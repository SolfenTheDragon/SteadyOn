package dev.steadyon.domain

import dev.steadyon.domain.EventKind.Use
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.TimeZone

class StatsTest {
    @Test
    fun aDayCountsOnlyAfterMidnight() {
        val h = habit("2026-01-01")
        assertEquals(DayCount(0, 0), stats(h, "2026-01-01T23:59:59").days)
        assertEquals(DayCount(1, 1), stats(h, "2026-01-02T00:00").days)
    }

    @Test
    fun aSlipRemovesOnlyItsOwnDay() {
        val slips = arrayOf(event(Use, "2026-01-05T10:00"), event(Use, "2026-01-05T22:00"))
        assertEquals(DayCount(11, 12), stats(habit("2026-01-01"), "2026-01-13T09:00", *slips).days)
    }

    @Test
    fun aSlipTodayDoesNotTouchCompletedDays() {
        assertEquals(DayCount(4, 4), stats(habit("2026-01-01"), "2026-01-05T12:00", event(Use, "2026-01-05T10:00")).days)
    }

    @Test
    fun slipsOnEitherSideOfMidnightAreTwoDays() {
        val slips = arrayOf(event(Use, "2026-01-02T23:59:59"), event(Use, "2026-01-03T00:00"))
        assertEquals(DayCount(8, 10), stats(habit("2026-01-01"), "2026-01-11T09:00", *slips).days)
    }

    @Test
    fun noQuitDateIsThePracticePeriod() {
        val s = stats(habit(null), "2026-01-05T12:00", event(Use, "2026-01-04T10:00"))
        assertNull(s.days)
        assertNull(s.currentRun)
        assertEquals(Savings.NotStarted, s.savings)
    }

    @Test
    fun aFutureQuitDateIsThePracticePeriodUntilItsMidnight() {
        assertNull(stats(habit("2026-01-06"), "2026-01-05T23:59:59").days)
        assertEquals(DayCount(0, 0), stats(habit("2026-01-06"), "2026-01-06T00:00").days)
    }

    @Test
    fun useBeforeTheQuitDateIsIgnored() {
        val s = stats(habit("2026-01-02"), "2026-01-04T00:00", event(Use, "2026-01-01T23:59"))
        assertEquals(DayCount(2, 2), s.days)
        assertEquals(48.hours, s.currentRun)
        assertEquals(Savings.Saved(10_000_000, "USD"), s.savings)
    }

    @Test
    fun daylightSavingDaysAreStillOneDay() {
        // US clocks go forward on 2026-03-08 (23 hours) and back on 2026-11-01 (25 hours).
        assertEquals(DayCount(1, 1), stats(habit("2026-03-08"), "2026-03-09T00:00").days)
        assertEquals(DayCount(1, 1), stats(habit("2026-11-01"), "2026-11-02T00:00").days)
        assertEquals(Savings.Saved(5_000_000, "USD"), stats(habit("2026-03-08"), "2026-03-09T00:00").savings)
        assertEquals(Savings.Saved(5_000_000, "USD"), stats(habit("2026-11-01"), "2026-11-02T00:00").savings)
        assertEquals(23.hours, stats(habit("2026-03-08"), "2026-03-09T00:00").currentRun)
    }

    @Test
    fun aZoneThatSkipsMidnightStillCounts() {
        // Clocks in Beirut jump from 00:00 to 01:00 on 2026-03-29.
        val beirut = "Asia/Beirut"
        assertEquals(DayCount(1, 1), stats(habit("2026-03-28"), "2026-03-29T01:00", zone = beirut).days)
    }

    @Test
    fun anEventKeepsTheDayItHappenedOnAfterTravel() {
        // 23:00 on 3 January in Los Angeles is already 4 January in New York.
        val slip = event(Use, "2026-01-03T23:00", zone = "America/Los_Angeles")
        assertEquals("2026-01-03", slip.localDate.toString())
        val another = event(Use, "2026-01-03T08:00")
        assertEquals(DayCount(8, 9), stats(habit("2026-01-01"), "2026-01-10T09:00", slip, another).days)
    }

    @Test
    fun crossingTheDateLineNeverGivesANegativeCount() {
        val slip = event(Use, "2026-01-02T08:00", zone = "Pacific/Auckland")
        // The same moment is still 1 January in Honolulu.
        assertEquals(DayCount(0, 0), stats(habit("2026-01-01"), "2026-01-01T12:00", slip, zone = "Pacific/Honolulu").days)
    }

    @Test
    fun anUnknownZoneDoesNotLoseTheEvent() {
        val slip = event(Use, "2026-01-03T12:00").copy(zoneId = "Mars/Olympus")
        assertEquals(DayCount(8, 9), stats(habit("2026-01-01"), "2026-01-10T09:00", slip).days)
    }

    @Test
    fun runIsHiddenAfterAUseUntilItReachesADay() {
        val slip = event(Use, "2026-01-05T12:00")
        assertNull(stats(habit("2026-01-01"), "2026-01-05T12:05", slip).runToShow)
        assertNull(stats(habit("2026-01-01"), "2026-01-06T11:59", slip).runToShow)
        assertEquals(24.hours, stats(habit("2026-01-01"), "2026-01-06T12:00", slip).runToShow)
        // On the first day nothing was lost, so the hours are worth showing.
        assertEquals(5.hours, stats(habit("2026-01-01"), "2026-01-01T05:00").runToShow)
    }

    @Test
    fun lastWeekShowsEachDayOnce() {
        val slip = event(Use, "2026-01-05T12:00")
        val week = lastWeek(habit("2026-01-03"), listOf(slip), at("2026-01-07T09:00"), TimeZone.of(NEW_YORK))
        assertEquals(
            listOf(DayMark.NotStarted, DayMark.NotStarted, DayMark.WithoutUse, DayMark.WithoutUse, DayMark.Used, DayMark.WithoutUse, DayMark.Today),
            week.map { it.second },
        )
        assertEquals(DayMark.Used, lastWeek(habit("2026-01-03"), listOf(slip), at("2026-01-05T13:00"), TimeZone.of(NEW_YORK)).last().second)
    }

    @Test
    fun currentRunStartsAtTheLastUse() {
        val s = stats(habit("2026-01-01"), "2026-01-05T12:30", event(Use, "2026-01-05T10:00"), event(Use, "2026-01-02T10:00"))
        assertEquals(150.minutes, s.currentRun)
    }

    @Test
    fun aUseFromAFastClockNeverMakesTheRunNegative() {
        assertEquals(Duration.ZERO, stats(habit("2026-01-01"), "2026-01-05T12:00", event(Use, "2026-01-09T10:00")).currentRun)
    }

    @Test
    fun savingsSubtractLoggedUseAndNeverGoBelowZero() {
        val h = habit("2026-01-01")
        assertEquals(Savings.Saved(7_500_000, "USD"), stats(h, "2026-01-02T12:00").savings)
        assertEquals(Savings.Saved(6_000_000, "USD"), stats(h, "2026-01-02T12:00", event(Use, "2026-01-01T10:00", quantity = 3.0)).savings)
        assertEquals(Savings.Saved(0, "USD"), stats(h, "2026-01-02T12:00", event(Use, "2026-01-01T10:00", quantity = 99.0)).savings)
    }

    @Test
    fun skippedCostIsUnknownRatherThanZero() {
        assertEquals(Savings.Unknown, stats(habit("2026-01-01", cost = null), "2026-01-05T12:00").savings)
        assertEquals(Savings.Unknown, stats(habit("2026-01-01", perDay = null), "2026-01-05T12:00").savings)
    }

    @Test
    fun cutDownComparesCompletedDaysWithTheUsualAmount() {
        val uses = arrayOf(
            event(Use, "2026-01-01T10:00", quantity = 4.0),
            event(Use, "2026-01-02T10:00", quantity = 3.0),
            event(Use, "2026-01-04T10:00", quantity = 2.0),
        )
        val s = stats(habit("2026-01-01", Goal.CutDown), "2026-01-04T12:00", *uses)
        assertEquals(CutDownProgress(used = 7.0, usual = 30.0, usedToday = 2.0), s.cutDown)
        // Only 3 January had no use at all.
        assertEquals(DayCount(1, 3), s.days)
        assertNull(stats(habit("2026-01-01"), "2026-01-04T12:00", *uses).cutDown)
    }

    @Test
    fun aZeroAmountIsNotAUse() {
        assertEquals(DayCount(4, 4), stats(habit("2026-01-01"), "2026-01-05T12:00", event(Use, "2026-01-02T10:00", quantity = 0.0)).days)
    }

    @Test
    fun otherHabitsAreIgnored() {
        assertEquals(DayCount(4, 4), stats(habit("2026-01-01"), "2026-01-05T12:00", event(Use, "2026-01-02T10:00", habitId = "x")).days)
    }
}
