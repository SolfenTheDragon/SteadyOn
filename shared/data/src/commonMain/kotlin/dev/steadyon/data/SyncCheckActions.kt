package dev.steadyon.data

import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.DeviceContext
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/** Milestone 1 only: sample actions behind the sync check screen. Removed in Milestone 2. */
class SyncCheckActions(private val repository: Repository, private val device: DeviceContext) {
    suspend fun useSampleHabit() {
        val today = device.now().toLocalDateTime(timeZoneOrUtc(device.zoneId())).date
        repository.saveHabit(
            Habit(
                device.newId(), "Smoking", "smoking", Goal.Stop, "cigarette", 10.0, 450_000, "USD",
                today.minus(5, DateTimeUnit.DAY), "smoking",
            ),
        )
    }

    suspend fun logPassedCraving() {
        val habit = repository.habit.first() ?: return
        val craving = Event(
            device.newId(), habit.id, EventKind.Craving, device.now(), device.zoneId(), "phone",
            outcome = CravingOutcome.Passed,
        )
        repository.log(listOf(craving))
    }
}
