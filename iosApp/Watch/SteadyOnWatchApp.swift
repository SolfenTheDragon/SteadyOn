import SwiftUI
import WatchCore
import WidgetKit

@MainActor @Observable
final class WatchModel {
    private(set) var state: WatchState?
    /// Counts taps on the complication, which return to a running timer even from the result screen.
    private(set) var openings = 0
    private var engine: WatchEngine?
    private let link = PhoneLink()

    init() {
        do {
            let engine = try WatchEngine(storage: SharedStore.appStorage(), transport: link)
            self.engine = engine
            state = engine.state
            engine.onChange = { [weak self] in self?.show() }
            link.onSnapshot = { snapshot in try? engine.onSnapshot(snapshot) }
            link.onReady = { engine.onLaunch() }
            link.activate()
        } catch {
            // Storage could not be opened. Nothing is logged, so nothing is falsely confirmed.
            state = nil
        }
    }

    private func show() {
        let before = state
        state = engine?.state
        // Craving taps don't change the watch face, and the system limits how often it is redrawn.
        let today = LocalDate(Date(), zone: TimeZone.current.identifier)
        if before?.view(today: today).days != state?.view(today: today).days { WidgetCenter.shared.reloadAllTimelines() }
    }

    /// Returns nil if nothing was saved. The caller then confirms nothing, and the screen hasn't changed.
    func act<T>(_ block: (WatchEngine) throws -> T?) -> T? {
        guard let engine else { return nil }
        return try? block(engine)
    }

    /// From the complication. A timer that is still running is kept.
    func openTimer() {
        openings += 1
        _ = act { try $0.startCraving() }
    }
}

@main
struct SteadyOnWatchApp: App {
    @State private var model = WatchModel()

    var body: some Scene {
        WindowGroup {
            RootView(model: model).onOpenURL { url in
                if url == cravingURL { model.openTimer() }
            }
        }
    }
}
