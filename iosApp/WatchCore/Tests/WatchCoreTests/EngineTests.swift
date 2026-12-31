import Foundation
import Testing
@testable import WatchCore

private let zone = "America/New_York"

private final class Clock: @unchecked Sendable {
    var now = Date(timeIntervalSince1970: 1_768_057_200) // 2026-01-10 10:00 in New York
}

/// Keeps the encoded text, as the real storage keeps a file.
private final class MemoryStorage: WatchStorage, @unchecked Sendable {
    struct Full: Error {}
    var saved: Data?
    var failNextSave = false

    func load() -> WatchState? { saved.map { try! JSONDecoder().decode(WatchState.self, from: $0) } }

    func save(_ state: WatchState) throws {
        if failNextSave {
            failNextSave = false
            throw Full()
        }
        saved = try JSONEncoder().encode(state)
    }
}

private final class Wire: WatchTransport, @unchecked Sendable {
    var connected = true
    var toPhone: [Data] = []

    func send(_ message: Message) {
        guard connected, case .event = message else { return }
        toPhone.append(try! encodeMessage(message))
    }
}

/// A small stand-in for the phone. The real phone rules are tested in Kotlin.
private final class FakePhone {
    var datasetId = UUID().uuidString.lowercased()
    var habitId = UUID().uuidString.lowercased()
    var events: [String: Event] = [:]
    var acked: [String] = []
    var erased: [String] = []
    var revision: Int64 = 1

    func receive(_ data: Data) {
        guard case let .event(_, dataset, event)? = decodeMessage(data), dataset == datasetId else { return }
        revision += 1
        if events[event.id] == nil { events[event.id] = event }
        acked.removeAll { $0 == event.id }
        acked = Array(([event.id] + acked).prefix(200))
    }

    var cravingsPassed: Int {
        let deleted = Set(events.values.filter { $0.kind == .deletion }.compactMap(\.targetId))
        let outcomes = events.values
            .filter { $0.kind == .correction && $0.outcome != nil && !deleted.contains($0.id) }
            .sorted { ($0.occurredAtMs, $0.id) < ($1.occurredAtMs, $1.id) }
        return Dictionary(outcomes.map { ($0.targetId!, $0.outcome!) }, uniquingKeysWith: { $1 })
            .filter { events[$0.key] != nil && $0.value == .passed }.count
    }

    func snapshot() throws -> Snapshot {
        let deleted = Set(events.values.filter { $0.kind == .deletion }.compactMap(\.targetId))
        let dates = Set(events.values.filter { $0.kind == .use && !deleted.contains($0.id) }
            .map { LocalDate(Date(timeIntervalSince1970: Double($0.occurredAtMs) / 1000), zone: $0.zone) })
        let body = Snapshot(
            datasetId: datasetId, revision: revision, configured: true, habitId: habitId, goal: .stop,
            quitDate: LocalDate("2026-01-01"), useDaysBefore: 0, recentFrom: LocalDate("2026-01-01"),
            recentUseDates: dates.sorted(), cravingsPassed: cravingsPassed, planPrompt: nil,
            ackedEventIds: acked, erasedDatasetIds: erased
        )
        guard case let .snapshot(decoded)? = decodeMessage(try encodeMessage(.snapshot(body))) else {
            throw ProtocolError.invalid
        }
        return decoded
    }
}

@MainActor
private final class World {
    let clock = Clock()
    let storage = MemoryStorage()
    let wire = Wire()
    let phone = FakePhone()
    var engine: WatchEngine

    init(configured: Bool = true) throws {
        engine = try Self.makeEngine(storage, wire, clock)
        if configured { try engine.onSnapshot(phone.snapshot()) }
    }

    private static func makeEngine(_ storage: MemoryStorage, _ wire: Wire, _ clock: Clock) throws -> WatchEngine {
        try WatchEngine(storage: storage, transport: wire, now: { clock.now }, zone: { zone })
    }

    func restart() throws { engine = try Self.makeEngine(storage, wire, clock) }

    func settle() throws {
        engine.resendAll()
        while !wire.toPhone.isEmpty { phone.receive(wire.toPhone.removeFirst()) }
        try engine.onSnapshot(phone.snapshot())
    }

    var view: WatchView { engine.state.view(today: LocalDate(clock.now, zone: zone)) }
}

@MainActor @Suite struct EngineTests {
    @Test func nothingCanBeLoggedBeforeSetUp() throws {
        let world = try World(configured: false)
        #expect(!world.view.configured)
        #expect(try world.engine.startCraving() == nil)
        #expect(try world.engine.slipped() == nil)
        #expect(world.engine.state.outbox.isEmpty)
    }

    @Test func aTapShowsImmediatelyAndCrossesOnce() throws {
        let world = try World()
        try world.engine.startCraving()
        try world.engine.passed()
        #expect(world.view.cravingsPassed == 1)
        #expect(world.view.waitingToSync)
        try world.settle()
        #expect(world.view.cravingsPassed == 1)
        #expect(!world.view.waitingToSync)
        #expect(world.phone.events.count == 2)
    }

    @Test func nothingIsSentWhenSavingFails() throws {
        let world = try World()
        world.storage.failNextSave = true
        #expect(throws: MemoryStorage.Full.self) { try world.engine.slipped() }
        #expect(world.wire.toPhone.isEmpty)
        #expect(world.engine.state.outbox.isEmpty)
    }

    @Test func theTimerSurvivesARestart() throws {
        let world = try World()
        let session = try #require(try world.engine.startCraving())
        #expect(session.endsAt == world.clock.now.addingTimeInterval(180))
        try world.restart()
        #expect(world.engine.state.session == session)
    }

    @Test func startingAgainKeepsARunningTimerButNotAnOldOne() throws {
        let world = try World()
        let first = try #require(try world.engine.startCraving())
        world.clock.now += 12 * 60
        #expect(try world.engine.startCraving() == first)
        #expect(world.engine.state.outbox.count == 1)
        world.clock.now += 2 * 60
        #expect(world.engine.state.activeSession(at: world.clock.now) == nil)
        let second = try #require(try world.engine.startCraving())
        #expect(second.cravingId != first.cravingId)
        world.clock.now -= 5 * 3600
        #expect(try world.engine.startCraving()?.cravingId != second.cravingId)
        #expect(world.engine.state.outbox.count == 3)
    }

    @Test func offlineTapsSurviveARestartAndDaysMoveOn() throws {
        let world = try World()
        world.wire.connected = false
        try world.engine.slipped()
        try world.restart()
        #expect(world.view.days == 9)
        world.clock.now += 3 * 86_400
        #expect(world.view.days == 11)
        world.wire.connected = true
        try world.settle()
        #expect(world.view.days == 11)
        #expect(world.engine.state.outbox.isEmpty)
    }

    @Test func aDoubleTapLogsOneUseAndUndoRemovesIt() throws {
        let world = try World()
        try world.engine.startCraving()
        let slip = try #require(try world.engine.usedDuringCraving())
        #expect(try world.engine.usedDuringCraving() == nil)
        #expect(world.engine.state.outbox.filter { $0.event.kind == .use }.count == 1)
        try world.engine.undo(slip)
        world.clock.now += 86_400
        #expect(world.view.days == 10)
    }

    @Test func theTriggerGoesToTheSlipAndKeepsTheCount() throws {
        let world = try World()
        try world.engine.startCraving()
        let passed = try #require(try world.engine.passed())
        try world.engine.nameTrigger(passed, "coffee")
        #expect(world.view.cravingsPassed == 1)
        try world.engine.startCraving()
        let used = try #require(try world.engine.usedDuringCraving())
        try world.engine.nameTrigger(used, "stress")
        let events = world.engine.state.outbox.map(\.event)
        let named = events.filter { $0.trigger != nil }
        #expect(named.map(\.trigger) == ["coffee", "stress"])
        #expect(named[0].targetId == events.first { $0.kind == .craving }?.id)
        #expect(named[1].targetId == events.first { $0.kind == .use }?.id)
    }

    @Test func aCravingOpenedByAccidentAndAMedicationCanBeUndone() throws {
        let world = try World()
        try world.engine.startCraving()
        let craving = try #require(try world.engine.stopTimer())
        #expect(try world.engine.stopTimer() == nil)
        let medication = try #require(try world.engine.usedMedication())
        try world.engine.undo(craving)
        try world.engine.undo(medication)
        let events = world.engine.state.outbox.map(\.event)
        #expect(events.map(\.kind) == [.craving, .medication, .deletion, .deletion])
        #expect(events[2].targetId == events[0].id && events[3].targetId == events[1].id)
    }

    @Test func erasingThePhoneErasesTheWatch() throws {
        let world = try World()
        world.wire.connected = false
        try world.engine.slipped()
        try world.engine.startCraving()
        world.phone.erased = [world.phone.datasetId]
        world.phone.datasetId = UUID().uuidString.lowercased()
        world.phone.revision = 1
        world.phone.events = [:]
        try world.engine.onSnapshot(world.phone.snapshot())
        #expect(world.engine.state.outbox.isEmpty)
        #expect(world.engine.state.session == nil)
        #expect(world.engine.state.snapshot?.datasetId == world.phone.datasetId)
    }

    @Test func anOldSnapshotStillConfirmsButDoesNotReplaceANewerOne() throws {
        let world = try World()
        try world.engine.slipped()
        world.phone.receive(world.wire.toPhone.removeFirst())
        let old = try world.phone.snapshot()
        world.phone.revision += 5
        var newer = try world.phone.snapshot()
        newer.ackedEventIds = []
        try world.engine.onSnapshot(newer)
        #expect(world.engine.state.outbox.count == 1)
        try world.engine.onSnapshot(old)
        #expect(world.engine.state.outbox.isEmpty)
        #expect(world.engine.state.snapshot?.revision == newer.revision)
    }

    @Test func aBusyExchangeDoesNotResendRecentEvents() throws {
        let world = try World()
        try world.engine.slipped()
        world.wire.toPhone.removeAll()
        try world.engine.onSnapshot(world.phone.snapshot())
        #expect(world.wire.toPhone.isEmpty)
        world.clock.now += 31
        try world.engine.onSnapshot(world.phone.snapshot())
        #expect(world.wire.toPhone.count == 1)
    }

    @Test(arguments: 0..<60) func anyMixOfFailuresEndsInAgreement(seed: UInt64) throws {
        var random = SplitMix(state: seed)
        let world = try World()
        var logged: [String: Event] = [:]
        var last: LogReceipt?
        var snapshots: [Snapshot] = []
        for _ in 0..<150 {
            switch Int.random(in: 0..<17, using: &random) {
            case 0, 1: try world.engine.startCraving()
            case 2: last = try world.engine.passed() ?? last
            case 3: try world.engine.stillHere()
            case 4: last = try world.engine.usedDuringCraving() ?? last
            case 5: last = try world.engine.slipped()
            case 6: if let last { try world.engine.undo(last) }
            case 13: last = try world.engine.usedMedication()
            case 14: last = try world.engine.stopTimer() ?? last
            case 15: if let last { try world.engine.nameTrigger(last, "coffee") }
            case 7, 8:
                if let index = world.wire.toPhone.indices.randomElement(using: &random) {
                    world.phone.receive(world.wire.toPhone[index])
                    if Bool.random(using: &random) { world.wire.toPhone.remove(at: index) }
                }
            case 9: snapshots.append(try world.phone.snapshot())
            case 10: if let old = snapshots.randomElement(using: &random) { try world.engine.onSnapshot(old) }
            case 11: world.wire.toPhone.removeAll()
            case 12: try world.restart()
            default:
                world.wire.connected = Bool.random(using: &random)
                world.clock.now += Double.random(in: 1...50_000, using: &random)
            }
            for item in world.engine.state.outbox { logged[item.event.id] = item.event }
        }
        world.wire.connected = true
        try world.settle()
        try world.settle()
        #expect(world.engine.state.outbox.isEmpty)
        #expect(world.phone.events == logged)
        #expect(world.view.cravingsPassed == world.phone.cravingsPassed)
    }
}

@Test func theTimerReadsLikeAClock() {
    #expect([180, 179.4, 65, 9.1, 0.2, 0].map(clockText) == ["3:00", "3:00", "1:05", "0:10", "0:01", "0:00"])
}

@Suite struct LocalDateTests {
    @Test func countsDaysAcrossDaylightSaving() throws {
        let start = try #require(LocalDate("2026-03-07"))
        #expect(start.days(until: try #require(LocalDate("2026-03-09"))) == 2)
        #expect(start.days(until: try #require(LocalDate("2027-03-07"))) == 365)
    }

    @Test func usesTheZoneOfTheEvent() {
        let moment = Date(timeIntervalSince1970: 1_767_510_000) // 2026-01-04 07:00 UTC
        #expect(LocalDate(moment, zone: "America/Los_Angeles").description == "2026-01-03")
        #expect(LocalDate(moment, zone: "America/New_York").description == "2026-01-04")
        #expect(LocalDate(moment, zone: "Mars/Olympus").description == "2026-01-04")
    }

    @Test(arguments: ["2026-02-30", "2026-1-1", "20260101", "", "2026-13-01", "2026-01-01T00"])
    func refusesBadDates(text: String) { #expect(LocalDate(text) == nil) }
}

private struct SplitMix: RandomNumberGenerator {
    var state: UInt64

    mutating func next() -> UInt64 {
        state &+= 0x9E37_79B9_7F4A_7C15
        var z = state
        z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
        z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
        return z ^ (z >> 31)
    }
}
