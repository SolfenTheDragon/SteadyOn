package dev.steadyon.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
                "INSERT INTO dataset VALUES ('d','current')",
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
        val snapshot = phone.repo.snapshot()
        assertEquals("d" to 7L, snapshot.datasetId to snapshot.revision)
        phone.repo.startCraving()
        assertEquals(2, phone.events().size)
    }
}
