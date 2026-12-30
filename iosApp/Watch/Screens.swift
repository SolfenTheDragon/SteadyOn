import SwiftUI
import WatchCore
import WatchKit

// The same three screens as wearApp/Screens.kt: status, timer and result.

private let accent = Color(red: 0x9B / 255, green: 0xD1 / 255, blue: 0xCA / 255)
private let onAccent = Color(red: 0, green: 0x37 / 255, blue: 0x33 / 255)

struct RootView: View {
    let model: WatchModel
    @State private var answering = false
    @State private var slip: SlipReceipt?

    var body: some View {
        // Keeps the count right across midnight and lets an unanswered timer lapse.
        TimelineView(.periodic(from: .now, by: 20)) { context in
            // The later of the two, because the entry can be a little older than a timer that has just started.
            let now = max(context.date, Date())
            let view = model.state?.view(today: LocalDate(now, zone: currentZone()))
            let session = model.state?.activeSession(at: now)
            ZStack {
                if let view, view.configured {
                    if let session {
                        if answering {
                            ResultScreen(model: model, vaping: view.vaping, slip: $slip)
                        } else {
                            TimerScreen(session: session) { answering = true }
                        }
                    } else {
                        StatusScreen(model: model, view: view, slip: $slip)
                    }
                } else {
                    Text("open_phone_app").multilineTextAlignment(.center)
                }
            }
            .onChange(of: session) { answering = false }
            .onChange(of: model.openings) { answering = false }
        }
    }
}

private struct StatusScreen: View {
    let model: WatchModel
    let view: WatchView
    @Binding var slip: SlipReceipt?
    @State private var medicationLogged = false

    var body: some View {
        ScrollView {
            VStack(spacing: 6) {
                if let logged = slip {
                    Text("slip_logged").multilineTextAlignment(.center)
                    Choice("undo") {
                        if model.act({ engine -> Bool? in
                            try engine.undo(logged)
                            return true
                        }) != nil {
                            play(.success)
                            slip = nil
                        }
                    }
                } else {
                    DayCount(view: view)
                }
                Choice("craving", main: true) { _ = model.act { try $0.startCraving() } }
                if slip == nil {
                    Choice(view.days != nil && view.goal == .stop ? "slipped" : view.vaping ? "i_vaped" : "i_smoked") {
                        if let logged = model.act({ try $0.slipped() }) {
                            play(.success)
                            slip = logged
                        }
                    }
                }
                Choice(medicationLogged ? "medication_logged" : "medication") {
                    // Ignored while the confirmation shows, so a double tap logs one.
                    if !medicationLogged, model.act({ try $0.usedMedication() }) == true {
                        play(.success)
                        medicationLogged = true
                    }
                }
                Text("cravings_passed \(view.cravingsPassed)").font(.footnote)
                if view.waitingToSync { Text("waiting_to_sync").font(.footnote) }
            }
        }
        .task(id: slip) {
            guard slip != nil, (try? await Task.sleep(for: .seconds(15))) != nil else { return }
            slip = nil
        }
        .task(id: medicationLogged) {
            guard medicationLogged, (try? await Task.sleep(for: .seconds(4))) != nil else { return }
            medicationLogged = false
        }
    }
}

private struct DayCount: View {
    let view: WatchView

    var body: some View {
        if let days = view.days {
            VStack(spacing: 0) {
                Text("\(days)").font(.system(.largeTitle, design: .rounded))
                Text(label).font(.footnote).multilineTextAlignment(.center)
            }
            .accessibilityElement(children: .combine)
        } else {
            Text("practice").font(.headline)
        }
    }

    private var label: LocalizedStringKey {
        if view.goal == .cutDown { return view.vaping ? "days_cut_down_vape" : "days_cut_down" }
        return view.vaping ? "days_stop_vape" : "days_stop"
    }
}

private struct TimerScreen: View {
    let session: CravingSession
    let onAnswer: () -> Void
    @State private var phase: LocalizedStringKey = "let_it_pass"
    @State private var guide = BreathingGuide()
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.5)) { context in
            let left = min(max(session.endsAt.timeIntervalSince(context.date), 0), cravingTimer)
            ZStack {
                Circle().stroke(accent.opacity(0.25), lineWidth: 5)
                Circle().trim(from: 0, to: left / cravingTimer)
                    .stroke(accent, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                VStack(spacing: 4) {
                    Text(clockText(left)).font(.system(.title, design: .rounded)).monospacedDigit()
                    Text(phase).font(.footnote)
                    Button("answer", action: onAnswer).font(.footnote).buttonStyle(.bordered).fixedSize()
                }
            }
            .padding(4)
        }
        .task(id: session.endsAt) { await breathe() }
        // The system refuses a session until the app is fully open, which takes a moment from the complication.
        .onChange(of: scenePhase, initial: true) {
            if scenePhase == .active { guide.start() }
        }
        .onDisappear { guide.stop() }
    }

    private func breathe() async {
        var wait = 3.0
        while true {
            let left = session.endsAt.timeIntervalSinceNow
            guard left > 0 else { break }
            guard (try? await Task.sleep(for: .seconds(min(wait, left)))) != nil else { return }
            guard session.endsAt.timeIntervalSinceNow > 0 else { break }
            let breathingIn = phase != "breathe_in"
            phase = breathingIn ? "breathe_in" : "breathe_out"
            play(breathingIn ? .directionUp : .directionDown)
            wait = breathingIn ? 4 : 6
        }
        play(.success)
        onAnswer()
    }
}

private struct ResultScreen: View {
    let model: WatchModel
    let vaping: Bool
    @Binding var slip: SlipReceipt?

    var body: some View {
        ScrollView {
            VStack(spacing: 6) {
                Choice("it_passed", main: true) {
                    if answer({ try $0.passed() }) { play(.success) }
                }
                Choice("still_here") { _ = answer { try $0.stillHere() } }
                Choice(vaping ? "i_vaped" : "i_smoked") {
                    if let logged = model.act({ try $0.usedDuringCraving() }) {
                        play(.success)
                        slip = logged
                    }
                }
                // For a timer opened by accident, or no wish to answer. The craving stays logged.
                Choice("stop_timer") { _ = answer { try $0.stopTimer() } }
            }
        }
    }

    private func answer(_ block: (WatchEngine) throws -> Void) -> Bool {
        model.act { engine -> Bool? in
            try block(engine)
            return true
        } != nil
    }
}

/// The main choice has a solid fill, as on the phone; the others only a thin border.
private struct Choice: View {
    let title: LocalizedStringKey
    let main: Bool
    let action: () -> Void

    init(_ title: LocalizedStringKey, main: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.main = main
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Text(title).multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, minHeight: 44)
                .foregroundStyle(main ? onAccent : .primary)
                .background {
                    let shape = RoundedRectangle(cornerRadius: 16)
                    if main { shape.fill(accent) } else { shape.stroke(.secondary) }
                }
        }
        .buttonStyle(.plain)
    }
}

@MainActor private func play(_ haptic: WKHapticType) { WKInterfaceDevice.current().play(haptic) }

/// Keeps the app running when the wrist drops, so the breathing taps go on without looking.
@MainActor
private final class BreathingGuide {
    private var session: WKExtendedRuntimeSession?

    /// Safe to repeat. Starts again if the system ended the last session.
    func start() {
        if let session, session.state != .invalid { return }
        session = WKExtendedRuntimeSession()
        session?.start()
    }

    func stop() {
        session?.invalidate()
        session = nil
    }
}
