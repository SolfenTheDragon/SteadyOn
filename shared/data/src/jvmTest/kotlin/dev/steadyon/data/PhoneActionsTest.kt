package dev.steadyon.data

import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.DayCount
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.effectiveEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class PhoneActionsTest : SyncTestBase() {
    @Test
    fun theTimerSurvivesARestartAndADoubleTapIsOneCraving() = runBlocking {
        val phone = readyPhone()
        phone.repo.startCraving()
        val session = assertNotNull(phone.repo.session.first())
        assertEquals((clock.now + 3.minutes).toEpochMilliseconds(), session.endsAtMs)
        clock.now += 1.minutes
        phone.restart()
        phone.repo.startCraving()
        assertEquals(session, phone.repo.session.first())
        assertEquals(1, phone.events().size)
    }

    @Test
    fun stillHereThenPassedCountsOneCravingWithDetails() = runBlocking {
        val phone = readyPhone()
        phone.repo.startCraving()
        clock.now += 3.minutes
        phone.repo.stillHere()
        clock.now += 3.minutes
        val id = assertNotNull(phone.repo.passed())
        assertNull(phone.repo.passed())
        assertNull(phone.repo.session.first())
        phone.repo.correct(id, trigger = "coffee", strength = 4)
        val craving = effectiveEvents(phone.events()).single()
        assertEquals(CravingOutcome.Passed, craving.outcome)
        assertEquals("coffee" to 4, craving.trigger to craving.strength)
        assertEquals(1, phone.stats().cravingsPassed)
    }

    @Test
    fun aSlipKeepsTheOtherDaysAndCanBeUndone() = runBlocking {
        val phone = readyPhone()
        phone.repo.startCraving()
        val slip = assertNotNull(phone.repo.usedDuringCraving())
        assertNull(phone.repo.usedDuringCraving())
        clock.now += 1.days
        assertEquals(DayCount(9, 10), phone.stats().days)
        phone.repo.delete(slip)
        assertEquals(DayCount(10, 10), phone.stats().days)
        assertEquals(5, phone.events().size)
    }

    @Test
    fun movingASlipToAnotherDayMovesTheDay() = runBlocking {
        val phone = readyPhone()
        val slip = assertNotNull(phone.repo.logNow(EventKind.Use))
        assertEquals(DayCount(9, 9), phone.stats().days)
        phone.repo.correct(slip.id, occurredAt = clock.now - 2.days)
        assertEquals(DayCount(8, 9), phone.stats().days)
    }

    @Test
    fun answeringAnAlertResetsTheIgnoredCount() = runBlocking {
        val phone = readyPhone()
        val alert = dev.steadyon.domain.Alert(
            "a", "h", kotlinx.datetime.LocalTime(9, 30), setOf(kotlinx.datetime.DayOfWeek.MONDAY), true,
        )
        phone.repo.saveAlert(alert)
        repeat(3) { phone.repo.alertIgnored("a") }
        assertEquals(true, phone.repo.alerts.first().single().shouldAskToChange)
        phone.repo.alertAnswered("a")
        assertEquals(alert, phone.repo.alerts.first().single())
    }
}
