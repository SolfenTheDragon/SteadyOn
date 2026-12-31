package dev.steadyon.wear

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.activeSession
import dev.steadyon.protocol.nextFits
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
    private var offerTimerNotice by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        offerTimerNotice = RunningTimer.canAsk(this)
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
            val view = state.view(AndroidDevice.today())
            val nextFits = view.nextFits(now, timeZoneOrUtc(AndroidDevice.zoneId()))
            WatchApp(view, state.activeSession(now), opening, openings, nextFits, ::timerNoticeOffer, ::change)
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

    override fun onStart() {
        super.onStart()
        RunningTimer.hide(this)
    }

    override fun onStop() {
        super.onStop()
        app.engine.state.value.activeSession(AndroidDevice.now())?.let { RunningTimer.show(this, it) }
    }

    /** At the end of the status screen, not during a craving, when a system question would be in the way. */
    private fun timerNoticeOffer(list: ScalingLazyListScope) {
        if (offerTimerNotice) list.item {
            CompactButton({
                offerTimerNotice = false
                RunningTimer.asked(this@MainActivity)
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }, colors = ButtonDefaults.filledTonalButtonColors()) {
                Text(stringResource(R.string.show_timer), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
            }
        }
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
