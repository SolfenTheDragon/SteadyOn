package dev.steadyon.domain

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** The most cigarettes a day from this date until the next entry. Null ends the schedule. See docs/CUTTING_DOWN_RESEARCH.md. */
data class DailyLimit(val from: LocalDate, val perDay: Int?)

const val DEFAULT_SCHEDULE_WEEKS = 4
const val MAX_DAILY_LIMIT = 200
private const val MAX_STEPS = 12

/** Hours the person is awake. [bed] may be after midnight. Used only to spread the day's number out. */
data class WakingHours(val wake: LocalTime = LocalTime(7, 0), val bed: LocalTime = LocalTime(23, 0)) {
    val minutes: Int
        get() = (bed.hour * 60 + bed.minute - wake.hour * 60 - wake.minute).mod(MINUTES_A_DAY).let { if (it == 0) MINUTES_A_DAY else it }

    private companion object {
        const val MINUTES_A_DAY = 24 * 60
    }
}

/**
 * About one step a week from [now] a day down to [end], covering [start] until just before [until]. Never rises and never
 * reaches 0: the stop day does that. Empty when there is no full day between the two dates.
 */
fun makeSchedule(now: Double, end: Double, start: LocalDate, until: LocalDate): List<DailyLimit> {
    val days = start.daysUntil(until)
    if (days < 1) return emptyList()
    val steps = (days / 7.0).roundToInt().coerceIn(1, MAX_STEPS)
    val lowest = minOf(end, now)
    return (1..steps).map { step ->
        // The small addition keeps an exact step such as 8 from becoming 7 through rounding in the computer.
        val amount = floor(now - (now - lowest) * step / steps + 1e-9).toInt().coerceIn(1, MAX_DAILY_LIMIT)
        DailyLimit(start.plus(days * (step - 1) / steps, DateTimeUnit.DAY), amount)
    }
}

/** Where a schedule that leads to a stop day ends: a quarter of the usual amount, as in the trials. */
fun lastStepBeforeStopping(now: Double, usual: Double?): Double = (usual ?: now) / 4

/** The day's number, or null without one: no schedule, vaping, or the stop day has come. */
fun limitOn(habit: Habit, limits: List<DailyLimit>, date: LocalDate): Int? {
    if (habit.vaping) return null
    if (habit.goal == Goal.Stop && habit.quitDate?.let { date >= it } == true) return null
    return limits.filter { it.from <= date }.maxByOrNull { it.from }?.perDay
}

/** The first day of the schedule that is running or still to come. */
fun scheduleStart(limits: List<DailyLimit>): LocalDate? =
    limits.sortedBy { it.from }.let { all -> all.drop(all.indexOfLast { it.perDay == null } + 1) }.firstOrNull()?.from

/** Moves every later step and the stop day, so today's number stays for [days] more. Days already over never change. */
fun stayLonger(habit: Habit, limits: List<DailyLimit>, today: LocalDate, days: Int = 7): Pair<Habit, List<DailyLimit>> {
    val moved = limits.map { if (it.from > today) it.copy(from = it.from.plus(days, DateTimeUnit.DAY)) else it }
    val stop = habit.quitDate?.takeIf { habit.goal == Goal.Stop && it > today }?.plus(days, DateTimeUnit.DAY)
    return (if (stop == null) habit else habit.copy(quitDate = stop)) to moved
}

/** Answers "nothing was used that day", so a forgotten day is never praised as a good one. */
val Event.saysNoneUsed: Boolean get() = kind == EventKind.CheckIn && quantity == 0.0

/** What Today shows. [nextFits] is never a prompt: it is null as soon as that time has come. */
data class ScheduleToday(val limit: Int, val used: Double, val nextFits: LocalTime?, val nextStep: DailyLimit?)

fun scheduleToday(
    habit: Habit, limits: List<DailyLimit>, events: Collection<Event>, now: Instant, zone: TimeZone, hours: WakingHours,
    freeTimes: List<FreeTime> = emptyList(),
): ScheduleToday? {
    val today = now.toLocalDateTime(zone).date
    val limit = limitOn(habit, limits, today) ?: return null
    val uses = effectiveEvents(events).filter { it.habitId == habit.id && it.unitsUsed > 0 && it.localDate == today }
    val used = uses.sumOf { it.unitsUsed }
    val next = limits.filter { it.from > today && (habit.goal != Goal.Stop || habit.quitDate == null || it.from < habit.quitDate) }.minByOrNull { it.from }
    val last = uses.maxOfOrNull { it.occurredAt }
    val fits = if (last != null && used < limit) nextFits(limit, last, now, zone, hours) else null
    return ScheduleToday(limit, used, fits?.let { afterFreeTimes(today, it, freeTimes, zone, hours) }, next)
}

private fun afterFreeTimes(today: LocalDate, fits: LocalTime, freeTimes: List<FreeTime>, zone: TimeZone, hours: WakingHours): LocalTime? {
    val later = freeUntil(freeTimes, today.atTime(fits).toInstant(zone), zone)?.toLocalDateTime(zone) ?: return fits
    return later.time.takeIf { later.date == today && (hours.bed <= hours.wake || it < hours.bed) }
}

/** [last], the newest one today, plus an even share of the waking day, when that is still ahead, today, and before bedtime. */
fun nextFits(limit: Int, last: Instant, now: Instant, zone: TimeZone, hours: WakingHours): LocalTime? {
    if (limit < 1 || last > now) return null
    val next = last.plus(hours.minutes.toLong() / limit, DateTimeUnit.MINUTE)
    if (next <= now) return null
    val today = now.toLocalDateTime(zone).date
    val local = next.toLocalDateTime(zone)
    if (local.date != today) return null
    val pastBed = hours.bed > hours.wake && next >= today.atTime(hours.bed).toInstant(zone)
    return local.time.takeUnless { pastBed }
}

private const val DAYS_TO_ASK_ABOUT = 3

/** Whether a finished day is measured against a number, so that nothing logged could look like success. */
private fun isMeasured(habit: Habit, limits: List<DailyLimit>, date: LocalDate): Boolean =
    limitOn(habit, limits, date) != null || (habit.countsUnderUsual && habit.quitDate?.let { date >= it } == true)

/** The newest of the last few finished days with nothing logged and no answer yet. */
fun dayToAskAbout(habit: Habit, limits: List<DailyLimit>, events: Collection<Event>, today: LocalDate): LocalDate? {
    val known = knownDays(habit, effectiveEvents(events))
    return (1..DAYS_TO_ASK_ABOUT).map { today.minus(it, DateTimeUnit.DAY) }.firstOrNull { isMeasured(habit, limits, it) && it !in known }
}

/** Days with something used, or where the person said there was nothing. */
internal fun knownDays(habit: Habit, effective: List<Event>): Set<LocalDate> =
    effective.filter { it.habitId == habit.id && (it.unitsUsed > 0 || it.saysNoneUsed) }.map { it.localDate }.toSet()

const val DAYS_OVER_BEFORE_ASKING = 4

/** Finished days over their number, among the last seven. */
fun daysOver(habit: Habit, limits: List<DailyLimit>, events: Collection<Event>, today: LocalDate): Int {
    val used = effectiveEvents(events).filter { it.habitId == habit.id && it.unitsUsed > 0 }.groupBy { it.localDate }.mapValues { (_, uses) -> uses.sumOf { it.unitsUsed } }
    return (1..7).map { today.minus(it, DateTimeUnit.DAY) }.count { date ->
        val limit = limitOn(habit, limits, date)
        limit != null && (used[date] ?: 0.0) > limit
    }
}

private const val DAYS_FOR_AN_AVERAGE = 3

/** For someone who doesn't know their usual amount: the average of up to seven finished days that have something logged. */
fun loggedPerDay(habit: Habit, events: Collection<Event>, today: LocalDate): Double? {
    val days = effectiveEvents(events).filter { it.habitId == habit.id && it.unitsUsed > 0 && it.localDate < today }
        .groupBy { it.localDate }.entries.sortedByDescending { it.key }.take(7)
    if (days.size < DAYS_FOR_AN_AVERAGE) return null
    return days.sumOf { (_, uses) -> uses.sumOf { it.unitsUsed } } / days.size
}
