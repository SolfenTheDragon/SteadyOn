package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.clearAndSetSemantics
import org.jetbrains.compose.resources.StringResource
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

private const val LAST_STEP = 5

@Composable
fun Onboarding(model: AppModel) {
    var step by rememberSaveable { mutableStateOf(0) }
    var draft by rememberSaveable(stateSaver = ScheduleDraft.Saver) { mutableStateOf(ScheduleDraft()) }
    var amounts by rememberSaveable(stateSaver = Amounts.Saver) { mutableStateOf(Amounts()) }
    var triggers by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var reason by rememberSaveable { mutableStateOf("") }
    var plan by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var restoring by rememberSaveable { mutableStateOf(false) }
    // Once the copy is restored, the app moves on to Today by itself.
    if (restoring) return ImportPage(model) { restoring = false }

    val finish = { checkIn: Boolean ->
        saving = true
        model.finishOnboarding(
            OnboardingAnswers(draft, amounts, triggers.toSet(), reason, plan, checkIn),
            name = if (amounts.vaping) "Vaping" else "Smoking",
        )
    }

    // Steps 2 to 4 can be skipped. Skipping also clears a half-typed answer.
    val answered = when (step) {
        1 -> amounts.answered
        2 -> triggers.isNotEmpty()
        3 -> reason.isNotBlank()
        else -> true
    }
    val skip: () -> Unit = {
        when (step) {
            1 -> amounts = amounts.cleared()
            2 -> {
                triggers = emptyList()
                plan = ""
            }
            3 -> reason = ""
        }
        step++
    }

    // Each step is a new page, so it opens at its question and not where the last one was scrolled to.
    CompositionLocalProvider(LocalVaping provides amounts.vaping) { key(step) {
        Page(
            title = if (step == 0) stringResource(Res.string.welcome_title) else null,
            onBack = if (step > 0) ({ step-- }) else null,
            top = {
                if (step > 0) Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label(stringResource(Res.string.step_of, step + 1, LAST_STEP + 1))
                    LinearProgressIndicator({ (step + 1f) / (LAST_STEP + 1) }, Modifier.fillMaxWidth().height(6.dp).clearAndSetSemantics {}, drawStopIndicator = {})
                }
            },
            bottom = {
                if (step == LAST_STEP) {
                    BigButton(stringResource(Res.string.check_in_yes), enabled = !saving) { finish(true) }
                    QuietButton(stringResource(Res.string.check_in_no), Modifier.fillMaxWidth()) { if (!saving) finish(false) }
                } else if (step == LAST_STEP - 1) {
                    val typed = draft.copy(now = amounts.perDay)
                    // Without an amount the log comes first.
                    val ready = (typed.amount == null && !amounts.vaping) || typed.ready(amounts.vaping, model.today, amounts.baseline)
                    BigButton(stringResource(Res.string.next), enabled = ready) { step++ }
                } else if (step > 0) {
                    BigButton(stringResource(Res.string.next), enabled = amounts.valid && answered) { step++ }
                    TextButton(skip, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(Res.string.skip)) }
                }
            },
        ) {
            when (step) {
                0 -> {
                    SkyBand(model.hour)
                    Text(stringResource(Res.string.welcome_body))
                    Subheading(stringResource(Res.string.product_title))
                    ProductChoices(amounts.vaping) { amounts = amounts.withVaping(it) }
                    Subheading(stringResource(Res.string.goal_title))
                    WayChoices(amounts.vaping, draft.way) {
                        if (it != draft.way) draft = draft.copy(way = it, date = suggestedDate(it, model.today))
                        step = 1
                    }
                    QuietButton(stringResource(Res.string.welcome_restore), Modifier.fillMaxWidth()) { restoring = true }
                }
                1 -> {
                    Question(if (amounts.vaping) Res.string.usual_title_vape else Res.string.usual_title, if (draft.usesNumbers(amounts.vaping)) Res.string.usual_note_schedule else Res.string.usual_note)
                    AmountFields(amounts) { amounts = it }
                }
                2 -> {
                    Question(Res.string.triggers_title, Res.string.triggers_note)
                    TriggerChoices(triggers.toSet()) { id -> triggers = if (id in triggers) triggers - id else triggers + id }
                    // Made here, while the moment is in mind. One plan, for the first trigger chosen.
                    triggers.firstOrNull()?.let { first ->
                        Subheading(stringResource(Res.string.setup_plan, midSentence(triggerName(first))))
                        Label(stringResource(Res.string.setup_plan_note))
                        ResponseFields(plan) { plan = it }
                    }
                }
                3 -> {
                    Question(Res.string.reason_title, Res.string.reason_note)
                    ReasonFields(reason) { reason = it }
                }
                LAST_STEP -> {
                    Heading(stringResource(Res.string.check_in_title))
                    Text(stringResource(Res.string.check_in_body, formatTime(CHECK_IN_TIME)))
                    Label(stringResource(Res.string.check_in_note))
                }
                else -> {
                    val typed = draft.copy(now = amounts.perDay)
                    val canCount = !amounts.vaping && typed.amount != null
                    if (draft.growsToStop(amounts.vaping)) {
                        Heading(stringResource(Res.string.schedule_title))
                        GrowingFields(draft, model.today) { draft = it }
                    } else if (draft.way == Way.CutThenStop && !canCount) {
                        Heading(stringResource(Res.string.goal_cut_then_stop))
                        Text(stringResource(Res.string.schedule_log_first))
                    } else if (canCount && draft.usesNumbers(false)) {
                        Heading(stringResource(Res.string.schedule_title))
                        if (draft.way == Way.CutDown) NumbersSwitch(true) { draft = draft.copy(numbers = it) }
                        ScheduleFields(typed, model.today, amounts.baseline) { draft = it }
                    } else {
                        val stopping = draft.way == Way.StopOnDay
                        Heading(stringResource(if (stopping) Res.string.schedule_stop_when else Res.string.date_title))
                        if (canCount && draft.way == Way.CutDown) NumbersSwitch(false) { draft = draft.copy(numbers = it) }
                        StartDateChoices(model.today, draft.date, stopping) { draft = draft.copy(date = it) }
                        if (draft.way == Way.CutDown) Label(words(Res.string.free_later, Res.string.free_later_vape))
                    }
                }
            }
        }
    } }
}

@Composable
private fun Question(title: StringResource, note: StringResource) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Heading(stringResource(title))
    Label(stringResource(note))
}

@Composable
fun StartDateChoices(today: LocalDate, chosen: LocalDate?, stopping: Boolean, onChoose: (LocalDate?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val near = if (stopping) listOf(7 to Res.string.date_week, 14 to Res.string.date_two_weeks).map { (days, name) -> today.plus(days, DateTimeUnit.DAY) to name } else emptyList()
    if (stopping) Label(stringResource(Res.string.date_note))
    OptionRow(stringResource(Res.string.date_today), null, chosen == today) { onChoose(today) }
    near.forEach { (date, name) -> OptionRow(stringResource(name), formatDay(date), chosen == date) { onChoose(date) } }
    val other = chosen?.takeIf { it != today && near.none { (date, _) -> date == it } }
    OptionRow(stringResource(Res.string.date_choose), other?.let(::formatDate), other != null) { picking = true }
    OptionRow(stringResource(Res.string.date_unsure), null, chosen == null) { onChoose(null) }
    if (chosen == null || chosen > today) Text(stringResource(Res.string.practice_note))
    if (picking) DateDialog(chosen ?: today, { picking = false }, onChoose)
}
