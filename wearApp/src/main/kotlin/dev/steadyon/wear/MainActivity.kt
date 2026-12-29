package dev.steadyon.wear

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.protocol.activeSession
import dev.steadyon.protocol.view
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as WearApplication
    /** True from a tap on the tile or watch face until the timer is saved, so the status screen doesn't flash by. */
    private var opening by mutableStateOf(false)
    private var openings by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openTimer(intent) else openings = savedInstanceState.getInt(CRAVING)
        setContent {
            val state by app.engine.state.collectAsState()
            // Keeps the count right if the screen is open across midnight, or opened again the next day.
            val now by produceState(AndroidDevice.now()) {
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while (true) {
                        value = AndroidDevice.now()
                        delay(20.seconds)
                    }
                }
            }
            WatchApp(state.view(AndroidDevice.today()), state.activeSession(now), opening, openings, ::change)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(CRAVING, openings)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openTimer(intent)
    }

    private fun openTimer(intent: Intent) {
        // Reopening from the list of recent apps repeats the old intent, which must not log another craving.
        if (!intent.getBooleanExtra(CRAVING, false) || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        opening = true
        openings++
        change {
            try {
                startCraving()
            } finally {
                opening = false
            }
        }
    }

    private fun change(block: suspend WatchEngine.() -> Unit) {
        app.scope.launch {
            try {
                app.engine.block()
            } catch (e: IOException) {
                // Not saved, so nothing was confirmed and the screen hasn't changed.
                Log.e("MainActivity", "Could not save", e)
            }
        }
    }

    companion object {
        const val CRAVING = "dev.steadyon.wear.CRAVING"
    }
}
