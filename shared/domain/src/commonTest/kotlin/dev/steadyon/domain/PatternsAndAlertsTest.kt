package dev.steadyon.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class PatternsAndAlertsTest {
    private val zone = TimeZone.of(NEW_YORK)
    private val everyDay = DayOfWeek.entries.toSet()

    private fun alert(time: String, days: Set<DayOfWeek> = everyDay, enabled: Boolean = true) =
        Alert("a", "h", LocalTime.parse(time), days, enabled)

    private fun next(alert: Alert, now: String) = alert.nextAfter(at(now), zone)

    @Test
    fun noPatternIsShownForNineCravings() {
        val nine = List(9) { event(EventKind.Craving, "2026-01-02T10:00", trigger = "coffee") }
        assertNull(cravingPatterns(nine + event(EventKind.Use, "2026-01-02T10:00")))
        val ten = cravingPatterns(nine + event(EventKind.Craving, "2026-01-02T23:59", zone = "Asia/Tokyo"))!!
        assertEquals(9, ten.byHour[10])
        assertEquals(1, ten.byHour[23])
        assertEquals(listOf("coffee" to 9), ten.byTrigger)
    }

    private fun patterns(byHour: Map<Int, Int>, vararg triggers: Pair<String, Int>) =
        CravingPatterns(List(24) { byHour[it] ?: 0 }, triggers.toList())

    @Test
    fun aPatternIsNamedOnlyWhenItClearlyLeads() {
        assertEquals(DayPart.Morning, patterns(mapOf(6 to 3, 11 to 3, 12 to 4)).clearPart)
        assertNull(patterns(mapOf(6 to 5, 12 to 4)).clearPart)
        assertNull(patterns(mapOf(6 to 4, 12 to 1)).clearPart)
        assertNull(patterns(mapOf(0 to 5, 18 to 5)).clearPart)
        assertEquals(DayPart.Night, patterns(mapOf(5 to 5)).clearPart)
        assertEquals(DayPart.Evening, patterns(mapOf(23 to 5)).clearPart)

        assertEquals("coffee", patterns(emptyMap(), "coffee" to 6, "meal" to 4).clearTrigger)
        assertEquals("coffee", patterns(emptyMap(), "coffee" to 5).clearTrigger)
        assertNull(patterns(emptyMap(), "coffee" to 6, "meal" to 5).clearTrigger)
        assertNull(patterns(emptyMap(), "coffee" to 1).clearTrigger)
        assertNull(patterns(emptyMap()).clearTrigger)
    }

    @Test
    fun onlyPassedCravingsCountAsGotThrough() {
        fun craving(trigger: String?, outcome: CravingOutcome?) = event(EventKind.Craving, "2026-01-02T10:00", trigger = trigger).copy(outcome = outcome)
        val events = listOf(
            craving("meal", CravingOutcome.Passed), craving("coffee", CravingOutcome.Passed), craving("coffee", CravingOutcome.Passed),
            craving("stress", CravingOutcome.Used), craving("stress", null), craving(null, CravingOutcome.Passed),
        )
        assertEquals(listOf("coffee" to 2, "meal" to 1), passedByTrigger(events))
    }

    @Test
    fun anAlertIsNextTodayOrTomorrow() {
        assertEquals(at("2026-01-05T09:00"), next(alert("09:00"), "2026-01-05T08:59"))
        assertEquals(at("2026-01-06T09:00"), next(alert("09:00"), "2026-01-05T09:00"))
    }

    @Test
    fun onlyChosenDaysCount() {
        // 5 January 2026 is a Monday.
        val mondays = alert("09:00", setOf(DayOfWeek.MONDAY))
        assertEquals(at("2026-01-12T09:00"), next(mondays, "2026-01-05T10:00"))
        assertNull(next(alert("09:00", emptySet()), "2026-01-05T10:00"))
        assertNull(next(alert("09:00", enabled = false), "2026-01-05T10:00"))
    }

    @Test
    fun daylightSavingKeepsTheWallClockTime() {
        assertEquals(at("2026-03-08T09:00"), next(alert("09:00"), "2026-03-07T10:00"))
        // 02:30 does not exist on 8 March.
        assertEquals(at("2026-03-08T03:30"), next(alert("02:30"), "2026-03-08T00:00"))
        // 01:30 happens twice on 1 November. After the first one, the next is the following day.
        val first = next(alert("01:30"), "2026-11-01T00:00")!!
        assertEquals("2026-11-01T05:30:00Z", first.toString())
        assertEquals(at("2026-11-02T01:30"), alert("01:30").nextAfter(first, zone))
    }

    @Test
    fun schedulingAgainKeepsAnAlertThatIsStillOwed() {
        val due = at("2026-01-05T09:00")
        val nine = alert("09:00")
        assertEquals(due, nine.nextToShow(at("2026-01-05T09:05"), zone, due))
        // Too late, not due yet, already moved to another time, or turned off.
        assertEquals(at("2026-01-06T09:00"), nine.nextToShow(at("2026-01-05T10:01"), zone, due))
        assertEquals(due, nine.nextToShow(at("2026-01-05T08:00"), zone, due))
        assertEquals(at("2026-01-05T15:00"), alert("15:00").nextToShow(at("2026-01-05T09:05"), zone, due))
        assertNull(alert("09:00", enabled = false).nextToShow(at("2026-01-05T09:05"), zone, due))
        // A new alert for a time that just passed starts tomorrow.
        assertEquals(at("2026-01-06T09:00"), nine.nextToShow(at("2026-01-05T09:05"), zone, null))
    }

    @Test
    fun upcomingTimesSkipOnlyTheQuietDay() {
        val alerts = listOf(alert("18:00"), alert("09:00"), alert("12:00", enabled = false))
        val today = LocalDate.parse("2026-01-05")
        val now = at("2026-01-05T10:00")
        fun times(quiet: LocalDate?, limit: Int = 3) = upcoming(alerts, now, zone, quiet, limit).map { it.second }
        fun expected(vararg times: String) = times.map(LocalDateTime::parse)
        assertEquals(expected("2026-01-05T18:00", "2026-01-06T09:00", "2026-01-06T18:00"), times(null))
        assertEquals(expected("2026-01-06T09:00", "2026-01-06T18:00", "2026-01-07T09:00"), times(today))
        assertEquals(60, times(null, 60).distinct().size)
        assertTrue(upcoming(listOf(alert("09:00", emptySet())), now, zone, null, 60).isEmpty())
    }

    @Test
    fun askingHappensOnceAfterThreeIgnored() {
        val ignored = alert("09:00").copy(ignoredCount = 3)
        assertEquals(false, ignored.copy(ignoredCount = 2).shouldAskToChange)
        assertEquals(true, ignored.shouldAskToChange)
        assertEquals(false, ignored.copy(asked = true).shouldAskToChange)
    }

    @Test
    fun dayBitsRoundTrip() {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)
        assertEquals(0b1000001, days.toBits())
        assertEquals(days, daysFromBits(days.toBits()))
    }
}
