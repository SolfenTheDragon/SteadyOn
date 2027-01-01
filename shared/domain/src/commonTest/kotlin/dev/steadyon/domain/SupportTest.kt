package dev.steadyon.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class SupportTest {
    private val days = (-7..14) + listOf(16, 42, 56)
    private fun card(stop: String?, today: String, goal: Goal = Goal.Stop) = cardDay(habit(stop, goal), LocalDate.parse(today), days)

    @Test
    fun aCardComesEachDayAroundTheStopDayAndNeverPilesUp() {
        assertNull(card("2026-01-20", "2026-01-12"))
        assertEquals(-7, card("2026-01-20", "2026-01-13"))
        assertEquals(0, card("2026-01-20", "2026-01-20"))
        assertEquals(14, card("2026-01-20", "2026-02-04"))
        assertEquals(16, card("2026-01-20", "2026-02-05"))
        assertEquals(56, card("2026-01-20", "2026-03-23"))
        assertNull(card("2026-01-20", "2026-03-24"))
    }

    @Test
    fun cuttingDownWithoutAStopDayHasNoCards() {
        assertNull(card("2026-01-10", "2026-01-12", Goal.CutDown))
        assertNull(card(null, "2026-01-12"))
    }

    private fun slip(stop: String?, vararg uses: String, goal: Goal = Goal.Stop) =
        slipYesterday(habit(stop, goal), uses.map { event(EventKind.Use, it) }, LocalDate(2026, 1, 12))

    @Test
    fun aSlipIsNamedOnTheDayAfterOnly() {
        assertEquals(at("2026-01-11T21:00"), slip("2026-01-02", "2026-01-11T09:00", "2026-01-11T21:00")?.occurredAt)
        assertNull(slip("2026-01-02", "2026-01-12T09:00"))
        assertNull(slip("2026-01-02", "2026-01-10T09:00"))
        // A second day in a row isn't repeated.
        assertNull(slip("2026-01-02", "2026-01-10T09:00", "2026-01-11T09:00"))
    }

    @Test
    fun usingBeforeTheStopDayOrWhileCuttingDownIsNoSlip() {
        assertNull(slip("2026-01-12", "2026-01-11T09:00"))
        assertNull(slip(null, "2026-01-11T09:00"))
        assertNull(slip("2026-01-02", "2026-01-11T09:00", goal = Goal.CutDown))
        // The day before the stop day doesn't count against the first slip after it.
        assertEquals(at("2026-01-11T09:00"), slip("2026-01-11", "2026-01-10T09:00", "2026-01-11T09:00")?.occurredAt)
    }

    @Test
    fun theUsualGapNeedsThreeDaysAndIgnoresNightsAndToday() {
        val two = listOf("2026-01-09", "2026-01-10").flatMap { listOf(event(EventKind.Use, "${it}T09:00"), event(EventKind.Use, "${it}T09:42"), event(EventKind.Use, "${it}T10:30")) }
        val today = LocalDate(2026, 1, 12)
        assertNull(usualGap(habit("2026-01-02"), two, today))
        assertNull(usualGap(habit("2026-01-02"), two + event(EventKind.Use, "2026-01-12T09:00") + event(EventKind.Use, "2026-01-12T09:10"), today))
        val three = two + event(EventKind.Use, "2026-01-11T09:00") + event(EventKind.Use, "2026-01-11T09:42")
        assertEquals(42, usualGap(habit("2026-01-02"), three, today))
        assertEquals(45, suggestedWait(42))
        assertEquals(45, suggestedWait(40))
        assertEquals(5, suggestedWait(0))
        assertEquals(240, suggestedWait(600))
    }

    @Test
    fun aCheckInIsSuggestedJustBeforeAClearlyHardHourButNotAtNight() {
        fun patterns(vararg hours: Pair<Int, Int>) = CravingPatterns(List(24) { hour -> hours.firstOrNull { it.first == hour }?.second ?: 0 }, emptyList())
        assertEquals(LocalTime(7, 45), patterns(8 to 4, 9 to 2, 20 to 3).timeToCheckIn())
        assertEquals(LocalTime(17, 45), patterns(18 to 8, 9 to 2).timeToCheckIn())
        assertNull(patterns(2 to 9, 9 to 2).timeToCheckIn())
        assertNull(patterns(8 to 5, 20 to 5).timeToCheckIn())
    }

    private val all = DayOfWeek.entries.toSet()

    @Test
    fun medicineRemindersAreNotCheckIns() {
        val medicine = Alert(MEDICINE_ALERT, "h", LocalTime(8, 0), all, enabled = true)
        val checkIn = Alert("a", "h", LocalTime(20, 0), all, enabled = true)
        assertFalse(listOf(medicine).covers(LocalTime(8, 0)))
        assertTrue(listOf(checkIn).covers(LocalTime(19, 0)))
        assertFalse(listOf(checkIn).covers(LocalTime(18, 45)))
        assertFalse(listOf(checkIn.copy(enabled = false)).covers(LocalTime(20, 0)))
        // "Not today" answers a check-in, so it doesn't silence medicine.
        val quiet = LocalDate(2026, 1, 12)
        val next = upcoming(listOf(medicine, checkIn), at("2026-01-12T07:00"), TimeZone.of(NEW_YORK), quiet, 3)
        assertEquals(listOf("medicine 2026-01-12", "medicine 2026-01-13", "a 2026-01-13"), next.map { (alert, on) -> "${alert.id} ${on.date}" })
    }
}
