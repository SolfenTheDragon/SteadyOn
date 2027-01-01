package dev.steadyon.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

/** Help that comes at the right moment: daily cards, the day after a slip, and suggestions drawn from the log. */

/** Cards start this many days before the stop day. */
const val CARDS_BEFORE = 7

/** After this many days there are no more cards: a week after the last one. */
const val CARDS_END = 63

/** "Getting ready" shows from two weeks before the stop day, the longest wait setup suggests. */
const val READY_FROM = 14

/** How long a daily check-in runs before the person is asked whether to go on. */
const val CHECK_IN_REVIEW_DAYS = 35

const val DATE_ASK_DAYS = 7

/** Days since the stop day, below 0 before it. Null when only cutting down or when no day is set. */
fun daysSinceStop(habit: Habit, today: LocalDate): Int? =
    habit.quitDate?.takeIf { habit.goal == Goal.Stop }?.daysUntil(today)

/** Which of [days] to show: the newest one reached, so a day without the app skips a card and never piles them up. */
fun cardDay(habit: Habit, today: LocalDate, days: Collection<Int>): Int? {
    val day = daysSinceStop(habit, today)?.takeIf { it < CARDS_END } ?: return null
    return days.filter { it <= day }.maxOrNull()
}

/**
 * The last logged use of yesterday, when it was a slip: after the stop day, and with nothing logged the day before.
 * Someone who slips for days hears this once, not every morning. Going over a daily number is never a slip.
 * Takes the result of [effectiveEvents].
 */
fun slipYesterday(habit: Habit, effective: Collection<Event>, today: LocalDate): Event? {
    val yesterday = today.minus(1, DateTimeUnit.DAY)
    if ((daysSinceStop(habit, yesterday) ?: -1) < 0) return null
    val uses = effective.filter { it.habitId == habit.id && it.unitsUsed > 0 }
    val before = yesterday.minus(1, DateTimeUnit.DAY)
    if (before >= habit.quitDate!! && uses.any { it.localDate == before }) return null
    return uses.filter { it.localDate == yesterday }.maxByOrNull { it.occurredAt }
}

private const val GAP_DAYS = 3

/**
 * The usual number of minutes from one logged use to the next within a day: the middle value over the last 14 full
 * days. Null until three of those days have at least two entries. Takes the result of [effectiveEvents].
 */
fun usualGap(habit: Habit, effective: Collection<Event>, today: LocalDate): Int? {
    val byDay = effective.filter { it.habitId == habit.id && it.unitsUsed > 0 && it.localDate < today && it.localDate.daysUntil(today) <= 14 }
        .groupBy { it.localDate }.values.filter { it.size >= 2 }
    if (byDay.size < GAP_DAYS) return null
    val gaps = byDay.flatMap { day -> day.map { it.occurredAt }.sorted().zipWithNext { a, b -> (b - a).inWholeMinutes.toInt() } }.sorted()
    return gaps[gaps.size / 2]
}

/** The next multiple of five above the usual gap, so the first wait is a small step for this person. */
fun suggestedWait(gap: Int): Int = ((gap / 5 + 1) * 5).coerceIn(5, 240)

/**
 * A time for a check-in shortly before the hardest hour, when one part of the day clearly leads. Null at night, when
 * it would only wake someone.
 */
fun CravingPatterns.timeToCheckIn(): LocalTime? {
    val part = clearPart?.takeIf { it != DayPart.Night } ?: return null
    val hours = part.ordinal * 6 until part.ordinal * 6 + 6
    return timeOfDay(hours.maxBy { byHour[it] } * 60 - 15)
}

/** An enabled check-in already comes within the hour around [time]. */
fun List<Alert>.covers(time: LocalTime): Boolean =
    any { it.enabled && !it.isMedicine && kotlin.math.abs(it.time.minuteOfDay - time.minuteOfDay) <= 60 }
