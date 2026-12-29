package dev.steadyon.protocol

import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Habit
import dev.steadyon.domain.effectiveEvents
import dev.steadyon.domain.localDate
import dev.steadyon.domain.unitsUsed
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

private const val RECENT_DAYS = 7

/** Reduces the full history to the little the watch needs. [today] is the phone's current local date. */
fun snapshotHabit(habit: Habit, events: Collection<Event>, today: LocalDate, planPrompt: String?): SnapshotHabit {
    val effective = effectiveEvents(events).filter { it.habitId == habit.id }
    val quitDate = habit.quitDate
    val recentFrom = quitDate?.let { maxOf(it, today.minus(RECENT_DAYS, DateTimeUnit.DAY)) }
    val useDates = if (quitDate == null) {
        emptyList()
    } else {
        effective.filter { it.unitsUsed > 0 }.map { it.localDate }.filter { it >= quitDate }.distinct().sorted()
    }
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
    )
}
