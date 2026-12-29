package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import dev.steadyon.domain.Goal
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

    Page(
        title = if (step == 0) stringResource(Res.string.welcome_title) else null,
        onBack = if (step > 0) ({ step-- }) else null,
        bottom = {
            if (step == LAST_STEP) {
                BigButton(stringResource(Res.string.finish), enabled = !saving, onClick = finish)
            } else if (step > 0) {
                BigButton(stringResource(Res.string.next), enabled = numbersFine) { step++ }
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
                BigButton(stringResource(Res.string.goal_stop)) { choose(Goal.Stop) }
                BigButton(stringResource(Res.string.goal_cut_down)) { choose(Goal.CutDown) }
            }
            1 -> {
                Heading(stringResource(Res.string.usual_title))
                AmountFields(perDay, { perDay = it }, price, { price = it }, size, { size = it })
            }
            2 -> {
                Heading(stringResource(Res.string.triggers_title))
                TriggerChoices(triggers.toSet()) { id -> triggers = if (id in triggers) triggers - id else triggers + id }
            }
            3 -> {
                Heading(stringResource(Res.string.reason_title))
                OutlinedTextField(reason, { reason = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.reason_label)) })
            }
            else -> {
                Heading(stringResource(Res.string.date_title))
                StartDateChoices(model.today, date?.let(LocalDate::parse)) { date = it?.toString() }
            }
        }
    }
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
    Choice(stringResource(Res.string.date_today), chosen == today) { onChoose(today) }
    Choice(stringResource(Res.string.date_choose), chosen != null && chosen != today) { picking = true }
    Choice(stringResource(Res.string.date_unsure), chosen == null) { onChoose(null) }
    if (chosen != null) Text(stringResource(Res.string.date_chosen, formatDate(chosen)))
    if (chosen == null || chosen > today) Text(stringResource(Res.string.practice_note))
    if (picking) DateDialog(chosen ?: today, { picking = false }, onChoose)
}
