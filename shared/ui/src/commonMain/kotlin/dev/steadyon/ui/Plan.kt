package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import dev.steadyon.data.PlanRow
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
fun Plan(model: AppModel, habit: Habit, open: (String) -> Unit) {
    val plans by model.repository.plans.collectAsState(emptyList())
    val reasons by model.repository.reasons.collectAsState(emptyList())
    val settings by model.repository.settings.collectAsState(emptyMap())
    var editing by remember { mutableStateOf<PlanRow?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var addingReason by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(Res.string.tab_plan)) {
        Subheading(stringResource(Res.string.plans_title))
        Text(stringResource(Res.string.plans_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
        plans.forEach { plan ->
            PanelButton({ editing = plan }) {
                Label(stringResource(Res.string.plan_if_short))
                Text(triggerName(plan.trigger), style = MaterialTheme.typography.titleMedium)
                Label(stringResource(Res.string.plan_then_short))
                Text(plan.response, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (plans.isEmpty()) BigButton(stringResource(Res.string.plan_add)) { adding = true }
        else QuietButton(stringResource(Res.string.plan_add), Modifier.fillMaxWidth()) { adding = true }
        Spacer(Modifier.height(8.dp))
        Subheading(stringResource(Res.string.reasons_title))
        if (reasons.isNotEmpty()) Panel {
            reasons.forEach { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton({ model.change { deleteReason(row.id) } }) { Text(stringResource(Res.string.remove)) }
                }
            }
        }
        QuietButton(stringResource(Res.string.reason_add), Modifier.fillMaxWidth()) { addingReason = true }
        Spacer(Modifier.height(8.dp))
        PanelButton({ open(Routes.HELP) }) {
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
        Ideas(listOf(Res.string.idea_walk, Res.string.idea_water, Res.string.idea_breathe, Res.string.idea_text), response) { response = it }
        OutlinedTextField(
            response, { response = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.plan_own)) },
        )
    }
}
