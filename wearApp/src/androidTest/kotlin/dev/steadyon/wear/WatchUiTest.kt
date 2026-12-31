package dev.steadyon.wear

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.WakingHours
import dev.steadyon.protocol.DayAmount
import dev.steadyon.protocol.DeviceContext
import dev.steadyon.protocol.EventMessage
import dev.steadyon.protocol.HelloMessage
import dev.steadyon.protocol.Snapshot
import dev.steadyon.protocol.SnapshotHabit
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.protocol.WatchState
import dev.steadyon.protocol.WatchStorage
import dev.steadyon.protocol.WatchTransport
import dev.steadyon.protocol.activeSession
import dev.steadyon.protocol.nextFits
import dev.steadyon.protocol.view
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The real screens and watch engine with the phone always away. The installed app's own data isn't touched. */
@RunWith(AndroidJUnit4::class)
class WatchUiTest {
    @get:Rule val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val device = object : DeviceContext {
        override fun now() = AndroidDevice.now()
        override fun zoneId() = "UTC"
        override fun newId() = UUID.randomUUID().toString()
    }
    private val away = object : WatchTransport {
        override suspend fun sendEvent(message: EventMessage) = error("Phone away")
        override suspend fun sendHello(message: HelloMessage) = error("Phone away")
    }
    private val memory = object : WatchStorage {
        private var saved: WatchState? = null
        override fun load() = saved
        override fun save(state: WatchState) { saved = state }
    }
    private val engine = WatchEngine(memory, away, device)
    private var opening by mutableStateOf(false)
    private var openings by mutableIntStateOf(0)
    private val today get() = device.now().toLocalDateTime(TimeZone.UTC).date

    @After
    fun close() = scope.cancel()

    private fun start(setUp: Boolean = true, change: (SnapshotHabit) -> SnapshotHabit = { it }) {
        if (setUp) runBlocking {
            val habit = SnapshotHabit(device.newId(), Goal.Stop, today.minus(12, DateTimeUnit.DAY), 0, null, emptyList(), 3, null)
            engine.onSnapshot(Snapshot(device.newId(), 1, change(habit), emptyList(), emptyList()))
        }
        compose.setContent {
            val state by engine.state.collectAsState()
            WatchApp(state.view(today), state.activeSession(device.now()), opening, openings, state.view(today).nextFits(device.now(), TimeZone.of(device.zoneId())), change = { block -> scope.launch { engine.block() } })
        }
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun scrollTo(text: String) {
        // The timer's button stays in place outside the pages, so there is nothing to scroll.
        val fixed = hasText(text) and !hasAnyAncestor(hasScrollToNodeAction())
        if (compose.onAllNodes(fixed).fetchSemanticsNodes().isNotEmpty()) return
        if (compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        }
    }

    private fun tap(text: String) {
        compose.waitForIdle()
        scrollTo(text)
        waitFor(text)
        compose.onNode(hasText(text) and hasClickAction()).assertIsDisplayed().performClick()
    }

    private fun waiting() = engine.state.value.outbox.map { it.event }

    private fun waitForEvents(count: Int) = compose.waitUntil(10_000) { waiting().size == count }

    @Test
    fun withoutAPhoneSetupItSaysWhatToDo() {
        start(setUp = false)
        compose.onNodeWithText("Open SteadyOn on your phone to set it up.").assertIsDisplayed()
    }

    @Test
    fun aPassedCravingIsCountedWhileThePhoneIsAway() {
        start()
        compose.onNodeWithText("12").assertIsDisplayed()
        tap("Craving")
        waitFor("How is it?")
        tap("How is it?")
        tap("It passed")
        waitForEvents(2)
        assertEquals(listOf(EventKind.Craving, EventKind.Correction), waiting().map { it.kind })
        assertEquals(CravingOutcome.Passed, waiting().last().outcome)
        waitFor("You got through it")
        compose.onNodeWithText("4 cravings passed").assertExists()
        tap("Skip")
        waitFor("12")
        scrollTo("Cravings passed: 4")
        compose.onNodeWithText("Cravings passed: 4").assertIsDisplayed()
        scrollTo("Waiting to sync")
        compose.onNodeWithText("Waiting to sync").assertIsDisplayed()
    }

    @Test
    fun aSlipCanBeUndone() {
        start()
        tap("Slipped")
        waitForEvents(1)
        assertEquals(EventKind.Use, waiting().single().kind)
        tap("Undo")
        waitForEvents(2)
        assertEquals(waiting()[0].id, waiting()[1].targetId)
        assertEquals(EventKind.Deletion, waiting()[1].kind)
        waitFor("12")
    }

    @Test
    fun smokingDuringACravingCanBeUndone() {
        start()
        tap("Craving")
        waitFor("How is it?")
        tap("How is it?")
        tap("I smoked")
        waitForEvents(3)
        assertEquals(listOf(EventKind.Craving, EventKind.Correction, EventKind.Use), waiting().map { it.kind })
        tap("Undo")
        waitForEvents(5)
    }

    @Test
    fun aDoubleTapOnMedicationLogsOne() {
        start()
        tap("Used medication")
        waitForEvents(1)
        tap("Medication logged")
        compose.waitForIdle()
        assertEquals(EventKind.Medication, waiting().single().kind)
    }

    @Test
    fun stillHereRestartsTheSameCraving() {
        start()
        tap("Craving")
        waitFor("How is it?")
        tap("How is it?")
        tap("Still here")
        waitForEvents(2)
        waitFor("How is it?")
        assertEquals(CravingOutcome.StillHere, waiting().last().outcome)
        assertEquals(waiting()[0].id, engine.state.value.session?.cravingId)
    }

    @Test
    fun stoppingTheTimerKeepsTheCravingWithoutAnAnswer() {
        start()
        tap("Craving")
        waitFor("How is it?")
        tap("How is it?")
        tap("Stop timer")
        waitFor("12")
        assertEquals(EventKind.Craving, waiting().single().kind)
        assertNull(engine.state.value.session)
    }

    @Test
    fun aCravingOpenedByAccidentCanBeUndone() {
        start()
        tap("Craving")
        waitFor("How is it?")
        tap("How is it?")
        tap("Stop timer")
        tap("Undo that craving")
        waitForEvents(2)
        assertEquals(EventKind.Deletion, waiting()[1].kind)
        assertEquals(waiting()[0].id, waiting()[1].targetId)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Undo that craving")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun medicationCanBeUndone() {
        start()
        tap("Used medication")
        waitForEvents(1)
        tap("Undo")
        waitForEvents(2)
        assertEquals(waiting()[0].id, waiting()[1].targetId)
        tap("Used medication")
        waitForEvents(3)
    }

    @Test
    fun theTriggerQuestionOffersTheMostUsedFirstAndIsAnsweredOnce() {
        start { it.copy(triggers = listOf("stress", "Night shift")) }
        tap("Craving")
        tap("How is it?")
        tap("It passed")
        waitFor("What set it off?")
        scrollTo("Night shift")
        compose.onNodeWithText("Night shift").assertExists()
        tap("More")
        tap("Waking up")
        waitForEvents(3)
        assertEquals("waking", waiting().last().trigger)
        assertEquals(waiting()[0].id, waiting().last().targetId)
        waitFor("12")
    }

    @Test
    fun aSlipCanBeExplained() {
        start()
        tap("Slipped")
        tap("What set it off?")
        tap("Coffee")
        waitForEvents(2)
        assertEquals("coffee", waiting()[1].trigger)
        assertEquals(waiting()[0].id, waiting()[1].targetId)
        // Undo is still offered afterwards.
        tap("Undo")
        waitForEvents(3)
    }

    @Test
    fun stillHereOffersThePersonsPlanNext() {
        start { it.copy(planPrompt = "Take a short walk", planTrigger = "coffee") }
        tap("Craving")
        waitFor("Let it pass")
        tap("How is it?")
        tap("Still here")
        waitFor("If coffee, then take a short walk")
        compose.onNodeWithText("If coffee, then take a short walk", substring = true).assertIsDisplayed()
        tap("How is it?")
        tap("Still here")
        waitFor("Move a little")
    }

    @Test
    fun withoutAPlanTheNextToolIsMoving() {
        start()
        tap("Craving")
        tap("How is it?")
        tap("Still here")
        waitFor("Move a little")
        compose.onNodeWithText("Your plan").assertDoesNotExist()
    }

    @Test
    fun cuttingDownShowsTodaysAmountAndNeverWhatIsLeft() {
        start { it.copy(goal = Goal.CutDown, recentAmounts = listOf(DayAmount(today, 4.0)), usualPerDay = 12.0) }
        compose.onNodeWithText("4").assertIsDisplayed()
        compose.onNodeWithText("today, usually 12").assertIsDisplayed()
        tap("I smoked")
        waitForEvents(1)
        tap("Undo")
        waitForEvents(2)
        waitFor("4")
        runBlocking { engine.slipped() }
        waitFor("5")
        scrollTo("Days without smoking: 12")
        compose.onNodeWithText("Days without smoking: 12").assertExists()
        compose.onNode(hasText("left", substring = true)).assertDoesNotExist()
    }

    @Test
    fun aScheduleShowsTheNumberWithoutTheWordingForASlip() {
        start {
            it.copy(
                quitDate = today.plus(9, DateTimeUnit.DAY), recentAmounts = listOf(DayAmount(today, 4.0, 1)), usualPerDay = 12.0,
                limits = listOf(DailyLimit(today, 12)), hours = WakingHours(LocalTime(7, 0), LocalTime(23, 0)),
            )
        }
        compose.onNodeWithText("of 12 today").assertIsDisplayed()
        tap("I smoked")
        waitFor("Logged. 5 of 12 today.")
        compose.onNode(hasText("Everything", substring = true)).assertDoesNotExist()
        tap("Undo")
        waitFor("of 12 today")
        compose.onNodeWithText("4").assertIsDisplayed()
    }

    @Test
    fun aDoubleTapOnSlippedLogsOne() {
        start()
        scrollTo("Slipped")
        val slipped = compose.onNode(hasText("Slipped") and hasClickAction())
        // Both taps land before the screen can change.
        val click = slipped.fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.runOnUiThread {
            click()
            click()
        }
        waitFor("Undo")
        assertEquals(EventKind.Use, waiting().single().kind)
    }

    @Test
    fun openingFromTheTileGoesStraightToTheTimer() {
        opening = true
        start()
        compose.waitForIdle()
        // Nothing to tap by mistake while the craving is being saved.
        compose.onNode(hasClickAction()).assertDoesNotExist()
        openings++
        runBlocking { engine.startCraving() }
        opening = false
        waitFor("How is it?")
        // Tapping it again from the result screen returns to the running timer.
        tap("How is it?")
        waitFor("It passed")
        openings++
        runBlocking { engine.startCraving() }
        waitFor("How is it?")
        assertEquals(EventKind.Craving, waiting().single().kind)
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onNodeWithText(text: String, substring: Boolean = false) = onNode(hasText(text, substring))
}
