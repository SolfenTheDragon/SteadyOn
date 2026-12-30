package dev.steadyon.wear

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import dev.steadyon.protocol.EventMessage
import dev.steadyon.protocol.HelloMessage
import dev.steadyon.protocol.Snapshot
import dev.steadyon.protocol.WatchTransport
import dev.steadyon.protocol.WearPaths
import dev.steadyon.protocol.decodeMessage
import dev.steadyon.protocol.encodeMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await

internal fun snapshotIn(item: DataItem): Snapshot? =
    DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.JSON)?.let { decodeMessage(it) as? Snapshot }

/** The watch's end of the Data Layer. A data item stays queued by the system until the phone is reachable. */
class WearPhoneLink(context: Context) : WatchTransport {
    private val data = Wearable.getDataClient(context)
    private val messages = Wearable.getMessageClient(context)
    private val nodes = Wearable.getNodeClient(context)

    /**
     * The system ignores an identical item, so an entry it lost on the way would stay stuck. The time makes each resend
     * count as new; the phone ignores it, and ignores entries it already has. This doesn't wait for the system's
     * answer, which could hold up the confirmation of a tap; the outbox covers a failure.
     */
    override suspend fun sendEvent(message: EventMessage) {
        val request = PutDataMapRequest.create(WearPaths.event(message.watchId, message.event.id))
        request.dataMap.putString(WearPaths.JSON, encodeMessage(message))
        request.dataMap.putLong(WearPaths.SENT_AT, System.currentTimeMillis())
        data.putDataItem(request.asPutDataRequest().setUrgent())
            .addOnFailureListener { Log.i("WearPhoneLink", "Not queued yet: ${it.javaClass.simpleName}") }
    }

    override suspend fun sendHello(message: HelloMessage) {
        val payload = encodeMessage(message).encodeToByteArray()
        for (node in nodes.connectedNodes.await()) messages.sendMessage(node.id, WearPaths.HELLO, payload).await()
    }

    /** The newest snapshot the system already holds, for example after the watch app is reinstalled. */
    suspend fun savedSnapshot(): Snapshot? = try {
        val items = data.getDataItems(Uri.Builder().scheme("wear").path(WearPaths.SNAPSHOT).build()).await()
        try {
            items.mapNotNull(::snapshotIn).maxByOrNull { it.revision }
        } finally {
            items.release()
        }
    } catch (e: ApiException) {
        Log.i("WearPhoneLink", "Phone link unavailable: ${e.statusCode}")
        null
    }
}

class WearListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val snapshots = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WearPaths.SNAPSHOT }
            .mapNotNull { snapshotIn(it.dataItem) }
        runBlocking { snapshots.forEach { (application as WearApplication).engine.onSnapshot(it) } }
    }
}
