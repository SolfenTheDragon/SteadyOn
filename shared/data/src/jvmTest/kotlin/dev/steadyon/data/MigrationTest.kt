package dev.steadyon.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.steadyon.domain.DailyLimit
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class MigrationTest : SyncTestBase() {
    /** Builds a database exactly as the exported schema of [version] describes it. */
    private fun createOld(version: Int, file: File, rows: List<String>) {
        val schema = Json.parseToJsonElement(File("schemas/dev.steadyon.data.SteadyOnDatabase/$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        BundledSQLiteDriver().open(file.path).use { db ->
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table))
                run(entity.getValue("createSql").jsonPrimitive.content)
                entity["indices"]?.jsonArray?.forEach { run(it.jsonObject.getValue("createSql").jsonPrimitive.content) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            rows.forEach(db::execSQL)
            db.execSQL("PRAGMA user_version = $version")
        }
    }

    @Test
    fun milestoneOneDataSurvivesTheUpdate() = runBlocking {
        val file = File(folder, "0.db")
        createOld(
            1, file,
            rows = listOf(
                "INSERT INTO habit VALUES ('h','Smoking','smoking','stop','cigarette',10.0,450000,'USD','2026-01-01','smoking')",
                "INSERT INTO event VALUES ('e','h','use',1767369600000,'America/New_York','phone',1,NULL,NULL,'coffee','note',NULL,NULL,NULL,NULL,1767369600000)",
                "INSERT INTO alert VALUES ('a','h',570,1,1,2)",
                "INSERT INTO plan VALUES ('p','h','coffee','Take a short walk',0)",
                "INSERT INTO reason VALUES ('r','h','My family',0)",
                "INSERT INTO setting VALUES ('discreet','false')",
                "INSERT INTO receipt VALUES ('e',7)",
                "INSERT INTO dataset VALUES ('d','current')",
                "INSERT INTO dataset VALUES ('gone','erased')",
                "INSERT INTO sync_state VALUES (0,7)",
            ),
        )
        val phone = phone()
        val event = phone.events().single()
        assertEquals("coffee" to "note", event.trigger to event.note)
        assertEquals(8, phone.stats().days!!.withoutUse)
        val alert = phone.repo.alerts.first().single()
        assertEquals(2 to false, alert.ignoredCount to alert.asked)
        assertNull(phone.repo.session.first())
        assertEquals("Take a short walk", phone.repo.plans.first().single().response)
        assertEquals("My family", phone.repo.reasons.first().single().text)
        assertEquals("false", phone.repo.settings.first()["discreet"])
        val snapshot = phone.repo.snapshot()
        assertEquals(listOf("e") to listOf("gone"), snapshot.ackedEventIds to snapshot.erasedDatasetIds)
        assertEquals("d" to 7L, snapshot.datasetId to snapshot.revision)
        phone.repo.startCraving()
        assertEquals(2, phone.events().size)
        assertEquals(emptyList(), phone.repo.limits.first())
    }

    @Test
    fun versionTwoDataSurvivesTheUpdateAndCanGetASchedule() = runBlocking {
        val file = File(folder, "0.db")
        createOld(
            2, file,
            rows = listOf(
                "INSERT INTO habit VALUES ('h','Smoking','smoking','cut_down','cigarette',10.0,450000,'USD','2026-01-01','smoking')",
                "INSERT INTO event VALUES ('e','h','use',1767369600000,'America/New_York','phone',1,3.0,NULL,NULL,NULL,NULL,NULL,NULL,NULL,1767369600000)",
                "INSERT INTO alert VALUES ('a','h',570,1,1,2,1)",
                "INSERT INTO craving_session VALUES (0,'c',5)",
                "INSERT INTO dataset VALUES ('d','current')",
                "INSERT INTO sync_state VALUES (0,7)",
            ),
        )
        val phone = phone()
        assertEquals(3.0, phone.events().single().quantity)
        assertEquals(true, phone.repo.alerts.first().single().asked)
        assertEquals("c", phone.repo.session.first()!!.cravingId)
        val step = DailyLimit(LocalDate(2026, 1, 11), 8)
        phone.repo.saveSchedule(phone.repo.habit.first()!!, step.from, listOf(step))
        phone.restart()
        assertEquals(listOf(step), phone.repo.limits.first())
    }
}
