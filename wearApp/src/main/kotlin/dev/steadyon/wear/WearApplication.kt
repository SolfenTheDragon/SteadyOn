package dev.steadyon.wear

import android.app.Application
import android.util.AtomicFile
import android.util.Log
import dev.steadyon.protocol.DeviceContext
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.protocol.WatchState
import dev.steadyon.protocol.WatchStorage
import dev.steadyon.protocol.decodeWatchState
import dev.steadyon.protocol.encodeWatchState
import java.io.File
import java.io.FileNotFoundException
import java.util.TimeZone
import java.util.UUID
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object AndroidDevice : DeviceContext {
    override fun now() = Clock.System.now()
    override fun zoneId(): String = TimeZone.getDefault().id
    override fun newId() = UUID.randomUUID().toString()
}

/** AtomicFile syncs to disk before replacing the old file, so a crash leaves either the old or the new state. */
class FileWatchStorage(private val path: File) : WatchStorage {
    private val file = AtomicFile(path)

    override fun load(): WatchState? {
        val text = try {
            file.readFully().decodeToString()
        } catch (_: FileNotFoundException) {
            return null
        }
        return decodeWatchState(text) ?: null.also {
            Log.w("WatchStorage", "Saved state was unreadable; kept aside")
            path.copyTo(File(path.path + ".damaged"), overwrite = true)
        }
    }

    override fun save(state: WatchState) {
        val stream = file.startWrite()
        try {
            stream.write(encodeWatchState(state).encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: java.io.IOException) {
            file.failWrite(stream)
            throw e
        }
    }
}

class WearApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val link by lazy { WearPhoneLink(this) }
    val engine by lazy { WatchEngine(FileWatchStorage(File(filesDir, "watch_state.json")), link, AndroidDevice) }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            link.savedSnapshot()?.let { engine.onSnapshot(it) }
            engine.onLaunch()
        }
    }
}
