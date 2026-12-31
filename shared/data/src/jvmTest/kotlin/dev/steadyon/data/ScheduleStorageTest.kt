package dev.steadyon.data

import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.FreeKind
import dev.steadyon.domain.FreeTime
import dev.steadyon.domain.Growth
import dev.steadyon.domain.Wait
import dev.steadyon.domain.WakingHours
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

private const val SECRET = "correct horse battery"

class ScheduleStorageTest : SyncTestBase() {
    private fun step(day: Int, perDay: Int?) = DailyLimit(LocalDate(2026, 1, day), perDay)

    private suspend fun scheduled() = readyPhone().also {
        val habit = it.repo.habit.first()!!.copy(quitDate = LocalDate(2026, 1, 25))
        it.repo.saveSchedule(habit, LocalDate(2026, 1, 11), listOf(step(11, 8), step(18, 4)))
    }

    @Test
    fun aNewScheduleKeepsTheDaysAlreadyLived() = runBlocking {
        val phone = scheduled()
        val habit = phone.repo.habit.first()!!
        phone.repo.saveSchedule(habit, LocalDate(2026, 1, 14), listOf(step(14, 6)))
        assertEquals(listOf(step(11, 8), step(14, 6)), phone.repo.limits.first())
        phone.repo.saveSchedule(habit.copy(quitDate = null), LocalDate(2026, 1, 15), listOf(step(15, null)))
        assertEquals(listOf(step(11, 8), step(14, 6), step(15, null)), phone.repo.limits.first())
        assertEquals(null, phone.repo.habit.first()!!.quitDate)
        assertFailsWith<IllegalArgumentException> { phone.repo.saveSchedule(habit, LocalDate(2026, 1, 20), listOf(step(19, 5))) }
        assertEquals(3, phone.repo.limits.first().size)
    }

    @Test
    fun aCopyBringsTheScheduleToANewPhoneOnly() = runBlocking {
        val old = scheduled()
        val file = old.repo.export(SECRET)
        val new = phone()
        assertTrue(new.repo.import(file, SECRET) is ImportResult.Imported)
        assertEquals(old.repo.habit.first(), new.repo.habit.first())
        assertEquals(old.repo.limits.first(), new.repo.limits.first())
        // This phone's own settings win.
        val other = readyPhone()
        other.repo.import(file, SECRET)
        assertEquals(emptyList(), other.repo.limits.first())
    }

    @Test
    fun onlyACopyWithAScheduleNeedsTheNewerApp() = runBlocking {
        suspend fun version(phone: TestPhone) = (ExportFile.open(phone.repo.export(SECRET), SECRET) as OpenResult.Opened).content.version
        assertEquals(1, version(readyPhone()))
        assertEquals(2, version(scheduled()))
    }

    @Test
    fun deletingEverythingErasesTheSchedule() = runBlocking {
        val phone = scheduled()
        val id = phone.repo.habit.first()!!.id
        phone.repo.deleteEverything()
        assertEquals(emptyList(), phone.dao.limits(id))
    }

    private val freeTimes = listOf(FreeTime(LocalTime(7, 0), LocalTime(10, 0), Growth(LocalDate(2026, 1, 12), 15, 6)), FreeTime(LocalTime(22, 0), LocalTime(6, 30)))
    private val wait = Wait(30, Growth(LocalDate(2026, 1, 12), 5, 8))

    @Test
    fun aCopyBringsFreeTimesToANewPhoneOnly() = runBlocking {
        val old = readyPhone()
        val chosen = ScheduleSettings(WakingHours(LocalTime(6, 0)), freeTimes = freeTimes, wait = wait)
        old.repo.saveScheduleSettings(chosen)
        old.repo.saveSetting("theme", "dark")
        val file = old.repo.export(SECRET)
        assertEquals(2, (ExportFile.open(file, SECRET) as OpenResult.Opened).content.version)
        val new = phone()
        new.repo.import(file, SECRET)
        assertEquals(chosen, new.repo.scheduleSettings.first())
        assertEquals(null, new.repo.settings.first()["theme"])
        val other = readyPhone()
        other.repo.import(file, SECRET)
        assertEquals(ScheduleSettings(), other.repo.scheduleSettings.first())
    }

    @Test
    fun damagedFreeTimesAreLeftOut() = runBlocking {
        val phone = readyPhone()
        phone.repo.saveSetting("free_times", "420;600;Between;false,x,5,1500;20;Between;false,60;60;Between;false,1;2;Between;false;never,1;2;Never;false,1;2;Between;false;2026-01-12/0/12,1320;390;Between;false")
        assertEquals(listOf(FreeTime(LocalTime(7, 0), LocalTime(10, 0)), freeTimes[1]), phone.repo.scheduleSettings.first().freeTimes)
    }

    @Test
    fun aDamagedWaitIsLeftOutAndItCanBeTurnedOff() = runBlocking {
        val phone = readyPhone()
        for (text in listOf("x", "0", "5000", "30;never", "30;2026-01-12/5")) {
            phone.repo.saveSetting("wait_between", text)
            assertEquals(null, phone.repo.scheduleSettings.first().wait, text)
        }
        phone.repo.saveScheduleSettings(ScheduleSettings(wait = wait))
        assertEquals(wait, phone.repo.scheduleSettings.first().wait)
        phone.repo.saveScheduleSettings(ScheduleSettings())
        assertEquals(null, phone.repo.scheduleSettings.first().wait)
    }

    @Test
    fun timesBeforeBedMoveWithTheWakingHours() = runBlocking {
        val phone = readyPhone()
        val evening = FreeTime(LocalTime(21, 0), LocalTime(23, 0), kind = FreeKind.BeforeBed)
        phone.repo.saveScheduleSettings(ScheduleSettings(WakingHours(bed = LocalTime(0, 30)), freeTimes = listOf(evening)))
        assertEquals(listOf(evening.copy(from = LocalTime(22, 30), until = LocalTime(0, 30))), phone.repo.scheduleSettings.first().freeTimes)
    }

    @Test
    fun wakingHoursAndTheSwitchAreRemembered() = runBlocking {
        val phone = readyPhone()
        assertEquals(ScheduleSettings(), phone.repo.scheduleSettings.first())
        val chosen = ScheduleSettings(WakingHours(LocalTime(9, 30), LocalTime(1, 15)), showNext = false, freeTimes, wait)
        phone.repo.saveScheduleSettings(chosen)
        phone.restart()
        assertEquals(chosen, phone.repo.scheduleSettings.first())
    }
}
