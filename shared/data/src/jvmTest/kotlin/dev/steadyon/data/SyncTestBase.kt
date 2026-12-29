package dev.steadyon.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest

/** Gives each test real databases in a temporary folder. */
abstract class SyncTestBase {
    protected val folder: File = Files.createTempDirectory("steadyon").toFile()
    protected val clock = TestClock()
    protected val phones = mutableListOf<TestPhone>()

    protected fun phone() = TestPhone(clock, File(folder, "${phones.size}.db")).also { phones += it }

    protected suspend fun readyPhone() = phone().also { it.repo.saveHabit(testHabit()) }

    @AfterTest
    fun cleanUp() {
        phones.forEach { it.close() }
        folder.deleteRecursively()
    }
}
