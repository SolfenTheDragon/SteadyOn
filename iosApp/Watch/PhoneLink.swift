import Foundation
import WatchConnectivity
import WatchCore

/// The watch's end of WatchConnectivity. See the transport table in docs/PROTOCOL.md.
final class PhoneLink: NSObject, WatchTransport, WCSessionDelegate, @unchecked Sendable {
    private static let jsonKey = "json"

    /// Set once at launch, before `activate`.
    @MainActor var onSnapshot: ((Snapshot) -> Void)?
    @MainActor var onReady: (() -> Void)?

    func activate() {
        guard WCSession.isSupported() else { return }
        WCSession.default.delegate = self
        WCSession.default.activate()
    }

    /// True while the system still holds something from the phone for `receive`.
    var isReceiving: Bool {
        WCSession.default.activationState != .activated || WCSession.default.hasContentPending
    }

    func send(_ message: Message) {
        let session = WCSession.default
        // Not lost: the outbox is sent again once the session is ready.
        guard session.activationState == .activated,
              let data = try? encodeMessage(message), let json = String(data: data, encoding: .utf8) else { return }
        let content = [Self.jsonKey: json]
        switch message {
        case .event:
            // The system keeps its own queue, so don't add a copy of something still waiting there.
            let waiting = session.outstandingUserInfoTransfers.contains { $0.userInfo[Self.jsonKey] as? String == json }
            if !waiting { session.transferUserInfo(content) }
            if session.isReachable { session.sendMessage(content, replyHandler: nil) }
        case .hello:
            if session.isReachable { session.sendMessage(content, replyHandler: nil) }
        case .snapshot:
            break
        }
    }

    private func receive(_ content: [String: Any]) {
        guard let json = content[Self.jsonKey] as? String,
              case let .snapshot(snapshot)? = decodeMessage(Data(json.utf8)) else { return }
        Task { @MainActor in onSnapshot?(snapshot) }
    }

    func session(_ session: WCSession, activationDidCompleteWith state: WCSessionActivationState, error: (any Error)?) {
        guard state == .activated else { return }
        receive(session.receivedApplicationContext)
        Task { @MainActor in onReady?() }
    }

    func session(_ session: WCSession, didReceiveApplicationContext context: [String: Any]) { receive(context) }

    func sessionReachabilityDidChange(_ session: WCSession) {
        guard session.isReachable else { return }
        Task { @MainActor in onReady?() }
    }
}
