package dev.steadyon.data

import dev.steadyon.protocol.EventMessage
import dev.steadyon.protocol.HelloMessage
import dev.steadyon.protocol.decodeMessage
import dev.steadyon.protocol.encodeMessage
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.Foundation.NSError
import platform.WatchConnectivity.WCSession
import platform.WatchConnectivity.WCSessionActivationState
import platform.WatchConnectivity.WCSessionActivationStateActivated
import platform.WatchConnectivity.WCSessionDelegateProtocol
import platform.darwin.NSObject

private const val JSON_KEY = "json"

/** The watch ignores this. */
private const val ROUND_KEY = "round"

/** The iPhone's end of WatchConnectivity. See the transport table in docs/PROTOCOL.md. */
class IosWatchLink(private val repository: Repository, private val scope: CoroutineScope) {
    // WCSession holds its delegate weakly, so this property keeps it alive.
    private val delegate = Delegate()

    /** Stops an older snapshot from replacing a newer one. */
    private val publishing = Mutex()

    /**
     * The system drops a snapshot equal to the last one, so a watch app that was reinstalled would stay empty. A new
     * value here sends it anyway.
     */
    @Volatile
    private var round = IosDevice.newId()

    /** Call at launch, before anything else, so events queued while the app was closed are delivered. */
    fun activate() {
        if (!WCSession.isSupported()) return
        WCSession.defaultSession.delegate = delegate
        WCSession.defaultSession.activateSession()
    }

    /** Call after any change the watch shows. Only the newest snapshot is kept by the system. */
    @OptIn(ExperimentalForeignApi::class)
    suspend fun publish(): Unit = publishing.withLock {
        if (!WCSession.isSupported()) return
        val session = WCSession.defaultSession
        if (session.activationState != WCSessionActivationStateActivated || !session.watchAppInstalled) return
        session.updateApplicationContext(mapOf(JSON_KEY to encodeMessage(repository.snapshot()), ROUND_KEY to round), error = null)
    }

    private suspend fun receive(content: Map<Any?, *>) {
        when (val message = (content[JSON_KEY] as? String)?.let(::decodeMessage)) {
            is EventMessage -> repository.receive(message)
            is HelloMessage -> round = IosDevice.newId()
            else -> return
        }
        publish()
    }

    private inner class Delegate : NSObject(), WCSessionDelegateProtocol {
        override fun session(session: WCSession, activationDidCompleteWithState: WCSessionActivationState, error: NSError?) {
            scope.launch { publish() }
        }

        // Called on a background queue. Blocking until the write finishes keeps a suspended app from losing it.
        @ObjCSignatureOverride
        override fun session(session: WCSession, didReceiveUserInfo: Map<Any?, *>) = runBlocking { receive(didReceiveUserInfo) }

        @ObjCSignatureOverride
        override fun session(session: WCSession, didReceiveMessage: Map<Any?, *>) = runBlocking { receive(didReceiveMessage) }

        override fun sessionWatchStateDidChange(session: WCSession) {
            round = IosDevice.newId()
            scope.launch { publish() }
        }

        override fun sessionDidBecomeInactive(session: WCSession) = Unit

        /** The person switched to another watch. */
        override fun sessionDidDeactivate(session: WCSession) = session.activateSession()
    }
}
