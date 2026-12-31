package dev.steadyon.data

import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.effectiveEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The trigger question and undo on the watch, through to the phone's own history. */
class WatchAnswersTest : SyncTestBase() {
    @Test
    fun theTriggerOfAPassedCravingReachesThePhone() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.connected = false
        watch.engine.startCraving()
        val log = assertNotNull(watch.engine.passed())
        watch.engine.nameTrigger(log, "coffee")
        assertEquals(1, watch.view().cravingsPassed)
        watch.connected = true
        settle(phone, watch)
        val craving = effectiveEvents(phone.events()).single()
        assertEquals("coffee" to CravingOutcome.Passed, craving.trigger to craving.outcome)
        assertEquals(listOf("coffee"), watch.view().triggers)
    }

    @Test
    fun theTriggerOfASlipDuringACravingGoesToTheSlip() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.startCraving()
        val log = assertNotNull(watch.engine.usedDuringCraving())
        assertNull(watch.engine.usedDuringCraving())
        watch.engine.nameTrigger(log, "stress")
        settle(phone, watch)
        val events = effectiveEvents(phone.events()).associateBy { it.kind }
        assertEquals("stress", events[EventKind.Use]?.trigger)
        assertNull(events[EventKind.Craving]?.trigger)
    }

    @Test
    fun aCravingOpenedByAccidentAndAMedicationCanBeUndone() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.startCraving()
        watch.engine.stillHere()
        val craving = assertNotNull(watch.engine.stopTimer())
        val medication = assertNotNull(watch.engine.usedMedication())
        settle(phone, watch)
        assertEquals(2, effectiveEvents(phone.events()).size)
        watch.engine.undo(craving)
        watch.engine.undo(medication)
        settle(phone, watch)
        assertEquals(emptyList(), effectiveEvents(phone.events()))
    }

    @Test
    fun theWatchGetsTheWholePlan() = runBlocking {
        val phone = readyPhone()
        phone.repo.savePlan(PlanRow("p", assertNotNull(phone.repo.habit.first()).id, "coffee", "take a short walk", 0))
        val watch = TestWatch(clock)
        settle(phone, watch)
        assertEquals("coffee" to "take a short walk", watch.view().planTrigger to watch.view().planPrompt)
        assertNull(watch.view().usedToday)
    }
}
