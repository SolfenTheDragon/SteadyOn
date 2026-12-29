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
    val plans by model.repository.plans.collectAsState(emptyList())
    var trigger by rememberSaveable { mutableStateOf<String?>(null) }
    var planning by rememberSaveable { mutableStateOf(false) }
    val plan = plans.firstOrNull { it.trigger == trigger }
    Page(stringResource(Res.string.slip_title), bottom = { BigButton(stringResource(Res.string.done), onClick = onLeave) }) {
        val days = stats?.days
        Text(if (days == null) stringResource(Res.string.slip_practice) else words(Res.string.slip_body, Res.string.slip_body_vape))
        if (days != null && days.completed > 0 && habit.goal == Goal.Stop) {
            Panel {
                Text(words(Res.string.slip_days, Res.string.slip_days_vape, days.withoutUse, days.completed), style = MaterialTheme.typography.headlineSmall)
                stats?.let { Label(stringResource(Res.string.passed_total, it.cravingsPassed)) }
            }
        }
        // One next step: naming what set it off, which then turns into a plan.
        Panel {
            Subheading(stringResource(Res.string.details_trigger))
            TriggerChoices(setOfNotNull(trigger)) { chosen ->
                trigger = chosen
                events.lastOrNull { it.kind == EventKind.Use }?.let { use -> model.change { correct(use.id, trigger = chosen) } }
            }
            if (trigger != null) {
                if (plan != null) Text(stringResource(Res.string.plan_short, midSentence(triggerName(plan.trigger)), midSentence(plan.response)))
                QuietButton(stringResource(if (plan == null) Res.string.slip_make_plan else Res.string.slip_change_plan)) { planning = true }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(Res.string.slip_mistake))
            TextButton({
                model.change { delete(events) }
                onLeave()
            }) { Text(stringResource(Res.string.undo)) }
        }
        TextButton({ open(Routes.HELP) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(Res.string.slip_get_help)) }
    }
    if (planning) {
        PlanDialog(
            plan, trigger, onDismiss = { planning = false }, onDelete = { model.change { deletePlan(it.id) } },
            onSave = { chosen, response -> model.savePlan(plan, habit.id, chosen, response, plans.size) },
        )
    }
}
