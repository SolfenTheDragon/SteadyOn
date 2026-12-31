import Foundation

// Swift side of docs/PROTOCOL.md. Kotlin has its own copy; both are tested against protocol-fixtures/.

public let protocolVersion = 1

public enum EventKind: String, Codable, Sendable {
    case craving, use, medication
    case checkIn = "check_in"
    case correction, deletion

    var refersToAnother: Bool { self == .correction || self == .deletion }
}

public enum CravingOutcome: String, Codable, Sendable {
    case passed
    case stillHere = "still_here"
    case used
}

public enum Goal: String, Codable, Sendable {
    case stop
    case cutDown = "cut_down"
}

public struct Event: Codable, Equatable, Sendable {
    public var id: String
    public var habitId: String
    public var kind: EventKind
    public var occurredAtMs: Int64
    public var zone: String
    public var source: String
    public var schema: Int = 1
    public var quantity: Double?
    public var strength: Int?
    public var trigger: String?
    public var outcome: CravingOutcome?
    public var targetId: String?
    public var newOccurredAtMs: Int64?
    public var newZone: String?

    public init(
        id: String, habitId: String, kind: EventKind, occurredAtMs: Int64, zone: String, source: String,
        outcome: CravingOutcome? = nil, targetId: String? = nil
    ) {
        self.id = id
        self.habitId = habitId
        self.kind = kind
        self.occurredAtMs = occurredAtMs
        self.zone = zone
        self.source = source
        self.outcome = outcome
        self.targetId = targetId
    }

    /// Where the event happened, not where the watch is now.
    var localDate: LocalDate { LocalDate(Date(timeIntervalSince1970: Double(occurredAtMs) / 1000), zone: zone) }

    func validate() throws {
        try requireUUID(id)
        try requireUUID(habitId)
        if let targetId { try requireUUID(targetId) }
        guard kind.refersToAnother == (targetId != nil) else { throw ProtocolError.invalid }
        guard kind == .correction || (newOccurredAtMs == nil && newZone == nil) else { throw ProtocolError.invalid }
        if let strength, !(1...5).contains(strength) { throw ProtocolError.invalid }
        if let quantity, quantity < 0 || !quantity.isFinite { throw ProtocolError.invalid }
    }
}

public struct DayAmount: Codable, Equatable, Sendable {
    public var date: LocalDate
    public var amount: Double
    /// When the day's last one was logged.
    public var lastMs: Int64?
}

/// The most cigarettes a day from this date until the next step. Nil ends the schedule.
public struct DailyLimit: Codable, Equatable, Sendable {
    public var from: LocalDate
    public var perDay: Int?
}

/// Minutes after midnight. `bed` may be after midnight.
public struct WakingHours: Codable, Equatable, Sendable {
    public var wake: Int
    public var bed: Int

    public init(wake: Int, bed: Int) {
        self.wake = wake
        self.bed = bed
    }

    var minutes: Int { bed > wake ? bed - wake : bed - wake + 1440 }
}

public struct Snapshot: Codable, Equatable, Sendable {
    public var datasetId: String
    public var revision: Int64
    public var configured: Bool
    public var habitId: String?
    public var goal: Goal?
    public var quitDate: LocalDate?
    public var useDaysBefore: Int?
    public var recentFrom: LocalDate?
    public var recentUseDates: [LocalDate]?
    public var cravingsPassed: Int?
    public var planPrompt: String?
    /// Only sent for vapes.
    public var vaping: Bool?
    /// The plan's trigger: a stored ID, or the person's own words.
    public var planTrigger: String?
    /// The person's own, most used first. The watch adds the standard ones after them.
    public var triggers: [String]?
    /// Only when cutting down on cigarettes, or before a stop day with a schedule. Nil means there is no amount to show.
    public var recentAmounts: [DayAmount]?
    public var usualPerDay: Double?
    /// The step that applied when the snapshot was made, and the later ones.
    public var limits: [DailyLimit]?
    /// Nil when the person doesn't want to see the next time.
    public var hours: WakingHours?
    public var ackedEventIds: [String]?
    public var erasedDatasetIds: [String]?

    func validate() throws {
        try requireUUID(datasetId)
        if configured {
            guard let habitId, goal != nil else { throw ProtocolError.invalid }
            try requireUUID(habitId)
        }
        for amount in (recentAmounts ?? []).map(\.amount) + [usualPerDay ?? 0] {
            guard amount >= 0, amount.isFinite else { throw ProtocolError.invalid }
        }
        guard (limits ?? []).allSatisfy({ ($0.perDay ?? 0) >= 0 }) else { throw ProtocolError.invalid }
        if let hours {
            guard (0..<1440).contains(hours.wake), (0..<1440).contains(hours.bed) else { throw ProtocolError.invalid }
        }
    }
}

public enum Message: Equatable, Sendable {
    case event(watchId: String, datasetId: String, event: Event)
    case hello(watchId: String)
    case snapshot(Snapshot)
}

enum ProtocolError: Error { case invalid }

private func requireUUID(_ text: String) throws {
    // UUID(uuidString:) also accepts capitals, which would break comparison with the phone's IDs.
    guard text.utf8.count == 36, text == text.lowercased(), UUID(uuidString: text) != nil else {
        throw ProtocolError.invalid
    }
}

private struct Header: Codable {
    var v: Int
    var type: String
}

private struct EventBody: Codable {
    var watchId: String
    var datasetId: String
    var event: Event
}

private struct HelloBody: Codable {
    var watchId: String
}

/// Writes the header and body into one flat JSON object.
private struct Flat<Body: Encodable>: Encodable {
    var header: Header
    var body: Body

    func encode(to encoder: Encoder) throws {
        try header.encode(to: encoder)
        try body.encode(to: encoder)
    }
}

public func encodeMessage(_ message: Message) throws -> Data {
    let encoder = JSONEncoder()
    encoder.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
    func flat(_ type: String, _ body: some Encodable) throws -> Data {
        try encoder.encode(Flat(header: Header(v: protocolVersion, type: type), body: body))
    }
    switch message {
    case let .event(watchId, datasetId, event):
        return try flat("event", EventBody(watchId: watchId, datasetId: datasetId, event: event))
    case let .hello(watchId):
        return try flat("hello", HelloBody(watchId: watchId))
    case let .snapshot(snapshot):
        return try flat("snapshot", snapshot)
    }
}

/// Returns nil for anything damaged, unknown or newer than this app.
public func decodeMessage(_ data: Data) -> Message? {
    let decoder = JSONDecoder()
    guard let header = try? decoder.decode(Header.self, from: data), (1...protocolVersion).contains(header.v) else {
        return nil
    }
    do {
        switch header.type {
        case "event":
            let body = try decoder.decode(EventBody.self, from: data)
            try requireUUID(body.watchId)
            try requireUUID(body.datasetId)
            try body.event.validate()
            return .event(watchId: body.watchId, datasetId: body.datasetId, event: body.event)
        case "hello":
            let body = try decoder.decode(HelloBody.self, from: data)
            try requireUUID(body.watchId)
            return .hello(watchId: body.watchId)
        case "snapshot":
            let snapshot = try decoder.decode(Snapshot.self, from: data)
            try snapshot.validate()
            return .snapshot(snapshot)
        default:
            return nil
        }
    } catch {
        return nil
    }
}
