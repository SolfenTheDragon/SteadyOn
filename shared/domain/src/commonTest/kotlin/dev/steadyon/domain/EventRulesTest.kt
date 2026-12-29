package dev.steadyon.domain

import dev.steadyon.domain.EventKind.Correction
import dev.steadyon.domain.EventKind.Craving
import dev.steadyon.domain.EventKind.Deletion
import dev.steadyon.domain.EventKind.Use
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class EventRulesTest {
    private val craving = event(Craving, "2026-01-02T10:00", id = "c", note = "work", trigger = "coffee")

    @Test
    fun aCorrectionChangesOnlyWhatItContains() {
        val passed = event(Correction, "2026-01-02T10:03", target = "c", outcome = CravingOutcome.Passed)
        val result = effectiveEvents(listOf(craving, passed)).single()
        assertEquals(craving.copy(outcome = CravingOutcome.Passed), result)
    }

    @Test
    fun anEmptyTextClearsTheField() {
        val clear = event(Correction, "2026-01-02T10:03", target = "c", note = "")
        val result = effectiveEvents(listOf(craving, clear)).single()
        assertNull(result.note)
        assertEquals("coffee", result.trigger)
    }

    @Test
    fun theLatestCorrectionWinsAndTiesGoToTheHigherId() {
        val a = event(Correction, "2026-01-02T11:00", id = "a", target = "c", note = "first")
        val b = event(Correction, "2026-01-02T11:00", id = "b", target = "c", note = "second")
        assertEquals("second", effectiveEvents(listOf(b, craving, a)).single().note)
    }

    @Test
    fun movingAnEventChangesItsDay() {
        val use = event(Use, "2026-01-03T00:10", id = "u")
        val move = event(Correction, "2026-01-03T09:00", target = "u", movedTo = "2026-01-02T23:50")
        assertEquals("2026-01-02", effectiveEvents(listOf(use, move)).single().localDate.toString())
    }

    @Test
    fun aDeletionBeatsALaterCorrection() {
        val delete = event(Deletion, "2026-01-02T11:00", target = "c")
        val late = event(Correction, "2026-01-02T12:00", target = "c", note = "back")
        assertEquals(emptyList(), effectiveEvents(listOf(craving, delete, late)))
    }

    @Test
    fun deletingACorrectionUndoesJustThatCorrection() {
        val used = event(Correction, "2026-01-02T10:03", id = "k", target = "c", outcome = CravingOutcome.Used)
        val undo = event(Deletion, "2026-01-02T10:04", target = "k")
        assertEquals(listOf(craving), effectiveEvents(listOf(craving, used, undo)))
    }

    @Test
    fun aMissingTargetIsHarmlessUntilItArrives() {
        val delete = event(Deletion, "2026-01-02T11:00", target = "c")
        assertEquals(emptyList(), effectiveEvents(listOf(delete)))
        assertEquals(emptyList(), effectiveEvents(listOf(delete, craving)))
    }

    @Test
    fun anotherHabitCannotChangeAnEvent() {
        val delete = event(Deletion, "2026-01-02T11:00", target = "c", habitId = "x")
        assertEquals(listOf(craving), effectiveEvents(listOf(craving, delete)))
    }

    @Test
    fun undoingASlipRestoresTheDay() {
        val slip = event(Use, "2026-01-02T10:00", id = "s")
        val undo = event(Deletion, "2026-01-02T10:01", target = "s")
        assertEquals(DayCount(4, 4), stats(habit("2026-01-01"), "2026-01-05T12:00", slip, undo).days)
    }

    @Test
    fun orderAndRepeatsNeverChangeTheResult() = runTest {
        val histories = arbitrary { rs ->
            val r = rs.random
            val events = mutableListOf<Event>()
            repeat(r.nextInt(1, 30)) { i ->
                val kind = EventKind.entries[r.nextInt(EventKind.entries.size)]
                events += Event(
                    id = "id$i", habitId = if (r.nextInt(10) == 0) "x" else "h", kind = kind,
                    // Few distinct minutes, so ties are common.
                    occurredAt = Instant.parse("2026-01-02T10:00:00Z") + (r.nextInt(6) * 700).minutes,
                    zoneId = listOf("UTC", NEW_YORK, "Pacific/Auckland")[r.nextInt(3)], source = "t",
                    quantity = if (r.nextBoolean()) r.nextInt(4).toDouble() else null,
                    note = listOf(null, "", "n$i")[r.nextInt(3)],
                    outcome = if (r.nextBoolean()) CravingOutcome.entries[r.nextInt(3)] else null,
                    targetId = if (kind.refersToAnother) "id${r.nextInt(30)}" else null,
                )
            }
            events.toList()
        }
        val now = Instant.parse("2026-01-09T10:00:00Z")
        checkAll(500, histories, Arb.int()) { events, seed ->
            val random = kotlin.random.Random(seed)
            val shuffled = (events + events.filter { random.nextBoolean() }).shuffled(random)
            assertEquals(effectiveEvents(events), effectiveEvents(shuffled))
            val h = habit("2026-01-02")
            assertEquals(calculateStats(h, events, now, TimeZone.UTC), calculateStats(h, shuffled, now, TimeZone.UTC))
        }
    }
}
