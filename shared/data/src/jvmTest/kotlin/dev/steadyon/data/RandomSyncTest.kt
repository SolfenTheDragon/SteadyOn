package dev.steadyon.data

import dev.steadyon.domain.Event
import dev.steadyon.domain.calculateStats
import dev.steadyon.protocol.LogReceipt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone

class RandomSyncTest : SyncTestBase() {
    @Test
    fun anyMixOfLossRepeatsReorderingAndRestartsEndsInAgreement() = runBlocking {
        repeat(40) { seed ->
            val random = Random(seed)
            clock.now = TestClock().now
            val phone = readyPhone()
            val watches = List(1 + random.nextInt(2)) {
                TestWatch(clock, listOf(0.minutes, 7.minutes, (-26).hours, 400.days)[random.nextInt(4)])
            }
            settle(phone, *watches.toTypedArray())
            val logged = HashMap<String, Event>()
            var last: LogReceipt? = null

            repeat(80) {
                val watch = watches.random(random)
                when (random.nextInt(18)) {
                    0, 1 -> watch.engine.startCraving()
                    2 -> last = watch.engine.passed() ?: last
                    3 -> watch.engine.stillHere()
                    4 -> last = watch.engine.usedDuringCraving() ?: last
                    5 -> last = watch.engine.slipped()
                    6 -> last?.let { watch.engine.undo(it) }
                    7 -> last = watch.engine.usedMedication()
                    16 -> last?.let { watch.engine.nameTrigger(it, listOf("coffee", "stress", "my own").random(random)) }
                    17 -> last = watch.engine.stopTimer() ?: last
                    8, 9 -> watch.toPhone.randomOrNull(random)?.let { text ->
                        phone.receive(text)
                        if (random.nextBoolean()) watch.toPhone -= text
                    }
                    10 -> phone.publishTo(*watches.toTypedArray())
                    11, 12 -> watch.toWatch.randomOrNull(random)?.let { text ->
                        watch.receive(text)
                        if (random.nextBoolean()) watch.toWatch -= text
                    }
                    13 -> (if (random.nextBoolean()) watch.toPhone else watch.toWatch).clear()
                    14 -> if (random.nextInt(4) == 0) phone.restart() else watch.restart()
                    15 -> {
                        watch.connected = random.nextBoolean()
                        clock.now += random.nextInt(1, 900).minutes
                    }
                }
                watches.forEach { w -> w.outbox.forEach { logged[it.event.id] = it.event } }
            }

            watches.forEach { it.connected = true }
            repeat(2) { settle(phone, *watches.toTypedArray()) }

            assertEquals(logged, phone.events().associateBy { it.id }, "seed $seed")
            val habit = phone.repo.habit.first()!!
            val expected = calculateStats(habit, logged.values, clock.now, TimeZone.of(ZONE))
            assertEquals(expected, phone.stats(), "seed $seed")
            watches.forEach {
                assertEquals(emptyList(), it.outbox, "seed $seed")
                assertEquals(expected.days!!.withoutUse, it.view().days, "seed $seed")
                assertEquals(expected.cravingsPassed, it.view().cravingsPassed, "seed $seed")
            }
        }
    }
}
