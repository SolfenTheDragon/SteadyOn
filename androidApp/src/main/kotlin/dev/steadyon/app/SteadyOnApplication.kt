package dev.steadyon.app

import android.app.Application
import androidx.room3.Room
import dev.steadyon.data.DATABASE_FILE_NAME
import dev.steadyon.data.Repository
import dev.steadyon.data.SteadyOnDatabase
import dev.steadyon.data.buildSteadyOn
import dev.steadyon.protocol.DeviceContext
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

class SteadyOnApplication : Application() {
    /** Outlives any screen, so a tap is saved even if the person leaves at once. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val repository by lazy {
        val database = Room.databaseBuilder<SteadyOnDatabase>(this, getDatabasePath(DATABASE_FILE_NAME).path)
            .buildSteadyOn(Dispatchers.IO)
        Repository(database, AndroidDevice)
    }

    val watchLink by lazy { PhoneWatchLink(this, repository) }

    private val alerts by lazy { AlertScheduler(this, repository) }

    suspend fun onDataChanged() {
        alerts.reschedule()
        watchLink.publish()
    }

    override fun onCreate() {
        super.onCreate()
        // Picks up anything that arrived while the app was not running, and repairs a lost confirmation.
        scope.launch {
            watchLink.syncNow()
            alerts.reschedule()
        }
    }
}
