import SteadyOnShared
import SwiftUI

@main
struct SteadyOnApp: App {
    // Created at launch, so events queued by the watch are received even if no screen opens.
    private let shared = IosApp()
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            SharedScreen(shared: shared).ignoresSafeArea()
        }
        .onChange(of: phase) { _, now in
            if now == .active { shared.onOpened() }
        }
    }
}

/// Hosts the Compose Multiplatform screens.
private struct SharedScreen: UIViewControllerRepresentable {
    let shared: IosApp

    func makeUIViewController(context: Context) -> UIViewController { shared.viewController() }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
