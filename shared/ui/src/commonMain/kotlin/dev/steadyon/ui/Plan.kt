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
    var reason by rememberSaveable { mutableStateOf("") }
    Page(stringResource(Res.string.tab_plan)) {
        Subheading(stringResource(Res.string.plans_title))
        if (plans.isEmpty()) Text(stringResource(Res.string.no_plan))
        plans.forEach { plan ->
            Card({ editing = plan }, Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.plan_sentence, triggerName(plan.trigger), plan.response), Modifier.padding(16.dp))
            }
        }
        QuietButton(stringResource(Res.string.add)) { adding = true }
        Subheading(stringResource(Res.string.reasons_title))
        reasons.forEach { row ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(row.text, Modifier.weight(1f))
                TextButton({ model.change { deleteReason(row.id) } }) { Text(stringResource(Res.string.remove)) }
            }
        }
        OutlinedTextField(reason, { reason = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.reason_label)) })
        if (reason.isNotBlank()) {
            QuietButton(stringResource(Res.string.add)) {
                model.addReason(habit.id, reason, reasons.size)
                reason = ""
            }
        }
        QuietButton(stringResource(Res.string.help_title)) { open(Routes.HELP) }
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
private fun PlanDialog(plan: PlanRow?, suggested: String?, onDismiss: () -> Unit, onDelete: (PlanRow) -> Unit, onSave: (String, String) -> Unit) {
    var trigger by rememberSaveable { mutableStateOf(plan?.trigger ?: suggested) }
    var response by rememberSaveable { mutableStateOf(plan?.response.orEmpty()) }
    FormDialog(
        stringResource(Res.string.plans_title), canSave = trigger != null && response.isNotBlank(), onDismiss,
        onSave = { onSave(trigger!!, response) }, onDelete = plan?.let { { onDelete(it) } },
    ) {
        Subheading(stringResource(Res.string.plan_if))
        TriggerChoices(setOfNotNull(trigger)) { trigger = it }
        OutlinedTextField(
            response, { response = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.plan_then)) },
            supportingText = { Text(stringResource(Res.string.plan_example)) },
        )
    }
}
