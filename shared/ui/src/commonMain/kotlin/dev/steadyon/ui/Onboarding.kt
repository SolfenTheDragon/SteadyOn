package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.clearAndSetSemantics
import dev.steadyon.domain.Goal
import org.jetbrains.compose.resources.StringResource
import kotlinx.datetime.LocalDate
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

private const val LAST_STEP = 4

@Composable
fun Onboarding(model: AppModel) {
    var step by rememberSaveable { mutableStateOf(0) }
    var goal by rememberSaveable { mutableStateOf<String?>(null) }
    var perDay by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf("20") }
    var triggers by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var reason by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val numbersFine = listOf(perDay, price, size).all { it.isBlank() || parseAmount(it) != null }
    val finish = {
        saving = true
        model.finishOnboarding(
            OnboardingAnswers(
                Goal.fromWire(goal!!)!!, parseAmount(perDay), parseAmount(price), parseAmount(size), triggers.toSet(), reason,
                date?.let(LocalDate::parse),
            ),
            name = "Smoking", unit = "cigarette",
        )
    }

    // Steps 2 to 4 can be skipped. Skipping also clears a half-typed answer.
    val answered = when (step) {
        1 -> perDay.isNotBlank() || price.isNotBlank()
        2 -> triggers.isNotEmpty()
        3 -> reason.isNotBlank()
        else -> true
    }
    val skip: () -> Unit = {
        when (step) {
            1 -> {
                perDay = ""
                price = ""
                size = "20"
            }
            2 -> triggers = emptyList()
            3 -> reason = ""
        }
        step++
    }

    Page(
        title = if (step == 0) stringResource(Res.string.welcome_title) else null,
        onBack = if (step > 0) ({ step-- }) else null,
        top = {
            if (step > 0) Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(stringResource(Res.string.step_of, step + 1, LAST_STEP + 1))
                LinearProgressIndicator({ (step + 1f) / (LAST_STEP + 1) }, Modifier.fillMaxWidth().clearAndSetSemantics {}, drawStopIndicator = {})
            }
        },
        bottom = {
            if (step == LAST_STEP) {
                BigButton(stringResource(Res.string.finish), enabled = !saving, onClick = finish)
            } else if (step > 0) {
                BigButton(stringResource(Res.string.next), enabled = numbersFine && answered) { step++ }
                TextButton(skip, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(Res.string.skip)) }
            }
        },
    ) {
        when (step) {
            0 -> {
                Text(stringResource(Res.string.welcome_body))
                Subheading(stringResource(Res.string.goal_title))
                val choose = { chosen: Goal ->
                    goal = chosen.wire
                    step = 1
                }
                OptionRow(stringResource(Res.string.goal_stop), stringResource(Res.string.goal_stop_note), goal == Goal.Stop.wire) { choose(Goal.Stop) }
                OptionRow(stringResource(Res.string.goal_cut_down), stringResource(Res.string.goal_cut_down_note), goal == Goal.CutDown.wire) { choose(Goal.CutDown) }
            }
            1 -> {
                Question(Res.string.usual_title, Res.string.usual_note)
                AmountFields(perDay, { perDay = it }, price, { price = it }, size, { size = it })
            }
            2 -> {
                Question(Res.string.triggers_title, Res.string.triggers_note)
                TriggerChoices(triggers.toSet()) { id -> triggers = if (id in triggers) triggers - id else triggers + id }
            }
            3 -> {
                Question(Res.string.reason_title, Res.string.reason_note)
                ReasonFields(reason) { reason = it }
            }
            else -> {
                Heading(stringResource(Res.string.date_title))
                StartDateChoices(model.today, date?.let(LocalDate::parse)) { date = it?.toString() }
            }
        }
    }
}

@Composable
private fun Question(title: StringResource, note: StringResource) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Heading(stringResource(title))
    Label(stringResource(note))
}

@Composable
fun AmountFields(
    perDay: String, onPerDay: (String) -> Unit, price: String, onPrice: (String) -> Unit, size: String, onSize: (String) -> Unit,
) {
    NumberField(perDay, stringResource(Res.string.usual_per_day), onPerDay)
    NumberField(price, stringResource(Res.string.pack_price), onPrice)
    NumberField(size, stringResource(Res.string.pack_size), onSize)
}

@Composable
fun StartDateChoices(today: LocalDate, chosen: LocalDate?, onChoose: (LocalDate?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    OptionRow(stringResource(Res.string.date_today), null, chosen == today) { onChoose(today) }
    val other = chosen?.takeIf { it != today }
    OptionRow(stringResource(Res.string.date_choose), other?.let(::formatDate), other != null) { picking = true }
    OptionRow(stringResource(Res.string.date_unsure), null, chosen == null) { onChoose(null) }
    if (chosen == null || chosen > today) Text(stringResource(Res.string.practice_note))
    if (picking) DateDialog(chosen ?: today, { picking = false }, onChoose)
}
