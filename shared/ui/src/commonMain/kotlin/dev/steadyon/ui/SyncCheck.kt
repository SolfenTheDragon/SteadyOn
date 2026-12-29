package dev.steadyon.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.data.Repository
import dev.steadyon.data.SyncCheckActions
import dev.steadyon.domain.Stats
import dev.steadyon.ui.resources.Res
import dev.steadyon.ui.resources.sync_test_days
import dev.steadyon.ui.resources.sync_test_events
import dev.steadyon.ui.resources.sync_test_log
import dev.steadyon.ui.resources.sync_test_passed
import dev.steadyon.ui.resources.sync_test_set_up
import dev.steadyon.ui.resources.sync_test_title
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource

/** Milestone 1 only: proves the watch link. Milestone 2 replaces it with the real screens. */
@Composable
fun SyncCheck(repository: Repository, actions: SyncCheckActions, run: (suspend () -> Unit) -> Unit) {
    val stats by remember { repository.stats(flowOf(Unit)) }.collectAsState(null)
    val events by repository.events.collectAsState(emptyList())
    SyncCheck(stats, events.size, onSetUp = { run(actions::useSampleHabit) }, onLog = { run(actions::logPassedCraving) })
}

@Composable
private fun SyncCheck(stats: Stats?, eventCount: Int, onSetUp: () -> Unit, onLog: () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(Res.string.sync_test_title), style = MaterialTheme.typography.headlineMedium)
                if (stats == null) {
                    Button(onSetUp, Modifier.heightIn(min = 56.dp)) { Text(stringResource(Res.string.sync_test_set_up)) }
                } else {
                    stats.days?.let { Text(stringResource(Res.string.sync_test_days, it.withoutUse)) }
                    Text(stringResource(Res.string.sync_test_passed, stats.cravingsPassed))
                    Text(stringResource(Res.string.sync_test_events, eventCount))
                    Button(onLog, Modifier.heightIn(min = 56.dp)) { Text(stringResource(Res.string.sync_test_log)) }
                }
            }
        }
    }
}
