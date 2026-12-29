package dev.steadyon.domain

import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

const val SUGGESTED_MAX_ALERTS = 2
const val IGNORED_BEFORE_ASKING = 3

data class Alert(
    val id: String,
    val habitId: String,
    val time: LocalTime,
    val days: Set<DayOfWeek>,
    val enabled: Boolean,
    val ignoredCount: Int = 0,
    /** The person was already asked about this alert, so don't ask again. */
    val asked: Boolean = false,
) {
    val shouldAskToChange: Boolean get() = enabled && !asked && ignoredCount >= IGNORED_BEFORE_ASKING
}

/**
 * The next time this alert is due after [now], or null if it never is.
 *
 * On the day clocks go forward, a skipped time moves later by the skipped amount. When they go back, the first of
 * the two matching times is used, so the alert shows once.
 */
fun Alert.nextAfter(now: Instant, zone: TimeZone): Instant? {
    if (!enabled || days.isEmpty()) return null
    val today = now.toLocalDateTime(zone).date
    return (0..8).firstNotNullOfOrNull { offset ->
        val date = today.plus(offset, DateTimeUnit.DAY)
        if (date.dayOfWeek !in days) null else LocalDateTime(date, time).toInstant(zone).takeIf { it > now }
    }
}

/** Bit 0 is Monday. */
fun Set<DayOfWeek>.toBits(): Int = fold(0) { bits, day -> bits or (1 shl (day.isoDayNumber - 1)) }

fun daysFromBits(bits: Int): Set<DayOfWeek> = DayOfWeek.entries.filterTo(mutableSetOf()) { bits and (1 shl (it.isoDayNumber - 1)) != 0 }
