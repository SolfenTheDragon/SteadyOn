package dev.steadyon.protocol

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
    }
}
