package dev.steadyon.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class WinsTest {
    private fun wins(habit: Habit, now: String, vararg events: Event) = wins(habit, events.toList(), at(now), TimeZone.of(NEW_YORK))

    private fun win(kind: WinKind, count: Int, on: String) = Win(kind, count, LocalDate.parse(on))

    private val slip = event(EventKind.Use, "2026-01-03T10:00")

    @Test
    fun daysAreMarkedOnceTheyAreOver() {
        assertEquals(emptyList(), wins(habit("2026-01-01"), "2026-01-01T23:59"))
        assertEquals(listOf(win(WinKind.DaysWithout, 1, "2026-01-01")), wins(habit("2026-01-01"), "2026-01-02T00:00"))
    }

    @Test
    fun aSlipDelaysTheNextWinButTakesNoneAway() {
        val before = wins(habit("2026-01-01"), "2026-01-03T09:00")
        assertEquals(listOf(2, 1), before.map { it.count })
        assertEquals(before, wins(habit("2026-01-01"), "2026-01-04T09:00", slip))
        assertEquals(win(WinKind.DaysWithout, 3, "2026-01-04"), wins(habit("2026-01-01"), "2026-01-05T09:00", slip).first())
    }

    @Test
    fun undoingASlipGivesItsDayBack() {
        val undone = event(EventKind.Deletion, "2026-01-03T10:01", target = slip.id)
        assertEquals(3, wins(habit("2026-01-01"), "2026-01-04T09:00", slip, undone).first().count)
    }

    @Test
    fun cuttingDownCountsDaysBelowTheUsualAmount() {
        val h = habit("2026-01-01", Goal.CutDown, perDay = 10.0)
        val events = arrayOf(event(EventKind.Use, "2026-01-01T10:00", quantity = 9.0), event(EventKind.Use, "2026-01-02T10:00", quantity = 10.0))
        assertEquals(listOf(win(WinKind.DaysUnderUsual, 1, "2026-01-01")), wins(h, "2026-01-03T09:00", *events))
    }

    @Test
    fun cuttingDownWithoutAUsualAmountCountsDaysWithoutUse() {
        val h = habit("2026-01-01", Goal.CutDown, perDay = null)
        assertEquals(WinKind.DaysWithout, wins(h, "2026-01-02T09:00").single().kind)
    }

    @Test
    fun onlyPassedCravingsCountAndPracticeCountsToo() {
        val passed = (1..5).map { event(EventKind.Craving, "2026-01-0${it}T10:00", outcome = CravingOutcome.Passed) }
        val other = event(EventKind.Craving, "2026-01-01T11:00", outcome = CravingOutcome.Used)
        assertEquals(
            listOf(win(WinKind.CravingsPassed, 5, "2026-01-05"), win(WinKind.CravingsPassed, 1, "2026-01-01")),
            wins(habit(null), "2026-01-06T09:00", other, *passed.toTypedArray()),
        )
    }

    @Test
    fun theLargestOfOneDayComesFirst() {
        val passed = Array(5) { event(EventKind.Craving, "2026-01-01T10:0$it", outcome = CravingOutcome.Passed) }
        assertEquals(listOf(5, 1), wins(habit(null), "2026-01-01T12:00", *passed).map { it.count })
    }

    @Test
    fun afterAYearEveryYearCounts() {
        assertEquals(listOf(1, 7, 365, 730, 1095), listOf(0, 5, 364, 365, 800).map(::nextDayStep))
        assertEquals(730, wins(habit("2024-01-01"), "2026-01-03T09:00").first().count)
    }
}
