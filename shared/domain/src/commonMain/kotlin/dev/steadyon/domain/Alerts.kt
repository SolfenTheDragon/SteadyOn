package dev.steadyon.domain

import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

const val SUGGESTED_MAX_ALERTS = 2
const val IGNORED_BEFORE_ASKING = 3

/** An alert held back longer than this is dropped: a check-in hours late is no help. */
val LATEST_ALERT = 1.hours

/** There is one medicine reminder at most, so its ID says what it is. Copies and older versions keep working. */
const val MEDICINE_ALERT = "medicine"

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
    val isMedicine: Boolean get() = id == MEDICINE_ALERT
    val isWeekly: Boolean get() = days.size == 1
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

/**
 * Like [nextAfter], but keeps [scheduled], a time already given to the system and not shown yet, for up to
 * [LATEST_ALERT]. Otherwise scheduling again just after an alert was due would silently skip it.
 */
fun Alert.nextToShow(now: Instant, zone: TimeZone, scheduled: Instant?): Instant? =
    scheduled?.takeIf { it <= now && now - it <= LATEST_ALERT && nextAfter(it - 1.milliseconds, zone) == it } ?: nextAfter(now, zone)

/**
 * The soonest [limit] times across all alerts, leaving out [quiet], the day the person asked for no more check-ins. That
 * answer says nothing about medicine, so its reminder stays.
 */
fun upcoming(alerts: List<Alert>, now: Instant, zone: TimeZone, quiet: LocalDate?, limit: Int): List<Pair<Alert, LocalDateTime>> =
    alerts.flatMap { alert ->
        generateSequence(alert.nextAfter(now, zone)) { alert.nextAfter(it, zone) }
            .filter { alert.isMedicine || it.toLocalDateTime(zone).date != quiet }.take(limit).map { alert to it }
    }.sortedBy { it.second }.take(limit).map { (alert, at) -> alert to at.toLocalDateTime(zone) }

/** Bit 0 is Monday. */
fun Set<DayOfWeek>.toBits(): Int = fold(0) { bits, day -> bits or (1 shl (day.isoDayNumber - 1)) }

fun daysFromBits(bits: Int): Set<DayOfWeek> = DayOfWeek.entries.filterTo(mutableSetOf()) { bits and (1 shl (it.isoDayNumber - 1)) != 0 }
