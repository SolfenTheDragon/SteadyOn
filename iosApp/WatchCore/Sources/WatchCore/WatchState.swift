import Foundation

private let maxErasedIds = 20
public let cravingTimer: TimeInterval = 180
private let answerWindow: TimeInterval = 600

public struct OutboxItem: Codable, Equatable, Sendable {
    public var datasetId: String
    public var event: Event

    public init(datasetId: String, event: Event) {
        self.datasetId = datasetId
        self.event = event
    }
}

/// A running craving timer. Storing the end time lets it survive a restart.
public struct CravingSession: Codable, Equatable, Sendable {
    public var datasetId: String
    public var habitId: String
    public var cravingId: String
    public var endsAt: Date
}

/// Rounded up, so the timer starts at 3:00 and reaches 0:00 only when it is over.
public func clockText(_ left: TimeInterval) -> String {
    let seconds = Int(left.rounded(.up))
    return "\(seconds / 60):" + (seconds % 60 < 10 ? "0" : "") + "\(seconds % 60)"
}

/// What the watch shows: the snapshot plus events the phone has not confirmed.
public struct WatchView: Equatable, Sendable {
    public var configured: Bool
    public var goal: Goal?
    /// Nil during the practice period.
    public var days: Int?
    public var cravingsPassed: Int
    public var planPrompt: String?
    public var waitingToSync: Bool
    public var vaping = false
    public var planTrigger: String?
    public var triggers: [String] = []
    /// Nil unless cutting down on cigarettes. Also counted before the start date.
    public var usedToday: Double?
    public var usualPerDay: Double?
    /// Today's number from the schedule.
    public var limit: Int?
    /// When today's last one was logged.
    public var lastToday: Date?
    public var hours: WakingHours?

    /// The last one plus an even share of the waking day. The phone has the same rule in Schedule.kt. Never a prompt: it
    /// is nil once that time has come, when today's number is reached, after bedtime and on the next day.
    public func nextFits(at now: Date, zone: String) -> Date? {
        guard let limit, limit > 0, let hours, let lastToday, lastToday <= now, (usedToday ?? 0) < Double(limit) else { return nil }
        let next = lastToday.addingTimeInterval(Double(hours.minutes / limit) * 60)
        let today = LocalDate(now, zone: zone)
        guard next > now, LocalDate(next, zone: zone) == today else { return nil }
        if hours.bed > hours.wake, minuteOfDay(next, zone: zone) >= hours.bed { return nil }
        return next
    }
}

func minuteOfDay(_ date: Date, zone: String) -> Int {
    var calendar = Calendar(identifier: .gregorian)
    calendar.timeZone = TimeZone(identifier: zone) ?? TimeZone(secondsFromGMT: 0)!
    let parts = calendar.dateComponents([.hour, .minute], from: date)
    return parts.hour! * 60 + parts.minute!
}

/// Everything the watch keeps. Always saved as a whole.
public struct WatchState: Codable, Equatable, Sendable {
    public var watchId: String
    public var snapshot: Snapshot?
    public var outbox: [OutboxItem] = []
    public var erasedDatasetIds: [String] = []
    public var session: CravingSession?

    public init(watchId: String, snapshot: Snapshot? = nil, outbox: [OutboxItem] = []) {
        self.watchId = watchId
        self.snapshot = snapshot
        self.outbox = outbox
    }

    /// Applies a snapshot by the steps under "Watch rules" in docs/PROTOCOL.md.
    public mutating func receive(_ incoming: Snapshot) {
        for id in incoming.erasedDatasetIds ?? [] where !erasedDatasetIds.contains(id) { erasedDatasetIds.append(id) }
        erasedDatasetIds = Array(erasedDatasetIds.suffix(maxErasedIds))
        let erased = Set(erasedDatasetIds)
        outbox.removeAll { erased.contains($0.datasetId) }
        if let saved = snapshot, erased.contains(saved.datasetId) { snapshot = nil }
        if let running = session, erased.contains(running.datasetId) { session = nil }
        if erased.contains(incoming.datasetId) { return }

        let acked = Set(incoming.ackedEventIds ?? [])
        outbox.removeAll { acked.contains($0.event.id) }
        if let saved = snapshot, saved.datasetId == incoming.datasetId, incoming.revision < saved.revision { return }
        snapshot = incoming
    }

    public func view(today: LocalDate) -> WatchView {
        guard let snapshot, snapshot.configured else {
            return WatchView(configured: false, cravingsPassed: 0, waitingToSync: !outbox.isEmpty)
        }
        let pending = outbox
            .filter { $0.datasetId == snapshot.datasetId && $0.event.habitId == snapshot.habitId }
            .map(\.event)
        let deleted = Set(pending.filter { $0.kind == .deletion }.compactMap(\.targetId))

        var days: Int?
        if let quitDate = snapshot.quitDate, quitDate <= today {
            // The watch never corrects the time or amount of a use, so deletions are the only changes to apply.
            let pendingDates = pending
                .filter { $0.kind == .use && ($0.quantity ?? 1) > 0 && !deleted.contains($0.id) }
                .map(\.localDate)
            let dates = Set((snapshot.recentUseDates ?? []) + pendingDates).filter { $0 >= quitDate && $0 < today }
            days = max(0, quitDate.days(until: today) - (snapshot.useDaysBefore ?? 0) - dates.count)
        }
        var view = WatchView(
            configured: true,
            goal: snapshot.goal,
            days: days,
            cravingsPassed: (snapshot.cravingsPassed ?? 0) + Self.pendingPassed(pending, deleted: deleted),
            planPrompt: snapshot.planPrompt,
            waitingToSync: !outbox.isEmpty,
            vaping: snapshot.vaping == true,
            planTrigger: snapshot.planTrigger,
            triggers: snapshot.triggers ?? [],
            usualPerDay: snapshot.usualPerDay
        )
        // From the stop day on, only days count, also if it comes while the phone is away.
        let counting = snapshot.goal == .cutDown || snapshot.quitDate.map { today < $0 } ?? true
        if let amounts = snapshot.recentAmounts, counting {
            let synced = amounts.filter { $0.date == today }
            let unsent = pending.filter {
                $0.kind == .use && ($0.quantity ?? 1) > 0 && !deleted.contains($0.id) && $0.localDate == today
            }
            view.usedToday = synced.reduce(0) { $0 + $1.amount } + unsent.reduce(0) { $0 + ($1.quantity ?? 1) }
            view.lastToday = (synced.compactMap(\.lastMs) + unsent.map(\.occurredAtMs)).max()
                .map { Date(timeIntervalSince1970: Double($0) / 1000) }
            view.limit = (snapshot.limits ?? []).filter { $0.from <= today }.max { $0.from < $1.from }?.perDay
            view.hours = snapshot.hours
        }
        return view
    }

    /// The timer to show. One left unanswered for ten minutes is over: the craving stays logged without an outcome,
    /// and the next one can start. An end time further off than the timer is long means the clock was moved back.
    public func activeSession(at now: Date) -> CravingSession? {
        guard let session else { return nil }
        let left = session.endsAt.timeIntervalSince(now)
        return (-answerWindow...cravingTimer + 60).contains(left) ? session : nil
    }

    /// The craving itself may already be on the phone while its outcome is still waiting here.
    private static func pendingPassed(_ pending: [Event], deleted: Set<String>) -> Int {
        var latest: [String: Event] = [:]
        for event in pending where event.outcome != nil && !deleted.contains(event.id) {
            guard event.kind == .craving || event.kind == .correction else { continue }
            let cravingId = event.targetId ?? event.id
            if let current = latest[cravingId], !isLater(event, than: current) { continue }
            latest[cravingId] = event
        }
        return latest.count { !deleted.contains($0.key) && $0.value.outcome == .passed }
    }

    private static func isLater(_ a: Event, than b: Event) -> Bool {
        if (a.kind == .correction) != (b.kind == .correction) { return a.kind == .correction }
        return (a.occurredAtMs, a.id) > (b.occurredAtMs, b.id)
    }
}
