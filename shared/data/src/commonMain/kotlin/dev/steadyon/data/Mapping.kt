package dev.steadyon.data

import dev.steadyon.domain.Alert
import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.daysFromBits
import dev.steadyon.domain.toBits
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

fun Event.toRow(receivedAt: Instant) = EventRow(
    id, habitId, kind.wire, occurredAt.toEpochMilliseconds(), zoneId, source, schemaVersion, quantity, strength,
    trigger, note, outcome?.wire, targetId, newOccurredAt?.toEpochMilliseconds(), newZoneId,
    receivedAt.toEpochMilliseconds(),
)

/** Null for a kind written by a newer app version: the row stays stored but isn't used in calculations. */
fun EventRow.toEvent(): Event? {
    return Event(
        id = id,
        habitId = habitId,
        kind = EventKind.fromWire(kind) ?: return null,
        occurredAt = Instant.fromEpochMilliseconds(occurredAtMs),
        zoneId = zoneId,
        source = source,
        schemaVersion = schemaVersion,
        quantity = quantity,
        strength = strength,
        trigger = trigger,
        note = note,
        outcome = outcome?.let(CravingOutcome::fromWire),
        targetId = targetId,
        newOccurredAt = newOccurredAtMs?.let(Instant::fromEpochMilliseconds),
        newZoneId = newZoneId,
    )
}

fun Alert.toRow() = AlertRow(id, habitId, time.hour * 60 + time.minute, days.toBits(), enabled, ignoredCount, asked)

fun AlertRow.toAlert() =
    Alert(id, habitId, LocalTime(minuteOfDay / 60, minuteOfDay % 60), daysFromBits(days), enabled, ignoredCount, asked)

fun DailyLimit.toRow(habitId: String) = DailyLimitRow(habitId, from.toString(), perDay)

fun DailyLimitRow.toLimit() = DailyLimit(LocalDate.parse(fromDate), perDay)

fun Habit.toRow() = HabitRow(
    id, name, type, goal.wire, unit, baselineUnitsPerDay, costPerUnitMicros, currency, quitDate?.toString(), contentPackId,
)

fun HabitRow.toHabit() = Habit(
    id, name, type, requireNotNull(Goal.fromWire(goal)), unit, baselineUnitsPerDay, costPerUnitMicros, currency,
    quitDate?.let(LocalDate::parse), contentPackId,
)
