package dev.steadyon.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.steadyon.data.ScheduleSettings
import dev.steadyon.domain.*
import dev.steadyon.ui.resources.*
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The three ways to go about it. None is ever chosen for the person. */
enum class Way { StopOnDay, CutThenStop, CutDown }

/** What can grow on the way to a stop day for vapes, which have no daily numbers. */
enum class Growing { AfterWaking, BeforeBed, Wait }

private val growingNames = mapOf(
    Growing.AfterWaking to Res.string.free_after_waking, Growing.BeforeBed to Res.string.free_before_bed, Growing.Wait to Res.string.wait_title,
)

private val lengths = listOf(2, DEFAULT_SCHEDULE_WEEKS, 6)

/** What the person has chosen so far. A schedule starts tomorrow, because part of today may not be logged. */
data class ScheduleDraft(
    val way: Way? = null,
    /** The stop day when stopping at once, or the start when cutting down without numbers. */
    val date: LocalDate? = null,
    /** Cigarettes a day now. */
    val now: String = "",
    val weeks: Int = DEFAULT_SCHEDULE_WEEKS,
    /** Chosen instead of a number of weeks. */
    val until: LocalDate? = null,
    /** The number to end at when only cutting down. Null means half. */
    val target: String? = null,
    val numbers: Boolean = true,
    /** Null until the person changes them. */
    val hours: WakingHours? = null,
    val growing: Set<Growing> = setOf(Growing.AfterWaking),
) {
    val amount: Double? get() = parseAmount(now)?.takeIf { it >= 1 && it <= MAX_DAILY_LIMIT }

    /** Half the amount, until the person types something else. */
    val goalNumber: Int? get() = if (target == null) amount?.let { (it / 2).toInt().coerceAtLeast(1) } else wholeNumber(target)

    fun usesNumbers(vaping: Boolean): Boolean = !vaping && (way == Way.CutThenStop || (way == Way.CutDown && numbers))

    fun growsToStop(vaping: Boolean): Boolean = vaping && way == Way.CutThenStop

    /** Enough is filled in to save. */
    fun ready(vaping: Boolean, today: LocalDate, usual: Double?): Boolean = when {
        growsToStop(vaping) -> growing.isNotEmpty() && lastDay(today) > firstDay(today)
        usesNumbers(vaping) -> steps(today, usual).isNotEmpty()
        else -> true
    }

    /** Adds what was chosen with its usual start, keeps what is already running, and takes out what was not chosen. */
    fun growingSettings(old: ScheduleSettings, today: LocalDate): ScheduleSettings {
        val length = ((today.daysUntil(lastDay(today)) + 6) / 7).coerceIn(GROWTH_WEEKS)
        fun part(kind: FreeKind, chosen: Growing): FreeTime? = when {
            chosen !in growing -> null
            else -> old.freeTimes.firstOrNull { it.kind == kind } ?: startingPart(kind, old.hours, Growth(today, weeks = length))
        }
        val parts = listOfNotNull(part(FreeKind.AfterWaking, Growing.AfterWaking), part(FreeKind.BeforeBed, Growing.BeforeBed))
        return old.copy(
            freeTimes = parts + old.freeTimes.filter { it.kind == FreeKind.Between },
            wait = if (Growing.Wait in growing) old.wait ?: Wait(START_WAIT, Growth(today, START_WAIT_GROWTH, length)) else null,
        )
    }

    fun lastDay(today: LocalDate): LocalDate = until ?: firstDay(today).plus(weeks * 7, DateTimeUnit.DAY)

    fun steps(today: LocalDate, usual: Double?): List<DailyLimit> {
        val start = amount ?: return emptyList()
        val end = when (way) {
            Way.CutThenStop -> lastStepBeforeStopping(start, usual)
            Way.CutDown -> goalNumber?.toDouble()?.takeIf { it <= start } ?: return emptyList()
            else -> return emptyList()
        }
        return makeSchedule(start, end, firstDay(today), lastDay(today))
    }

    companion object {
        fun firstDay(today: LocalDate): LocalDate = today.plus(1, DateTimeUnit.DAY)

        val Saver = listSaver<ScheduleDraft, Any?>(
            { listOf(it.way?.name, it.date?.toString(), it.now, it.weeks, it.until?.toString(), it.target, it.numbers, it.hours?.wake?.toString(), it.hours?.bed?.toString(), it.growing.joinToString(",")) },
            {
                ScheduleDraft(
                    (it[0] as String?)?.let(Way::valueOf), (it[1] as String?)?.let(LocalDate::parse), it[2] as String, it[3] as Int,
                    (it[4] as String?)?.let(LocalDate::parse), it[5] as String?, it[6] as Boolean,
                    (it[7] as String?)?.let { wake -> WakingHours(LocalTime.parse(wake), LocalTime.parse(it[8] as String)) },
                    (it[9] as String).split(',').filter(String::isNotEmpty).map(Growing::valueOf).toSet(),
                )
            },
        )
    }
}

/** What is chosen until the person picks something else. For a stop day, smokefree.gov suggests no more than a week or two away. */
fun suggestedDate(way: Way?, today: LocalDate, saved: LocalDate? = null): LocalDate? = when (way) {
    Way.StopOnDay -> today.plus(7, DateTimeUnit.DAY)
    // An earlier start keeps its totals.
    Way.CutDown -> saved?.takeIf { it <= today } ?: today
    else -> null
}

fun wholeNumber(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..MAX_DAILY_LIMIT }

@Composable
fun WayChoices(vaping: Boolean, chosen: Way?, onChoose: (Way) -> Unit) {
    OptionRow(stringResource(if (vaping) Res.string.goal_stop_vape else Res.string.goal_stop), stringResource(Res.string.goal_stop_note), chosen == Way.StopOnDay) { onChoose(Way.StopOnDay) }
    // Puffs can't be counted, so for vapes the free times grow instead of a number getting smaller.
    OptionRow(stringResource(Res.string.goal_cut_then_stop), stringResource(if (vaping) Res.string.goal_cut_then_stop_note_vape else Res.string.goal_cut_then_stop_note), chosen == Way.CutThenStop) { onChoose(Way.CutThenStop) }
    OptionRow(stringResource(Res.string.goal_cut_down), stringResource(Res.string.goal_cut_down_note), chosen == Way.CutDown) { onChoose(Way.CutDown) }
}

/** Length, target and the finished steps. The same in setup and later. */
@Composable
fun ScheduleFields(draft: ScheduleDraft, today: LocalDate, usual: Double?, hours: WakingHours = WakingHours(), onChange: (ScheduleDraft) -> Unit) {
    val stopping = draft.way == Way.CutThenStop
    if (!stopping) NumberField(
        draft.target ?: draft.goalNumber?.toString().orEmpty(), stringResource(Res.string.schedule_target),
        if (draft.goalNumber == null || draft.goalNumber!! > (draft.amount ?: 0.0)) stringResource(Res.string.schedule_target_error) else null,
    ) { onChange(draft.copy(target = it)) }
    Subheading(stringResource(if (stopping) Res.string.schedule_stop_when else Res.string.schedule_reach_when))
    LengthChoices(draft, today, onChange)
    val steps = draft.steps(today, usual)
    if (steps.isEmpty()) {
        if (draft.lastDay(today) <= ScheduleDraft.firstDay(today)) Text(stringResource(Res.string.schedule_too_soon))
    } else Panel {
        Subheading(stringResource(Res.string.schedule_preview))
        steps.forEach { StepLine(it) }
        if (stopping) Text(stringResource(Res.string.schedule_stop_day, formatDate(draft.lastDay(today))), style = MaterialTheme.typography.titleMedium)
        Label(stringResource(Res.string.schedule_change_later))
    }
    if (steps.isNotEmpty()) Hours(draft.hours ?: hours) { onChange(draft.copy(hours = it)) }
    if (steps.isNotEmpty() && (draft.amount ?: 0.0) <= 4) Label(stringResource(Res.string.schedule_small))
    if (!stopping) Text(stringResource(Res.string.schedule_only_less))
    Label(stringResource(Res.string.schedule_medicine))
    Label(stringResource(Res.string.schedule_pregnant))
}

@Composable
private fun LengthChoices(draft: ScheduleDraft, today: LocalDate, onChange: (ScheduleDraft) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lengths.forEach { weeks ->
            Choice(stringResource(Res.string.schedule_weeks, weeks), draft.until == null && draft.weeks == weeks) { onChange(draft.copy(weeks = weeks, until = null)) }
        }
        Choice(draft.until?.let(::formatDate) ?: stringResource(Res.string.date_choose), draft.until != null) { picking = true }
    }
    if (picking) DateDialog(draft.lastDay(today), { picking = false }) { onChange(draft.copy(until = it)) }
}

/** Asked where a schedule is made: when the next one fits, and both ends of the day, follow from them. */
@Composable
private fun Hours(hours: WakingHours, onChange: (WakingHours) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(0) }
    Group(stringResource(Res.string.schedule_hours)) {
        ListRow(stringResource(Res.string.schedule_wake), formatTime(hours.wake)) { picking = 1 }
        ListRow(stringResource(Res.string.schedule_bed), formatTime(hours.bed)) { picking = 2 }
    }
    if (picking > 0) TimeDialog(if (picking == 1) hours.wake else hours.bed, { picking = 0 }) { time ->
        onChange(if (picking == 1) hours.copy(wake = time) else hours.copy(bed = time))
    }
}

/** The way to a stop day for vapes: one or more pauses that grow every week. The same in setup and later. */
@Composable
fun GrowingFields(draft: ScheduleDraft, today: LocalDate, settings: ScheduleSettings = ScheduleSettings(), onChange: (ScheduleDraft) -> Unit) {
    Subheading(stringResource(Res.string.schedule_stop_when))
    LengthChoices(draft, today, onChange)
    Subheading(stringResource(Res.string.growing_title))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        growingNames.forEach { (kind, name) ->
            Choice(stringResource(name), kind in draft.growing) { onChange(draft.copy(growing = if (kind in draft.growing) draft.growing - kind else draft.growing + kind)) }
        }
    }
    val hours = draft.hours ?: settings.hours
    if (draft.growing.isEmpty()) Text(stringResource(Res.string.growing_none))
    else if (!draft.ready(true, today, null)) Text(stringResource(Res.string.schedule_too_soon))
    else {
        val result = draft.growingSettings(settings.copy(hours = hours), today)
        Panel {
            result.freeTimes.forEach { time ->
                Text(stringResource(Res.string.free_range, formatTime(time.movedTo(hours).fromOn(today)), formatTime(time.movedTo(hours).untilOn(today))), style = MaterialTheme.typography.titleMedium)
                growingText(time.growth, today)?.let { Label(it) }
            }
            result.wait?.let { wait ->
                Text(stringResource(Res.string.growing_wait, wait.minutesOn(today)), style = MaterialTheme.typography.titleMedium)
                growingText(wait.growth, today)?.let { Label(it) }
            }
            Text(stringResource(Res.string.schedule_stop_day, formatDate(draft.lastDay(today))), style = MaterialTheme.typography.titleMedium)
            Label(stringResource(Res.string.schedule_change_later))
        }
        Hours(hours) { onChange(draft.copy(hours = it)) }
    }
    Label(stringResource(Res.string.free_little_known))
}

@Composable
private fun StepLine(step: DailyLimit) = FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween) {
    Text(stringResource(Res.string.schedule_from, formatDate(step.from)))
    Text(stringResource(Res.string.schedule_a_day, step.perDay ?: 0), style = MaterialTheme.typography.titleMedium)
}

@Composable
fun wayText(habit: Habit, limits: List<DailyLimit>, settings: ScheduleSettings, today: LocalDate): String = when {
    habit.goal == Goal.CutDown -> stringResource(Res.string.goal_cut_down)
    habit.isCuttingToStop(limits, settings, today) -> stringResource(Res.string.goal_cut_then_stop)
    else -> words(Res.string.goal_stop, Res.string.goal_stop_vape)
}

/** For vapes, free times or a wait before a stop day are the way there. */
fun Habit.isCuttingToStop(limits: List<DailyLimit>, settings: ScheduleSettings, today: LocalDate) =
    goal == Goal.Stop && quitDate?.let { it > today } == true &&
        (if (vaping) settings.freeTimes.isNotEmpty() || settings.wait != null else scheduleStart(limits) != null)

/** The running schedule, or the choice between the three ways when there is none. */
@Composable
fun SchedulePage(model: AppModel, habit: Habit, onBack: () -> Unit) {
    val picture = remember { model.schedule }.collectAsState(null).value ?: return Page(stringResource(Res.string.schedule_title), onBack) {}
    val settings = model.repository.settings.collectAsState(null).value ?: return Page(stringResource(Res.string.schedule_title), onBack) {}
    val today = model.today
    val running = (habit.goal == Goal.CutDown && habit.quitDate != null) || habit.isCuttingToStop(picture.limits, picture.settings, today)
    // Deleting the last free time must not turn the open page into another one.
    val opened by rememberSaveable { mutableStateOf(running) }
    var changing by rememberSaveable { mutableStateOf(false) }
    if ((running || opened) && !changing) Running(model, habit, picture, onBack) { changing = true }
    else Choosing(model, habit, picture, settings[Settings.WANTS_SCHEDULE] == "true", { if (changing) changing = false else onBack() }, onBack)
}

@Composable
private fun Running(model: AppModel, habit: Habit, picture: SchedulePicture, onBack: () -> Unit, onChange: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(0) }
    var stopping by rememberSaveable { mutableStateOf(false) }
    val today = model.today
    val ahead = picture.limits.filter { it.from > today }
    val current = picture.limits.filter { it.from <= today }.maxByOrNull { it.from }?.takeIf { it.perDay != null }
    val counting = !habit.vaping && scheduleStart(picture.limits) != null
    Page(stringResource(Res.string.schedule_title), onBack) {
        if (!counting) habit.quitDate?.let {
            Text("${wayText(habit, picture.limits, picture.settings, today)}. " + stringResource(if (habit.goal == Goal.Stop) Res.string.schedule_stop_day else Res.string.settings_date, formatDate(it)))
        }
        if (counting) Group(stringResource(Res.string.schedule_steps)) {
            (listOfNotNull(current) + ahead).filter { it.perDay != null }.forEach { step ->
                ListRow(
                    if (step == current) stringResource(Res.string.schedule_now) else stringResource(Res.string.schedule_from, formatDate(step.from)),
                    stringResource(Res.string.schedule_a_day, step.perDay!!),
                ) { editing = step.from.toString() }
            }
            if (habit.goal == Goal.Stop) habit.quitDate?.let {
                Text(stringResource(Res.string.schedule_stop_day, formatDate(it)), Modifier.padding(20.dp, 10.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (current != null && picture.canStay(habit, today)) {
            QuietButton(stringResource(Res.string.schedule_stay, current.perDay!!), Modifier.fillMaxWidth()) { model.stayLonger(habit, picture.limits) }
            Label(stringResource(if (habit.goal == Goal.Stop) Res.string.schedule_stay_note_stop else Res.string.schedule_stay_note))
        }
        if (counting || habit.vaping) QuietButton(stringResource(if (habit.goal == Goal.Stop) Res.string.schedule_move_stop else Res.string.schedule_add_stop), Modifier.fillMaxWidth()) { stopping = true }
        QuietButton(stringResource(Res.string.schedule_change), Modifier.fillMaxWidth(), onChange)
        FreeTimes(model, habit, picture.settings)
        if (habit.vaping) WaitBetween(model, picture.settings.wait, picture.usualGap)
        if (counting) Group(stringResource(Res.string.schedule_options)) {
            val shown = picture.settings
            SwitchRow(stringResource(Res.string.schedule_show_next), stringResource(Res.string.schedule_show_next_note), shown.showNext) { on ->
                model.change { saveScheduleSettings(shown.copy(showNext = on)) }
            }
            ListRow(stringResource(Res.string.schedule_wake), formatTime(shown.hours.wake)) { picking = 1 }
            ListRow(stringResource(Res.string.schedule_bed), formatTime(shown.hours.bed)) { picking = 2 }
        }
        if (!habit.vaping) Label(stringResource(Res.string.schedule_medicine))
    }
    if (stopping) DateDialog(habit.quitDate?.takeIf { it > today } ?: ScheduleDraft.firstDay(today), { stopping = false }) { date ->
        model.setStopDay(habit, picture.limits, date)
        // Nothing is left to cut down from here.
        if (date <= today) onBack()
    }
    picture.limits.firstOrNull { it.from.toString() == editing }?.let { step ->
        var number by rememberSaveable { mutableStateOf(step.perDay.toString()) }
        FormDialog(
            stringResource(Res.string.schedule_edit), wholeNumber(number) != null, { editing = null },
            onSave = { model.changeStep(habit, picture.limits, step, wholeNumber(number)!!) }, onDelete = null,
        ) {
            Text(stringResource(Res.string.schedule_from, formatDate(maxOf(step.from, today))))
            NumberField(number, stringResource(Res.string.usual_per_day), if (wholeNumber(number) == null) stringResource(Res.string.schedule_whole) else null) { number = it }
            Label(stringResource(Res.string.schedule_edit_note))
        }
    }
    if (picking > 0) {
        val hours = picture.settings.hours
        TimeDialog(if (picking == 1) hours.wake else hours.bed, { picking = 0 }) { time ->
            val changed = if (picking == 1) hours.copy(wake = time) else hours.copy(bed = time)
            model.change { saveScheduleSettings(picture.settings.copy(hours = changed)) }
        }
    }
}

@Composable
private fun Choosing(model: AppModel, habit: Habit, picture: SchedulePicture, wanted: Boolean, onBack: () -> Unit, onSaved: () -> Unit) {
    val today = model.today
    var draft by rememberSaveable(stateSaver = ScheduleDraft.Saver) {
        val now = picture.today?.limit?.toDouble() ?: habit.baselineUnitsPerDay?.takeIf { !habit.vaping } ?: picture.loggedPerDay
        val way = when {
            habit.goal == Goal.CutDown -> Way.CutDown
            wanted || habit.isCuttingToStop(picture.limits, picture.settings, today) -> Way.CutThenStop
            else -> Way.StopOnDay
        }
        val numbers = way != Way.CutDown || scheduleStart(picture.limits) != null
        val old = picture.settings
        val growing = setOfNotNull(
            Growing.AfterWaking.takeIf { old.freeTimes.any { it.kind == FreeKind.AfterWaking } },
            Growing.BeforeBed.takeIf { old.freeTimes.any { it.kind == FreeKind.BeforeBed } }, Growing.Wait.takeIf { old.wait != null },
        ).ifEmpty { setOf(Growing.AfterWaking) }
        mutableStateOf(ScheduleDraft(way, habit.quitDate ?: suggestedDate(way, today), now?.let { formatAmount(it) }.orEmpty(), numbers = numbers, growing = growing))
    }
    val ownWay by rememberSaveable { mutableStateOf(draft.way) }
    val numbers = draft.usesNumbers(habit.vaping)
    Page(
        stringResource(Res.string.schedule_title), onBack,
        bottom = {
            BigButton(stringResource(Res.string.save), enabled = draft.ready(habit.vaping, today, habit.baselineUnitsPerDay)) {
                model.saveSchedule(habit, draft)
                onSaved()
            }
        },
    ) {
        WayChoices(habit.vaping, draft.way) { way ->
            if (way != draft.way) draft = draft.copy(way = way, date = habit.quitDate?.takeIf { way == ownWay } ?: suggestedDate(way, today, habit.quitDate))
        }
        if (draft.way == Way.CutDown && !habit.vaping) NumbersSwitch(draft.numbers) { draft = draft.copy(numbers = it) }
        if (numbers) {
            NumberField(draft.now, stringResource(Res.string.schedule_amount_now)) { draft = draft.copy(now = it) }
            ScheduleFields(draft, today, habit.baselineUnitsPerDay, picture.settings.hours) { draft = it }
        } else if (draft.growsToStop(habit.vaping)) {
            GrowingFields(draft, today, picture.settings) { draft = it }
        } else {
            val stopping = draft.way == Way.StopOnDay
            Subheading(stringResource(if (stopping) Res.string.schedule_stop_when else Res.string.date_title))
            StartDateChoices(today, draft.date, stopping) { draft = draft.copy(date = it) }
        }
    }
}

@Composable
fun NumbersSwitch(on: Boolean, onChange: (Boolean) -> Unit) =
    // Not a Panel, because the row brings its own padding.
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainerLow) {
        SwitchRow(stringResource(Res.string.schedule_numbers), stringResource(Res.string.schedule_numbers_note), on, onChange)
    }

/** The count, never what is "left": that would sound like something to use up. */
@Composable
fun ScheduleHero(hour: Int, habit: Habit, picture: SchedulePicture, today: ScheduleToday, onOpen: () -> Unit) = SkyPanel(hour) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(stringResource(Res.string.schedule_smoked_today), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.schedule_count, formatAmount(today.used), today.limit), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.displayMedium)
    }
    val over = today.used - today.limit
    if (over > 0) Text(stringResource(Res.string.schedule_over, formatAmount(over)))
    else if (over == 0.0) Text(stringResource(Res.string.schedule_reached, today.limit))
    else today.nextFits?.takeIf { picture.settings.showNext && it != picture.freeUntil }?.let { Text(stringResource(Res.string.schedule_next_fits, formatTime(it))) }
    today.nextStep?.perDay?.let { Label(stringResource(Res.string.schedule_next_step, formatDate(today.nextStep!!.from), it)) }
    if (habit.goal == Goal.Stop) habit.quitDate?.let { Label(stringResource(Res.string.schedule_stop_day, formatDate(it))) }
    QuietButton(stringResource(Res.string.schedule_title), onClick = onOpen)
}

/** Nothing logged may mean nothing smoked, or a forgotten day. Only the person knows. */
@Composable
fun AskAboutDay(model: AppModel, habit: Habit, date: LocalDate) = Panel {
    var adding by rememberSaveable(date.toString()) { mutableStateOf(false) }
    Text(stringResource(Res.string.day_nothing, formatDay(date)))
    ChoiceButtons(Res.string.day_yes to { model.confirmNone(habit, date) }, Res.string.day_add to { adding = true })
    if (adding) {
        var number by rememberSaveable { mutableStateOf("") }
        FormDialog(formatDay(date), (parseAmount(number) ?: 0.0) > 0, { adding = false }, onSave = { model.addForDay(habit, date, parseAmount(number)!!) }, onDelete = null) {
            NumberField(number, stringResource(Res.string.amount_label)) { number = it }
        }
    }
}

@Composable
fun OfferToStay(model: AppModel, habit: Habit, picture: SchedulePicture, limit: Int) = Panel {
    Text(stringResource(Res.string.schedule_offer, picture.daysOver))
    ChoiceButtons(
        Res.string.schedule_offer_stay to {
            model.stayLonger(habit, picture.limits)
            model.answeredOffer()
        },
        Res.string.schedule_offer_go to { model.answeredOffer() },
    )
    Label(stringResource(Res.string.schedule_offer_note, limit))
}

@Composable
fun ChoiceButtons(vararg choices: Pair<StringResource, () -> Unit>) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { (text, act) -> QuietButton(stringResource(text), onClick = act) }
    }
