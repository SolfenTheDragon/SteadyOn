package dev.steadyon.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.WatchView
import dev.steadyon.protocol.view
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WearApplication
        setContent {
            val state by app.engine.state.collectAsState()
            val today = AndroidDevice.now().toLocalDateTime(timeZoneOrUtc(AndroidDevice.zoneId())).date
            SyncCheck(state.view(today)) {
                app.scope.launch {
                    app.engine.startCraving()
                    app.engine.passed()
                }
            }
        }
    }
}

/** Milestone 1 only: proves the phone link. Milestone 3 replaces it with the real screens. */
@Composable
private fun SyncCheck(view: WatchView, onLog: () -> Unit) = MaterialTheme {
    AppScaffold {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!view.configured) {
                Text(stringResource(R.string.open_phone_app), textAlign = TextAlign.Center)
            } else {
                view.days?.let { Text(stringResource(R.string.days, it)) }
                Text(stringResource(R.string.cravings_passed, view.cravingsPassed))
                Button(onLog) { Text(stringResource(R.string.log_craving)) }
                if (view.waitingToSync) Text(stringResource(R.string.waiting_to_sync))
            }
        }
    }
}
