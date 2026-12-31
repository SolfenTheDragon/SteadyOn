package dev.steadyon.domain

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

private const val DAY = 24 * 60
private const val LONGEST_GROWN = 16 * 60
/** Limits for what can be typed. */
val GROWTH_MINUTES = 1..120
val GROWTH_WEEKS = 1..52
val PART_MINUTES = 5..LONGEST_GROWN
val WAIT_MINUTES = 1..12 * 60

/** Gets longer by [minutes] each full week after [since], for [weeks] weeks. */
data class Growth(val since: LocalDate, val minutes: Int = 30, val weeks: Int = 12) {
    private fun weeksOn(date: LocalDate) = (since.daysUntil(date) / 7).coerceIn(0, weeks)
    fun extraOn(date: LocalDate): Int = weeksOn(date) * minutes
    fun isOver(date: LocalDate): Boolean = weeksOn(date) == weeks
}

/** What a free time follows. [AfterWaking] and [BeforeBed] move along when the waking hours change. */
enum class FreeKind { Between, AfterWaking, BeforeBed }

/**
 * A part of every day the person wants to keep free of smoking or vaping. It may pass midnight. While it grows it ends
 * later, or starts earlier with [growsEarlier]: more time after bedtime would change nothing.
 */
data class FreeTime(
    val from: LocalTime, val until: LocalTime, val growth: Growth? = null,
    val kind: FreeKind = FreeKind.Between, val growsEarlier: Boolean = kind == FreeKind.BeforeBed,
) {
    private val chosenMinutes get() = (until.minuteOfDay - from.minuteOfDay).mod(DAY)

    fun minutesOn(date: LocalDate): Int =
        minOf(chosenMinutes + (growth?.extraOn(date) ?: 0), maxOf(chosenMinutes, LONGEST_GROWN))

    /** Minutes from the start of [date]. Below 0 when it has grown back into the evening before. */
    private fun startMinute(date: LocalDate) = from.minuteOfDay - if (growsEarlier) minutesOn(date) - chosenMinutes else 0

    fun fromOn(date: LocalDate): LocalTime = timeOfDay(startMinute(date))
    fun untilOn(date: LocalDate): LocalTime = timeOfDay(startMinute(date) + minutesOn(date))

    internal fun startOn(date: LocalDate, zone: TimeZone): Instant = instant(date, startMinute(date), zone)
    internal fun endOn(date: LocalDate, zone: TimeZone): Instant = instant(date, startMinute(date) + minutesOn(date), zone)

    /** The same length, moved to these waking hours when it follows them. */
    fun movedTo(hours: WakingHours): FreeTime = when (kind) {
        FreeKind.Between -> this
        FreeKind.AfterWaking -> copy(from = hours.wake, until = timeOfDay(hours.wake.minuteOfDay + chosenMinutes))
        FreeKind.BeforeBed -> copy(from = timeOfDay(hours.bed.minuteOfDay - chosenMinutes), until = hours.bed)
    }
}

val LocalTime.minuteOfDay: Int get() = hour * 60 + minute

/** Also for minutes before or after the day itself. */
fun timeOfDay(minute: Int): LocalTime = minute.mod(DAY).let { LocalTime(it / 60, it % 60) }

private fun instant(date: LocalDate, minute: Int, zone: TimeZone): Instant =
    date.plus(minute.floorDiv(DAY), DateTimeUnit.DAY).atTime(timeOfDay(minute)).toInstant(zone)

/** When the free time running at [at] ends, going on through any that follow directly. Null outside of them. */
fun freeUntil(times: List<FreeTime>, at: Instant, zone: TimeZone): Instant? {
    var end = at
    // Limited, because times that together cover the whole day would never end.
    repeat(times.size) {
        val date = end.toLocalDateTime(zone).date
        // Tomorrow's too, because one that starts just after midnight may have grown back into this evening.
        end = times.flatMap { time -> (-1..1).map { date.plus(it, DateTimeUnit.DAY) }.filter { time.startOn(it, zone) <= end }.map { time.endOn(it, zone) } }
            .filter { it > end }.maxOrNull() ?: return@repeat
    }
    return end.takeIf { it > at }
}

/** Free times and waits are for before the stop day. After it, every hour is free. */
fun usesFreeTimes(habit: Habit, today: LocalDate): Boolean = habit.goal == Goal.CutDown || habit.quitDate?.let { it > today } != false

/** A pause the person chose between one time vaping and the next. Never an alert: that would be a prompt to vape. */
data class Wait(val minutes: Int, val growth: Growth? = null) {
    fun minutesOn(date: LocalDate): Int = minOf(minutes + (growth?.extraOn(date) ?: 0), WAIT_MINUTES.last)
}

/** When the wait after the newest logged use ends, moved past any free time. Null when nothing is left to wait for. */
fun waitUntil(wait: Wait, habit: Habit, events: Collection<Event>, freeTimes: List<FreeTime>, now: Instant, zone: TimeZone): Instant? {
    val last = effectiveEvents(events).filter { it.habitId == habit.id && it.unitsUsed > 0 && it.occurredAt <= now }.maxOfOrNull { it.occurredAt } ?: return null
    val end = last + wait.minutesOn(last.toLocalDateTime(zone).date).minutes
    return if (end <= now) null else freeUntil(freeTimes, end, zone) ?: end
}
