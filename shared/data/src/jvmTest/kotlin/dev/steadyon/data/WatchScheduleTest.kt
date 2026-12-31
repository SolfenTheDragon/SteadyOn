package dev.steadyon.data

import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.FreeTime
import dev.steadyon.domain.Goal
import dev.steadyon.domain.WakingHours
import dev.steadyon.domain.scheduleToday
import dev.steadyon.protocol.nextFits
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Daily numbers on the watch, sent through the real database and the real message text. */
class WatchScheduleTest : SyncTestBase() {
    private val zone = TimeZone.of(ZONE)
    private fun day(day: Int) = LocalDate(2026, 1, day)

    private suspend fun scheduled(goal: Goal, hours: WakingHours = WakingHours()): TestPhone {
        val phone = readyPhone()
        val habit = assertNotNull(phone.repo.habit.first()).copy(goal = goal, quitDate = day(24))
        phone.repo.saveSchedule(habit, day(10), listOf(DailyLimit(day(10), 5), DailyLimit(day(17), 2)))
        phone.repo.saveScheduleSettings(ScheduleSettings(hours))
        return phone
    }

    /** The watch works alone for two weeks and must show what the phone would, across steps, midnights and the stop day. */
    @Test
    fun theWatchAloneAgreesWithThePhonesRules() = runBlocking {
        var shown = 0
        repeat(30) { seed ->
            val random = Random(seed)
            clock.now = TestClock().now
            val hours = if (seed % 2 == 0) WakingHours() else WakingHours(LocalTime(9, 30), LocalTime(1, 15))
            val goal = if (seed % 3 == 0) Goal.CutDown else Goal.Stop
            val phone = scheduled(goal, hours)
            val watch = TestWatch(clock)
            settle(phone, watch)
            repeat(80) {
                watch.connected = random.nextInt(3) == 0
                if (random.nextInt(3) > 0) {
                    val log = watch.engine.slipped()
                    if (random.nextInt(5) == 0) watch.engine.undo(assertNotNull(log))
                }
                if (watch.connected && random.nextBoolean()) settle(phone, watch)
                clock.now += random.nextInt(1, 480).minutes

                // Everything logged so far, whether the phone has it yet or not.
                val events = (phone.events() + watch.outbox.map { it.event }).distinctBy { it.id }
                val habit = assertNotNull(phone.repo.habit.first())
                val expected = scheduleToday(habit, phone.repo.limits.first(), events, clock.now, zone, hours)
                val view = watch.view()
                assertEquals(expected?.limit, view.limit, "seed $seed")
                if (expected != null) assertEquals(expected.used, view.usedToday, "seed $seed")
                assertEquals(expected?.nextFits, view.nextFits(clock.now, zone), "seed $seed at ${clock.now}")
                if (expected?.nextFits != null) shown++
                if (goal == Goal.Stop && clock.now.toLocalDateTime(zone).date >= habit.quitDate!!) assertNull(view.usedToday)
            }
        }
        assertTrue(shown > 100, "The next time was compared only $shown times")
    }

    @Test
    fun turningOffTheNextTimeKeepsTheNumber() = runBlocking {
        val phone = scheduled(Goal.CutDown)
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.slipped()
        assertNotNull(watch.view().nextFits(clock.now, zone))
        phone.repo.saveScheduleSettings(ScheduleSettings(showNext = false))
        settle(phone, watch)
        assertEquals(5, watch.view().limit)
        assertEquals(1.0, watch.view().usedToday)
        assertNull(watch.view().nextFits(clock.now, zone))
    }

    /** The watch doesn't know smoke-free times, and would otherwise name a time inside one. */
    @Test
    fun withSmokeFreeTimesTheWatchShowsOnlyTheNumber() = runBlocking {
        val phone = scheduled(Goal.CutDown)
        val watch = TestWatch(clock)
        settle(phone, watch)
        watch.engine.slipped()
        assertNotNull(watch.view().nextFits(clock.now, zone))
        phone.repo.saveScheduleSettings(ScheduleSettings(freeTimes = listOf(FreeTime(LocalTime(7, 0), LocalTime(10, 0)))))
        settle(phone, watch)
        assertEquals(5, watch.view().limit)
        assertEquals(1.0, watch.view().usedToday)
        assertNull(watch.view().nextFits(clock.now, zone))
    }

    @Test
    fun endingTheScheduleRemovesTheNumberFromTheWatch() = runBlocking {
        val phone = scheduled(Goal.CutDown)
        val watch = TestWatch(clock)
        settle(phone, watch)
        phone.repo.saveSchedule(assertNotNull(phone.repo.habit.first()), day(10), listOf(DailyLimit(day(10), null)))
        settle(phone, watch)
        assertNull(watch.view().limit)
        assertEquals(0.0, watch.view().usedToday)
    }
}
