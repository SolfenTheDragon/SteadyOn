package dev.steadyon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import dev.steadyon.data.ScheduleSettings
import dev.steadyon.domain.*
import dev.steadyon.ui.resources.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource

/** Enough for a day, and few enough to read. */
private const val MOST = 5

/** Where each one starts until the person types something else. */
const val START_WAIT = 30
const val START_WAIT_GROWTH = 5
private fun startMinutes(kind: FreeKind) = if (kind == FreeKind.AfterWaking) 30 else 120

fun startingPart(kind: FreeKind, hours: WakingHours, growth: Growth?): FreeTime {
    val minutes = startMinutes(kind)
    return if (kind == FreeKind.AfterWaking) FreeTime(hours.wake, timeOfDay(hours.wake.minuteOfDay + minutes), growth, kind)
    else FreeTime(timeOfDay(hours.bed.minuteOfDay - minutes), hours.bed, growth, kind)
}

/** Parts of the day to keep free. There is no alert when one ends: that would be a prompt to smoke. */
@Composable
fun FreeTimes(model: AppModel, habit: Habit, settings: ScheduleSettings) {
    val times = settings.freeTimes
    val today = model.today
    // The place in the list, or below 0 for a new one of that kind.
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    fun new(kind: FreeKind) = -1 - kind.ordinal
    Group(words(Res.string.free_title, Res.string.free_title_vape)) {
        times.forEachIndexed { index, time ->
            val notes = listOfNotNull(kindName(time.kind), growingText(time.growth, today))
            ListRow(stringResource(Res.string.free_range, formatTime(time.fromOn(today)), formatTime(time.untilOn(today))), notes.joinToString(". ").ifEmpty { null }) { editing = index }
        }
        if (times.size < MOST) {
            if (times.none { it.kind == FreeKind.AfterWaking }) ListRow(stringResource(Res.string.free_after_waking), stringResource(Res.string.free_after_waking_note)) { editing = new(FreeKind.AfterWaking) }
            if (times.none { it.kind == FreeKind.BeforeBed }) ListRow(stringResource(Res.string.free_before_bed), stringResource(Res.string.free_before_bed_note)) { editing = new(FreeKind.BeforeBed) }
            ListRow(words(Res.string.free_add, Res.string.free_add_vape), if (times.isEmpty()) stringResource(Res.string.free_note) else null) { editing = new(FreeKind.Between) }
        }
    }
    if (habit.vaping) Label(stringResource(Res.string.free_little_known))
    editing?.let { index ->
        val old = times.getOrNull(index)
        val onDelete = if (old == null) null else ({ model.saveFreeTimes(times.filterIndexed { at, _ -> at != index }) })
        val onSave = { time: FreeTime, hours: WakingHours ->
            model.saveFreeTimes(if (old == null) times + time else times.toMutableList().also { it[index] = time }, hours)
        }
        when (val kind = old?.kind ?: FreeKind.entries.getOrNull(-1 - index)) {
            null -> Unit
            FreeKind.Between -> BetweenDialog(old, settings.hours, today, { editing = null }, { onSave(it, settings.hours) }, onDelete)
            else -> PartDialog(kind, old, settings.hours, today, { editing = null }, onSave, onDelete)
        }
    }
}

@Composable
private fun kindName(kind: FreeKind): String? = when (kind) {
    FreeKind.Between -> null
    FreeKind.AfterWaking -> stringResource(Res.string.free_after_waking)
    FreeKind.BeforeBed -> stringResource(Res.string.free_before_bed)
}

@Composable
fun growingText(growth: Growth?, today: LocalDate): String? =
    growth?.takeIf { !it.isOver(today) }?.let { stringResource(Res.string.free_growing, it.minutes) }

/** What is typed about growing, as text until it is saved. */
private class GrowthDraft(private val old: Growth?, minutes: Int) {
    var on by mutableStateOf(old != null)
    var minutes by mutableStateOf((old?.minutes ?: minutes).toString())
    var weeks by mutableStateOf((old?.weeks ?: 12).toString())
    val valid get() = !on || (whole(minutes, GROWTH_MINUTES) != null && whole(weeks, GROWTH_WEEKS) != null)

    /** Something changed grows from what was just chosen, not from the weeks before. */
    fun result(today: LocalDate): Growth? = if (on) Growth(today, whole(minutes, GROWTH_MINUTES)!!, whole(weeks, GROWTH_WEEKS)!!) else null
    fun unchanged(): Boolean = result(old?.since ?: LocalDate(2000, 1, 1)) == old
}

/** Kept when the phone is turned. */
private val timeSaver = Saver<LocalTime, Int>({ it.minuteOfDay }, { timeOfDay(it) })

@Composable
private fun rememberGrowth(old: Growth?, minutes: Int): GrowthDraft = rememberSaveable(
    saver = listSaver(
        { listOf(it.on, it.minutes, it.weeks) },
        { saved -> GrowthDraft(old, minutes).also { it.on = saved[0] as Boolean; it.minutes = saved[1] as String; it.weeks = saved[2] as String } },
    ),
) { GrowthDraft(old, minutes) }

private fun whole(text: String, allowed: IntRange): Int? = text.trim().toIntOrNull()?.takeIf { it in allowed }

@Composable
private fun WholeField(text: String, label: String, allowed: IntRange, onChange: (String) -> Unit) =
    NumberField(text, label, if (whole(text, allowed) == null) stringResource(Res.string.number_between, allowed.first, allowed.last) else null, onChange)

@Composable
private fun GrowthFields(draft: GrowthDraft, sides: @Composable () -> Unit = {}) {
    SwitchRow(stringResource(Res.string.free_grow), null, draft.on) { draft.on = it }
    if (draft.on) {
        sides()
        WholeField(draft.minutes, stringResource(Res.string.grow_minutes), GROWTH_MINUTES) { draft.minutes = it }
        WholeField(draft.weeks, stringResource(Res.string.grow_weeks), GROWTH_WEEKS) { draft.weeks = it }
    }
}

/** The first or last part of the waking day. */
@Composable
private fun PartDialog(
    kind: FreeKind, old: FreeTime?, hours: WakingHours, today: LocalDate, onDismiss: () -> Unit, onSave: (FreeTime, WakingHours) -> Unit, onDelete: (() -> Unit)?,
) {
    val waking = kind == FreeKind.AfterWaking
    val start = old?.minutesOn(today) ?: startMinutes(kind)
    val edge = if (waking) hours.wake else hours.bed
    var minutes by rememberSaveable { mutableStateOf(start.toString()) }
    var time by rememberSaveable(stateSaver = timeSaver) { mutableStateOf(edge) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val growth = rememberGrowth(old?.growth, 30)
    val length = whole(minutes, PART_MINUTES)
    FormDialog(
        kindName(kind).orEmpty(), length != null && growth.valid, onDismiss,
        onSave = {
            val changed = if (waking) hours.copy(wake = time) else hours.copy(bed = time)
            val new = if (old != null && length == start && growth.unchanged()) old
            else timeOfDay(time.minuteOfDay + if (waking) length!! else -length!!).let { other -> FreeTime(if (waking) time else other, if (waking) other else time, growth.result(today), kind) }
            onSave(new, changed)
        },
        onDelete = onDelete,
    ) {
        WholeField(minutes, stringResource(Res.string.free_minutes), PART_MINUTES) { minutes = it }
        ListRow(stringResource(if (waking) Res.string.schedule_wake else Res.string.schedule_bed), formatTime(time)) { picking = true }
        GrowthFields(growth)
    }
    if (picking) TimeDialog(time, { picking = false }) { time = it }
}

@Composable
private fun BetweenDialog(old: FreeTime?, hours: WakingHours, today: LocalDate, onDismiss: () -> Unit, onSave: (FreeTime) -> Unit, onDelete: (() -> Unit)?) {
    val startFrom = old?.fromOn(today) ?: hours.wake
    val startUntil = old?.untilOn(today) ?: timeOfDay(hours.wake.minuteOfDay + 180)
    var from by rememberSaveable(stateSaver = timeSaver) { mutableStateOf(startFrom) }
    var until by rememberSaveable(stateSaver = timeSaver) { mutableStateOf(startUntil) }
    var earlier by rememberSaveable { mutableStateOf(old?.growsEarlier ?: false) }
    var picking by rememberSaveable { mutableStateOf(0) }
    val growth = rememberGrowth(old?.growth, 30)
    FormDialog(
        words(Res.string.free_title, Res.string.free_title_vape), from != until && growth.valid, onDismiss,
        onSave = {
            val same = old != null && from == startFrom && until == startUntil && earlier == old.growsEarlier && growth.unchanged()
            onSave(if (same) old!! else FreeTime(from, until, growth.result(today), growsEarlier = earlier))
        },
        onDelete = onDelete,
    ) {
        ListRow(stringResource(Res.string.free_from), formatTime(from)) { picking = 1 }
        ListRow(stringResource(Res.string.free_to), formatTime(until)) { picking = 2 }
        if (from == until) Text(stringResource(Res.string.free_same), color = MaterialTheme.colorScheme.error)
        GrowthFields(growth) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(stringResource(Res.string.free_later_end), !earlier) { earlier = false }
                Choice(stringResource(Res.string.free_earlier_start), earlier) { earlier = true }
            }
        }
    }
    if (picking > 0) TimeDialog(if (picking == 1) from else until, { picking = 0 }) { if (picking == 1) from = it else until = it }
}

/** A pause after each time vaping. Off until the person sets one. */
@Composable
fun WaitBetween(model: AppModel, wait: Wait?, usualGap: Int?) {
    val today = model.today
    var editing by rememberSaveable { mutableStateOf(false) }
    Group(stringResource(Res.string.wait_title)) {
        if (wait == null) ListRow(stringResource(Res.string.wait_add), stringResource(Res.string.wait_add_note)) { editing = true }
        else ListRow(stringResource(Res.string.wait_length, wait.minutesOn(today)), growingText(wait.growth, today)) { editing = true }
    }
    if (!editing) return
    // A little longer than usual. One number for everyone would be far too long for some and pointless for others.
    val start = wait?.minutesOn(today) ?: usualGap?.let(::suggestedWait) ?: START_WAIT
    var minutes by rememberSaveable { mutableStateOf(start.toString()) }
    val growth = rememberGrowth(wait?.growth, START_WAIT_GROWTH)
    val length = whole(minutes, WAIT_MINUTES)
    FormDialog(
        stringResource(Res.string.wait_title), length != null && growth.valid, { editing = false },
        onSave = { model.saveWait(if (wait != null && length == start && growth.unchanged()) wait else Wait(length!!, growth.result(today))) },
        onDelete = if (wait == null) null else ({ model.saveWait(null) }),
    ) {
        WholeField(minutes, stringResource(Res.string.wait_minutes), WAIT_MINUTES) { minutes = it }
        if (wait == null && usualGap != null) Label(stringResource(Res.string.wait_suggested, usualGap))
        GrowthFields(growth)
        Label(stringResource(Res.string.wait_no_alert))
    }
}
