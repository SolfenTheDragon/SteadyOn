package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import dev.steadyon.data.PlanRow
import dev.steadyon.data.ScheduleSettings
import dev.steadyon.domain.Habit
import dev.steadyon.domain.daysSinceStop
import dev.steadyon.domain.saysOnlyWhatNotToDo
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun Plan(model: AppModel, habit: Habit, open: (String) -> Unit) {
    val plans by model.repository.plans.collectAsState(emptyList())
    val reasons by model.repository.reasons.collectAsState(emptyList())
    val settings by model.repository.settings.collectAsState(emptyMap())
    val limits by model.repository.limits.collectAsState(emptyList())
    val schedule by model.repository.scheduleSettings.collectAsState(ScheduleSettings())
    var editing by remember { mutableStateOf<PlanRow?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var addingReason by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(Res.string.tab_plan)) {
        Subheading(stringResource(Res.string.plans_title))
        // One plan worked in studies and several at once did not, so the first gets the attention. More are never refused.
        val note = when (plans.size) {
            0 -> Res.string.plans_note_first
            1 -> Res.string.plans_note_one
            else -> Res.string.plans_note
        }
        Text(stringResource(note), color = MaterialTheme.colorScheme.onSurfaceVariant)
        plans.forEach { plan ->
            PanelButton({ editing = plan }) {
                Label(stringResource(Res.string.plan_if_short))
                Text(triggerName(plan.trigger), style = MaterialTheme.typography.titleMedium)
                Label(stringResource(Res.string.plan_then_short))
                Text(plan.response, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (plans.isEmpty()) BigButton(stringResource(Res.string.plan_add)) { adding = true }
        else QuietButton(stringResource(Res.string.plan_add_another), Modifier.fillMaxWidth()) { adding = true }
        Spacer(Modifier.height(8.dp))
        Subheading(stringResource(Res.string.reasons_title))
        if (reasons.isNotEmpty()) Panel {
            reasons.forEach { row ->
                EntryRow({ Text(row.text, it, style = MaterialTheme.typography.titleMedium) }) {
                    EntryButton(stringResource(Res.string.remove), stringResource(Res.string.remove_named, row.text)) { model.change { deleteReason(row.id) } }
                }
            }
        }
        QuietButton(stringResource(Res.string.reason_add), Modifier.fillMaxWidth()) { addingReason = true }
        Spacer(Modifier.height(8.dp))
        PanelButton({ open(Routes.SCHEDULE) }, Icons.Hills) {
            Text(stringResource(Res.string.settings_way), style = MaterialTheme.typography.titleMedium)
            Label(wayText(habit, limits, schedule, model.today))
        }
        PanelButton({ open(Routes.MEDICINE) }, Icons.Pill) {
            Text(stringResource(Res.string.medicine_title), style = MaterialTheme.typography.titleMedium)
            Label(medicineText(settings))
        }
        if (daysSinceStop(habit, model.today)?.let { it >= dayCards.keys.first() } == true) PanelButton({ open(Routes.DAYS) }, Icons.Calendar) {
            Text(stringResource(Res.string.days_title), style = MaterialTheme.typography.titleMedium)
            Label(stringResource(Res.string.days_note))
        }
        PanelButton({ open(Routes.HELP) }, Icons.Heart) {
            Text(stringResource(Res.string.slip_get_help), style = MaterialTheme.typography.titleMedium)
            Label(stringResource(Res.string.help_quitline_note))
        }
    }
    if (addingReason) {
        var reason by rememberSaveable { mutableStateOf("") }
        FormDialog(
            stringResource(Res.string.reason_title), canSave = reason.isNotBlank(), { addingReason = false },
            onSave = { model.addReason(habit.id, reason, reasons.size) }, onDelete = null,
        ) { ReasonFields(reason) { reason = it } }
    }
    if (adding || editing != null) {
        val common = settings[Settings.COMMON_TRIGGERS].orEmpty().split(',').firstOrNull { it.isNotEmpty() && plans.none { p -> p.trigger == it } }
        PlanDialog(
            editing, common,
            onDismiss = {
                adding = false
                editing = null
            },
            onDelete = { model.change { deletePlan(it.id) } },
            onSave = { trigger, response -> model.savePlan(editing, habit.id, trigger, response, plans.size) },
        )
    }
}

@Composable
fun ReasonFields(reason: String, onChange: (String) -> Unit) {
    Ideas(listOf(Res.string.reason_health, Res.string.reason_family, Res.string.reason_money, Res.string.reason_control), reason, onChange)
    OutlinedTextField(reason, onChange, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.reason_label)) })
}

@Composable
fun PlanDialog(plan: PlanRow?, suggested: String?, onDismiss: () -> Unit, onDelete: (PlanRow) -> Unit, onSave: (String, String) -> Unit) {
    var trigger by rememberSaveable { mutableStateOf(plan?.trigger ?: suggested) }
    var response by rememberSaveable { mutableStateOf(plan?.response.orEmpty()) }
    FormDialog(
        stringResource(Res.string.plans_title), canSave = trigger != null && response.isNotBlank(), onDismiss,
        onSave = { onSave(trigger!!, response) }, onDelete = plan?.let { { onDelete(it) } },
    ) {
        Subheading(stringResource(Res.string.plan_if))
        TriggerChoices(setOfNotNull(trigger)) { trigger = it }
        Subheading(stringResource(Res.string.plan_then))
        ResponseFields(response) { response = it }
    }
}

@Composable
fun ResponseFields(response: String, onChange: (String) -> Unit) {
    Ideas(listOf(Res.string.idea_walk, Res.string.idea_water, Res.string.idea_breathe, Res.string.idea_text), response, onChange)
    OutlinedTextField(
        response, onChange, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.plan_own)) },
        supportingText = if (saysOnlyWhatNotToDo(response)) ({ Text(stringResource(Res.string.plan_name_action)) }) else null,
    )
}
