import SwiftUI
import WatchCore
import WidgetKit

@MainActor @Observable
final class WatchModel {
    private(set) var state: WatchState?
    private var engine: WatchEngine?
    private let link = PhoneLink()

    init() {
        do {
            let engine = try WatchEngine(storage: SharedStore.appStorage(), transport: link)
            self.engine = engine
            state = engine.state
            engine.onChange = { [weak self] in
                self?.state = self?.engine?.state
                WidgetCenter.shared.reloadAllTimelines()
            }
            link.onSnapshot = { snapshot in try? engine.onSnapshot(snapshot) }
            link.onReady = { engine.onLaunch() }
            link.activate()
        } catch {
            // Storage could not be opened. Nothing is logged, so nothing is falsely confirmed.
            state = nil
        }
    }

    func logPassedCraving() {
        guard let engine else { return }
        do {
            try engine.startCraving()
            try engine.passed()
        } catch {
            // Not saved, so the count does not change.
        }
    }
}

@main
struct SteadyOnWatchApp: App {
    @State private var model = WatchModel()

    var body: some Scene {
        WindowGroup { SyncCheck(model: model) }
    }
}

/// Milestone 1 only: proves the phone link. Milestone 3 replaces it with the real screens.
private struct SyncCheck: View {
    let model: WatchModel

    var body: some View {
        let view = model.state?.view(today: LocalDate(Date(), zone: TimeZone.current.identifier))
        ScrollView {
            if let view, view.configured {
                if let days = view.days { Text("Days: \(days)") }
                Text("Cravings passed: \(view.cravingsPassed)")
                Button("Log passed craving") { model.logPassedCraving() }
                if view.waitingToSync { Text("Waiting to sync") }
            } else {
                Text("Open SteadyOn on your phone to set it up.")
            }
        }
    }
}
