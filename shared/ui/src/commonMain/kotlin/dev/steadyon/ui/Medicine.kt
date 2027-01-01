package dev.steadyon.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import dev.steadyon.domain.Alert
import dev.steadyon.domain.Habit
import dev.steadyon.domain.MEDICINE_ALERT
import dev.steadyon.ui.resources.*
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource

private val answers = linkedMapOf("yes" to Res.string.medicine_yes, "thinking" to Res.string.medicine_thinking, "no" to Res.string.medicine_no)

@Composable
fun medicineText(settings: Map<String, String>): String = stringResource(answers[settings[Settings.MEDICINE]] ?: Res.string.medicine_unanswered)

/** Only what the person says about their own medicine. Never a dose, a number allowed, or a product to buy. */
@Composable
fun MedicinePage(model: AppModel, habit: Habit, open: (String) -> Unit, onBack: () -> Unit) {
    val settings by model.repository.settings.collectAsState(emptyMap())
    val alerts by model.repository.alerts.collectAsState(emptyList())
    Page(stringResource(Res.string.medicine_title), onBack) {
        Text(words(Res.string.help_best_chance, Res.string.help_best_chance_vape))
        Subheading(stringResource(Res.string.medicine_question))
        answers.forEach { (id, name) ->
            OptionRow(stringResource(name), null, settings[Settings.MEDICINE] == id) { model.change { saveSetting(Settings.MEDICINE, id) } }
        }
        val reminder = alerts.firstOrNull { it.isMedicine }
        if (settings[Settings.MEDICINE] == "thinking") QuietButton(stringResource(Res.string.slip_get_help)) { open(Routes.HELP) }
        // A reminder set earlier stays in reach, whatever the answer is now.
        if (settings[Settings.MEDICINE] == "yes" || reminder != null) Group(stringResource(Res.string.medicine_support)) {
            SwitchRow(stringResource(Res.string.medicine_fast), stringResource(Res.string.medicine_fast_note), settings[Settings.MEDICINE_FAST] == "true") {
                model.setting(Settings.MEDICINE_FAST, it)
            }
            Reminder(model, habit, reminder)
        }
        Label(stringResource(Res.string.medicine_follow))
    }
}

@Composable
private fun Reminder(model: AppModel, habit: Habit, reminder: Alert?) {
    val scope = rememberCoroutineScope()
    var picking by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    SwitchRow(stringResource(Res.string.medicine_remind), stringResource(Res.string.medicine_remind_note), reminder?.enabled == true) { on ->
        if (!on) model.change { saveAlert(reminder!!.copy(enabled = false)) }
        else scope.launch {
            denied = !model.platform.requestNotificationPermission()
            if (denied) return@launch
            if (reminder == null) picking = true else model.change { saveAlert(reminder.copy(enabled = true, ignoredCount = 0)) }
        }
    }
    if (reminder != null) ListRow(formatTime(reminder.time), stringResource(Res.string.alert_move)) { picking = true }
    if (denied) ListNote(stringResource(Res.string.alert_denied))
    if (picking) TimeDialog(reminder?.time ?: LocalTime(9, 0), { picking = false }) { time ->
        val alert = reminder?.copy(time = time, ignoredCount = 0, asked = false) ?: Alert(MEDICINE_ALERT, habit.id, time, DayOfWeek.entries.toSet(), enabled = true)
        model.change { saveAlert(alert) }
    }
}
