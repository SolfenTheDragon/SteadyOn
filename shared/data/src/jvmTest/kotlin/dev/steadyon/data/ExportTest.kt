package dev.steadyon.data

import dev.steadyon.domain.EventKind
import dev.steadyon.domain.effectiveEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private const val PASSPHRASE = "correct horse battery"

class ExportTest : SyncTestBase() {
    private suspend fun filledPhone() = readyPhone().also { phone ->
        val habitId = phone.repo.habit.first()!!.id
        phone.repo.startCraving()
        phone.repo.correct(assertNotNull(phone.repo.passed()), note = "zq-private-note ünï 🙂", trigger = "coffee")
        phone.repo.delete(listOf(assertNotNull(phone.repo.logNow(EventKind.Use))))
        phone.repo.savePlan(PlanRow("p", habitId, "coffee", "Take a walk", 0))
        phone.repo.saveReason(ReasonRow("r", habitId, "My kids", 0))
    }

    @Test
    fun aFreshPhoneGetsEverythingBack() = runBlocking {
        val old = filledPhone()
        val file = old.repo.export(PASSPHRASE)
        val new = phone()
        assertEquals(ImportResult.Imported(old.events().size), new.repo.import(file, PASSPHRASE))
        assertEquals(old.repo.habit.first(), new.repo.habit.first())
        assertEquals(old.events().toSet(), new.events().toSet())
        assertEquals(old.repo.plans.first(), new.repo.plans.first())
        assertEquals(old.repo.reasons.first(), new.repo.reasons.first())
        assertEquals(old.stats(), new.stats())
    }

    @Test
    fun repeatedImportAddsNothing() = runBlocking {
        val phone = filledPhone()
        val file = phone.repo.export(PASSPHRASE)
        val before = phone.events().toSet()
        repeat(2) { assertEquals(ImportResult.Imported(0), phone.repo.import(file, PASSPHRASE)) }
        assertEquals(before, phone.events().toSet())
    }

    @Test
    fun importMergesIntoExistingHistory() = runBlocking {
        val file = filledPhone().repo.export(PASSPHRASE)
        val phone = readyPhone()
        val habit = phone.repo.habit.first()
        phone.repo.logNow(EventKind.Medication)
        phone.repo.import(file, PASSPHRASE)
        assertEquals(habit, phone.repo.habit.first())
        assertEquals(listOf(EventKind.Craving, EventKind.Medication), effectiveEvents(phone.events()).map { it.kind }.sorted())
    }

    @Test
    fun aWrongPassphraseOrAnyChangedByteChangesNothing() = runBlocking {
        val file = filledPhone().repo.export(PASSPHRASE)
        val phone = readyPhone()
        val revision = phone.repo.snapshot().revision
        assertEquals(ImportResult.WrongPassphraseOrDamaged, phone.repo.import(file, "$PASSPHRASE "))
        // One byte in each part: passes, memory, salt, nonce, start and end of the ciphertext.
        for (index in listOf(12, 14, 20, 40, 57, file.size - 1)) {
            val damaged = file.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertEquals(ImportResult.WrongPassphraseOrDamaged, phone.repo.import(damaged, PASSPHRASE), "byte $index")
        }
        for (size in listOf(9, 30, 57, file.size - 1)) {
            assertEquals(ImportResult.WrongPassphraseOrDamaged, phone.repo.import(file.copyOf(size), PASSPHRASE), "size $size")
        }
        assertEquals(emptyList(), phone.events())
        assertEquals(revision, phone.repo.snapshot().revision)
    }

    @Test
    fun otherFilesAndNewerFilesAreNamedAsSuch() = runBlocking {
        val phone = readyPhone()
        assertEquals(ImportResult.NotAnExport, phone.repo.import(ByteArray(0), PASSPHRASE))
        assertEquals(ImportResult.NotAnExport, phone.repo.import("a holiday photo".encodeToByteArray(), PASSPHRASE))
        val newer = phone.repo.export(PASSPHRASE).also { it[8] = 2 }
        assertEquals(ImportResult.MadeByNewerApp, phone.repo.import(newer, PASSPHRASE))
    }

    @Test
    fun theFileShowsNoContentAndNeverRepeats() = runBlocking {
        val phone = filledPhone()
        val first = phone.repo.export(PASSPHRASE)
        assertTrue(!String(first, Charsets.UTF_8).contains("private-note"))
        assertTrue(!first.contentEquals(phone.repo.export(PASSPHRASE)))
        assertFailsWith<IllegalArgumentException> { phone.repo.export("short") }
        Unit
    }

    @Test
    fun importSettlesWatchEventsFromTheOldPhone() = runBlocking {
        val old = readyPhone()
        val watch = TestWatch(clock)
        settle(old, watch)
        val file = old.repo.export(PASSPHRASE)
        watch.engine.slipped()
        watch.toPhone.clear()

        val new = readyPhone()
        settle(new, watch)
        assertEquals(1, new.repo.heldCount.first())
        new.repo.import(file, PASSPHRASE)
        assertEquals(0, new.repo.heldCount.first())
        assertEquals(EventKind.Use, new.events().single().kind)
    }
}
