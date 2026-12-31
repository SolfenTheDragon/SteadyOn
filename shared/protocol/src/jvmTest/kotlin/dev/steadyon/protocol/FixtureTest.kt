package dev.steadyon.protocol

import dev.steadyon.domain.Goal
import dev.steadyon.domain.WakingHours
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

class FixtureTest {
    private val root = File(checkNotNull(System.getProperty("fixtures")))

    private fun files(folder: String) =
        File(root, folder).listFiles()!!.filter { it.extension == "json" }.also { assertTrue(it.isNotEmpty()) }

    @Test
    fun validFixturesRoundTrip() = files("valid").forEach { file ->
        val message = assertNotNull(decodeMessage(file.readText()), file.name)
        assertEquals(Json.parseToJsonElement(file.readText()), Json.parseToJsonElement(encodeMessage(message)), file.name)
    }

    @Test
    fun unknownFieldsAreIgnored() = files("tolerated").forEach { file ->
        val plain = decodeMessage(File(root, "valid/event_craving.json").readText())
        assertEquals(plain, assertNotNull(decodeMessage(file.readText()), file.name))
    }

    @Test
    fun rejectedFixturesDecodeToNothing() = files("rejected").forEach { assertNull(decodeMessage(it.readText()), it.name) }

    @Test
    fun damagedTextDecodesToNothing() =
        listOf("", "{", "[]", "null", "7", "{\"v\":\"one\"}", "{\"v\":1}").forEach { assertNull(decodeMessage(it), it) }

    @Test
    fun watchViewCases() = Json.parseToJsonElement(File(root, "watch_view_cases.json").readText()).jsonArray.forEach { case ->
        val fields = case.jsonObject
        val pending = fields.getValue("pending").jsonArray.map { item ->
            val datasetId = item.jsonObject.getValue("datasetId").jsonPrimitive.content
            val event = Json.decodeFromJsonElement(EventWire.serializer(), item.jsonObject.getValue("event")).toEvent()
            OutboxItem(datasetId, event)
        }
        val name = fields.getValue("name").toString()
        val snapshot = assertNotNull(decodeMessage(fields.getValue("snapshot").toString()) as? Snapshot, name)
        val state = WatchState("w", snapshot, pending)
        val view = state.view(LocalDate.parse(fields.getValue("today").jsonPrimitive.content))
        val expected = fields.getValue("expected").jsonObject
        fun value(key: String): JsonElement = expected[key] ?: JsonNull
        assertEquals(value("configured").jsonPrimitive.booleanOrNull, view.configured, name)
        assertEquals(value("goal").jsonPrimitive.contentOrNull, view.goal?.wire, name)
        assertEquals(value("days").jsonPrimitive.intOrNull, view.days, name)
        assertEquals(value("cravingsPassed").jsonPrimitive.int, view.cravingsPassed, name)
        assertEquals(value("waiting").jsonPrimitive.booleanOrNull, view.waitingToSync, name)
        assertEquals(value("usedToday").jsonPrimitive.doubleOrNull, view.usedToday, name)
        assertEquals(value("limit").jsonPrimitive.intOrNull, view.limit, name)
    }

    @Test
    fun nextFitsCases() = Json.parseToJsonElement(File(root, "next_fits_cases.json").readText()).jsonArray.forEach { case ->
        val fields = case.jsonObject.mapValues { it.value.jsonPrimitive }
        fun time(minute: Int) = LocalTime(minute / 60, minute % 60)
        val view = WatchView(
            configured = true, goal = Goal.CutDown, days = null, cravingsPassed = 0, planPrompt = null, waitingToSync = false,
            usedToday = fields.getValue("usedToday").double, limit = fields.getValue("limit").int,
            lastToday = Instant.fromEpochMilliseconds(fields.getValue("lastMs").long),
            hours = WakingHours(time(fields.getValue("wake").int), time(fields.getValue("bed").int)),
        )
        val next = view.nextFits(Instant.fromEpochMilliseconds(fields.getValue("nowMs").long), TimeZone.of(fields.getValue("zone").content))
        assertEquals(fields["expected"]?.content, next?.toString()?.take(5), fields.getValue("name").content)
    }
}
