package dev.steadyon.protocol

import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.VAPE_UNIT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.datetime.LocalDate

class VapingTest {
    private val id = "00000000-0000-4000-8000-000000000001"
    private val today = LocalDate(2026, 1, 5)
    private fun snapshot(unit: String) = Snapshot(
        id, 1, snapshotHabit(Habit(id, "n", "smoking", Goal.Stop, unit, 1.0, 1, "EUR", today, "smoking"), emptyList(), today, null),
    )

    @Test
    fun theWatchLearnsAboutVapes() {
        val received = decodeMessage(encodeMessage(snapshot(VAPE_UNIT))) as Snapshot
        assertEquals(true, received.habit?.vaping)
    }

    @Test
    fun nothingNewIsSentForCigarettes() {
        val text = encodeMessage(snapshot("cigarette"))
        assertFalse("vaping" in text)
        assertEquals(false, (decodeMessage(text) as Snapshot).habit?.vaping)
    }
}
