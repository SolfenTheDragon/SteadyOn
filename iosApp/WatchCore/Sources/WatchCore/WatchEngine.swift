import Foundation

public protocol WatchStorage: Sendable {
    func load() -> WatchState?
    /// Must be atomic and must not return before the data is safely stored.
    func save(_ state: WatchState) throws
}

/// Sending is best effort; the outbox is what guarantees delivery.
public protocol WatchTransport: Sendable {
    func send(_ message: Message)
}

/// What "Slipped" or "I smoked" logged, kept so it can be undone.
public struct SlipReceipt: Equatable, Sendable {
    let items: [OutboxItem]
}

/// Same behavior as the Kotlin WatchEngine used on Wear OS.
@MainActor
public final class WatchEngine {
    public private(set) var state: WatchState
    /// Called after every saved change.
    public var onChange: (() -> Void)?

    private let storage: WatchStorage
    private let transport: WatchTransport
    private let now: () -> Date
    private let zone: () -> String
    private let newId: () -> String
    private let timerLength: TimeInterval
    private let resendPause: TimeInterval = 30
    private var lastSent: [String: Date] = [:]

    public init(
        storage: WatchStorage,
        transport: WatchTransport,
        now: @escaping () -> Date = { Date() },
        zone: @escaping () -> String = currentZone,
        newId: @escaping () -> String = { UUID().uuidString.lowercased() },
        timerLength: TimeInterval = cravingTimer
    ) throws {
        self.storage = storage
        self.transport = transport
        self.now = now
        self.zone = zone
        self.newId = newId
        self.timerLength = timerLength
        if let saved = storage.load() {
            state = saved
        } else {
            state = WatchState(watchId: newId())
            try storage.save(state)
        }
    }

    public func onLaunch() {
        transport.send(.hello(watchId: state.watchId))
        resendAll()
    }

    public func onSnapshot(_ snapshot: Snapshot) throws {
        try change { state in
            state.receive(snapshot)
            return []
        }
        // The pause stops a busy exchange from resending events whose confirmation is already on its way.
        let time = now()
        send(state.outbox.filter { item in
            lastSent[item.event.id].map { abs(time.timeIntervalSince($0)) > resendPause } ?? true
        })
    }

    /// Safe to repeat: the phone ignores IDs it already has.
    public func resendAll() { send(state.outbox) }

    /// Logs the craving when the timer starts, so it counts even if the person walks away. A timer that is still
    /// active is kept, so a double tap or a tap on the complication adds nothing.
    @discardableResult
    public func startCraving() throws -> CravingSession? {
        if let running = state.activeSession(at: now()) { return running }
        guard let craving = newItem(.craving) else { return nil }
        let session = CravingSession(
            datasetId: craving.datasetId, habitId: craving.event.habitId, cravingId: craving.event.id,
            endsAt: now().addingTimeInterval(timerLength)
        )
        try change { state in
            state.session = session
            return [craving]
        }
        return session
    }

    /// Leaves the craving logged without an outcome.
    public func stopTimer() throws {
        try change { state in
            state.session = nil
            return []
        }
    }

    public func passed() throws {
        guard let session = state.session else { return }
        let item = outcome(session, .passed)
        try change { state in
            state.session = nil
            return [item]
        }
    }

    /// Records the answer and restarts the timer for the same craving.
    public func stillHere() throws {
        guard var session = state.session else { return }
        let item = outcome(session, .stillHere)
        session.endsAt = now().addingTimeInterval(timerLength)
        try change { state in
            state.session = session
            return [item]
        }
    }

    /// Returns nil when the timer was already answered, so a double tap logs one use.
    @discardableResult
    public func usedDuringCraving() throws -> SlipReceipt? {
        guard let session = state.session else { return nil }
        let items = [outcome(session, .used), item(session.datasetId, session.habitId, .use)]
        try change { state in
            state.session = nil
            return items
        }
        return SlipReceipt(items: items)
    }

    @discardableResult
    public func slipped() throws -> SlipReceipt? {
        guard let item = newItem(.use) else { return nil }
        try change { _ in [item] }
        return SlipReceipt(items: [item])
    }

    @discardableResult
    public func usedMedication() throws -> Bool {
        guard let item = newItem(.medication) else { return false }
        try change { _ in [item] }
        return true
    }

    public func undo(_ slip: SlipReceipt) throws {
        let deletions = slip.items.map { target in
            var deletion = item(target.datasetId, target.event.habitId, .deletion)
            deletion.event.targetId = target.event.id
            return deletion
        }
        try change { _ in deletions }
    }

    /// Uses the session's own dataset, in case the phone was reinstalled while the timer ran.
    private func outcome(_ session: CravingSession, _ result: CravingOutcome) -> OutboxItem {
        var item = item(session.datasetId, session.habitId, .correction)
        item.event.targetId = session.cravingId
        item.event.outcome = result
        return item
    }

    private func newItem(_ kind: EventKind) -> OutboxItem? {
        guard let snapshot = state.snapshot, snapshot.configured, let habitId = snapshot.habitId else { return nil }
        return item(snapshot.datasetId, habitId, kind)
    }

    private func item(_ datasetId: String, _ habitId: String, _ kind: EventKind) -> OutboxItem {
        OutboxItem(datasetId: datasetId, event: Event(
            id: newId(), habitId: habitId, kind: kind, occurredAtMs: Int64((now().timeIntervalSince1970 * 1000).rounded()),
            zone: zone(), source: "watch:\(state.watchId)"
        ))
    }

    /// Saves before returning, so callers may confirm or vibrate afterwards. If saving throws, nothing changes.
    private func change(_ block: (inout WatchState) -> [OutboxItem]) throws {
        var next = state
        let items = block(&next)
        let added = items.filter { !next.erasedDatasetIds.contains($0.datasetId) }
        next.outbox += added
        if next != state {
            try storage.save(next)
            state = next
            onChange?()
        }
        send(added)
    }

    private func send(_ items: [OutboxItem]) {
        for item in items {
            lastSent[item.event.id] = now()
            transport.send(.event(watchId: state.watchId, datasetId: item.datasetId, event: item.event))
        }
        let queued = Set(state.outbox.map(\.event.id))
        lastSent = lastSent.filter { queued.contains($0.key) }
    }
}

/// One JSON file, replaced as a whole.
public struct FileWatchStorage: WatchStorage {
    private let url: URL

    public init(url: URL) { self.url = url }

    public func load() -> WatchState? {
        guard let data = try? Data(contentsOf: url) else { return nil }
        if let state = try? JSONDecoder().decode(WatchState.self, from: data) { return state }
        // Keep the damaged file so nothing is silently lost.
        let aside = url.appendingPathExtension("damaged")
        try? FileManager.default.removeItem(at: aside)
        try? FileManager.default.moveItem(at: url, to: aside)
        return nil
    }

    public func save(_ state: WatchState) throws {
        let new = url.appendingPathExtension("new")
        try JSONEncoder().encode(state).write(to: new)
        guard Self.waitForDisk(new), rename(new.path, url.path) == 0 else { throw CocoaError(.fileWriteUnknown) }
        // The old or new file is complete either way, so a folder that can't be flushed isn't an error.
        _ = Self.waitForDisk(url.deletingLastPathComponent())
    }

    /// Without this, a flat battery can lose the newest log after the watch already confirmed it.
    private static func waitForDisk(_ url: URL) -> Bool {
        let file = open(url.path, O_RDONLY)
        guard file >= 0 else { return false }
        defer { close(file) }
        #if canImport(Darwin)
        // On Apple systems fsync alone leaves the data in the drive's own memory.
        if fcntl(file, F_FULLFSYNC) == 0 { return true }
        #endif
        return fsync(file) == 0
    }
}
