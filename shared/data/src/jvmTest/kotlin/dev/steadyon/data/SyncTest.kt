package dev.steadyon.data

import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class SyncTest : SyncTestBase() {
    @Test
    fun oneTapCrossesExactlyOnceAndShowsImmediately() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        assertEquals(9, watch.view().days)

        watch.engine.startCraving()
        watch.engine.passed()
        assertEquals(1, watch.view().cravingsPassed)
        assertTrue(watch.view().waitingToSync)

        settle(phone, watch)
        assertEquals(1, phone.stats().cravingsPassed)
        assertEquals(1, watch.view().cravingsPassed)
        assertTrue(!watch.view().waitingToSync)
    }

    @Test
    fun duplicatesAndReversedOrderChangeNothing() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.startCraving()
        watch.engine.passed()
        val slip = assertNotNull(watch.engine.slipped())
        watch.engine.undo(slip)
        (watch.toPhone + watch.toPhone).reversed().forEach { phone.receive(it) }
        assertEquals(4, phone.dao.events(phone.repo.habit.first()!!.id).size)
        assertEquals(listOf(EventKind.Craving), dev.steadyon.domain.effectiveEvents(phone.events()).map { it.kind })
    }

    @Test
    fun nothingIsSentOrConfirmedWhenSavingFails() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.storage.failNextSave = true
        assertFailsWith<IllegalStateException> { watch.engine.slipped() }
        assertEquals(emptyList(), watch.toPhone)
        assertEquals(emptyList(), watch.outbox)
    }

    @Test
    fun tapsAndTheTimerSurviveAWatchRestartWhileOffline() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.connected = false
        val session = assertNotNull(watch.engine.startCraving())
        clock.now += 1.minutes
        watch.restart()
        assertEquals(session, watch.engine.state.value.session)
        watch.engine.passed()
        watch.restart()
        assertEquals(1, watch.view().cravingsPassed)

        clock.now += 3.days
        assertEquals(12, watch.view().days)
        watch.connected = true
        settle(phone, watch)
        assertEquals(1, phone.stats().cravingsPassed)
    }

    @Test
    fun aDoubleTapLogsOneUse() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.startCraving()
        val slip = assertNotNull(watch.engine.usedDuringCraving())
        assertNull(watch.engine.usedDuringCraving())
        settle(phone, watch)
        assertEquals(1, phone.events().count { it.kind == EventKind.Use })

        watch.engine.undo(slip)
        settle(phone, watch)
        assertEquals(listOf(EventKind.Craving), dev.steadyon.domain.effectiveEvents(phone.events()).map { it.kind })
        assertNull(dev.steadyon.domain.effectiveEvents(phone.events()).single().outcome)
    }

    @Test
    fun aLostConfirmationIsRepaired() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.slipped()
        phone.receive(watch.toPhone.removeAt(0))
        phone.publishTo(watch)
        watch.toWatch.clear()
        phone.restart()
        watch.restart()
        assertEquals(1, watch.outbox.size)
        settle(phone, watch)
        assertEquals(0, watch.outbox.size)
        assertEquals(1, phone.events().size)
    }

    @Test
    fun aRepeatedEventStillProducesANewRevision() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.slipped()
        val text = watch.toPhone.single()
        phone.receive(text)
        val first = phone.repo.snapshot()
        assertEquals(first.revision, phone.repo.snapshot().revision)
        phone.receive(text)
        assertTrue(phone.repo.snapshot().revision > first.revision)
    }

    @Test
    fun anOldSnapshotNeverReplacesANewerOne() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        phone.publishTo(watch)
        val old = watch.toWatch.removeAt(0)
        watch.receive(old)
        watch.engine.startCraving()
        watch.engine.passed()
        settle(phone, watch)
        watch.receive(old)
        assertEquals(1, watch.view().cravingsPassed)
    }

    @Test
    fun moreQueuedEventsThanTheConfirmationListStillClear() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        repeat(450) { watch.engine.usedMedication() }
        repeat(3) { settle(phone, watch) }
        assertEquals(0, watch.outbox.size)
        assertEquals(450, phone.events().size)
    }

    @Test
    fun aReinstalledWatchGetsTheCurrentState() = runBlocking {
        val phone = readyPhone()
        val old = TestWatch(clock)
        settle(phone, old)
        old.engine.slipped()
        settle(phone, old)
        val new = TestWatch(clock)
        assertTrue(!new.view().configured)
        assertNull(new.engine.slipped())
        settle(phone, new)
        assertTrue(new.view().configured)
        assertTrue(new.engine.state.value.watchId != old.engine.state.value.watchId)
    }

    @Test
    fun aReinstalledPhoneHoldsOldEventsUntilThePersonChooses() = runBlocking {
        for (add in listOf(true, false)) {
            val before = readyPhone()
            val watch = TestWatch(clock)
            settle(before, watch)
            watch.engine.slipped()
            watch.toPhone.clear()

            val after = readyPhone()
            settle(after, watch)
            assertEquals(emptyList(), after.events())
            assertEquals(1, after.repo.heldCount.first())
            assertEquals(0, watch.outbox.size)

            if (add) after.repo.addHeldEvents() else after.repo.discardHeldEvents()
            assertEquals(if (add) 1 else 0, after.events().size)
            assertEquals(0, after.repo.heldCount.first())
        }
    }

    @Test
    fun lateEventsFollowTheEarlierChoice() = runBlocking {
        val before = readyPhone()
        val watch = TestWatch(clock)
        settle(before, watch)
        val slip = assertNotNull(watch.engine.slipped())
        watch.engine.undo(slip)
        val (use, undo) = watch.toPhone.toList()

        val adding = readyPhone()
        assertEquals(ReceiveResult.Held, adding.receive(use))
        adding.repo.addHeldEvents()
        assertEquals(ReceiveResult.Stored, adding.receive(undo))
        assertEquals(emptyList(), dev.steadyon.domain.effectiveEvents(adding.events()))

        val refusing = readyPhone()
        refusing.receive(use)
        refusing.repo.discardHeldEvents()
        assertEquals(ReceiveResult.Erased, refusing.receive(undo))
    }

    @Test
    fun deletingEverythingErasesTheWatchAndRefusesItsOldEvents() = runBlocking {
        val phone = readyPhone()
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.connected = false
        watch.engine.slipped()
        watch.engine.startCraving()
        phone.repo.deleteEverything()
        phone.repo.saveHabit(testHabit(quit = "2026-01-09"))

        watch.connected = true
        settle(phone, watch)
        assertEquals(emptyList(), phone.events())
        assertEquals(0, phone.repo.heldCount.first())
        assertEquals(emptyList(), watch.outbox)
        assertNull(watch.engine.state.value.session)
        assertEquals(1, watch.view().days)
    }

    @Test
    fun deletedTextIsGoneFromTheDatabaseFiles() = runBlocking {
        val phone = readyPhone()
        val habit = phone.repo.habit.first()!!
        val secret = "zq-private-note-zq"
        val device = TestDevice(clock)
        phone.repo.log(List(50) { Event(device.newId(), habit.id, EventKind.Craving, clock.now, ZONE, "phone", note = "$secret $it") })
        fun found() = folder.listFiles()!!.any { String(it.readBytes(), Charsets.ISO_8859_1).contains(secret) }
        assertTrue(found())
        phone.repo.deleteEverything()
        assertTrue(!found())
    }
}
