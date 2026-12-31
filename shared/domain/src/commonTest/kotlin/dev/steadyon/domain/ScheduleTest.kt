package dev.steadyon.domain

import dev.steadyon.domain.EventKind.CheckIn
import dev.steadyon.domain.EventKind.Use
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

class ScheduleTest {
    private fun day(text: String) = LocalDate.parse(text)

    private val start = day("2026-01-01")

    private fun toStop(usual: Double, days: Int) = makeSchedule(usual, lastStepBeforeStopping(usual, usual), start, start.plus(days, DateTimeUnit.DAY))

    /** Twenty a day, four weeks, stopping on January 29. */
    private val limits = toStop(20.0, 28)
    private val stopping = habit("2026-01-29", perDay = 20.0)

    private fun today(now: String, vararg events: Event, habit: Habit = stopping, hours: WakingHours = WakingHours(), zone: String = NEW_YORK) =
        scheduleToday(habit, limits, events.toList(), at(now, zone), TimeZone.of(zone), hours)

    @Test
    fun theSuggestedScheduleMatchesTheResearch() {
        assertEquals(listOf(16, 12, 8, 5), limits.map { it.perDay })
        assertEquals(listOf("2026-01-01", "2026-01-08", "2026-01-15", "2026-01-22"), limits.map { it.from.toString() })
        assertEquals(listOf(12, 5), toStop(20.0, 14).map { it.perDay })
        assertEquals(listOf(8, 7, 6, 5, 3, 2), toStop(10.0, 42).map { it.perDay })
        assertEquals(listOf(4, 3, 2, 1), toStop(5.0, 28).map { it.perDay })
        assertEquals(listOf(17, 15, 12, 10), makeSchedule(20.0, 10.0, start, day("2026-01-29")).map { it.perDay })
    }

    @Test
    fun noScheduleRisesReachesZeroOrLeavesItsDates() {
        for (usual in 1..60) for (days in 1..200) {
            val steps = toStop(usual.toDouble(), days)
            val amounts = steps.map { assertNotNull(it.perDay) }
            assertEquals(start, steps.first().from)
            assertTrue(steps.last().from < start.plus(days, DateTimeUnit.DAY))
            assertTrue(amounts.all { it in 1..usual }, "$usual over $days days: $amounts")
            assertEquals(amounts.sortedDescending(), amounts)
            assertEquals(steps.map { it.from }.distinct().sorted(), steps.map { it.from })
        }
        assertEquals(emptyList(), toStop(20.0, 0))
        assertEquals(emptyList(), toStop(20.0, -3))
    }

    @Test
    fun aNewScheduleFromALowerNumberNeverGoesBackUp() {
        assertEquals(listOf(7, 6, 5, 5), makeSchedule(8.0, lastStepBeforeStopping(8.0, 20.0), start, day("2026-01-29")).map { it.perDay })
        assertEquals(listOf(3, 3), makeSchedule(3.0, lastStepBeforeStopping(3.0, 20.0), start, day("2026-01-15")).map { it.perDay })
    }

    @Test
    fun theNumberFollowsTheDateAndEndsOnTheStopDay() {
        assertNull(limitOn(stopping, limits, day("2025-12-31")))
        assertEquals(16, limitOn(stopping, limits, day("2026-01-07")))
        assertEquals(12, limitOn(stopping, limits, day("2026-01-08")))
        assertEquals(5, limitOn(stopping, limits, day("2026-01-28")))
        assertNull(limitOn(stopping, limits, day("2026-01-29")))
        // Only cutting down: the last number stays.
        assertEquals(5, limitOn(habit("2026-01-01", Goal.CutDown), limits, day("2027-01-01")))
        assertNull(limitOn(stopping.copy(unit = VAPE_UNIT), limits, day("2026-01-07")))
        assertNull(limitOn(stopping, limits + DailyLimit(day("2026-01-10"), null), day("2026-01-14")))
    }

    @Test
    fun stayingLongerMovesWhatIsAheadAndNothingBehind() {
        val (habit, moved) = stayLonger(stopping, limits, day("2026-01-10"))
        assertEquals(listOf("2026-01-01", "2026-01-08", "2026-01-22", "2026-01-29"), moved.map { it.from.toString() })
        assertEquals(day("2026-02-05"), habit.quitDate)
        val cutting = habit("2026-01-01", Goal.CutDown)
        assertEquals(cutting, stayLonger(cutting, limits, day("2026-01-10")).first)
    }

    @Test
    fun todayShowsTheCountAndWhenTheNextFits() {
        val one = event(Use, "2026-01-02T10:00")
        val first = assertNotNull(today("2026-01-02T10:05", one))
        assertEquals(16 to 1.0, first.limit to first.used)
        // 16 waking hours for 16 cigarettes.
        assertEquals(LocalTime(11, 0), first.nextFits)
        assertEquals(DailyLimit(day("2026-01-08"), 12), first.nextStep)
        // Once the time has come it disappears, so nothing on the screen says "now".
        assertNull(today("2026-01-02T11:00", one)!!.nextFits)
        assertNull(today("2026-01-02T09:00")!!.nextFits)
        assertNull(today("2026-01-02T22:30", event(Use, "2026-01-02T22:15"))!!.nextFits)
        assertNull(today("2026-01-02T10:05", one, event(Use, "2026-01-02T09:00", quantity = 15.0))!!.nextFits)
        assertNull(today("2026-01-29T10:05"))
    }

    @Test
    fun wakingHoursMayPassMidnight() {
        assertEquals(17 * 60, WakingHours(LocalTime(8, 0), LocalTime(1, 0)).minutes)
        val late = WakingHours(LocalTime(16, 0), LocalTime(8, 0))
        assertEquals(LocalTime(23, 0), today("2026-01-02T22:10", event(Use, "2026-01-02T22:00"), hours = late)!!.nextFits)
        assertNull(today("2026-01-02T23:40", event(Use, "2026-01-02T23:30"), hours = late)!!.nextFits)
    }

    @Test
    fun theCountFollowsDeletionsMidnightAndClockChanges() {
        val one = event(Use, "2026-01-02T23:50")
        assertEquals(1.0, today("2026-01-02T23:55", one)!!.used)
        assertEquals(0.0, today("2026-01-03T00:05", one)!!.used)
        assertEquals(0.0, today("2026-01-02T23:55", one, event(EventKind.Deletion, "2026-01-02T23:52", target = one.id))!!.used)
        val spring = habit("2026-01-01", Goal.CutDown)
        // Clocks go from 2:00 to 3:00 on March 8. 192 minutes after 1:30 is 5:42 by the clock.
        val night = WakingHours(LocalTime(0, 0), LocalTime(16, 0))
        assertEquals(LocalTime(5, 42), today("2026-03-08T01:40", event(Use, "2026-03-08T01:30"), habit = spring, hours = night)!!.nextFits)
    }

    @Test
    fun aForgottenDayIsAskedAboutAndNeverPraisedBeforeAnAnswer() {
        val events = mutableListOf(event(Use, "2026-01-01T10:00", quantity = 14.0))
        fun within(now: String) = wins(stopping, events, at(now), TimeZone.of(NEW_YORK), limits).filter { it.kind == WinKind.DaysWithinNumber }.map { it.count }
        assertEquals(listOf(1), within("2026-01-03T09:00"))
        assertEquals(day("2026-01-02"), dayToAskAbout(stopping, limits, events, day("2026-01-03")))
        events += event(CheckIn, "2026-01-02T12:00", quantity = 0.0)
        assertEquals(listOf(2, 1), within("2026-01-03T09:00"))
        assertNull(dayToAskAbout(stopping, limits, events, day("2026-01-03")))
        // An ordinary check-in is no answer.
        events += event(CheckIn, "2026-01-03T12:00")
        assertEquals(day("2026-01-03"), dayToAskAbout(stopping, limits, events, day("2026-01-04")))
        assertEquals(listOf(2, 1), within("2026-01-04T09:00"))
        // From the stop day on, nothing logged is the normal case.
        assertNull(dayToAskAbout(stopping, limits, events, day("2026-02-05")))
        assertNull(dayToAskAbout(habit("2026-01-01"), emptyList(), emptyList(), day("2026-01-10")))
    }

    @Test
    fun aForgottenDayIsNotUnderTheUsualAmountEither() {
        val h = habit("2026-01-01", Goal.CutDown, perDay = 10.0)
        fun count(vararg events: Event) = wins(h, events.toList(), at("2026-01-02T09:00"), TimeZone.of(NEW_YORK)).size
        assertEquals(0, count())
        assertEquals(1, count(event(CheckIn, "2026-01-01T12:00", quantity = 0.0)))
        assertEquals(day("2026-01-01"), dayToAskAbout(h, emptyList(), emptyList(), day("2026-01-02")))
    }

    @Test
    fun goingOverIsCountedOnlyForFinishedDays() {
        val over = (1..5).map { event(Use, "2026-01-0${it}T10:00", quantity = 17.0) }
        assertEquals(4, daysOver(stopping, limits, over, day("2026-01-05")))
        assertEquals(5, daysOver(stopping, limits, over, day("2026-01-06")))
        assertEquals(0, daysOver(stopping, limits, listOf(event(Use, "2026-01-01T10:00", quantity = 16.0)), day("2026-01-02")))
    }

    @Test
    fun daysWithinTheNumberAndSmokeFreeDaysAreSeparateTotals() {
        val events = (1..28).map { event(Use, "2026-01-${it.toString().padStart(2, '0')}T10:00", quantity = 5.0) }
        val all = wins(stopping, events, at("2026-01-31T09:00"), TimeZone.of(NEW_YORK), limits)
        assertEquals(21, all.first { it.kind == WinKind.DaysWithinNumber }.count)
        assertEquals(2, all.first { it.kind == WinKind.DaysWithout }.count)
    }

    @Test
    fun moneyCountsFromTheStartOfTheSchedule() {
        val used = event(Use, "2026-01-01T10:00", quantity = 16.0)
        fun saved(now: String, vararg events: Event) = calculateStats(stopping, events.toList(), at(now), TimeZone.of(NEW_YORK), limits)
        assertEquals(Savings.NotStarted, saved("2025-12-31T12:00").savings)
        // Four fewer than usual on the first day, at half a dollar each.
        assertEquals(Savings.Saved(2_000_000, "USD"), saved("2026-01-02T00:00", used).savings)
        assertNull(saved("2026-01-02T00:00", used).days)
        val later = saved("2026-01-30T00:00", used)
        assertEquals(DayCount(1, 1), later.days)
        assertEquals(Savings.Saved((29 * 20 - 16) * 500_000L, "USD"), later.savings)
        // Without a schedule nothing changes.
        assertEquals(Savings.NotStarted, stats(stopping, "2026-01-02T00:00", used).savings)
    }

    @Test
    fun aRestartedScheduleBeginsAfterTheOldOneEnded() {
        // Ending a schedule replaces every step from that day on.
        val ended = limits.filter { it.from < day("2026-01-10") } + DailyLimit(day("2026-01-10"), null)
        assertNull(scheduleStart(ended))
        assertEquals(day("2026-01-20"), scheduleStart(ended + DailyLimit(day("2026-01-20"), 10)))
    }

    @Test
    fun theUsualAmountCanComeFromTheLog() {
        val events = listOf(event(Use, "2026-01-01T10:00", quantity = 10.0), event(Use, "2026-01-02T10:00", quantity = 14.0))
        assertNull(loggedPerDay(stopping, events, day("2026-01-03")))
        val third = events + event(Use, "2026-01-04T10:00", quantity = 12.0)
        assertNull(loggedPerDay(stopping, third, day("2026-01-04")))
        assertEquals(12.0, loggedPerDay(stopping, third, day("2026-01-05")))
    }
}
