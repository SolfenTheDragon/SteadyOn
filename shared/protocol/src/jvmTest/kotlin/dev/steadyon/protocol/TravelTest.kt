package dev.steadyon.protocol

import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.calculateStats
import java.util.UUID
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

class TravelTest {
    /** Zones on both sides of the date line, with half hours, and with clock changes at different dates, one at midnight. */
    private val zones = listOf(
        "America/New_York", "America/Los_Angeles", "Europe/London", "Asia/Kolkata", "Asia/Tokyo", "Australia/Lord_Howe",
        "Pacific/Kiritimati", "Pacific/Pago_Pago", "America/Santiago", "Africa/Cairo", "UTC",
    )

    @Test
    fun aWatchThatTravelsWithoutThePhoneCountsTheSameDays() = repeat(3000) { seed ->
        val random = Random(seed)
        fun zone() = zones.random(random)
        val start = Instant.parse("2026-01-01T00:00:00Z") + random.nextInt(0, 700).days + random.nextInt(0, 1440).minutes
        val quit = start.toLocalDateTime(TimeZone.of(zone())).date.plus(random.nextInt(-1, 3), DateTimeUnit.DAY)
        val goal = if (seed % 2 == 0) Goal.Stop else Goal.CutDown
        val habit = Habit(UUID(0, 1).toString(), "Smoking", "smoking", goal, "cigarette", 10.0, null, "USD", quit, "smoking")
        val synced = start + random.nextInt(0, 60 * 1440).minutes
        val events = List(random.nextInt(0, 15)) {
            val at = start + random.nextInt(0, (synced - start).inWholeMinutes.toInt() + 1).minutes
            Event(UUID(1, it.toLong()).toString(), habit.id, EventKind.Use, at, zone(), "phone")
        }
        val snapshot = Snapshot(UUID(0, 2).toString(), 1, snapshotHabit(habit, events, synced.toLocalDateTime(TimeZone.of(zone())).date, null))

        val now = synced + random.nextInt(0, 10 * 1440).minutes
        val here = TimeZone.of(zone())
        val watch = WatchState("w", snapshot).view(now.toLocalDateTime(here).date)
        val phone = calculateStats(habit, events, now, here)
        assertEquals(phone.days?.withoutUse, watch.days, "seed $seed")
        phone.cutDown?.let { assertEquals(it.usedToday, watch.usedToday, "seed $seed") }
    }
}
