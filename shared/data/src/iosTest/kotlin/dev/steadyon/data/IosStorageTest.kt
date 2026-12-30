package dev.steadyon.data

import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate

/** Runs in the iOS simulator with the app's real database and encryption libraries. Everything else is tested on the JVM. */
class IosStorageTest {
    private val habit = Habit(
        IosDevice.newId(), "Smoking", "smoking", Goal.Stop, "cigarette", 10.0, 450_000, "USD", LocalDate(2026, 1, 1), "smoking",
    )

    @Test
    fun entriesSurviveARestartAndAnExport() = runBlocking {
        var database = openIosDatabase()
        var repository = Repository(database, IosDevice)
        repository.deleteEverything()
        repository.saveHabit(habit)
        val logged = assertNotNull(repository.logNow(EventKind.Medication))
        database.close()

        database = openIosDatabase()
        repository = Repository(database, IosDevice)
        assertEquals(listOf(logged.id), repository.events.first().map { it.id })
        val file = repository.export("correct horse battery")
        repository.deleteEverything()
        assertEquals(ImportResult.Imported(1), repository.import(file, "correct horse battery"))
        repository.deleteEverything()
        database.close()
    }
}
