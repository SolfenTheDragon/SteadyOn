package dev.steadyon.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.view
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WearApplication
        setContent {
            val state by app.engine.state.collectAsState()
            // Keeps the count right if the screen is open across midnight.
            val today by produceState(today()) {
                while (true) {
                    delay(20.seconds)
                    value = today()
                }
            }
            WatchApp(state.view(today), state.session) { block -> app.scope.launch { app.engine.block() } }
        }
    }

    private fun today() = AndroidDevice.now().toLocalDateTime(timeZoneOrUtc(AndroidDevice.zoneId())).date
}
