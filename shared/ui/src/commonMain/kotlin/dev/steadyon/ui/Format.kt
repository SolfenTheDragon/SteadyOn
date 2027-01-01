package dev.steadyon.ui

import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.char
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime

private val dateFormat = LocalDate.Format {
    monthName(MonthNames.ENGLISH_ABBREVIATED)
    char(' ')
    day(kotlinx.datetime.format.Padding.NONE)
    chars(", ")
    year()
}

private val dayFormat = LocalDate.Format {
    dayOfWeek(DayOfWeekNames.ENGLISH_FULL)
    chars(", ")
    monthName(MonthNames.ENGLISH_ABBREVIATED)
    char(' ')
    day(kotlinx.datetime.format.Padding.NONE)
}

private val weekdayFormat = LocalDate.Format { dayOfWeek(DayOfWeekNames.ENGLISH_FULL) }

/** January 1, 2024 was a Monday. */
fun formatWeekday(day: DayOfWeek): String = weekdayFormat.format(LocalDate(2024, 1, day.isoDayNumber))

/** Without the year, for days close to today. */
fun formatDay(date: LocalDate): String = dayFormat.format(date)

fun formatDate(date: LocalDate): String = dateFormat.format(date)

fun formatTime(time: LocalTime): String {
    val hour = if (time.hour % 12 == 0) 12 else time.hour % 12
    return "$hour:${time.minute.toString().padStart(2, '0')} ${if (time.hour < 12) "AM" else "PM"}"
}

fun localTime(at: Instant, zone: TimeZone): LocalDateTime = at.toLocalDateTime(zone)

/** For the middle of a sentence. Leaves "I" and words like "TV" alone. */
fun midSentence(text: String): String =
    if (text.length > 1 && text[0] != 'I' && text[0].isUpperCase() && text[1].isLowerCase()) text.replaceFirstChar { it.lowercase() } else text

/** Whole numbers without a decimal point, others with one digit. */
fun formatAmount(value: Double): String {
    val tenths = (value * 10).roundToLong()
    return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}

fun formatCountdown(left: Duration): String {
    val seconds = (left.inWholeMilliseconds.coerceAtLeast(0) + 999) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/** Accepts a comma as the decimal separator. Null when the text isn't a usable number. */
fun parseAmount(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 && it <= 100_000 }
