package dev.steadyon.protocol

import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.WakingHours
import dev.steadyon.domain.effectiveEvents
import dev.steadyon.domain.localDate
import dev.steadyon.domain.unitsUsed
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

private const val RECENT_DAYS = 7

/**
 * Reduces the full history to the little the watch needs. [today] is the phone's current local date. [hours] is null when
 * the person doesn't want to see the next time.
 */
fun snapshotHabit(
    habit: Habit,
    events: Collection<Event>,
    today: LocalDate,
    planPrompt: String?,
    planTrigger: String? = null,
    limits: List<DailyLimit> = emptyList(),
    hours: WakingHours? = null,
): SnapshotHabit {
    val effective = effectiveEvents(events).filter { it.habitId == habit.id }
    val quitDate = habit.quitDate
    val recentFrom = quitDate?.let { maxOf(it, today.minus(RECENT_DAYS, DateTimeUnit.DAY)) }
    val useDates = if (quitDate == null) {
        emptyList()
    } else {
        effective.filter { it.unitsUsed > 0 }.map { it.localDate }.filter { it >= quitDate }.distinct().sorted()
    }
    // Puffs can't be counted, so vaping has no amount (D29). Includes days before the start date.
    val steps = limits.sortedBy { it.from }.let { all -> all.drop(maxOf(0, all.indexOfLast { it.from <= today })) }
    val beforeStopDay = quitDate == null || today < quitDate
    val counting = !habit.vaping && (habit.goal == Goal.CutDown || (steps.any { it.perDay != null } && beforeStopDay))
    val amounts = effective.filter { it.unitsUsed > 0 && it.localDate >= today.minus(RECENT_DAYS, DateTimeUnit.DAY) }
        .groupBy { it.localDate }.map { (date, uses) -> DayAmount(date, uses.sumOf { it.unitsUsed }, uses.maxOf { it.occurredAt }.toEpochMilliseconds()) }.sortedBy { it.date }
    return SnapshotHabit(
        habitId = habit.id,
        goal = habit.goal,
        quitDate = quitDate,
        useDaysBefore = useDates.count { it < recentFrom!! },
        recentFrom = recentFrom,
        recentUseDates = useDates.filter { it >= recentFrom!! },
        cravingsPassed = effective.count { it.kind == EventKind.Craving && it.outcome == CravingOutcome.Passed },
        planPrompt = planPrompt?.take(MAX_PLAN_PROMPT_LENGTH),
        vaping = habit.vaping,
        planTrigger = planTrigger?.take(MAX_TRIGGER_LENGTH),
        triggers = triggersByUse(effective),
        recentAmounts = amounts.takeIf { counting },
        usualPerDay = habit.baselineUnitsPerDay?.takeIf { counting },
        limits = if (counting) steps else emptyList(),
        hours = hours?.takeIf { counting && steps.isNotEmpty() },
    )
}

private const val MAX_TRIGGERS = 12

/** A trigger too long for the watch is left out, because a shortened one would be stored as a different trigger. */
private fun triggersByUse(effective: List<Event>): List<String> =
    effective.mapNotNull { it.trigger }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
        .toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        .map { it.first }.filter { it.length <= MAX_TRIGGER_LENGTH }.take(MAX_TRIGGERS)
