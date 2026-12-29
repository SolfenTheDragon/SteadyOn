package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun Slip(model: AppModel, habit: Habit, events: List<Event>, open: (String) -> Unit, onLeave: () -> Unit) {
    val stats by remember { model.stats }.collectAsState(null)
    var noting by rememberSaveable { mutableStateOf(false) }
    var trigger by rememberSaveable { mutableStateOf<String?>(null) }
    Page(stringResource(Res.string.slip_title), bottom = { BigButton(stringResource(Res.string.done), onClick = onLeave) }) {
        val days = stats?.days
        if (days == null) {
            Text(stringResource(Res.string.slip_practice))
        } else {
            Text(stringResource(Res.string.slip_body))
            if (days.completed > 0 && habit.goal == Goal.Stop) {
                Text(stringResource(Res.string.slip_days, days.withoutUse, days.completed), style = MaterialTheme.typography.headlineSmall)
            }
        }
        QuietButton(stringResource(Res.string.undo)) {
            model.change { delete(events) }
            onLeave()
        }
        Subheading(stringResource(Res.string.slip_next))
        QuietButton(stringResource(Res.string.slip_note_trigger)) { noting = true }
        if (noting) {
            TriggerChoices(setOfNotNull(trigger)) { chosen ->
                trigger = chosen
                events.lastOrNull { it.kind == EventKind.Use }?.let { use -> model.change { correct(use.id, trigger = chosen) } }
            }
        }
        QuietButton(stringResource(Res.string.slip_adjust_plan)) { open(Routes.PLAN) }
        QuietButton(stringResource(Res.string.slip_get_help)) { open(Routes.HELP) }
    }
}
