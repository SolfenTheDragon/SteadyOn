package dev.steadyon.data

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class DurabilityTest {
    private val file = File.createTempFile("steadyon", ".db").apply { deleteOnExit() }
    private val firstText = { statement: SQLiteStatement -> statement.step().let { statement.getText(0) } }

    /** A saved entry must survive a flat battery, so SQLite has to wait for the disk (2 is FULL) each time. */
    @Test
    fun everySaveWaitsForTheDisk() = runTest {
        // A database from an earlier build, which used the faster mode.
        BundledSQLiteDriver().open(file.path).apply { execSQL("PRAGMA journal_mode = WAL") }.close()
        val database = Room.databaseBuilder<SteadyOnDatabase>(file.path).buildSteadyOn(Dispatchers.IO)
        database.useWriterConnection {
            assertEquals("truncate", it.usePrepared("PRAGMA journal_mode", firstText))
            assertEquals("2", it.usePrepared("PRAGMA synchronous", firstText))
            assertEquals("1", it.usePrepared("PRAGMA fullfsync", firstText))
        }
        database.useReaderConnection { assertEquals("truncate", it.usePrepared("PRAGMA journal_mode", firstText)) }
        database.close()
    }
}
