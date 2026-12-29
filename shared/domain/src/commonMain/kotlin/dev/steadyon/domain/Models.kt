package dev.steadyon.domain

import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/** Version of the event fields below. Raise it when their meaning changes. */
const val EVENT_SCHEMA_VERSION = 1

enum class EventKind(val wire: String) {
    Craving("craving"),
    Use("use"),
    Medication("medication"),
    CheckIn("check_in"),
    Correction("correction"),
    Deletion("deletion"),
    ;

    val refersToAnother: Boolean get() = this == Correction || this == Deletion

    companion object {
        fun fromWire(value: String): EventKind? = entries.firstOrNull { it.wire == value }
    }
}

enum class CravingOutcome(val wire: String) {
    Passed("passed"),
    StillHere("still_here"),
    Used("used"),
    ;

    companion object {
        fun fromWire(value: String): CravingOutcome? = entries.firstOrNull { it.wire == value }
    }
}

/**
 * One append-only record. Nothing edits or removes a stored event; [EventKind.Correction] and
 * [EventKind.Deletion] events refer to it through [targetId] instead.
 */
data class Event(
    val id: String,
    val habitId: String,
    val kind: EventKind,
    val occurredAt: Instant,
    /** The device's time zone when the event happened, such as `America/New_York`. */
    val zoneId: String,
    val source: String,
    val schemaVersion: Int = EVENT_SCHEMA_VERSION,
    val quantity: Double? = null,
    val strength: Int? = null,
    /** On a correction, an empty string clears the field. */
    val trigger: String? = null,
    /** On a correction, an empty string clears the field. */
    val note: String? = null,
    val outcome: CravingOutcome? = null,
    val targetId: String? = null,
    /** Correction only: when the target really happened. */
    val newOccurredAt: Instant? = null,
    val newZoneId: String? = null,
)

enum class Goal(val wire: String) {
    Stop("stop"),
    CutDown("cut_down"),
    ;

    companion object {
        fun fromWire(value: String): Goal? = entries.firstOrNull { it.wire == value }
    }
}

/** Vapes have no countable unit, so usual use is one "day of vaping" and its cost is what a day costs. */
const val VAPE_UNIT = "vape"

data class Habit(
    val id: String,
    val name: String,
    val type: String,
    val goal: Goal,
    val unit: String,
    /** Null when the person skipped the question. */
    val baselineUnitsPerDay: Double?,
    /** Millionths of the currency unit, so one cigarette from a $8.99 pack stays exact enough. */
    val costPerUnitMicros: Long?,
    val currency: String,
    /** Null means "not sure yet": the practice period. */
    val quitDate: LocalDate?,
    val contentPackId: String,
) {
    val vaping: Boolean get() = unit == VAPE_UNIT
}
