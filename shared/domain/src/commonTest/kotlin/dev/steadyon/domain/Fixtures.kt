package dev.steadyon.domain

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

const val NEW_YORK = "America/New_York"

fun at(local: String, zone: String = NEW_YORK): Instant = LocalDateTime.parse(local).toInstant(TimeZone.of(zone))

fun habit(quit: String?, goal: Goal = Goal.Stop, perDay: Double? = 10.0, cost: Long? = 500_000) =
    Habit("h", "Smoking", "smoking", goal, "cigarette", perDay, cost, "USD", quit?.let(LocalDate::parse), "smoking")

private var counter = 0

fun event(
    kind: EventKind,
    local: String,
    zone: String = NEW_YORK,
    id: String = "e${counter++}",
    target: String? = null,
    outcome: CravingOutcome? = null,
    quantity: Double? = null,
    note: String? = null,
    trigger: String? = null,
    movedTo: String? = null,
    habitId: String = "h",
) = Event(
    id, habitId, kind, at(local, zone), zone, "phone", quantity = quantity, note = note, trigger = trigger,
    outcome = outcome, targetId = target, newOccurredAt = movedTo?.let { at(it, zone) },
)

fun stats(habit: Habit, now: String, vararg events: Event, zone: String = NEW_YORK) =
    calculateStats(habit, events.toList(), at(now, zone), TimeZone.of(zone))
