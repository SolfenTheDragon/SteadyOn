package dev.steadyon.domain

import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.toLocalDateTime

/** Days fully over since the quit date, and how many of them had no use. */
data class DayCount(val withoutUse: Int, val completed: Int)

sealed interface Savings {
    /** No quit date yet, or it is in the future. */
    data object NotStarted : Savings

    /** The person skipped the usual amount or the cost. */
    data object Unknown : Savings

    data class Saved(val micros: Long, val currency: String) : Savings
}

/** Logged use against the usual amount, over completed days only. */
data class CutDownProgress(val used: Double, val usual: Double?, val usedToday: Double)

data class Stats(
    /** Null during the practice period. */
    val days: DayCount?,
    val currentRun: Duration?,
    val cravingsPassed: Int,
    val savings: Savings,
    /** Only for a cut-down goal that has started. */
    val cutDown: CutDownProgress?,
    val usedSinceStart: Boolean = false,
) {
    /** Hidden after a use until it reaches a day, because a counter back at zero makes people give up (docs/UX_RESEARCH.md). */
    val runToShow: Duration? get() = currentRun?.takeIf { !usedSinceStart || it >= 1.days }
}

enum class DayMark { NotStarted, WithoutUse, Used, Today }

/** The last seven days, today last. Today counts as without use only once it is over. */
fun lastWeek(habit: Habit, events: Collection<Event>, now: Instant, zone: TimeZone): List<Pair<LocalDate, DayMark>> {
    val today = now.toLocalDateTime(zone).date
    val used = effectiveEvents(events).filter { it.habitId == habit.id && it.unitsUsed > 0 }.map { it.localDate }.toSet()
    return (6 downTo 0).map { back ->
        val date = today.minus(back, DateTimeUnit.DAY)
        val quitDate = habit.quitDate
        date to when {
            quitDate == null || date < quitDate -> DayMark.NotStarted
            date in used -> DayMark.Used
            date == today -> DayMark.Today
            else -> DayMark.WithoutUse
        }
    }
}

/** A stored zone ID may be unknown on another device; UTC keeps the event rather than losing it. */
fun timeZoneOrUtc(id: String): TimeZone =
    try {
        TimeZoneContext.System.get(id)
    } catch (_: IllegalArgumentException) {
        TimeZone.UTC
    }

/** The calendar day the person experienced, in the zone they were in. */
val Event.localDate: LocalDate get() = occurredAt.toLocalDateTime(timeZoneOrUtc(zoneId)).date

/** Logging a use without an amount means one. */
val Event.unitsUsed: Double
    get() = if (kind == EventKind.Use) max(0.0, quantity ?: 1.0) else 0.0

/** Money counts from the start of a cutting-down schedule, days only from the quit date. */
fun calculateStats(habit: Habit, events: Collection<Event>, now: Instant, zone: TimeZone, limits: List<DailyLimit> = emptyList()): Stats {
    val effective = effectiveEvents(events).filter { it.habitId == habit.id }
    val passed = effective.count { it.kind == EventKind.Craving && it.outcome == CravingOutcome.Passed }
    val today = now.toLocalDateTime(zone).date
    val quitDate = habit.quitDate
    val used = effective.filter { it.unitsUsed > 0 }
    val scheduled = scheduleStart(limits)?.takeIf { !habit.vaping && it <= today }
    val savingFrom = listOfNotNull(quitDate?.takeIf { it <= today }, scheduled).minOrNull()
    val savings = if (savingFrom == null) Savings.NotStarted else {
        savings(habit, used.filter { it.localDate >= savingFrom }, savingFrom.daysUntil(today) + fractionOfDay(today, now, zone))
    }
    if (quitDate == null || quitDate > today) return Stats(null, null, passed, savings, null)

    val uses = used.filter { it.localDate >= quitDate }
    val completed = quitDate.daysUntil(today)
    val daysWithUse = uses.map { it.localDate }.filter { it < today }.distinct().size

    val runStart = maxOf(quitDate.atStartOfDayIn(zone), uses.maxOfOrNull { it.occurredAt } ?: Instant.DISTANT_PAST)

    return Stats(
        days = DayCount(withoutUse = completed - daysWithUse, completed = completed),
        // A use dated in the future by a wrong clock reads as "just now", never as a negative time.
        currentRun = (now - runStart).coerceAtLeast(Duration.ZERO),
        cravingsPassed = passed,
        savings = savings,
        cutDown = if (habit.goal == Goal.CutDown) {
            CutDownProgress(
                used = uses.filter { it.localDate < today }.sumOf { it.unitsUsed },
                usual = habit.baselineUnitsPerDay?.takeIf { !habit.vaping }?.let { it * completed },
                usedToday = uses.filter { it.localDate == today }.sumOf { it.unitsUsed },
            )
        } else {
            null
        },
        usedSinceStart = uses.isNotEmpty(),
    )
}

private fun savings(habit: Habit, uses: List<Event>, elapsedDays: Double): Savings {
    val usual = habit.baselineUnitsPerDay ?: return Savings.Unknown
    val cost = habit.costPerUnitMicros ?: return Savings.Unknown
    val unitsUsed = if (habit.vaping) uses.distinctBy { it.localDate }.size.toDouble() else uses.sumOf { it.unitsUsed }
    val unitsAvoided = usual * elapsedDays - unitsUsed
    return Savings.Saved((unitsAvoided * cost).roundToLong().coerceAtLeast(0), habit.currency)
}

/** Measured against the real length of today, so a 23 or 25 hour day still adds up to exactly one. */
private fun fractionOfDay(today: LocalDate, now: Instant, zone: TimeZone): Double {
    val start = today.atStartOfDayIn(zone)
    val end = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
    return ((now - start) / (end - start)).coerceIn(0.0, 1.0)
}
