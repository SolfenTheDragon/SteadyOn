package dev.steadyon.app

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.google.android.gms.wearable.DataEventBuffer
import dev.steadyon.data.ReceiveResult
import dev.steadyon.data.Repository
import dev.steadyon.protocol.EventMessage
import dev.steadyon.protocol.WearPaths
import dev.steadyon.protocol.decodeMessage
import dev.steadyon.protocol.encodeMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

private const val TAG = "PhoneWatchLink"

/** The phone's end of the Data Layer. See the transport table in docs/PROTOCOL.md. */
class PhoneWatchLink(context: Context, private val repository: Repository) {
    private val data = Wearable.getDataClient(context)
    private val mutex = Mutex()

    /** Saves every waiting event, removes its data item, then publishes one snapshot for the whole batch. */
    suspend fun syncNow(): Unit = mutex.withLock {
        try {
            for ((uri, text) in waitingEvents()) {
                // Left in place when it can't be read, so a newer app version can still accept it.
                val message = decodeMessage(text) as? EventMessage ?: continue
                val result = repository.receive(message)
                if (result != ReceiveResult.Erased) Log.d(TAG, "Saved one watch event")
                data.deleteDataItems(uri).await()
            }
            putSnapshot()
        } catch (e: ApiException) {
            // No Wear OS support or no watch on this phone. The app works without one.
            Log.i(TAG, "Watch link unavailable: ${e.statusCode}")
        }
    }

    /** Call after any change the watch shows. */
    suspend fun publish(): Unit = mutex.withLock {
        try {
            putSnapshot()
        } catch (e: ApiException) {
            Log.i(TAG, "Watch link unavailable: ${e.statusCode}")
        }
    }

    private suspend fun waitingEvents(): List<Pair<Uri, String>> {
        val uri = Uri.Builder().scheme("wear").path(WearPaths.EVENTS).build()
        val items = data.getDataItems(uri, com.google.android.gms.wearable.DataClient.FILTER_PREFIX).await()
        try {
            return items.mapNotNull { item ->
                DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.JSON)?.let { item.uri to it }
            }
        } finally {
            items.release()
        }
    }

    private suspend fun putSnapshot() {
        val request = PutDataMapRequest.create(WearPaths.SNAPSHOT)
        request.dataMap.putString(WearPaths.JSON, encodeMessage(repository.snapshot()))
        data.putDataItem(request.asPutDataRequest().setUrgent()).await()
    }
}

/** Woken by Google Play services, even when the app is closed. Callbacks run on a background thread. */
class PhoneListenerService : WearableListenerService() {
    private val link get() = (application as SteadyOnApplication).watchLink

    // Blocking keeps the service alive until the events are stored.
    override fun onDataChanged(events: DataEventBuffer) = runBlocking { link.syncNow() }

    override fun onMessageReceived(event: MessageEvent) = runBlocking { link.syncNow() }
}
