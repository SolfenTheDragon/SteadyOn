package dev.steadyon.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.steadyon.data.Repository
import dev.steadyon.data.SteadyOnDatabase
import dev.steadyon.data.buildSteadyOn
import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.effectiveEvents
import dev.steadyon.protocol.DeviceContext
import dev.steadyon.ui.App
import dev.steadyon.ui.AppModel
import dev.steadyon.ui.Platform
import dev.steadyon.ui.Settings
import java.io.File
import java.util.UUID
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PASSPHRASE = "correct horse battery"

/** Records what would have left the app, so no dialer, message or file screen opens. */
private class FakePlatform : Platform {
    val opened = mutableListOf<String>()
    var file: ByteArray? = null
    var askedForNotifications = 0

    override fun dial(number: String) { opened += "tel:$number" }
    override fun composeMessage(text: String) { opened += "message:$text" }
    override fun openUrl(url: String) { opened += url }
    override suspend fun saveFile(suggestedName: String, content: ByteArray): Boolean { file = content; return true }
    override suspend fun chooseFile(): ByteArray? = file
    override suspend fun requestNotificationPermission(): Boolean { askedForNotifications++; return true }
    override suspend fun onDataChanged() = Unit
}

/** The real screens and a real database file, kept apart from the installed app's own data. */
@RunWith(AndroidJUnit4::class)
class PhoneUiTest {
    @get:Rule val compose = createComposeRule()

    private val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "ui-test-${UUID.randomUUID()}")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val platform = FakePlatform()

    /** Fixed at 11 AM in New York, unless a test moves it. */
    @Volatile private var now = Instant.parse("2026-01-12T16:00:00Z")
    private val device = object : DeviceContext {
        override fun now() = now
        override fun zoneId() = "America/New_York"
        override fun newId() = UUID.randomUUID().toString()
    }
    private lateinit var database: SteadyOnDatabase
    private lateinit var repository: Repository
    private var alertTaps by mutableStateOf(0)

    @Before
    fun open() {
        folder.mkdirs()
        database = open("main.db")
        repository = Repository(database, device)
        // The breathing circle never stops moving, and the tests wait for the screen to be still.
        runBlocking { repository.saveSetting(Settings.LESS_MOTION, "true") }
    }

    @After
    fun close() {
        scope.cancel()
        database.close()
        folder.deleteRecursively()
    }

    private fun open(name: String): SteadyOnDatabase =
        Room.databaseBuilder<SteadyOnDatabase>(InstrumentationRegistry.getInstrumentation().targetContext, File(folder, name).path).buildSteadyOn(Dispatchers.IO)

    private fun habit(quit: String?, goal: Goal = Goal.Stop) =
        Habit(UUID.randomUUID().toString(), "Smoking", "smoking", goal, "cigarette", 10.0, 500_000, "USD", quit?.let(LocalDate::parse), "smoking")

    private fun setUp(quit: String? = "2026-01-02", goal: Goal = Goal.Stop) = runBlocking {
        repository.saveHabit(habit(quit, goal))
        // Achievements have their own test.
        repository.saveSetting(Settings.SEEN_DAYS, "1000")
        repository.saveSetting(Settings.SEEN_CRAVINGS, "1000")
    }

    private fun start() {
        val model = AppModel(repository, device, platform, scope)
        compose.setContent { App(model, alertTaps) }
    }

    /** Saving runs outside the screen, as in the app, so the test waits for the result to show. */
    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitUntilGone(text: String) = compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

    private fun see(text: String) {
        waitFor(text)
        compose.onAllNodes(hasText(text)).onFirst().assertExists()
    }

    private val scrolls = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    private val editable = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)

    private fun tap(text: String) {
        waitFor(text)
        val button = hasText(text) and hasClickAction()
        val scrolling = compose.onAllNodes(button and hasAnyAncestor(scrolls))
        if (scrolling.fetchSemanticsNodes().isNotEmpty()) scrolling.onFirst().performScrollTo()
        compose.onAllNodes(button).onFirst().assertIsDisplayed().performClick()
    }

    private fun type(label: String, text: String) {
        waitFor(label)
        compose.onNode(hasText(label) and editable).performScrollTo().performTextReplacement(text)
    }

    private fun events(): List<Event> = runBlocking { effectiveEvents(repository.events.first()) }

    @Test
    fun setupLeadsToAPassedCraving() {
        start()
        tap("Stop smoking")
        type("Cigarettes per day", "10")
        tap("Next")
        tap("Coffee")
        tap("Next")
        tap("My family")
        tap("Next")
        tap("Today")
        tap("Finish")
        see("Your first day")

        tap("Craving right now")
        see("You can ride this out")
        tap("Reasons")
        see("My family")
        tap("It passed")
        see("You got through it")
        tap("Coffee")
        tap("Done")
        see("Your first day")

        val saved = runBlocking { repository.habit.first()!! }
        assertEquals(LocalDate(2026, 1, 12), saved.quitDate)
        assertEquals(10.0, saved.baselineUnitsPerDay!!, 0.0)
        val craving = events().single()
        assertEquals(CravingOutcome.Passed, craving.outcome)
        assertEquals("coffee", craving.trigger)
    }

    @Test
    fun everyQuestionAfterTheGoalCanBeSkipped() {
        start()
        tap("Cut down")
        repeat(3) { tap("Skip") }
        tap("Finish")
        see("Practice period")
        val saved = runBlocking { repository.habit.first()!! }
        assertEquals(Goal.CutDown, saved.goal)
        assertNull(saved.quitDate)
        assertNull(saved.baselineUnitsPerDay)
    }

    @Test
    fun aSlipKeepsTheTotalAndUndoTakesItBack() {
        setUp()
        start()
        see("10")
        tap("I slipped")
        see("Thanks for logging it")
        see("10 of 10 days smoke-free")
        assertEquals(EventKind.Use, events().single().kind)
        tap("Undo")
        waitFor("Craving right now")
        compose.waitUntil(10_000) { events().isEmpty() }
    }

    @Test
    fun aSlipYesterdayRemovesOneDayOnly() {
        setUp()
        runBlocking {
            now = Instant.parse("2026-01-11T16:00:00Z")
            repository.logNow(EventKind.Use)
            now = Instant.parse("2026-01-12T16:00:00Z")
        }
        start()
        see("9")
        see("of 10 days so far")
    }

    @Test
    fun smokingDuringACravingIsOneUseAndUndoRestoresTheCraving() {
        setUp()
        start()
        tap("Craving right now")
        tap("I smoked")
        see("Thanks for logging it")
        assertEquals(1, events().count { it.kind == EventKind.Use })
        assertEquals(CravingOutcome.Used, events().single { it.kind == EventKind.Craving }.outcome)
        tap("Undo")
        compose.waitUntil(10_000) { events().none { it.kind == EventKind.Use } }
        assertNull(events().single().outcome)
    }

    @Test
    fun stillHereRestartsTheTimerWithSomethingElse() {
        setUp()
        start()
        tap("Craving right now")
        compose.waitUntil(10_000) { runBlocking { repository.session.first() } != null }
        now = Instant.parse("2026-01-12T16:03:01Z")
        see("Time is up. How is it now?")
        tap("Still here")
        see("That's okay. The timer has started again. Here is something different to try.")
        waitUntilGone("Time is up. How is it now?")
        assertEquals(Instant.parse("2026-01-12T16:06:01Z").toEpochMilliseconds(), runBlocking { repository.session.first()!!.endsAtMs })
        assertEquals(1, events().size)
    }

    @Test
    fun medicationCanBeUndone() {
        setUp()
        start()
        tap("Used medication")
        see("Medication logged")
        assertEquals(EventKind.Medication, events().single().kind)
        tap("Undo")
        compose.waitUntil(10_000) { events().isEmpty() }
    }

    @Test
    fun anAlertOpensTheTimer() {
        setUp()
        start()
        see("Craving right now")
        alertTaps++
        see("You can ride this out")
        compose.waitUntil(10_000) { events().size == 1 }
    }

    @Test
    fun aCopyCanBeRestoredDuringSetup() {
        val old = open("old.db")
        platform.file = runBlocking {
            Repository(old, device).run {
                saveHabit(habit("2026-01-02"))
                log(listOf(Event(device.newId(), habit.first()!!.id, EventKind.Craving, now, device.zoneId(), "phone", outcome = CravingOutcome.Passed)))
                export(PASSPHRASE)
            }
        }
        old.close()
        start()
        tap("I have a saved copy")
        type("Passphrase", "not the passphrase")
        tap("Choose file")
        see("Wrong passphrase, or the file is damaged. Nothing was changed.")
        assertNull(runBlocking { repository.habit.first() })

        compose.onNode(editable).performTextReplacement(PASSPHRASE)
        tap("Choose file")
        see("Craving right now")
        see("10 smoke-free days")
        assertEquals(1, events().size)
        assertEquals(0, platform.askedForNotifications)
    }

    @Test
    fun helpOpensTheRightPlacesAndSendsNothing() {
        setUp()
        start()
        tap("Help")
        for (name in listOf("Call 1-800-QUIT-NOW", "Message someone you trust", "Call 988 for crisis support", "Call 911 in an emergency", "CDC: How to quit", "Smokefree.gov")) tap(name)
        assertEquals(
            listOf(
                "tel:18007848669", "message:Hi, I could use some support right now. Do you have a few minutes?", "tel:988", "tel:911",
                "https://www.cdc.gov/tobacco/campaign/tips/quit-smoking/index.html", "https://smokefree.gov",
            ),
            platform.opened,
        )
    }

    @Test
    fun anAchievementIsShownOnceAndCanBeShared() {
        setUp()
        runBlocking { repository.saveSetting(Settings.SEEN_DAYS, "0") }
        start()
        see("You did that. It stays in your total.")
        tap("Tell someone")
        assertEquals("message:Some good news I wanted to share: 10 smoke-free days so far!", platform.opened.single())
        tap("Done")
        waitUntilGone("You did that. It stays in your total.")
    }
}
