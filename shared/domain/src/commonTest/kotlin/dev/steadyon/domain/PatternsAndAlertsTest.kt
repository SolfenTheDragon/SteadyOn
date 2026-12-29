package dev.steadyon.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.DayOfWeek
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
