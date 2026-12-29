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
    public var ackedEventIds: [String]?
    public var erasedDatasetIds: [String]?

    func validate() throws {
        try requireUUID(datasetId)
        if configured {
            guard let habitId, goal != nil else { throw ProtocolError.invalid }
            try requireUUID(habitId)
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
