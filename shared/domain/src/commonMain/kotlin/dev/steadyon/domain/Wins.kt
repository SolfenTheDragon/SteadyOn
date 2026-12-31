package dev.steadyon.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

enum class WinKind {
    /** Full days without use. */
    DaysWithout,

    /** Full days below the usual amount, for a cut-down goal. */
    DaysUnderUsual,

    /** Full days within the day's number, while following a schedule. */
    DaysWithinNumber,

    CravingsPassed,
}

/** A total worth marking, and the day it was reached. */
data class Win(val kind: WinKind, val count: Int, val on: LocalDate)

private val daySteps = listOf(1, 2, 3, 5, 7, 10, 14, 21, 30, 45, 60, 90, 120, 180, 270, 365)
private val cravingSteps = listOf(1, 5, 10, 25, 50, 100, 250, 500, 1000)

private fun isDayStep(count: Int) = count in daySteps || count % 365 == 0

fun nextDayStep(count: Int): Int = daySteps.firstOrNull { it > count } ?: ((count / 365 + 1) * 365)

/**
 * Newest first. Counts totals, never days in a row, so a slip can't take one away. Worked out from the log each time,
 * so nothing extra is stored and corrections stay right.
 */
fun wins(habit: Habit, events: Collection<Event>, now: Instant, zone: TimeZone, limits: List<DailyLimit> = emptyList()): List<Win> {
    val effective = effectiveEvents(events).filter { it.habitId == habit.id }
    val passed = effective.filter { it.kind == EventKind.Craving && it.outcome == CravingOutcome.Passed }
        .sortedBy { it.occurredAt }
        .mapIndexedNotNull { index, event -> Win(WinKind.CravingsPassed, index + 1, event.localDate).takeIf { it.count in cravingSteps } }
    return (passed + dayWins(habit, effective, now.toLocalDateTime(zone).date, limits))
        .sortedWith(compareByDescending<Win> { it.on }.thenBy { it.kind }.thenByDescending { it.count })
}

/** Cutting down is measured against the usual amount, when it is known and can be counted. */
val Habit.countsUnderUsual: Boolean get() = goal == Goal.CutDown && !vaping && baselineUnitsPerDay != null

private fun dayWins(habit: Habit, effective: List<Event>, today: LocalDate, limits: List<DailyLimit>): List<Win> {
    var date = listOfNotNull(habit.quitDate, limits.minOfOrNull { it.from }).minOrNull() ?: return emptyList()
    val used = effective.filter { it.unitsUsed > 0 }.groupBy { it.localDate }.mapValues { (_, uses) -> uses.sumOf { it.unitsUsed } }
    val known = knownDays(habit, effective)
    val usual = habit.baselineUnitsPerDay?.takeIf { habit.countsUnderUsual }
    val counts = mutableMapOf<WinKind, Int>()
    return buildList {
        while (date < today) {
            val amount = used[date] ?: 0.0
            val limit = limitOn(habit, limits, date)
            // A day with nothing logged may be a forgotten one. Measured against a number, it counts once the person confirms it.
            val reached = when {
                limit != null -> WinKind.DaysWithinNumber.takeIf { date in known && amount <= limit }
                habit.quitDate == null || date < habit.quitDate -> null
                usual != null -> WinKind.DaysUnderUsual.takeIf { date in known && amount < usual }
                else -> WinKind.DaysWithout.takeIf { amount == 0.0 }
            }
            if (reached != null) {
                val count = (counts[reached] ?: 0) + 1
                counts[reached] = count
                if (isDayStep(count)) add(Win(reached, count, date))
            }
            date = date.plus(1, DateTimeUnit.DAY)
        }
    }
}
