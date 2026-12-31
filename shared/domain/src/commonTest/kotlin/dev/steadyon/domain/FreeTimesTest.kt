package dev.steadyon.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

class FreeTimesTest {
    private val zone = TimeZone.of(NEW_YORK)
    private val morning = FreeTime(LocalTime(7, 0), LocalTime(10, 0))
    private val night = FreeTime(LocalTime(22, 0), LocalTime(6, 30))

    private fun until(now: String, vararg times: FreeTime) = freeUntil(times.toList(), at(now, NEW_YORK), zone)

    @Test
    fun aFreeTimeRunsFromItsStartUntilJustBeforeItsEnd() {
        assertNull(until("2026-01-12T06:59", morning))
        assertEquals(at("2026-01-12T10:00", NEW_YORK), until("2026-01-12T07:00", morning))
        assertEquals(at("2026-01-12T10:00", NEW_YORK), until("2026-01-12T09:59", morning))
        assertNull(until("2026-01-12T10:00", morning))
        assertNull(until("2026-01-12T08:00"))
    }

    @Test
    fun itMayPassMidnightAndRunIntoAnother() {
        assertEquals(at("2026-01-13T06:30", NEW_YORK), until("2026-01-12T23:00", night))
        assertEquals(at("2026-01-12T06:30", NEW_YORK), until("2026-01-12T01:00", night))
        val early = FreeTime(LocalTime(6, 0), LocalTime(9, 0))
        assertEquals(at("2026-01-13T10:00", NEW_YORK), until("2026-01-12T23:00", morning, early, night))
        // Times that cover the whole day still give an answer.
        assertTrue(until("2026-01-12T12:00", FreeTime(LocalTime(0, 0), LocalTime(13, 0)), FreeTime(LocalTime(12, 0), LocalTime(1, 0)))!! > at("2026-01-12T12:00", NEW_YORK))
    }

    @Test
    fun aClockChangeMovesNeitherEnd() {
        assertEquals(at("2026-03-08T06:30", NEW_YORK), until("2026-03-08T01:00", night))
        assertEquals(at("2026-11-01T06:30", NEW_YORK), until("2026-11-01T00:30", night))
    }

    @Test
    fun itGrowsByHalfAnHourAWeekForTwelveWeeks() {
        val since = LocalDate(2026, 1, 1)
        val growing = morning.copy(growth = Growth(since))
        fun end(days: Int) = growing.untilOn(since.plus(days, DateTimeUnit.DAY))
        assertEquals(listOf(LocalTime(10, 0), LocalTime(10, 0), LocalTime(10, 30), LocalTime(11, 0)), listOf(-9, 6, 7, 14).map(::end))
        assertEquals(LocalTime(16, 0), end(84))
        assertEquals(LocalTime(16, 0), end(400))
        // One that is already long never grows to a full day, and never shrinks.
        assertEquals(16 * 60, FreeTime(LocalTime(0, 0), LocalTime(15, 0), Growth(since)).minutesOn(since.plus(100, DateTimeUnit.DAY)))
        assertEquals(18 * 60, FreeTime(LocalTime(0, 0), LocalTime(18, 0), Growth(since)).minutesOn(since.plus(100, DateTimeUnit.DAY)))
    }

    @Test
    fun theNextOneNeverFitsInsideAFreeTime() {
        val habit = habit("2026-01-29", perDay = 20.0)
        val limits = listOf(DailyLimit(LocalDate(2026, 1, 1), 16))
        fun next(vararg times: FreeTime) =
            scheduleToday(habit, limits, listOf(event(EventKind.Use, "2026-01-12T11:00")), at("2026-01-12T11:10", NEW_YORK), zone, WakingHours(), times.toList())!!.nextFits
        assertEquals(LocalTime(12, 0), next())
        assertEquals(LocalTime(12, 0), next(morning))
        assertEquals(LocalTime(13, 0), next(FreeTime(LocalTime(11, 30), LocalTime(13, 0))))
        assertNull(next(FreeTime(LocalTime(11, 30), LocalTime(23, 30))))
        assertNull(next(FreeTime(LocalTime(11, 30), LocalTime(7, 0))))
    }

    @Test
    fun theyEndWithTheStopDay() {
        val today = LocalDate(2026, 1, 12)
        assertTrue(usesFreeTimes(habit("2026-01-13"), today))
        assertFalse(usesFreeTimes(habit("2026-01-12"), today))
        assertTrue(usesFreeTimes(habit("2026-01-12").copy(goal = Goal.CutDown), today))
    }

    @Test
    fun theStepsCanBeChosen() {
        val since = LocalDate(2026, 1, 1)
        val growing = morning.copy(growth = Growth(since, 10, 3))
        assertEquals(listOf(190, 200, 210, 210), listOf(7, 14, 21, 28).map { growing.minutesOn(since.plus(it, DateTimeUnit.DAY)) })
        assertEquals(listOf(false, true), listOf(20, 21).map { growing.growth!!.isOver(since.plus(it, DateTimeUnit.DAY)) })
    }

    @Test
    fun timeBeforeBedStartsEarlierAndEndsAtBedtime() {
        val since = LocalDate(2026, 1, 5)
        val evening = FreeTime(LocalTime(21, 0), LocalTime(23, 0), Growth(since), FreeKind.BeforeBed)
        assertEquals(LocalTime(20, 30) to LocalTime(23, 0), LocalDate(2026, 1, 12).let { evening.fromOn(it) to evening.untilOn(it) })
        assertNull(until("2026-01-12T20:29", evening))
        assertEquals(at("2026-01-12T23:00", NEW_YORK), until("2026-01-12T20:30", evening))
        assertNull(until("2026-01-12T23:00", evening))
        // One that starts after midnight grows back into the evening before.
        val late = FreeTime(LocalTime(0, 15), LocalTime(2, 0), Growth(since), FreeKind.BeforeBed)
        assertNull(until("2026-01-12T23:44", late))
        assertEquals(at("2026-01-13T02:00", NEW_YORK), until("2026-01-12T23:45", late))
        assertEquals(at("2026-01-13T02:00", NEW_YORK), until("2026-01-13T01:00", late))
    }

    @Test
    fun onlyTimesThatFollowTheWakingHoursMoveWithThem() {
        val hours = WakingHours(LocalTime(9, 30), LocalTime(1, 0))
        assertEquals(morning, morning.movedTo(hours))
        fun moved(from: LocalTime, until: LocalTime, kind: FreeKind) = FreeTime(from, until, kind = kind).movedTo(hours).let { it.from to it.until }
        assertEquals(LocalTime(9, 30) to LocalTime(10, 0), moved(LocalTime(7, 0), LocalTime(7, 30), FreeKind.AfterWaking))
        assertEquals(LocalTime(23, 0) to LocalTime(1, 0), moved(LocalTime(21, 0), LocalTime(23, 0), FreeKind.BeforeBed))
    }

    @Test
    fun aWaitRunsFromTheNewestUseAndPastAFreeTime() {
        val habit = habit("2026-01-01").copy(goal = Goal.CutDown)
        val used = listOf(event(EventKind.Use, "2026-01-12T09:00"), event(EventKind.Use, "2026-01-12T11:00"), event(EventKind.Craving, "2026-01-12T11:20"))
        fun end(now: String, wait: Wait, vararg times: FreeTime) = waitUntil(wait, habit, used, times.toList(), at(now, NEW_YORK), zone)
        assertEquals(at("2026-01-12T11:30", NEW_YORK), end("2026-01-12T11:25", Wait(30)))
        assertNull(end("2026-01-12T11:30", Wait(30)))
        assertNull(end("2026-01-12T08:59", Wait(30)))
        // Two weeks of 5 more minutes each.
        assertEquals(at("2026-01-12T11:40", NEW_YORK), end("2026-01-12T11:25", Wait(30, Growth(LocalDate(2025, 12, 29), 5))))
        assertEquals(at("2026-01-12T13:00", NEW_YORK), end("2026-01-12T11:25", Wait(30), FreeTime(LocalTime(11, 30), LocalTime(13, 0))))
        assertNull(waitUntil(Wait(30), habit, emptyList(), emptyList(), at("2026-01-12T11:25", NEW_YORK), zone))
        assertEquals(12 * 60, Wait(700, Growth(LocalDate(2025, 1, 1), 60)).minutesOn(LocalDate(2026, 1, 12)))
    }
}
