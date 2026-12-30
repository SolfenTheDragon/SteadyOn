import Foundation
import WatchCore

/// Where the watch app keeps its state so the complication can read it.
///
/// The App Group needs signing. Without it the app uses its own folder and works normally, while the complication
/// can't see the state and shows a plain launch icon.
enum SharedStore {
    /// Nil without signing. The name comes from APP_ID in Signing.xcconfig.
    private static var groupFolder: URL? {
        guard let name = Bundle.main.object(forInfoDictionaryKey: "AppGroup") as? String,
              let folder = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: name),
              FileManager.default.isWritableFile(atPath: folder.path) else { return nil }
        return folder
    }

    private static func file(in folder: URL) -> URL { folder.appendingPathComponent("watch_state.json") }

    static func appStorage() throws -> FileWatchStorage {
        let own = try FileManager.default.url(
            for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true
        )
        guard let groupFolder else { return FileWatchStorage(url: file(in: own)) }
        // Signing was added later: carry the queue over so no event is lost.
        let (old, new) = (file(in: own), file(in: groupFolder))
        if FileManager.default.fileExists(atPath: old.path), !FileManager.default.fileExists(atPath: new.path) {
            do { try FileManager.default.moveItem(at: old, to: new) } catch { return FileWatchStorage(url: old) }
        }
        return FileWatchStorage(url: new)
    }

    /// For the complication, which only reads.
    static func stateForWidget() -> WatchState? {
        guard let groupFolder, let data = try? Data(contentsOf: file(in: groupFolder)) else { return nil }
        return try? JSONDecoder().decode(WatchState.self, from: data)
    }
}
