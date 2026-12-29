package dev.steadyon.wear

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.protocol.DeviceContext
import dev.steadyon.protocol.EventMessage
import dev.steadyon.protocol.HelloMessage
import dev.steadyon.protocol.Snapshot
import dev.steadyon.protocol.SnapshotHabit
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.protocol.WatchState
import dev.steadyon.protocol.WatchStorage
import dev.steadyon.protocol.WatchTransport
import dev.steadyon.protocol.view
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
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
    private val today get() = device.now().toLocalDateTime(TimeZone.UTC).date

    @After
    fun close() = scope.cancel()

    private fun start(setUp: Boolean = true) {
        if (setUp) runBlocking {
            val habit = SnapshotHabit(device.newId(), Goal.Stop, today.minus(12, DateTimeUnit.DAY), 0, null, emptyList(), 3, null)
            engine.onSnapshot(Snapshot(device.newId(), 1, habit, emptyList(), emptyList()))
        }
        compose.setContent {
            val state by engine.state.collectAsState()
            WatchApp(state.view(today), state.session) { block -> scope.launch { engine.block() } }
        }
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun scrollTo(text: String) {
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

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onNodeWithText(text: String) = onNode(hasText(text))
}
