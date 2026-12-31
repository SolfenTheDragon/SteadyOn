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
import dev.steadyon.domain.DayMark
import dev.steadyon.domain.WinKind
import dev.steadyon.domain.lastWeek
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun Slip(model: AppModel, habit: Habit, events: List<Event>, open: (String) -> Unit, onLeave: () -> Unit) {
    val stats by remember { model.stats }.collectAsState(null)
    val plans by model.repository.plans.collectAsState(emptyList())
    val schedule by remember { model.schedule }.collectAsState(null)
    var trigger by rememberSaveable { mutableStateOf<String?>(null) }
    var planning by rememberSaveable { mutableStateOf(false) }
    val history by remember { model.history }.collectAsState(emptyList())
    val helped = helpedBefore(history)
    val plan = plans.firstOrNull { it.trigger == trigger }
    Page(stringResource(Res.string.slip_title), bottom = { BigButton(stringResource(Res.string.done), onClick = onLeave) }) {
        val days = stats?.days
        val stopping = days != null && habit.goal == Goal.Stop
        Text(if (stopping) words(Res.string.slip_body, Res.string.slip_body_vape) else stringResource(Res.string.slip_practice))
        if (schedule?.today == null) stats?.cutDown?.let { Text(words(Res.string.cut_down_today, Res.string.cut_down_today_vape, formatAmount(it.usedToday)), style = MaterialTheme.typography.titleMedium) }
        schedule?.today?.let { Text(stringResource(Res.string.schedule_count_today, formatAmount(it.used), it.limit), style = MaterialTheme.typography.titleMedium) }
        // Proof from their own log that they can do this. A zero would be the opposite, so it is left out.
        val cravings = stats?.cravingsPassed ?: 0
        val withDays = stopping && days != null && days.withoutUse > 0
        if (withDays || cravings > 0) {
            Panel {
                if (withDays) Text(words(Res.string.slip_days, Res.string.slip_days_vape, days!!.withoutUse, days.completed), style = MaterialTheme.typography.headlineSmall)
                if (cravings > 0) Text(winText(WinKind.CravingsPassed, cravings), style = MaterialTheme.typography.titleMedium)
            }
        }
        val hardWeek = stopping && lastWeek(habit, history, model.device.now(), model.zone).count { it.second == DayMark.Used } >= 3
        if (hardWeek) Panel {
            Text(stringResource(Res.string.slip_hard_week))
            QuietButton(stringResource(Res.string.slip_get_help)) { open(Routes.HELP) }
        }
        // One next step: naming what set it off, which then turns into a plan.
        Panel {
            Subheading(stringResource(Res.string.details_trigger))
            TriggerChoices(setOfNotNull(trigger)) { chosen ->
                trigger = chosen
                events.lastOrNull { it.kind == EventKind.Use }?.let { use -> model.change { correct(use.id, trigger = chosen) } }
            }
            if (trigger != null) {
                val before = timesPassed(history, trigger)
                if (before > 0) Text(pluralStringResource(Res.plurals.slip_trigger_before, before, before, triggerName(trigger!!)), style = MaterialTheme.typography.titleMedium)
                if (helped.isNotEmpty()) Text(stringResource(Res.string.slip_helped, helped.joinToString(", ") { midSentence(it) }))
                if (plan != null) Text(stringResource(Res.string.plan_short, midSentence(triggerName(plan.trigger)), midSentence(plan.response)))
                QuietButton(stringResource(if (plan == null) Res.string.slip_make_plan else Res.string.slip_change_plan)) { planning = true }
            }
        }
        FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(Res.string.slip_mistake))
            TextButton({
                model.change { delete(events) }
                onLeave()
            }) { Text(stringResource(Res.string.undo)) }
        }
        if (!hardWeek) TextButton({ open(Routes.HELP) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(Res.string.slip_get_help)) }
    }
    if (planning) {
        PlanDialog(
            plan, trigger, onDismiss = { planning = false }, onDelete = { model.change { deletePlan(it.id) } },
            onSave = { chosen, response -> model.savePlan(plan, habit.id, chosen, response, plans.size) },
        )
    }
}
