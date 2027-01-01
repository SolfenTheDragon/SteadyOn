import SwiftUI
import WatchCore
import WatchKit

// The same screens as wearApp/Screens.kt: status, timer and result, with one optional question afterwards.

private let accent = Color(red: 0x9B / 255, green: 0xD1 / 255, blue: 0xCA / 255)
private let onAccent = Color(red: 0, green: 0x37 / 255, blue: 0x33 / 255)

/// The last thing logged, while it can still be undone or explained.
private struct Recent: Equatable {
    enum Kind { case craving, passed, slip, medication }
    var kind: Kind
    var log: LogReceipt
}

private enum Tool: Hashable { case breathe, plan, move }

struct RootView: View {
    let model: WatchModel
    @State private var answering = false
    @State private var tool = Tool.breathe
    @State private var recent: Recent?
    @State private var question: Recent?

    var body: some View {
        // Keeps the count right across midnight and lets an unanswered timer lapse.
        TimelineView(.periodic(from: .now, by: 20)) { context in
            // The later of the two, because the entry can be a little older than a timer that has just started.
            let now = max(context.date, Date())
            let view = model.state?.view(today: LocalDate(now, zone: currentZone()))
            let session = model.state?.activeSession(at: now)
            ZStack {
                if let view, view.configured {
                    let tools: [Tool] = view.planPrompt == nil ? [.breathe, .move] : [.breathe, .plan, .move]
                    if let session {
                        if answering {
                            ResultScreen(model: model, vaping: view.vaping, recent: $recent, question: $question) {
                                // What was tried didn't help enough, so offer the next thing.
                                let next = (tools.firstIndex(of: tool) ?? 0) + 1
                                tool = tools[next % tools.count]
                            }
                        } else {
                            TimerScreen(session: session, view: view, tools: tools, tool: $tool) { answering = true }
                        }
                    } else if let asked = question {
                        TriggerQuestion(model: model, view: view, about: asked) { question = nil }
                    } else {
                        StatusScreen(model: model, view: view, now: now, recent: $recent, question: $question)
                    }
                } else {
                    Text("open_phone_app").multilineTextAlignment(.center)
                }
            }
            .onChange(of: session) { answering = false }
            .onChange(of: session?.cravingId) {
                guard session != nil else { return }
                // A new craving matters more than a question about the last one.
                tool = .breathe
                recent = nil
                question = nil
            }
            .onChange(of: model.openings) { answering = false }
        }
        .task(id: recent) {
            guard recent != nil, (try? await Task.sleep(for: .seconds(15))) != nil else { return }
            recent = nil
        }
        .task(id: question) {
            guard question != nil, (try? await Task.sleep(for: .seconds(60))) != nil else { return }
            question = nil
        }
    }
}

private struct StatusScreen: View {
    let model: WatchModel
    let view: WatchView
    let now: Date
    @Binding var recent: Recent?
    @Binding var question: Recent?

    var body: some View {
        ScrollView {
            VStack(spacing: 6) {
                if let recent, recent.kind == .slip {
                    logged.multilineTextAlignment(.center)
                    Choice("undo") { undo(recent) }
                    Choice("what_set_it_off") { question = recent }
                } else if let used = view.usedToday {
                    Figure(number: amountText(used), label: todayLabel)
                    if let next = view.nextFits(at: now, zone: currentZone()) {
                        Text("next_fits \(next.formatted(date: .omitted, time: .shortened))").font(.footnote).multilineTextAlignment(.center)
                    }
                } else if let days = view.days {
                    Figure(number: "\(days)", label: Text(dayLabel))
                } else {
                    Text("practice").font(.headline)
                }
                Choice("craving", main: true) { _ = model.act { try $0.startCraving() } }
                // Below the button just tapped, so a double tap can't undo by mistake.
                if let recent, recent.kind == .craving { Choice("undo_craving") { undo(recent) } }
                if recent?.kind != .slip {
                    Choice(view.days != nil && view.goal == .stop ? "slipped" : view.vaping ? "i_vaped" : "i_smoked") {
                        if let log = model.act({ try $0.slipped() }) {
                            play(.success)
                            recent = Recent(kind: .slip, log: log)
                        }
                    }
                }
                medication
                if view.usedToday != nil, let days = view.days { Text("days_without_total \(days)").font(.footnote) }
                Text("cravings_passed \(view.cravingsPassed)").font(.footnote)
                if view.waitingToSync { Text("waiting_to_sync").font(.footnote) }
            }
        }
    }

    @ViewBuilder private var medication: some View {
        let done = recent.flatMap { $0.kind == .medication ? $0 : nil }
        Choice(done != nil ? "medication_logged" : "medication") {
            // Ignored while the confirmation shows, so a double tap logs one.
            if done == nil, let log = model.act({ try $0.usedMedication() }) {
                play(.success)
                recent = Recent(kind: .medication, log: log)
            }
        }
        if let done { Choice("undo") { undo(done) } }
    }

    private func undo(_ item: Recent) {
        let saved = model.act { engine -> Bool? in
            try engine.undo(item.log)
            return true
        }
        guard saved != nil else { return }
        play(.success)
        recent = nil
    }

    /// Someone cutting down hasn't slipped, so this only says what was logged.
    private var logged: Text {
        guard let used = view.usedToday else { return Text("slip_logged") }
        if let limit = view.limit { return Text("logged_of \(amountText(used)) \(limit)") }
        return Text("logged_today \(amountText(used))")
    }

    /// Says what was used and never what is "left", which would sound like something to use up.
    private var todayLabel: Text {
        if let limit = view.limit { return Text("of_today \(limit)") }
        if let usual = view.usualPerDay { return Text("today_usually \(amountText(usual))") }
        return Text("smoked_today")
    }

    private var dayLabel: LocalizedStringKey {
        if view.goal == .cutDown { return view.vaping ? "days_cut_down_vape" : "days_cut_down" }
        return view.vaping ? "days_stop_vape" : "days_stop"
    }
}

/// Whole numbers without a decimal, as on the phone.
private func amountText(_ amount: Double) -> String { amount.formatted(.number.precision(.fractionLength(0...1))) }

private struct Figure: View {
    let number: String
    let label: Text

    var body: some View {
        VStack(spacing: 0) {
            Text(verbatim: number).font(.system(.largeTitle, design: .rounded))
            label.font(.footnote).multilineTextAlignment(.center)
        }
        .accessibilityElement(children: .combine)
    }
}

/// One tool per page. The ring and the button stay in place while the pages move.
private struct TimerScreen: View {
    let session: CravingSession
    let view: WatchView
    let tools: [Tool]
    @Binding var tool: Tool
    let onAnswer: () -> Void
    @State private var phase: LocalizedStringKey = "let_it_pass"
    @State private var size = 0.6
    @State private var guide = BreathingGuide()
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var still

    private static let smallest = 0.6

    private struct Breath: Equatable {
        var endsAt: Date
        var on: Bool
    }

    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.5)) { context in
            let left = min(max(session.endsAt.timeIntervalSince(context.date), 0), cravingTimer)
            ZStack {
                TabView(selection: $tool) {
                    ForEach(tools, id: \.self) { item in
                        page(item, left).padding(.horizontal, 14).padding(.bottom, 38).tag(item)
                    }
                }
                .tabViewStyle(.verticalPage)
                ZStack {
                    Circle().stroke(accent.opacity(0.25), lineWidth: 5)
                    Circle().trim(from: 0, to: left / cravingTimer)
                        .stroke(accent, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                }
                .padding(4).allowsHitTesting(false).accessibilityHidden(true)
                VStack {
                    Spacer()
                    Button("answer", action: onAnswer).font(.footnote).buttonStyle(.bordered).fixedSize()
                }
            }
        }
        .task(id: session.endsAt) { await waitForEnd() }
        // Pulses would only confuse someone reading their plan or walking.
        .task(id: Breath(endsAt: session.endsAt, on: tool == .breathe)) { if tool == .breathe { await breathe() } }
        // The system refuses a session until the app is fully open, which takes a moment from the complication.
        .onChange(of: scenePhase, initial: true) {
            if scenePhase == .active { guide.start() }
        }
        .onDisappear { guide.stop() }
    }

    @ViewBuilder private func page(_ item: Tool, _ left: TimeInterval) -> some View {
        switch item {
        case .breathe:
            // The moving circle is the guide. The words alone are enough, so it still works with motion off.
            ZStack {
                Circle().fill(accent.opacity(0.3)).scaleEffect(still ? 1 : size)
                VStack(spacing: 2) {
                    Text(phase).font(.headline).multilineTextAlignment(.center)
                    Text(clockText(left)).font(.body).monospacedDigit()
                }
            }
        case .plan: Advice(title: "your_plan", text: planText)
        case .move: Advice(title: "move_title", text: Text("move_text"))
        }
    }

    private var planText: Text {
        let response = view.planPrompt ?? ""
        guard let trigger = view.planTrigger else { return Text(verbatim: response) }
        // On a small screen with large text only this much fits, and in a craving what to do matters most.
        guard response.count <= 60 else { return Text(verbatim: response.prefix(1).uppercased() + response.dropFirst()) }
        return Text("plan_short \(midSentence(triggerName(trigger))) \(midSentence(response))")
    }

    private func waitForEnd() async {
        while case let left = session.endsAt.timeIntervalSinceNow, left > 0 {
            guard (try? await Task.sleep(for: .seconds(left))) != nil else { return }
        }
        play(.success)
        onAnswer()
    }

    private func breathe() async {
        phase = "let_it_pass"
        size = Self.smallest
        var wait = 3.0
        var breathingIn = false
        while (try? await Task.sleep(for: .seconds(wait))) != nil, session.endsAt.timeIntervalSinceNow > 0 {
            breathingIn.toggle()
            wait = breathingIn ? 4 : 6
            phase = breathingIn ? "breathe_in" : "breathe_out"
            play(breathingIn ? .directionUp : .directionDown)
            withAnimation(.linear(duration: wait)) { size = breathingIn ? 1 : Self.smallest }
        }
    }
}

/// Shrinks long text instead of cutting it, because a plan is the person's own words.
private struct Advice: View {
    let title: LocalizedStringKey
    let text: Text

    var body: some View {
        VStack(spacing: 2) {
            Text(title).font(.caption).foregroundStyle(accent)
            text.font(.headline).multilineTextAlignment(.center).minimumScaleFactor(0.5)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .accessibilityElement(children: .combine)
    }
}

/// The phone's stored IDs, which never change.
private let standardTriggers = ["coffee", "meal", "stress", "boredom", "driving", "social", "drinks", "waking", "low", "nearby"]

/// An unknown ID is the person's own words, or comes from a newer phone app.
private func triggerName(_ id: String) -> String {
    standardTriggers.contains(id) ? Bundle.main.localizedString(forKey: "trigger_\(id)", value: nil, table: nil) : id
}

/// The phone's wording rule: a capital from a list or keyboard looks wrong inside a sentence, but "I" and "TV" don't.
private func midSentence(_ text: String) -> String {
    guard !text.hasPrefix("I"), text.dropFirst().first?.isLowercase == true else { return text }
    return text.prefix(1).lowercased() + text.dropFirst()
}

/// Credit first, then one question that can be skipped. A form would go unanswered on a watch.
private struct TriggerQuestion: View {
    let model: WatchModel
    let view: WatchView
    let about: Recent
    let onDone: () -> Void
    @State private var all = false

    var body: some View {
        let choices = view.triggers + standardTriggers.filter { !view.triggers.contains($0) }
        ScrollView {
            VStack(spacing: 6) {
                if about.kind == .passed {
                    Text("passed_title").font(.headline).foregroundStyle(accent).multilineTextAlignment(.center)
                    Text("cravings_passed \(view.cravingsPassed)").font(.footnote)
                }
                Text("what_set_it_off").multilineTextAlignment(.center)
                ForEach(all ? choices : Array(choices.prefix(3)), id: \.self) { trigger in
                    Choice(Text(verbatim: triggerName(trigger))) {
                        let saved = model.act { engine -> Bool? in
                            try engine.nameTrigger(about.log, trigger)
                            return true
                        }
                        guard saved != nil else { return }
                        play(.success)
                        onDone()
                    }
                }
                if !all { Choice("more") { all = true } }
                Choice("skip", action: onDone)
            }
        }
    }
}

private struct ResultScreen: View {
    let model: WatchModel
    let vaping: Bool
    @Binding var recent: Recent?
    @Binding var question: Recent?
    let onStillHere: () -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 6) {
                Choice("it_passed", main: true) {
                    if let log = model.act({ try $0.passed() }) {
                        play(.success)
                        question = Recent(kind: .passed, log: log)
                    }
                }
                Choice("still_here") {
                    let saved = model.act { engine -> Bool? in
                        try engine.stillHere()
                        return true
                    }
                    if saved != nil { onStillHere() }
                }
                Choice(vaping ? "i_vaped" : "i_smoked") {
                    if let log = model.act({ try $0.usedDuringCraving() }) {
                        play(.success)
                        recent = Recent(kind: .slip, log: log)
                    }
                }
                // For a timer opened by accident, or no wish to answer. The craving stays logged unless it is undone next.
                Choice("stop_timer") {
                    if let log = model.act({ try $0.stopTimer() }) { recent = Recent(kind: .craving, log: log) }
                }
            }
        }
    }
}

/// The main choice has a solid fill, as on the phone; the others only a thin border.
private struct Choice: View {
    let title: Text
    let main: Bool
    let action: () -> Void

    init(_ title: LocalizedStringKey, main: Bool = false, action: @escaping () -> Void) {
        self.init(Text(title), main: main, action: action)
    }

    init(_ title: Text, main: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.main = main
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            title.multilineTextAlignment(.center)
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
