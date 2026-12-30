package dev.steadyon.app

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.steadyon.data.PlanRow
import dev.steadyon.data.ReasonRow
import dev.steadyon.data.Repository
import dev.steadyon.data.SteadyOnDatabase
import dev.steadyon.data.buildSteadyOn
import dev.steadyon.domain.Alert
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
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PASSPHRASE = "correct horse battery"
private const val NAME_AN_ACTION = "What could you do instead? A plan is easier to follow when it names something to do."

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
        // The database stays open, as in the app. The screen is still reading here, and closing it then crashes SQLite.
        scope.cancel()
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
    fun aPlanThatOnlySaysNotGetsASuggestionButCanBeSaved() {
        setUp()
        start()
        tap("Plan")
        see("Start with one plan, for your hardest moment. Deciding ahead can make it easier.")
        tap("Add a plan")
        tap("Coffee")
        type("Or write your own", "Not smoke")
        see(NAME_AN_ACTION)
        tap("Take a short walk")
        waitUntilGone(NAME_AN_ACTION)
        type("Take a short walk", "Not smoke")
        see(NAME_AN_ACTION)
        tap("Save")
        see("One plan is a good start. You can add another once this one feels natural.")
        assertEquals("Not smoke", runBlocking { repository.plans.first() }.single().response)

        tap("Add another plan")
        tap("Stress")
        tap("Text a friend")
        tap("Save")
        see("Deciding ahead can make a hard moment easier.")
        assertEquals(2, runBlocking { repository.plans.first() }.size)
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

    private val toggles = SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)

    /**
     * Every control on the screen, scrolled to in turn, must have its own name for a screen reader and be at least
     * 48 dp both ways. Run with `-e shots true` to also save a picture of each screen, as in docs/PROGRESS.md.
     */
    private fun check(screen: String) {
        compose.waitForIdle()
        if (InstrumentationRegistry.getArguments().getString("shots") == "true") shoot(screen)
        checkText(screen)
        val controls = compose.onAllNodes(hasClickAction() or toggles or editable)
        val names = List(controls.fetchSemanticsNodes().size) { index ->
            val control = controls[index]
            if (compose.onAllNodes(hasAnyAncestor(scrolls)).fetchSemanticsNodes().any { it.id == control.fetchSemanticsNode().id }) control.performScrollTo()
            val node = control.fetchSemanticsNode()
            // A screen reader reads the description where there is one, otherwise the text.
            val said = (node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text })
            val name = said.joinToString(" ").trim()
            assertTrue("$screen: a control has no name: ${node.config}", name.isNotEmpty())
            val needed = with(node.layoutInfo.density) { 48.dp.toPx() } - 1
            val area = node.touchBoundsInRoot
            assertTrue("$screen: \"$name\" is too small: $area", area.width >= needed && area.height >= needed)
            name
        }
        assertEquals("$screen: names used twice", emptySet<String>(), names.groupBy { it }.filterValues { it.size > 1 }.keys)
        assertTrue("$screen: nothing to check", names.isNotEmpty())
    }

    /** Large text may wrap between words but not inside one, and fixed buttons must leave room to read the page. */
    private fun checkText(screen: String) {
        val broken = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and !editable, useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { node ->
                val found = mutableListOf<TextLayoutResult>()
                compose.runOnUiThread { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(found) }
                found.filter { layout ->
                    val text = layout.layoutInput.text
                    (0 until layout.lineCount - 1).any { line ->
                        val end = layout.getLineEnd(line)
                        end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
                    }
                }.map { it.layoutInput.text.text }
            }
        assertEquals("$screen: words broken across lines", emptyList<String>(), broken)
        for (node in compose.onAllNodes(scrolls).fetchSemanticsNodes()) {
            val height = with(node.layoutInfo.density) { node.size.height.toDp() }
            assertTrue("$screen: only $height left to read the page", height >= 120.dp)
        }
    }

    /** A new page must start at its top, not where the last one was scrolled to. */
    private fun opensAt(question: String) = compose.onNodeWithText(question).assertIsDisplayed()

    private fun shoot(screen: String) {
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "shots").apply { mkdirs() }
        val picture = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(folder, "$screen.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun everyControlInSetupHasANameAndIsBigEnough() {
        start()
        see("Stop smoking")
        check("setup-1-goal")
        tap("Stop smoking")
        see("Cigarettes per day")
        check("setup-2-amounts")
        tap("Skip")
        see("Coffee")
        opensAt("When do cravings usually come?")
        check("setup-3-triggers")
        tap("Skip")
        see("My family")
        opensAt("What is one reason you want this?")
        check("setup-4-reason")
        tap("Skip")
        see("Today")
        opensAt("When would you like to start?")
        check("setup-5-date")
    }

    @Test
    fun everyControlHasANameAndIsBigEnough() {
        setUp()
        runBlocking {
            val habit = repository.habit.first()!!.id
            repository.saveReason(ReasonRow("r1", habit, "My family", 0))
            repository.saveReason(ReasonRow("r2", habit, "Being able to run for the bus again without stopping to breathe", 1))
            repository.savePlan(PlanRow("p1", habit, "coffee", "Take a short walk", 0))
            for ((id, hour) in listOf("a1" to 9, "a2" to 17)) repository.saveAlert(Alert(id, habit, LocalTime(hour, 0), DayOfWeek.entries.toSet(), enabled = true))
            val today = now
            repeat(12) {
                now = today - (it * 7 + 1).hours
                repository.log(listOf(Event(device.newId(), habit, EventKind.Craving, now, device.zoneId(), "phone", trigger = "coffee", outcome = CravingOutcome.Passed)))
            }
            now = today
        }
        start()
        see("Craving right now")
        check("today")
        tap("Settings")
        see("My goal and amounts")
        check("settings")
        for (page in listOf("Save a copy", "Restore a copy", "Privacy")) {
            tap(page)
            waitUntilGone("My goal and amounts")
            check("settings-$page")
            tap("Back")
            see("My goal and amounts")
        }
        for (dialog in listOf("My goal and amounts", "Start date", "Delete all my data")) {
            tap(dialog)
            see("Cancel")
            check("settings-$dialog")
            tap("Cancel")
            waitUntilGone("Cancel")
        }
        tap("Back")
        tap("Help")
        see("Call 1-800-QUIT-NOW")
        check("help")
        tap("Back")
        tap("What you have done")
        see("Along the way")
        check("achievements")
        tap("Back")
        tap("Plan")
        see("Add another plan")
        check("plan")
        tap("Add another plan")
        see("Cancel")
        check("plan-dialog")
        type("Or write your own", "Not smoke")
        see(NAME_AN_ACTION)
        check("plan-dialog-not")
        tap("Cancel")
        tap("History")
        see("Coffee")
        check("history")
        tap("Today")
        tap("Craving right now")
        see("You can ride this out")
        check("craving")
        tap("It passed")
        see("You got through it")
        check("passed")
        tap("Done")
        tap("I slipped")
        see("Thanks for logging it")
        check("slip")
    }
}
