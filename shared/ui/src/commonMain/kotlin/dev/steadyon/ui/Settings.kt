package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.steadyon.data.ImportResult
import dev.steadyon.data.MIN_PASSPHRASE_LENGTH
import dev.steadyon.domain.Alert
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsPage(model: AppModel, habit: Habit, open: (String) -> Unit, onBack: () -> Unit) {
    val settings by model.repository.settings.collectAsState(emptyMap())
    var editingGoal by rememberSaveable { mutableStateOf(false) }
    var editingDate by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(Res.string.settings), onBack) {
        Group(stringResource(Res.string.settings_quit_title)) {
            ListRow(
                stringResource(Res.string.settings_goal), stringResource(if (habit.goal == Goal.Stop) Res.string.goal_stop else Res.string.goal_cut_down),
            ) { editingGoal = true }
            ListRow(
                stringResource(Res.string.settings_date), habit.quitDate?.let(::formatDate) ?: stringResource(Res.string.settings_no_date),
            ) { editingDate = true }
        }
        Group(stringResource(Res.string.alerts_title)) {
            Alerts(model, habit)
            SwitchRow(stringResource(Res.string.discreet), stringResource(Res.string.discreet_note), settings[Settings.DISCREET] != "false") {
                model.setting(Settings.DISCREET, it)
            }
        }
        Group(stringResource(Res.string.display_title)) {
            SwitchRow(stringResource(Res.string.larger_text), null, settings[Settings.LARGER_TEXT] == "true") { model.setting(Settings.LARGER_TEXT, it) }
            SwitchRow(stringResource(Res.string.less_motion), null, settings[Settings.LESS_MOTION] == "true") { model.setting(Settings.LESS_MOTION, it) }
        }
        Group(stringResource(Res.string.data_title)) {
            ListRow(stringResource(Res.string.export_title), stringResource(Res.string.export_note)) { open(Routes.EXPORT) }
            ListRow(stringResource(Res.string.import_title)) { open(Routes.IMPORT) }
            ListRow(stringResource(Res.string.privacy_title)) { open(Routes.PRIVACY) }
            DeleteAll(model)
        }
    }
    if (editingGoal) GoalDialog(model, habit) { editingGoal = false }
    if (editingDate) {
        var chosen by rememberSaveable { mutableStateOf(habit.quitDate?.toString()) }
        FormDialog(
            stringResource(Res.string.date_title), true, { editingDate = false },
            onSave = { model.change { saveHabit(habit.copy(quitDate = chosen?.let(LocalDate::parse))) } }, onDelete = null,
        ) { StartDateChoices(model.today, chosen?.let(LocalDate::parse)) { chosen = it?.toString() } }
    }
}

@Composable
private fun GoalDialog(model: AppModel, habit: Habit, onDismiss: () -> Unit) {
    var goal by rememberSaveable { mutableStateOf(habit.goal) }
    var perDay by rememberSaveable { mutableStateOf(habit.baselineUnitsPerDay?.let(::formatAmount).orEmpty()) }
    // Shown as the price of a 20-pack, because only the cost of one cigarette is stored.
    val oldPrice = habit.costPerUnitMicros?.let { formatMoney(it * 20, "USD").drop(1) }.orEmpty()
    var price by rememberSaveable { mutableStateOf(oldPrice) }
    var size by rememberSaveable { mutableStateOf("20") }
    val fine = listOf(perDay, price, size).all { it.isBlank() || parseAmount(it) != null }
    FormDialog(
        stringResource(Res.string.settings_goal), fine, onDismiss,
        onSave = {
            val cost = if (price == oldPrice && size == "20") habit.costPerUnitMicros else costPerUnitMicros(parseAmount(price), parseAmount(size))
            model.change { saveHabit(habit.copy(goal = goal, baselineUnitsPerDay = parseAmount(perDay), costPerUnitMicros = cost)) }
        },
        onDelete = null,
    ) {
        OptionRow(stringResource(Res.string.goal_stop), null, goal == Goal.Stop) { goal = Goal.Stop }
        OptionRow(stringResource(Res.string.goal_cut_down), null, goal == Goal.CutDown) { goal = Goal.CutDown }
        AmountFields(perDay, { perDay = it }, price, { price = it }, size, { size = it })
    }
}

@Composable
private fun Alerts(model: AppModel, habit: Habit) {
    val alerts by model.repository.alerts.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var denied by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.padding(20.dp, 8.dp)) { Label(stringResource(Res.string.alerts_note)) }
    alerts.forEach { alert ->
        SwitchRow(formatTime(alert.time), null, alert.enabled) { on -> model.change { saveAlert(alert.copy(enabled = on, ignoredCount = 0)) } }
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton({ picking = alert.id }) { Text(stringResource(Res.string.alert_move)) }
            TextButton({ model.change { deleteAlert(alert.id) } }) { Text(stringResource(Res.string.remove)) }
        }
    }
    QuietButton(stringResource(Res.string.alert_add), Modifier.padding(20.dp, 4.dp)) {
        scope.launch {
            denied = !model.platform.requestNotificationPermission()
            if (!denied) picking = ""
        }
    }
    if (denied) Text(stringResource(Res.string.alert_denied), Modifier.padding(20.dp, 4.dp))
    picking?.let { id ->
        val existing = alerts.firstOrNull { it.id == id }
        TimeDialog(existing?.time ?: LocalTime(9, 0), { picking = null }) { time ->
            val alert = existing?.copy(time = time, ignoredCount = 0, asked = false)
                ?: Alert(model.device.newId(), habit.id, time, DayOfWeek.entries.toSet(), enabled = true)
            model.change { saveAlert(alert) }
        }
    }
}

/** Shown once, after three ignored alerts at the same time. */
@Composable
fun AskAboutAlert(model: AppModel, alert: Alert) = Panel {
    var picking by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(Res.string.alert_ignored, formatTime(alert.time)))
    QuietButton(stringResource(Res.string.alert_move)) { picking = true }
    QuietButton(stringResource(Res.string.remove)) { model.change { deleteAlert(alert.id) } }
    QuietButton(stringResource(Res.string.alert_keep)) { model.change { saveAlert(alert.copy(ignoredCount = 0, asked = true)) } }
    if (picking) TimeDialog(alert.time, { picking = false }) { time ->
        model.change { saveAlert(alert.copy(time = time, ignoredCount = 0, asked = false)) }
    }
}

@Composable
private fun DeleteAll(model: AppModel) {
    var asking by rememberSaveable { mutableStateOf(false) }
    ListRow(stringResource(Res.string.delete_all)) { asking = true }
    if (asking) {
        AlertDialog(
            { asking = false }, title = { Text(stringResource(Res.string.delete_all)) }, text = { Text(stringResource(Res.string.delete_all_body)) },
            confirmButton = {
                TextButton({
                    asking = false
                    model.change { deleteEverything() }
                }) { Text(stringResource(Res.string.delete_all_confirm)) }
            },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

@Composable
private fun PassphraseField(text: String, label: String, onChange: (String) -> Unit) =
    OutlinedTextField(text, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation())

/** Passphrases are kept out of saved screen state on purpose. */
@Composable
fun ExportPage(model: AppModel, onBack: () -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()
    Page(stringResource(Res.string.export_title), onBack) {
        Text(stringResource(Res.string.passphrase_rules))
        PassphraseField(first, stringResource(Res.string.passphrase)) { first = it }
        PassphraseField(second, stringResource(Res.string.passphrase_again)) { second = it }
        if (second.isNotEmpty() && first != second) Text(stringResource(Res.string.passphrase_mismatch))
        BigButton(stringResource(Res.string.export_title), enabled = !working && first.length >= MIN_PASSPHRASE_LENGTH && first == second) {
            working = true
            scope.launch {
                saved = model.platform.saveFile("backup-${model.today}.steadyon", model.repository.export(first))
                if (saved == true) model.restartExportReminder()
                working = false
            }
        }
        if (working) Text(stringResource(Res.string.working))
        saved?.let { Result(stringResource(if (it) Res.string.export_done else Res.string.export_failed)) }
    }
}

@Composable
fun ImportPage(model: AppModel, onBack: () -> Unit) {
    var passphrase by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ImportResult?>(null) }
    val scope = rememberCoroutineScope()
    Page(stringResource(Res.string.import_title), onBack) {
        PassphraseField(passphrase, stringResource(Res.string.passphrase)) { passphrase = it }
        BigButton(stringResource(Res.string.import_choose), enabled = !working && passphrase.isNotEmpty()) {
            working = true
            result = null
            scope.launch {
                model.platform.chooseFile()?.let { file ->
                    result = model.repository.import(file, passphrase)
                    model.platform.onDataChanged()
                }
                working = false
            }
        }
        if (working) Text(stringResource(Res.string.working))
        when (val r = result) {
            null -> Unit
            is ImportResult.Imported -> Result(stringResource(Res.string.import_done, r.newEvents))
            ImportResult.WrongPassphraseOrDamaged -> Result(stringResource(Res.string.import_wrong))
            ImportResult.NotAnExport -> Result(stringResource(Res.string.import_not_export))
            ImportResult.MadeByNewerApp -> Result(stringResource(Res.string.import_newer))
        }
    }
}

@Composable
private fun Result(text: String) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)

@Composable
fun PrivacyPage(onBack: () -> Unit) = Page(stringResource(Res.string.privacy_title), onBack) { Text(stringResource(Res.string.privacy_body)) }

@Composable
fun HelpPage(model: AppModel, onBack: () -> Unit) = Page(stringResource(Res.string.help_title), onBack) {
    val platform = model.platform
    val message = stringResource(Res.string.help_message_text)
    Panel {
        Text(stringResource(Res.string.help_quitline_note))
        BigButton(stringResource(Res.string.help_call_quitline)) { platform.dial(SmokingPack.QUITLINE) }
    }
    Panel {
        QuietButton(stringResource(Res.string.help_message), Modifier.fillMaxWidth()) { platform.composeMessage(message) }
        Label(stringResource(Res.string.help_message_note))
    }
    Group(stringResource(Res.string.help_urgent)) {
        ListRow(stringResource(Res.string.help_988)) { platform.dial("988") }
        ListRow(stringResource(Res.string.help_911)) { platform.dial("911") }
    }
    Text(stringResource(Res.string.help_best_chance))
    Group(stringResource(Res.string.help_read)) {
        ListRow(stringResource(Res.string.help_cdc)) { platform.openUrl(SmokingPack.CDC_URL) }
        ListRow(stringResource(Res.string.help_smokefree)) { platform.openUrl(SmokingPack.SMOKEFREE_URL) }
    }
    Label(stringResource(Res.string.help_disclaimer))
}
