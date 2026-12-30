import Foundation
import Testing
@testable import WatchCore

@Suite struct StorageTests {
    private let folder: URL

    init() throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    private func state(_ kind: EventKind) -> WatchState {
        let id = UUID().uuidString.lowercased()
        let event = Event(id: id, habitId: id, kind: kind, occurredAtMs: 1_768_057_200_123, zone: "UTC", source: "watch:\(id)")
        var state = WatchState(watchId: id, outbox: [OutboxItem(datasetId: id, event: event)])
        state.session = CravingSession(datasetId: id, habitId: id, cravingId: id, endsAt: Date(timeIntervalSince1970: 1_768_057_380.5))
        return state
    }

    @Test func theNewestSaveReplacesTheLastAndLeavesNothingBehind() throws {
        defer { try? FileManager.default.removeItem(at: folder) }
        let storage = FileWatchStorage(url: folder.appendingPathComponent("state.json"))
        #expect(storage.load() == nil)
        for saved in [state(.craving), state(.use)] {
            try storage.save(saved)
            #expect(storage.load() == saved)
        }
        #expect(try FileManager.default.contentsOfDirectory(atPath: folder.path) == ["state.json"])
    }

    @Test func aFailedSaveIsReported() {
        let missing = folder.appendingPathComponent("missing/state.json")
        #expect(throws: (any Error).self) { try FileWatchStorage(url: missing).save(state(.use)) }
        try? FileManager.default.removeItem(at: folder)
    }

    @Test func aDamagedFileIsKeptAside() throws {
        defer { try? FileManager.default.removeItem(at: folder) }
        let url = folder.appendingPathComponent("state.json")
        try Data("{".utf8).write(to: url)
        #expect(FileWatchStorage(url: url).load() == nil)
        #expect(try FileManager.default.contentsOfDirectory(atPath: folder.path) == ["state.json.damaged"])
    }
}
