package dev.steadyon.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.steadyon.data.PlanRow
import dev.steadyon.domain.*
import dev.steadyon.ui.resources.*
import kotlin.math.abs
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What a card adds from the person's own answers, or the one thing it offers to do. */
private enum class Extra { Ready, Tell, Thank, Medicine, Plan, Reason, Done, Helped, Help, Saving }

class DayCard internal constructor(internal val title: StringResource, internal val body: StringResource, internal val bodyVape: StringResource, extra: Any?) {
    private val kind = extra as Extra?

    /** The card has the button itself, so Today doesn't show a second one. */
    internal val leadsToReady get() = kind == Extra.Ready

    @Composable
    internal fun Content(model: AppModel, habit: Habit, open: (String) -> Unit) {
        Subheading(stringResource(title), MaterialTheme.typography.titleLarge)
        Text(words(body, bodyVape))
        when (kind) {
            null -> Unit
            Extra.Ready -> QuietButton(stringResource(Res.string.ready_see)) { open(Routes.READY) }
            Extra.Medicine -> QuietButton(stringResource(Res.string.medicine_title)) { open(Routes.MEDICINE) }
            Extra.Help -> QuietButton(stringResource(Res.string.slip_get_help)) { open(Routes.HELP) }
            Extra.Saving -> QuietButton(stringResource(Res.string.wins_title)) { open(Routes.WINS) }
            Extra.Tell -> habit.quitDate?.let { TellAboutStopDay(model, it) }
            Extra.Thank -> {
                val message = stringResource(Res.string.day_thank_message)
                QuietButton(stringResource(Res.string.day_thank)) { model.platform.composeMessage(message) }
            }
            Extra.Plan -> OwnPlan(model, open)
            Extra.Reason -> model.repository.reasons.collectAsState(emptyList()).value.firstOrNull()?.let { Text(it.text, style = MaterialTheme.typography.titleMedium) }
            Extra.Done -> remember { model.stats }.collectAsState(null).value?.let { stats ->
                stats.days?.withoutUse?.takeIf { it > 0 }?.let { Text(winText(WinKind.DaysWithout, it), style = MaterialTheme.typography.titleMedium) }
                if (stats.cravingsPassed > 0) Text(winText(WinKind.CravingsPassed, stats.cravingsPassed), style = MaterialTheme.typography.titleMedium)
            }
            Extra.Helped -> helpedBefore(remember { model.history }.collectAsState(emptyList()).value).forEach { Text(it, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

private fun card(title: StringResource, body: StringResource, bodyVape: StringResource = body, extra: Extra? = null) = DayCard(title, body, bodyVape, extra)

/**
 * One short card for each day around the stop day, by days since it. Every health statement is listed in
 * docs/CONTENT_SOURCES.md. Later cards come further apart.
 */
val dayCards: Map<Int, DayCard> = linkedMapOf(
    -7 to card(Res.string.day_week_title, Res.string.day_week, extra = Extra.Ready),
    -6 to card(Res.string.day_tell_title, Res.string.day_tell, extra = Extra.Tell),
    -5 to card(Res.string.day_medicine_title, Res.string.day_medicine, Res.string.help_best_chance_vape, Extra.Medicine),
    -4 to card(Res.string.day_plan_title, Res.string.day_plan, extra = Extra.Plan),
    -3 to card(Res.string.day_hands_title, Res.string.day_hands, Res.string.day_hands_vape),
    -2 to card(Res.string.day_routine_title, Res.string.day_routine),
    -1 to card(Res.string.day_eve_title, Res.string.day_eve, Res.string.day_eve_vape, Extra.Ready),
    0 to card(Res.string.day_stop_title, Res.string.day_stop, Res.string.day_stop_vape, Extra.Reason),
    1 to card(Res.string.day_restless_title, Res.string.day_restless),
    2 to card(Res.string.day_hardest_title, Res.string.day_hardest, Res.string.day_hardest_vape),
    3 to card(Res.string.day_sleep_title, Res.string.day_sleep),
    4 to card(Res.string.day_alcohol_title, Res.string.day_alcohol, Res.string.day_alcohol_vape),
    5 to card(Res.string.day_food_title, Res.string.day_food),
    6 to card(Res.string.day_focus_title, Res.string.day_focus),
    7 to card(Res.string.day_one_week_title, Res.string.day_one_week, extra = Extra.Done),
    8 to card(Res.string.day_just_one_title, Res.string.day_just_one),
    9 to card(Res.string.day_slip_title, Res.string.day_slip, extra = Extra.Plan),
    10 to card(Res.string.day_others_title, Res.string.day_others, Res.string.day_others_vape),
    11 to card(Res.string.day_low_title, Res.string.day_low, extra = Extra.Help),
    12 to card(Res.string.day_caffeine_title, Res.string.day_caffeine),
    13 to card(Res.string.day_reason_title, Res.string.day_reason, extra = Extra.Reason),
    14 to card(Res.string.day_two_weeks_title, Res.string.day_two_weeks, Res.string.day_two_weeks_vape, Extra.Done),
    16 to card(Res.string.day_money_title, Res.string.day_money, extra = Extra.Saving),
    18 to card(Res.string.day_stress_title, Res.string.day_stress),
    21 to card(Res.string.day_next_plan_title, Res.string.day_next_plan, extra = Extra.Plan),
    24 to card(Res.string.day_thank_title, Res.string.day_thanks, extra = Extra.Thank),
    27 to card(Res.string.day_enjoy_title, Res.string.day_enjoy),
    30 to card(Res.string.day_month_title, Res.string.day_month, extra = Extra.Done),
    33 to card(Res.string.day_trips_title, Res.string.day_trips),
    35 to card(Res.string.day_five_weeks_title, Res.string.day_five_weeks, extra = Extra.Plan),
    42 to card(Res.string.day_surprise_title, Res.string.day_surprise),
    49 to card(Res.string.day_worked_title, Res.string.day_worked, extra = Extra.Helped),
    56 to card(Res.string.day_last_title, Res.string.day_last, extra = Extra.Done),
)

@Composable
private fun dayLabel(day: Int): String = when {
    day < 0 -> pluralStringResource(Res.plurals.day_before, -day, -day)
    day == 0 -> stringResource(Res.string.day_zero)
    else -> stringResource(Res.string.day_after, day)
}

fun cardSeenKey(habit: Habit, day: Int) = "${habit.quitDate}/$day"

/** The card to show now, unless it was put away. */
fun cardToShow(habit: Habit, today: LocalDate, settings: Map<String, String>): Int? =
    cardDay(habit, today, dayCards.keys)?.takeIf { settings[Settings.CARD_SEEN] != cardSeenKey(habit, it) }

@Composable
fun TodayCard(model: AppModel, habit: Habit, day: Int, open: (String) -> Unit) = Panel {
    Label(dayLabel(day))
    dayCards.getValue(day).Content(model, habit, open)
    TextButton({ model.change { saveSetting(Settings.CARD_SEEN, cardSeenKey(habit, day)) } }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
        Text(stringResource(Res.string.day_put_away))
    }
}

/** The cards reached so far, newest first, so one put away can be read again. */
@Composable
fun DaysPage(model: AppModel, habit: Habit, open: (String) -> Unit, onBack: () -> Unit) = Page(stringResource(Res.string.days_title), onBack) {
    val reached = daysSinceStop(habit, model.today)?.let { now -> dayCards.keys.filter { it <= now }.sortedDescending() }.orEmpty()
    Text(stringResource(if (reached.isEmpty()) Res.string.days_empty else Res.string.days_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
    // What a card offers to do is on Today. Here it would repeat the same buttons many times.
    reached.forEach { day ->
        val card = dayCards.getValue(day)
        Panel {
            Label(dayLabel(day))
            Subheading(stringResource(card.title))
            Text(words(card.body, card.bodyVape))
        }
    }
}

@Composable
private fun OwnPlan(model: AppModel, open: (String) -> Unit) {
    val plans = model.repository.plans.collectAsState(null).value ?: return
    plans.firstOrNull()?.let { PlanText(it) }
    QuietButton(stringResource(if (plans.isEmpty()) Res.string.plan_add else Res.string.day_see_plans)) { open(Routes.PLAN) }
}

@Composable
fun PlanText(plan: PlanRow) =
    Text(stringResource(Res.string.plan_short, midSentence(triggerName(plan.trigger)), midSentence(plan.response)), style = MaterialTheme.typography.titleMedium)

@Composable
private fun TellAboutStopDay(model: AppModel, date: LocalDate) {
    val message = words(Res.string.day_tell_message, Res.string.day_tell_message_vape, formatDate(date))
    QuietButton(stringResource(Res.string.win_tell)) { model.platform.composeMessage(message) }
}

/** Ticking is only for the person's own overview. Nothing says what is missing. */
private val readyItems = listOf("throw", "tell", "medicine", "plan", "hands")

private fun readyDone(settings: Map<String, String>) = settings[Settings.READY_DONE].orEmpty().split(',').filter { it in readyItems }

/** From two weeks before the stop day. It goes away by itself on the day. */
fun gettingReady(habit: Habit, today: LocalDate): Boolean = daysSinceStop(habit, today)?.let { it < 0 && abs(it) <= READY_FROM } == true

@Composable
fun ReadyButton(settings: Map<String, String>, open: (String) -> Unit) = PanelButton({ open(Routes.READY) }, Icons.Check) {
    Text(stringResource(Res.string.ready_title), style = MaterialTheme.typography.titleMedium)
    val done = readyDone(settings).size
    Label(if (done == 0) stringResource(Res.string.ready_note) else stringResource(Res.string.ready_done, done))
}

@Composable
fun ReadyPage(model: AppModel, habit: Habit, open: (String) -> Unit, onBack: () -> Unit) {
    val settings = model.repository.settings.collectAsState(null).value
    Page(stringResource(Res.string.ready_title), onBack) {
        if (settings == null) return@Page
        habit.quitDate?.let { Text(stringResource(Res.string.schedule_stop_day, formatDate(it)), style = MaterialTheme.typography.titleMedium) }
        Text(stringResource(Res.string.ready_intro))
        val done = readyDone(settings)
        readyItems.forEach { item ->
            Panel {
                val checked = item in done
                Row(
                    Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) { on ->
                        model.change { saveSetting(Settings.READY_DONE, (if (on) done + item else done - item).joinToString(",")) }
                    }.heightIn(min = 48.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Checkbox(checked, null)
                    Text(
                        when (item) {
                            "throw" -> words(Res.string.ready_throw, Res.string.ready_throw_vape)
                            "tell" -> stringResource(Res.string.ready_tell)
                            "medicine" -> stringResource(Res.string.ready_medicine)
                            "plan" -> stringResource(Res.string.ready_plan)
                            else -> stringResource(Res.string.ready_hands)
                        },
                        Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    )
                }
                when (item) {
                    "tell" -> habit.quitDate?.let { TellAboutStopDay(model, it) }
                    "medicine" -> QuietButton(stringResource(Res.string.medicine_title)) { open(Routes.MEDICINE) }
                    "plan" -> OwnPlan(model, open)
                    "throw" -> Label(stringResource(Res.string.ready_throw_note))
                    else -> Label(stringResource(Res.string.ready_hands_note))
                }
            }
        }
    }
}

/** Shown once, the day after a slip. The help on the slip page ends when it is closed, and the next day matters as much. */
@Composable
fun AfterSlip(model: AppModel, habit: Habit, slip: Event, plans: List<PlanRow>, open: (String) -> Unit) = Panel {
    var planning by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(Res.string.after_slip), style = MaterialTheme.typography.titleLarge)
    val plan = plans.firstOrNull { it.trigger == slip.trigger } ?: plans.firstOrNull()?.takeIf { slip.trigger == null }
    plan?.let { PlanText(it) }
    val answers = mutableListOf<Pair<StringResource, () -> Unit>>()
    if (plan == null) answers += Res.string.slip_make_plan to { planning = true }
    answers += Res.string.slip_get_help to { open(Routes.HELP) }
    answers += Res.string.done to { model.change { saveSetting(Settings.SLIP_SEEN, slip.localDate.toString()) } }
    ChoiceButtons(*answers.toTypedArray())
    if (planning) PlanDialog(
        null, slip.trigger, onDismiss = { planning = false }, onDelete = {},
        onSave = { trigger, response -> model.savePlan(null, habit.id, trigger, response, plans.size) },
    )
}

/** One question, a week after choosing no date. Either answer settles it. */
@Composable
fun AskForDate(model: AppModel, habit: Habit, open: (String) -> Unit) = Panel {
    val settled = { model.change { saveSetting(Settings.UNDATED_SINCE, "") } }
    Text(stringResource(if (habit.goal == Goal.Stop) Res.string.ask_date_stop else Res.string.ask_date_start))
    ChoiceButtons(
        Res.string.ask_date_yes to {
            settled()
            open(Routes.SCHEDULE)
        },
        Res.string.not_now to { settled() },
    )
}

fun shouldAskForDate(habit: Habit, settings: Map<String, String>, today: LocalDate): Boolean =
    habit.quitDate == null && settings[Settings.UNDATED_SINCE]?.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it).daysUntil(today) >= DATE_ASK_DAYS } == true

/** The daily check-in from setup, once it has run for five weeks. Before the stop day it has hardly begun. */
fun checkInToReview(habit: Habit, alerts: List<Alert>, settings: Map<String, String>, today: LocalDate): Alert? {
    val (id, added) = settings[Settings.CHECK_IN_ADDED]?.split('/')?.takeIf { it.size == 2 } ?: return null
    val from = maxOf(LocalDate.parse(added), habit.quitDate ?: LocalDate.parse(added))
    return alerts.firstOrNull { it.id == id && it.enabled && !it.isWeekly && from.plus(CHECK_IN_REVIEW_DAYS, DateTimeUnit.DAY) <= today }
}

/** Alerts are never meant to go on forever without a yes. */
@Composable
fun ReviewCheckIn(model: AppModel, alert: Alert) = Panel {
    fun settle(change: suspend dev.steadyon.data.Repository.() -> Unit) = model.change {
        change()
        saveSetting(Settings.CHECK_IN_ADDED, "")
    }
    Text(stringResource(Res.string.review_check_in, formatTime(alert.time)))
    ChoiceButtons(
        Res.string.review_weekly to { settle { saveAlert(alert.copy(days = setOf(model.today.dayOfWeek))) } },
        Res.string.review_daily to { settle { } },
        Res.string.review_stop to { settle { deleteAlert(alert.id) } },
    )
}
