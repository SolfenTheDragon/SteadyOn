import Foundation
import Testing
@testable import WatchCore

private let root: URL = {
    if let path = ProcessInfo.processInfo.environment["FIXTURES"] { return URL(fileURLWithPath: path) }
    return URL(fileURLWithPath: #filePath)
        .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
        .deletingLastPathComponent().deletingLastPathComponent()
        .appendingPathComponent("protocol-fixtures")
}()

private func files(_ folder: String) throws -> [URL] {
    let found = try FileManager.default
        .contentsOfDirectory(at: root.appendingPathComponent(folder), includingPropertiesForKeys: nil)
        .filter { $0.pathExtension == "json" }
    try #require(!found.isEmpty)
    return found
}

private func object(_ data: Data) throws -> NSDictionary {
    try #require(try JSONSerialization.jsonObject(with: data) as? NSDictionary)
}

@Test func validFixturesRoundTrip() throws {
    for file in try files("valid") {
        let data = try Data(contentsOf: file)
        let message = try #require(decodeMessage(data), "\(file.lastPathComponent)")
        #expect(try object(encodeMessage(message)) == object(data), "\(file.lastPathComponent)")
    }
}

@Test func unknownFieldsAreIgnored() throws {
    let plain = decodeMessage(try Data(contentsOf: root.appendingPathComponent("valid/event_craving.json")))
    for file in try files("tolerated") {
        #expect(decodeMessage(try Data(contentsOf: file)) == plain, "\(file.lastPathComponent)")
    }
}

@Test func rejectedFixturesDecodeToNothing() throws {
    for file in try files("rejected") {
        #expect(decodeMessage(try Data(contentsOf: file)) == nil, "\(file.lastPathComponent)")
    }
}

@Test func damagedTextDecodesToNothing() {
    for text in ["", "{", "[]", "null", "7", "{\"v\":\"one\"}", "{\"v\":1}"] {
        #expect(decodeMessage(Data(text.utf8)) == nil, "\(text)")
    }
}

@Test func theWatchLearnsAboutVapes() throws {
    let data = try Data(contentsOf: root.appendingPathComponent("valid/snapshot_vaping.json"))
    guard case let .snapshot(snapshot)? = decodeMessage(data) else { throw ProtocolError.invalid }
    let today = try #require(LocalDate("2026-01-14"))
    #expect(WatchState(watchId: "w", snapshot: snapshot).view(today: today).vaping)
}

private struct ViewCase: Decodable {
    struct Expected: Decodable {
        var configured: Bool
        var goal: Goal?
        var days: Int?
        var cravingsPassed: Int
        var waiting: Bool
    }

    var name: String
    var today: LocalDate
    var snapshot: Snapshot
    var pending: [OutboxItem]
    var expected: Expected
}

@Test func watchViewCases() throws {
    let data = try Data(contentsOf: root.appendingPathComponent("watch_view_cases.json"))
    let cases = try JSONDecoder().decode([ViewCase].self, from: data)
    try #require(!cases.isEmpty)
    for item in cases {
        let view = WatchState(watchId: "w", snapshot: item.snapshot, outbox: item.pending).view(today: item.today)
        #expect(view.configured == item.expected.configured, "\(item.name)")
        #expect(view.goal == item.expected.goal, "\(item.name)")
        #expect(view.days == item.expected.days, "\(item.name)")
        #expect(view.cravingsPassed == item.expected.cravingsPassed, "\(item.name)")
        #expect(view.waitingToSync == item.expected.waiting, "\(item.name)")
    }
}
