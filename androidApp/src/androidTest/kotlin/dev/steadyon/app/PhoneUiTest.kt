package dev.steadyon.app

import dev.steadyon.ui.darkScene
import dev.steadyon.ui.lightScene
import dev.steadyon.ui.darkColors
import dev.steadyon.ui.lightColors
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithContentDescription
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
import androidx.compose.ui.test.onLast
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
import dev.steadyon.data.ScheduleSettings
import dev.steadyon.data.SteadyOnDatabase
import dev.steadyon.data.buildSteadyOn
import dev.steadyon.domain.Alert
import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.FreeKind
import dev.steadyon.domain.FreeTime
import dev.steadyon.domain.Growth
import dev.steadyon.domain.Wait
import dev.steadyon.domain.WakingHours
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.MEDICINE_ALERT
import dev.steadyon.domain.Savings
import dev.steadyon.domain.VAPE_UNIT
import dev.steadyon.domain.effectiveEvents
import dev.steadyon.protocol.DeviceContext
import dev.steadyon.ui.App
import dev.steadyon.ui.AppModel
import dev.steadyon.ui.Platform
import dev.steadyon.ui.Settings
import dev.steadyon.ui.dayCards
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

    /** The last question is whether to have a daily check-in. */
    private fun finishSetup(checkIn: Boolean = false) {
        tap("Next")
        see("Would one check-in a day help?")
        tap(if (checkIn) "Yes" else "No thanks")
    }

    private fun gone(text: String) = assertTrue("$text is shown", compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty())

    private fun setting(key: String) = runBlocking { repository.settings.first() }[key]

    /** A person who vapes and stopped, or will stop, on [quit]. */
    private fun setUpVaping(quit: String?, goal: Goal = Goal.Stop) {
        setUp(quit, goal)
        runBlocking { repository.saveHabit(repository.habit.first()!!.copy(unit = VAPE_UNIT)) }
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
        finishSetup()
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
        tap("Just cut down")
        repeat(3) { tap("Skip") }
        finishSetup()
        // Counting starts at once: with no start date nothing would ever be counted.
        see("Your first day")
        val saved = runBlocking { repository.habit.first()!! }
        assertEquals(Goal.CutDown, saved.goal)
        assertEquals(LocalDate(2026, 1, 12), saved.quitDate)
        assertNull(saved.baselineUnitsPerDay)
        assertTrue(runBlocking { repository.alerts.first() }.isEmpty())
        assertEquals(0, platform.askedForNotifications)
    }

    @Test
    fun stoppingIsSuggestedInAWeekAndAPlanAndCheckInCanBeMadeInSetup() {
        start()
        tap("Stop smoking")
        tap("Skip")
        tap("Coffee")
        see("If coffee, what could you do instead?")
        tap("Take a short walk")
        tap("Next")
        tap("Skip")
        see("When would you like to stop?")
        see("Monday, Jan 19")
        finishSetup(checkIn = true)
        see("Your stop day is Jan 19, 2026.")
        see("A week to get ready")
        compose.waitUntil(10_000) { !setting(Settings.CHECK_IN_ADDED).isNullOrEmpty() }
        assertEquals(LocalDate(2026, 1, 19), runBlocking { repository.habit.first()!! }.quitDate)
        assertEquals(LocalTime(20, 0), runBlocking { repository.alerts.first() }.single().time)
        assertEquals(1, platform.askedForNotifications)
        val plan = runBlocking { repository.plans.first() }.single()
        assertEquals("coffee" to "Take a short walk", plan.trigger to plan.response)
    }

    @Test
    fun withoutAStopDayOneQuestionComesAfterAWeek() {
        start()
        tap("Stop smoking")
        repeat(3) { tap("Skip") }
        tap("Not sure yet")
        finishSetup()
        see("Choose a stop day when you are ready.")
        gone("Pick a day")
        now = Instant.parse("2026-01-19T16:00:00Z")
        compose.mainClock.advanceTimeBy(21_000)
        see("It has been a week since you set this up. Would you like to pick a stop day now?")
        tap("Not now")
        waitUntilGone("Pick a day")
        assertEquals("", setting(Settings.UNDATED_SINCE))
    }

    @Test
    fun aVapeStopDayIsReachedThroughGrowingTimes() {
        start()
        tap("Vapes")
        tap("Cut down, then stop")
        repeat(3) { tap("Skip") }
        see("What grows until then?")
        see("7:00 AM to 7:30 AM")
        tap("After I wake up")
        see("Choose at least one.")
        tap("After I wake up")
        tap("Wait between vapes")
        see("30 min between vapes")
        see("Stop day: Feb 10, 2026")
        finishSetup()
        tap("See my schedule")
        see("Cut down, then stop. Stop day: Feb 10, 2026")
        val settings = runBlocking { repository.scheduleSettings.first() }
        assertEquals(listOf(FreeTime(LocalTime(7, 0), LocalTime(7, 30), Growth(LocalDate(2026, 1, 12), 30, 5), FreeKind.AfterWaking)), settings.freeTimes)
        assertEquals(Wait(30, Growth(LocalDate(2026, 1, 12), 5, 5)), settings.wait)
        assertEquals(Goal.Stop to LocalDate(2026, 2, 10), runBlocking { repository.habit.first()!! }.let { it.goal to it.quitDate })

        // Stopping at once takes the steps away.
        tap("Change my schedule")
        tap("Stop vaping")
        tap("Today")
        tap("Save")
        see("Your first day")
        assertEquals(ScheduleSettings(), runBlocking { repository.scheduleSettings.first() })
    }

    @Test
    fun aCardADayCanBePutAwayAndReadAgain() {
        setUp("2026-01-08")
        start()
        see("Day 4")
        see("Alcohol makes a slip more likely. Staying away from it for the first few weeks may make this easier.")
        tap("Put away")
        waitUntilGone("Day 4")
        now = Instant.parse("2026-01-13T16:00:00Z")
        compose.mainClock.advanceTimeBy(21_000)
        see("Hungrier than usual?")
        tap("Plan")
        tap("Day by day")
        see("Day 4")
        see("A week to get ready")
        gone("Day 6")
    }

    @Test
    fun everyCardFitsSmokingAndVapingAndMakesNoDemands() {
        assertEquals((-7..14).toList() + listOf(16, 18, 21, 24, 27, 30, 33, 35, 42, 49, 56), dayCards.keys.toList())
        setUpVaping("2026-01-20")
        start()
        for (day in dayCards.keys) {
            now = Instant.parse("2026-01-20T17:00:00Z") + (day * 24).hours
            compose.mainClock.advanceTimeBy(21_000)
            see(if (day < 0) "${-day} day${if (day == -1) "" else "s"} until your stop day" else if (day == 0) "Your stop day" else "Day $day")
            // A word about smoking would be wrong for someone who vapes. Medicine made for it is the one exception.
            val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }.map { it.text }
            for (text in texts) {
                val checked = text.replace("quitting smoking", "")
                for (word in listOf("smok", "cigar", "lighter", "must ", "should ")) assertTrue("day $day: $text", !checked.contains(word, ignoreCase = true))
            }
        }
    }

    @Test
    fun gettingReadyIsOptionalAndEndsOnTheStopDay() {
        setUp("2026-01-18")
        start()
        tap("Getting ready")
        tap("Throw away cigarettes, lighters and ashtrays")
        compose.waitUntil(10_000) { setting(Settings.READY_DONE) == "throw" }
        tap("Tell someone")
        assertEquals("message:I plan to stop smoking on Jan 18, 2026. Your support would mean a lot to me.", platform.opened.single())
        tap("Back")
        see("Done so far: 1")
        now = Instant.parse("2026-01-18T16:00:00Z")
        compose.mainClock.advanceTimeBy(21_000)
        waitUntilGone("Getting ready")
        see("One craving at a time")
    }

    @Test
    fun theDayAfterASlipOffersAPlanOnce() {
        setUp()
        runBlocking {
            now = Instant.parse("2026-01-11T16:00:00Z")
            val use = repository.logNow(EventKind.Use)!!
            repository.correct(use.id, trigger = "stress")
            now = Instant.parse("2026-01-12T16:00:00Z")
        }
        start()
        see("Yesterday was hard. Everything you have done still counts.")
        // One thing at a time.
        gone("Put away")
        tap("Plan for next time")
        tap("Take a short walk")
        tap("Save")
        see("If stress, then take a short walk")
        waitUntilGone("Plan for next time")
        assertEquals("stress", runBlocking { repository.plans.first() }.single().trigger)
        tap("Done")
        waitUntilGone("Yesterday was hard. Everything you have done still counts.")
        see("Put away")
    }

    @Test
    fun medicineIsMentionedInACravingOnlyToThoseWhoUseIt() {
        val line = "If you use gum or lozenges, this may be a moment for one. Follow the package or your pharmacist's advice."
        setUp()
        start()
        tap("Craving right now")
        see("Breathe in")
        gone(line)
        tap("Stop timer")
        tap("Plan")
        tap("Medicine to help")
        gone("I use gum or lozenges")
        tap("Yes, I use it")
        tap("I use gum or lozenges")
        tap("Medicine reminder")
        tap("Done")
        see("9:00 AM")
        val reminder = runBlocking { repository.alerts.first() }.single()
        assertEquals(MEDICINE_ALERT to LocalTime(9, 0), reminder.id to reminder.time)
        tap("Back")
        tap("Today")
        tap("Craving right now")
        see(line)
    }

    @Test
    fun aTriggerInOwnWordsIsOfferedAgain() {
        setUp()
        start()
        tap("Plan")
        tap("Add a plan")
        tap("Something else")
        type("In your own words", "The bus stop, mornings")
        compose.onAllNodes(hasText("Save") and hasClickAction()).onLast().performClick()
        tap("Drink a glass of water")
        tap("Save")
        see("The bus stop  mornings")
        tap("Add another plan")
        see("The bus stop  mornings")
        // A usual one typed by hand is that one.
        tap("Something else")
        type("In your own words", "feeling LOW")
        compose.onAllNodes(hasText("Save") and hasClickAction()).onLast().performClick()
        tap("Text a friend")
        tap("Save")
        compose.waitUntil(10_000) { runBlocking { repository.plans.first() }.size == 2 }
        assertEquals("low", runBlocking { repository.plans.first() }.last().trigger)
    }

    @Test
    fun theTimerOpensOnWhatHelpedBeforeAndTheExerciseChanges() {
        setUp()
        runBlocking {
            val habit = repository.habit.first()!!.id
            repository.log(listOf(Event(device.newId(), habit, EventKind.Craving, now - 30.hours, device.zoneId(), "phone", outcome = CravingOutcome.Passed, note = "Waiting it out")))
        }
        start()
        tap("Craving right now")
        see("Picture the craving as a wave. It grows, and then it gets smaller, like every wave does.\n\nBreathe slowly and let it roll past.")
        gone("Breathe in")
        tap("Another one")
        see("Look around you. Name five things you can see.\n\nThen three you can hear, and one you can smell.")
    }

    @Test
    fun afterFiveWeeksTheCheckInIsNotJustKept() {
        setUp("2026-01-08")
        runBlocking {
            repository.saveAlert(Alert("a1", repository.habit.first()!!.id, LocalTime(20, 0), DayOfWeek.entries.toSet(), enabled = true))
            repository.saveSetting(Settings.CHECK_IN_ADDED, "a1/2026-01-02")
            now = Instant.parse("2026-02-11T16:00:00Z")
        }
        start()
        see("Put away")
        gone("Once a week")
        now = Instant.parse("2026-02-12T16:00:00Z")
        compose.mainClock.advanceTimeBy(21_000)
        see("You have had a daily check-in at 8:00 PM for five weeks. How would you like to go on?")
        tap("Once a week")
        waitUntilGone("Once a week")
        assertEquals(setOf(DayOfWeek.THURSDAY), runBlocking { repository.alerts.first() }.single().days)
        tap("Settings")
        see("Once a week, on Thursday")
    }

    @Test
    fun aHardTimeOfDayOffersACheckInButNeverAddsOne() {
        setUp()
        logCravings(listOf(7, 8, 8, 8, 9, 10, 13, 14, 19, 20), null, CravingOutcome.Passed)
        start()
        tap("History")
        see("Add a check-in at 7:45 AM")
        assertTrue(runBlocking { repository.alerts.first() }.isEmpty())
        tap("Add a check-in at 7:45 AM")
        waitUntilGone("Add a check-in at 7:45 AM")
        assertEquals(LocalTime(7, 45), runBlocking { repository.alerts.first() }.single().time)
        assertEquals(1, platform.askedForNotifications)
    }

    @Test
    fun vapingGetsItsOwnMedicineAdviceAndItsOwnWait() {
        setUpVaping("2026-01-08", Goal.CutDown)
        runBlocking {
            val habit = repository.habit.first()!!.id
            repository.log((9..11).flatMap { day -> listOf(15, 16).map { hour -> Event(device.newId(), habit, EventKind.Use, Instant.parse("2026-01-${day.toString().padStart(2, '0')}T$hour:00:00Z"), device.zoneId(), "phone") } })
        }
        start()
        tap("Help")
        see("Medicines made for quitting smoking are not approved in the US for quitting vaping. A doctor can tell you whether one might be right for you.")
        gone("Combining counseling with medication gives you the best chance of quitting. Ask a doctor or pharmacist which medication is right for you.")
        tap("Back")
        tap("Plan")
        tap("How I am doing this")
        tap("Set a wait")
        see("Your log shows about 60 minutes between vapes. This is a little longer.")
        tap("Save")
        see("65 min")
    }

    private fun limits() = runBlocking { repository.limits.first() }

    /** Sixteen a day today, twelve from January 15, and a stop day on February 5. */
    private fun setUpSchedule() = runBlocking {
        val steps = listOf("2026-01-08" to 16, "2026-01-15" to 12, "2026-01-22" to 8, "2026-01-29" to 5).map { (date, number) -> DailyLimit(LocalDate.parse(date), number) }
        setUp("2026-02-05")
        repository.saveSetting(Settings.SEEN_WITHIN, "1000")
        repository.saveSchedule(repository.habit.first()!!.copy(baselineUnitsPerDay = 20.0), steps.first().from, steps)
    }

    /** One entry a day from January 8 to 11, so no day has to be asked about. */
    private fun logEarlierDays(amount: Double) = runBlocking {
        val habit = repository.habit.first()!!.id
        repository.log((8..11).map { Event(device.newId(), habit, EventKind.Use, Instant.parse("2026-01-${it.toString().padStart(2, '0')}T17:00:00Z"), device.zoneId(), "phone", quantity = amount) })
    }

    @Test
    fun setupMakesAFourWeekScheduleUnlessChanged() {
        start()
        tap("Cut down, then stop")
        type("Cigarettes per day", "20")
        tap("Next")
        repeat(2) { tap("Skip") }
        see("When would you like to stop?")
        for (number in listOf("16 a day", "12 a day", "8 a day", "5 a day")) see(number)
        see("Stop day: Feb 10, 2026")
        tap("2 weeks")
        see("Stop day: Jan 27, 2026")
        tap("4 weeks")
        finishSetup()
        see("Starts Jan 13, 2026 with 16 a day. Until then, log as usual.")
        val saved = runBlocking { repository.habit.first()!! }
        assertEquals(Goal.Stop to LocalDate(2026, 2, 10), saved.goal to saved.quitDate)
        assertEquals(listOf(16, 12, 8, 5), limits().map { it.perDay })
    }

    @Test
    fun justCuttingDownEndsAtTheChosenNumberOrHasNone() {
        start()
        tap("Just cut down")
        type("Cigarettes per day", "20")
        tap("Next")
        repeat(2) { tap("Skip") }
        see("17 a day")
        type("Cut down to this many a day", "")
        see("Enter a whole number, no higher than what you smoke now.")
        type("Cut down to this many a day", "4")
        see("16 a day")
        tap("Use daily numbers")
        see("When would you like to start?")
        tap("Use daily numbers")
        finishSetup()
        see("Starts Jan 13, 2026 with 16 a day. Until then, log as usual.")
        assertEquals(listOf(16, 12, 8, 4), limits().map { it.perDay })
        assertEquals(Goal.CutDown, runBlocking { repository.habit.first()!! }.goal)
    }

    @Test
    fun withoutAUsualAmountTheLogSuggestsASchedule() {
        start()
        tap("Cut down, then stop")
        repeat(3) { tap("Skip") }
        see("Log each cigarette for three full days. SteadyOn will then suggest a schedule based on what you logged.")
        finishSetup()
        see("Practice period")
        assertTrue(limits().isEmpty())
        logEarlierDays(12.0)
        see("You logged about 12 a day. Would you like to see a schedule based on that?")
        tap("See my schedule")
        see("9 a day")
        tap("Save")
        see("Starts Jan 13, 2026 with 9 a day. Until then, log as usual.")
        assertEquals(12.0, runBlocking { repository.habit.first()!! }.baselineUnitsPerDay!!, 0.0)
    }

    @Test
    fun loggingWithinAScheduleStaysOnTodayAndCanBeUndone() {
        setUpSchedule()
        logEarlierDays(10.0)
        start()
        see("0 of 16")
        tap("I smoked")
        see("1 of 16")
        see("Next one fits after 12:00 PM")
        tap("Undo")
        see("0 of 16")
        tap("I smoked")
        see("Next one fits after 12:00 PM")
        // The time disappears once it has come. Nothing ever says that it is time to smoke.
        now = Instant.parse("2026-01-12T17:00:00Z")
        compose.mainClock.advanceTimeBy(21_000) // Screens follow the clock every 20 seconds, and tests have a clock of their own.
        waitUntilGone("Next one fits after 12:00 PM")
        see("1 of 16")
    }

    @Test
    fun reachingAndPassingTheNumberIsSaidKindly() {
        setUpSchedule()
        logEarlierDays(10.0)
        runBlocking { repository.logNow(EventKind.Use, 15.0) }
        start()
        see("15 of 16")
        tap("I smoked")
        see("That is your 16 for today. Cravings usually fade within a few minutes.")
        tap("I smoked")
        see("1 over your number today. Tomorrow is a new day.")
        see("17 of 16")
    }

    @Test
    fun aForgottenDayIsAskedAboutOnce() {
        setUpSchedule()
        start()
        see("Nothing was logged on Sunday, Jan 11. Did you smoke nothing that day?")
        tap("Yes, nothing")
        see("Nothing was logged on Saturday, Jan 10. Did you smoke nothing that day?")
        tap("Add what I smoked")
        type("Cigarettes", "14")
        tap("Save")
        see("Nothing was logged on Friday, Jan 9. Did you smoke nothing that day?")
        tap("Yes, nothing")
        waitUntilGone("Yes, nothing")
        assertEquals(14.0, events().single { it.kind == EventKind.Use }.quantity!!, 0.0)
        tap("History")
        see("Nothing smoked that day")
    }

    @Test
    fun afterAHardWeekMoreTimeIsOfferedOnce() {
        setUpSchedule()
        logEarlierDays(18.0)
        start()
        see("4 of the last 7 days went over your number. Would more time at this step help?")
        tap("Stay another week")
        waitUntilGone("Stay another week")
        see("Stop day: Feb 12, 2026")
        assertEquals(listOf("2026-01-08", "2026-01-22", "2026-01-29", "2026-02-05"), limits().map { it.from.toString() })
    }

    @Test
    fun aScheduleCanBeChangedAndEnded() {
        setUpSchedule()
        logEarlierDays(10.0)
        start()
        tap("My schedule")
        see("Stop day: Feb 5, 2026")
        tap("From Jan 15, 2026")
        type("Cigarettes per day", "14")
        tap("Save")
        see("14 a day")
        tap("Now")
        type("Cigarettes per day", "15")
        tap("Save")
        see("15 a day")
        // The days before today keep the number they were lived by.
        assertEquals(listOf(16, 15, 14, 8, 5), limits().map { it.perDay })
        tap("Show when the next one fits")
        compose.waitUntil(10_000) { !runBlocking { repository.scheduleSettings.first() }.showNext }

        tap("Change my schedule")
        tap("Stop smoking")
        tap("Today")
        tap("Save")
        see("Your first day")
        assertEquals(LocalDate(2026, 1, 12), runBlocking { repository.habit.first()!! }.quitDate)
        assertEquals(listOf(16), limits().map { it.perDay })
        // Money saved on the way there stays: ten fewer than usual on each of four days, at half a dollar.
        val savings = runBlocking { repository.stats(flowOf(Unit)).first()!!.savings } as Savings.Saved
        assertTrue("$savings", savings.micros >= 20_000_000)
    }

    @Test
    fun aSmokeFreeTimeMovesTheNextOne() {
        setUpSchedule()
        logEarlierDays(10.0)
        start()
        tap("My schedule")
        tap("Add a smoke-free time")
        see("Until")
        tap("Save")
        see("7:00 AM to 10:00 AM")
        // Four hours longer after eight weeks, so 11 AM is inside it.
        runBlocking { repository.saveScheduleSettings(ScheduleSettings(freeTimes = listOf(FreeTime(LocalTime(7, 0), LocalTime(10, 0), Growth(LocalDate(2025, 11, 17)))))) }
        see("7:00 AM to 2:00 PM")
        see("30 min longer each week")
        tap("Back")
        see("Smoke-free until 2:00 PM")
        tap("I smoked")
        see("1 of 16")
        // Said once, not twice.
        assertTrue(compose.onAllNodes(hasText("Next one fits", substring = true)).fetchSemanticsNodes().isEmpty())
        tap("My schedule")
        tap("7:00 AM to 2:00 PM")
        tap("Delete")
        waitUntilGone("7:00 AM to 2:00 PM")
        tap("Back")
        see("Next one fits after 12:00 PM")
        waitUntilGone("Smoke-free until 2:00 PM")
    }

    @Test
    fun vapesGetFreeTimesInsteadOfNumbers() {
        setUp("2026-01-08", Goal.CutDown)
        runBlocking { repository.saveHabit(repository.habit.first()!!.copy(unit = VAPE_UNIT)) }
        logEarlierDays(1.0)
        start()
        tap("Plan")
        tap("How I am doing this")
        see("There is little research on cutting down vaping, so go by what works for you.")
        tap("Add a vape-free time")
        tap("Make it longer each week")
        tap("Save")
        see("30 min longer each week")
        assertEquals(listOf(FreeTime(LocalTime(7, 0), LocalTime(10, 0), Growth(LocalDate(2026, 1, 12)))), runBlocking { repository.scheduleSettings.first() }.freeTimes)
        now = Instant.parse("2026-01-13T14:00:00Z")
        tap("Back")
        tap("Today")
        compose.mainClock.advanceTimeBy(21_000)
        see("Vape-free until 10:00 AM")
    }

    @Test
    fun timesAfterWakingAndBeforeBedFollowTheHoursAndTheirOwnSteps() {
        setUp("2026-01-08", Goal.CutDown)
        runBlocking { repository.saveHabit(repository.habit.first()!!.copy(unit = VAPE_UNIT)) }
        logEarlierDays(1.0)
        start()
        tap("Plan")
        tap("How I am doing this")
        tap("After I wake up")
        see("How many minutes")
        tap("Save")
        see("7:00 AM to 7:30 AM")
        tap("Before I go to bed")
        type("How many minutes", "90")
        tap("Make it longer each week")
        type("Minutes each week", "0")
        see("Enter a whole number from 1 to 120.")
        type("Minutes each week", "15")
        type("For how many weeks", "6")
        tap("Save")
        see("9:30 PM to 11:00 PM")
        see("Before I go to bed. 15 min longer each week")
        val expected = listOf(
            FreeTime(LocalTime(7, 0), LocalTime(7, 30), kind = FreeKind.AfterWaking),
            FreeTime(LocalTime(21, 30), LocalTime(23, 0), Growth(LocalDate(2026, 1, 12), 15, 6), FreeKind.BeforeBed),
        )
        assertEquals(expected, runBlocking { repository.scheduleSettings.first() }.freeTimes)
        // A week later it starts earlier, and still ends at bedtime.
        now = Instant.parse("2026-01-20T02:20:00Z")
        tap("Back")
        tap("Today")
        compose.mainClock.advanceTimeBy(21_000)
        see("Vape-free until 11:00 PM")
        runBlocking { repository.saveScheduleSettings(repository.scheduleSettings.first().copy(hours = WakingHours(LocalTime(8, 0), LocalTime(0, 0)))) }
        waitUntilGone("Vape-free until 11:00 PM")
        tap("Plan")
        tap("How I am doing this")
        see("8:00 AM to 8:30 AM")
        see("10:15 PM to 12:00 AM")
    }

    @Test
    fun aWaitBetweenVapesIsShownWithoutAnAlert() {
        setUp("2026-01-08", Goal.CutDown)
        runBlocking { repository.saveHabit(repository.habit.first()!!.copy(unit = VAPE_UNIT)) }
        logEarlierDays(1.0)
        start()
        tap("Plan")
        tap("How I am doing this")
        tap("Set a wait")
        type("Minutes to wait", "45")
        tap("Make it longer each week")
        type("Minutes each week", "10")
        tap("Save")
        see("10 min longer each week")
        assertEquals(Wait(45, Growth(LocalDate(2026, 1, 12), 10, 12)), runBlocking { repository.scheduleSettings.first() }.wait)
        tap("Back")
        tap("Today")
        // Logged at once, without opening another page.
        tap("I vaped")
        see("Waiting until 11:45 AM")
        assertEquals(0, platform.askedForNotifications)
        now = Instant.parse("2026-01-12T16:46:00Z")
        compose.mainClock.advanceTimeBy(21_000)
        waitUntilGone("Waiting until 11:45 AM")
        tap("Plan")
        tap("How I am doing this")
        tap("45 min")
        tap("Delete")
        see("Set a wait")
        assertNull(runBlocking { repository.scheduleSettings.first() }.wait)
    }

    @Test
    fun theStopDayCanBeMovedByItself() {
        setUpSchedule()
        logEarlierDays(10.0)
        start()
        tap("My schedule")
        tap("Change my stop day")
        // The calendar opens on the stop day, February 5.
        compose.onNode(hasText("February 1,", substring = true) and hasClickAction()).performClick()
        tap("Done")
        see("Stop day: Feb 1, 2026")
        // An earlier day drops the steps from then on.
        tap("Change my stop day")
        compose.onNodeWithContentDescription("previous month", substring = true).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("January 20,", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("January 20,", substring = true) and hasClickAction()).performClick()
        tap("Done")
        see("Stop day: Jan 20, 2026")
        assertEquals(listOf(16, 12), limits().map { it.perDay })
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

    /** Cravings in the given hours on January 11, New York time, a minute apart so that no two read the same. */
    private fun logCravings(hours: List<Int>, trigger: String?, outcome: CravingOutcome?) = runBlocking {
        val habit = repository.habit.first()!!.id
        val midnight = Instant.parse("2026-01-11T05:00:00Z")
        repository.log(hours.mapIndexed { index, hour -> Event(device.newId(), habit, EventKind.Craving, midnight + hour.hours + index.minutes, device.zoneId(), "phone", trigger = trigger, outcome = outcome) })
    }

    @Test
    fun historyLeadsWithWhatWasGotThroughAndOffersAPlan() {
        setUp()
        logCravings(listOf(7, 8, 8, 9, 9, 10), "coffee", CravingOutcome.Passed)
        logCravings(listOf(13, 14), "stress", CravingOutcome.Passed)
        logCravings(listOf(19, 20), null, CravingOutcome.Used)
        start()
        tap("History")
        see("You got through 8 cravings")
        see("They came most often in the morning.")
        see("Most common trigger: Coffee")
        check("history-offer")
        assertTrue(compose.onAllNodes(hasText("When cravings came")).fetchSemanticsNodes().isEmpty())
        tap("See the details")
        see("Cravings you got through")
        check("history-offer-details")
        compose.onNode(hasText("Coffee") and hasText("6")).assertExists()
        compose.onNode(hasText("Stress") and hasText("2")).assertExists()
        compose.onNode(hasText("Evening, 6 PM to midnight") and hasText("2")).assertExists()
        tap("Hide the details")
        waitUntilGone("When cravings came")

        tap("Make a plan for this")
        tap("Take a short walk")
        tap("Save")
        see("Your plan")
        see("Take a short walk")
        waitUntilGone("Make a plan for this")
        val plan = runBlocking { repository.plans.first() }.single()
        assertEquals("coffee" to "Take a short walk", plan.trigger to plan.response)
    }

    @Test
    fun historyNamesNoPatternThatMayBeChance() {
        setUp()
        logCravings(listOf(8, 9, 10, 11), "coffee", null)
        logCravings(listOf(13, 14, 15), "stress", null)
        logCravings(listOf(19, 20), "meal", null)
        start()
        tap("History")
        see("After 10 logged cravings, you will see when they tend to come. So far: 9.")
        logCravings(listOf(21), null, null)
        see("You logged 10 cravings")
        see("See the details")
        for (absent in listOf("They came most often", "Most common trigger", "You got through"))
            assertTrue(absent, compose.onAllNodes(hasText(absent, substring = true)).fetchSemanticsNodes().isEmpty())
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
            // A short dialog that shows everything at once hides nothing, so it needs no more room.
            if (node.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() == 0f) continue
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
        tap("Coffee")
        see("If coffee, what could you do instead?")
        check("setup-3-plan")
        tap("Skip")
        see("My family")
        opensAt("What is one reason you want this?")
        check("setup-4-reason")
        tap("Skip")
        see("Today")
        opensAt("When would you like to stop?")
        check("setup-5-date")
        tap("Next")
        opensAt("Would one check-in a day help?")
        check("setup-6-check-in")
    }

    @Test
    fun everyScheduleSetupControlHasANameAndIsBigEnough() {
        start()
        tap("Cut down, then stop")
        type("Cigarettes per day", "20")
        tap("Next")
        repeat(2) { tap("Skip") }
        see("When would you like to stop?")
        check("setup-5-schedule")
        finishSetup()
        see("See my schedule")
        check("today-schedule-ahead")
    }

    @Test
    fun everyScheduleControlHasANameAndIsBigEnough() {
        setUpSchedule()
        start()
        see("Yes, nothing")
        check("today-schedule-ask")
        logEarlierDays(18.0)
        see("Stay another week")
        check("today-schedule-offer")
        tap("Keep going as planned")
        waitUntilGone("Stay another week")
        tap("I smoked")
        see("1 of 16")
        compose.mainClock.advanceTimeBy(10_000)
        waitUntilGone("Undo")
        check("today-schedule")
        tap("My schedule")
        see("Steps")
        check("schedule")
        tap("Now")
        see("Cancel")
        check("schedule-step")
        tap("Cancel")
        tap("Add a smoke-free time")
        see("Until")
        check("schedule-free-time")
        tap("Cancel")
        tap("Change my schedule")
        see("Cigarettes per day now")
        check("schedule-change")
        tap("Just cut down")
        see("Cut down to this many a day")
        check("schedule-cut-down")
    }

    @Test
    fun everyVapeControlHasANameAndIsBigEnough() {
        setUp("2026-01-08", Goal.CutDown)
        runBlocking { repository.saveHabit(repository.habit.first()!!.copy(unit = VAPE_UNIT)) }
        logEarlierDays(1.0)
        start()
        tap("Plan")
        tap("How I am doing this")
        for ((row, field) in listOf("Before I go to bed" to "How many minutes", "Add a vape-free time" to "Until", "Set a wait" to "Minutes to wait")) {
            tap(row)
            see(field)
            tap("Make it longer each week")
            see("For how many weeks")
            check("vape-$row")
            tap("Save")
            waitUntilGone(field)
        }
        see("30 min")
        check("vape-schedule")
        tap("Back")
        tap("Today")
        tap("I vaped")
        see("Waiting until 11:30 AM")
        compose.mainClock.advanceTimeBy(10_000)
        waitUntilGone("Undo")
        check("vape-today")
    }

    @Test
    fun everyNewPageHasNamesAndIsBigEnough() {
        setUp("2026-01-19")
        runBlocking { repository.saveSetting(Settings.MEDICINE, "yes") }
        start()
        see("A week to get ready")
        check("today-card")
        gone("Getting ready")
        tap("See ideas to get ready")
        see("Pick what suits you. None of it is required.")
        check("getting-ready")
        tap("Back")
        tap("Plan")
        tap("Medicine to help")
        see("Medicine reminder")
        check("medicine")
        tap("Back")
        tap("Day by day")
        see("7 days until your stop day")
        checkText("day-by-day")
        tap("Back")
        // From a page, because over another dialog there would be two of each button, one pair out of reach.
        tap("Today")
        tap("I smoked")
        tap("Something else")
        see("In your own words")
        check("own-trigger")
    }

    @Test
    fun theVapeStopDayPageAndSlipCardAreBigEnough() {
        setUpVaping("2026-01-02")
        runBlocking {
            now = Instant.parse("2026-01-11T16:00:00Z")
            repository.logNow(EventKind.Use)
            now = Instant.parse("2026-01-12T16:00:00Z")
        }
        start()
        see("Yesterday was hard. Everything you have done still counts.")
        check("today-after-slip")
        tap("Plan")
        tap("How I am doing this")
        tap("Cut down, then stop")
        tap("Wait between vapes")
        see("30 min between vapes")
        check("schedule-vape-stop-day")
    }

    @Test
    fun everyOpenSourceLicenseCanBeRead() {
        setUp()
        start()
        tap("Settings")
        tap("Open-source licenses")
        for ((name, words) in listOf("libsodium" to "Frank Denis", "Kotlin, in Google Play services" to "Files: kotlinc", "Apache License 2.0" to "Android Jetpack")) {
            tap(name)
            compose.waitUntil(10_000) { compose.onAllNodes(hasText(words, substring = true)).fetchSemanticsNodes().isNotEmpty() }
            check("license-$name")
            tap("Back")
            waitFor("libsodium")
        }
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
        see("My usual amount and costs")
        check("settings")
        for (page in listOf("Save a copy", "Restore a copy", "Privacy", "Open-source licenses")) {
            tap(page)
            waitUntilGone("My usual amount and costs")
            check("settings-$page")
            tap("Back")
            see("My usual amount and costs")
        }
        for (dialog in listOf("My usual amount and costs", "Delete all my data")) {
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
        see("Most common trigger: Coffee")
        check("history")
        tap("See the details")
        see("When cravings came")
        check("history-details")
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

    /** At least 4.5 to 1, the WCAG AA level for normal text, everywhere text can stand. */
    @Test
    fun textIsReadableOnEveryColor() {
        fun contrast(a: Color, b: Color): Float {
            val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
            return (high + .05f) / (low + .05f)
        }
        listOf(lightColors to lightScene, darkColors to darkScene).forEach { (colors, scene) ->
            val plain = listOf(colors.surfaceContainerLow, colors.surfaceContainerHigh, colors.secondaryContainer) + scene.sky + scene.page
            val pairs = listOf(colors.onSurface, colors.onSurfaceVariant, colors.primary).flatMap { text -> plain.map { text to it } } + listOf(
                colors.onPrimary to colors.primary, colors.onPrimaryContainer to colors.primaryContainer, colors.onSecondaryContainer to colors.secondaryContainer,
                colors.onSurface to colors.primaryContainer, colors.onSurface to colors.tertiaryContainer, colors.onTertiaryContainer to colors.tertiaryContainer,
                colors.tertiary to colors.tertiaryContainer,
            )
            pairs.forEach { (text, ground) -> assertTrue("$text on $ground: ${contrast(text, ground)}", contrast(text, ground) >= 4.5f) }
        }
    }
}
