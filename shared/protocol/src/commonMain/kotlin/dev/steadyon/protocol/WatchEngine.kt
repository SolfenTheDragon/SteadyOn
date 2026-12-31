package dev.steadyon.protocol

import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.WakingHours
import dev.steadyon.domain.effectiveEvents
import dev.steadyon.domain.localDate
import dev.steadyon.domain.nextFits
import dev.steadyon.domain.unitsUsed
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val MAX_ERASED_IDS = 20
val CRAVING_TIMER = 3.minutes
val ANSWER_WINDOW = 10.minutes

data class OutboxItem(val datasetId: String, val event: Event)

/** A running craving timer. Storing the end time lets it survive a restart. */
data class CravingSession(val datasetId: String, val habitId: String, val cravingId: String, val endsAt: Instant)

/** Everything the watch keeps. Always saved as a whole. */
data class WatchState(
    val watchId: String,
    val snapshot: Snapshot? = null,
    val outbox: List<OutboxItem> = emptyList(),
    val erasedDatasetIds: List<String> = emptyList(),
    val session: CravingSession? = null,
)

/** Applies a snapshot by the steps under "Watch rules" in docs/PROTOCOL.md. */
fun WatchState.receive(incoming: Snapshot): WatchState {
    val erased = (erasedDatasetIds + incoming.erasedDatasetIds).distinct().takeLast(MAX_ERASED_IDS)
    val cleaned = copy(
        erasedDatasetIds = erased,
        outbox = outbox.filter { it.datasetId !in erased },
        snapshot = snapshot?.takeIf { it.datasetId !in erased },
        session = session?.takeIf { it.datasetId !in erased },
    )
    if (incoming.datasetId in erased) return cleaned

    val acked = incoming.ackedEventIds.toHashSet()
    val saved = cleaned.snapshot
    val isNewer = saved == null || saved.datasetId != incoming.datasetId || incoming.revision >= saved.revision
    return cleaned.copy(
        outbox = cleaned.outbox.filter { it.event.id !in acked },
        snapshot = if (isNewer) incoming else saved,
    )
}

/**
 * The timer to show. One left unanswered for ten minutes is over: the craving stays logged without an outcome, and
 * the next one can start. An end time further off than the timer is long means the clock was moved back.
 */
fun WatchState.activeSession(now: Instant): CravingSession? =
    session?.takeIf { it.endsAt - now in -ANSWER_WINDOW..CRAVING_TIMER + 1.minutes }

/** What the watch shows: the snapshot plus events the phone has not confirmed. */
data class WatchView(
    val configured: Boolean,
    val goal: Goal?,
    /** Null during the practice period. */
    val days: Int?,
    val cravingsPassed: Int,
    val planPrompt: String?,
    val waitingToSync: Boolean,
    val vaping: Boolean = false,
    val planTrigger: String? = null,
    val triggers: List<String> = emptyList(),
    /** Null unless cutting down on cigarettes. Also counted before the start date. */
    val usedToday: Double? = null,
    val usualPerDay: Double? = null,
    /** Today's number from the schedule. */
    val limit: Int? = null,
    /** When today's last one was logged. */
    val lastToday: Instant? = null,
    val hours: WakingHours? = null,
)

fun WatchState.view(today: LocalDate): WatchView {
    val waiting = outbox.isNotEmpty()
    val habit = snapshot?.habit ?: return WatchView(false, null, null, 0, null, waiting)
    val pending = outbox.filter { it.datasetId == snapshot.datasetId && it.event.habitId == habit.habitId }.map { it.event }
    val quitDate = habit.quitDate
    val days = if (quitDate == null || quitDate > today) {
        null
    } else {
        val dates = habit.recentUseDates + effectiveEvents(pending).filter { it.unitsUsed > 0 }.map { it.localDate }
        val used = habit.useDaysBefore + dates.filter { it >= quitDate && it < today }.distinct().size
        maxOf(0, quitDate.daysUntil(today) - used)
    }
    // From the stop day on, only days count, also if it comes while the phone is away.
    val amounts = habit.recentAmounts?.takeIf { habit.goal == Goal.CutDown || quitDate == null || today < quitDate }
    val synced = amounts?.filter { it.date == today }.orEmpty()
    val unsent = effectiveEvents(pending).filter { it.unitsUsed > 0 && it.localDate == today }
    val times = synced.mapNotNull { it.lastMs }.map(Instant::fromEpochMilliseconds) + unsent.map { it.occurredAt }
    return WatchView(
        true, habit.goal, days, habit.cravingsPassed + pendingPassed(pending), habit.planPrompt, waiting, habit.vaping,
        habit.planTrigger, habit.triggers, amounts?.let { synced.sumOf { it.amount } + unsent.sumOf { it.unitsUsed } }, habit.usualPerDay,
        amounts?.let { habit.limits.filter { it.from <= today }.maxByOrNull { it.from }?.perDay }, times.maxOrNull(), habit.hours,
    )
}

/** The craving itself may already be on the phone while its outcome is still waiting here. */
private fun pendingPassed(pending: List<Event>): Int {
    val deleted = pending.filter { it.kind == EventKind.Deletion }.mapNotNull { it.targetId }.toSet()
    return pending
        .filter { it.outcome != null && it.id !in deleted }
        .filter { it.kind == EventKind.Craving || it.kind == EventKind.Correction }
        .groupBy { if (it.kind == EventKind.Correction) it.targetId!! else it.id }
        .count { (cravingId, changes) ->
            cravingId !in deleted &&
                changes.maxWith(
                    compareBy<Event>({ it.kind == EventKind.Correction }, { it.occurredAt }, { it.id }),
                ).outcome == CravingOutcome.Passed
        }
}

/** The phone's rule. Never a prompt: it is null once that time has come. */
fun WatchView.nextFits(now: Instant, zone: TimeZone): LocalTime? {
    if (limit == null || hours == null || lastToday == null || (usedToday ?: 0.0) >= limit) return null
    return nextFits(limit, lastToday, now, zone, hours)
}

interface WatchStorage {
    fun load(): WatchState?

    /** Must be atomic and must not return before the data is safely stored. */
    fun save(state: WatchState)
}

/** The watch's side of the link. Sending is best effort; the outbox is what guarantees delivery. */
interface WatchTransport {
    suspend fun sendEvent(message: EventMessage)
    suspend fun sendHello(message: HelloMessage)
}

interface DeviceContext {
    fun now(): Instant
    fun zoneId(): String
    fun newId(): String
}

/**
 * What one tap logged. [undoIds] are the events that undoing deletes, and [about] is the event a trigger is added to.
 * Holds its own dataset, in case the phone is reinstalled meanwhile.
 */
data class LogReceipt(val datasetId: String, val habitId: String, val about: String, val undoIds: List<String>)

private val RESEND_PAUSE = 30.seconds

class WatchEngine(
    private val storage: WatchStorage,
    private val transport: WatchTransport,
    private val device: DeviceContext,
    private val timerLength: Duration = CRAVING_TIMER,
) {
    private val mutex = Mutex()
    private val current = MutableStateFlow(storage.load() ?: WatchState(device.newId()).also(storage::save))
    private val lastSent = HashMap<String, Instant>()
    val state: StateFlow<WatchState> = current.asStateFlow()

    suspend fun onLaunch() {
        attempt { transport.sendHello(HelloMessage(state.value.watchId)) }
        resendAll()
    }

    suspend fun onSnapshot(snapshot: Snapshot) {
        change { it.receive(snapshot) to emptyList() }
        // The pause stops a busy exchange from resending events whose confirmation is already on its way.
        val now = device.now()
        val due = mutex.withLock {
            current.value.outbox.filter { item ->
                val sent = lastSent[item.event.id]
                sent == null || (now - sent).absoluteValue > RESEND_PAUSE
            }
        }
        send(due)
    }

    /** Safe to repeat: the phone ignores IDs it already has. */
    suspend fun resendAll() = send(state.value.outbox)

    /**
     * Logs the craving when the timer starts, so it counts even if the person walks away. A timer that is still
     * active is kept, so a double tap or a tap on the tile adds nothing.
     */
    suspend fun startCraving(): CravingSession? {
        val saved = change { state ->
            if (state.activeSession(device.now()) != null) return@change state to emptyList()
            val craving = state.newItem(EventKind.Craving) ?: return@change null
            val session = CravingSession(craving.datasetId, craving.event.habitId, craving.event.id, device.now() + timerLength)
            state.copy(session = session) to listOf(craving)
        } ?: return null
        return saved.session
    }

    /** Leaves the craving logged without an outcome. The receipt can undo it, for a timer opened by accident. */
    suspend fun stopTimer(): LogReceipt? = finish { emptyList() }

    suspend fun passed(): LogReceipt? = finish { listOf(outcome(it, CravingOutcome.Passed)) }

    /** Returns null when the timer was already answered, so a double tap counts once. */
    private suspend fun finish(answer: WatchState.(CravingSession) -> List<OutboxItem>): LogReceipt? {
        var receipt: LogReceipt? = null
        change { state ->
            val session = state.session ?: return@change null
            receipt = LogReceipt(session.datasetId, session.habitId, session.cravingId, listOf(session.cravingId))
            state.copy(session = null) to state.answer(session)
        }
        return receipt
    }

    /** Records the answer and restarts the timer for the same craving. */
    suspend fun stillHere() {
        change { state ->
            val session = state.session ?: return@change null
            state.copy(session = session.copy(endsAt = device.now() + timerLength)) to
                listOf(state.outcome(session, CravingOutcome.StillHere))
        }
    }

    /** Returns null when the timer was already answered, so a double tap logs one use. */
    suspend fun usedDuringCraving(): LogReceipt? {
        var items = emptyList<OutboxItem>()
        val craving = finish { session ->
            listOf(outcome(session, CravingOutcome.Used), item(session.datasetId, session.habitId, EventKind.Use)).also { items = it }
        } ?: return null
        return craving.copy(about = items.last().event.id, undoIds = items.map { it.event.id })
    }

    suspend fun slipped(): LogReceipt? = logOne(EventKind.Use)

    suspend fun usedMedication(): LogReceipt? = logOne(EventKind.Medication)

    suspend fun undo(log: LogReceipt) {
        change { state ->
            state to log.undoIds.map { id ->
                val deletion = state.item(log.datasetId, log.habitId, EventKind.Deletion)
                deletion.copy(event = deletion.event.copy(targetId = id))
            }
        }
    }

    /** The answer to "What set it off?". */
    suspend fun nameTrigger(log: LogReceipt, trigger: String) {
        change { state ->
            val correction = state.item(log.datasetId, log.habitId, EventKind.Correction)
            state to listOf(correction.copy(event = correction.event.copy(targetId = log.about, trigger = trigger)))
        }
    }

    private suspend fun logOne(kind: EventKind): LogReceipt? {
        var receipt: LogReceipt? = null
        change { state ->
            val created = state.newItem(kind) ?: return@change null
            receipt = LogReceipt(created.datasetId, created.event.habitId, created.event.id, listOf(created.event.id))
            state to listOf(created)
        }
        return receipt
    }

    /** Uses the session's own dataset, in case the phone was reinstalled while the timer ran. */
    private fun WatchState.outcome(session: CravingSession, result: CravingOutcome): OutboxItem {
        val item = item(session.datasetId, session.habitId, EventKind.Correction)
        return item.copy(event = item.event.copy(targetId = session.cravingId, outcome = result))
    }

    private fun WatchState.newItem(kind: EventKind): OutboxItem? {
        val habit = snapshot?.habit ?: return null
        return item(snapshot.datasetId, habit.habitId, kind)
    }

    private fun WatchState.item(datasetId: String, habitId: String, kind: EventKind) =
        OutboxItem(datasetId, Event(device.newId(), habitId, kind, device.now(), device.zoneId(), "watch:$watchId"))

    /**
     * Runs one change at a time. New events are saved with the state before this returns, so callers may confirm
     * or vibrate afterwards. Events for an erased dataset are dropped. Returns null if [block] did nothing.
     */
    private suspend fun change(block: (WatchState) -> Pair<WatchState, List<OutboxItem>>?): WatchState? {
        var added = emptyList<OutboxItem>()
        val next = mutex.withLock {
            val before = current.value
            val (changed, items) = block(before) ?: return null
            added = items.filter { it.datasetId !in changed.erasedDatasetIds }
            val after = changed.copy(outbox = changed.outbox + added)
            if (after != before) {
                storage.save(after)
                current.value = after
            }
            after
        }
        send(added)
        return next
    }

    private suspend fun send(items: List<OutboxItem>) {
        for (item in items) {
            mutex.withLock { lastSent[item.event.id] = device.now() }
            attempt { transport.sendEvent(EventMessage(state.value.watchId, item.datasetId, item.event)) }
        }
        mutex.withLock { lastSent.keys.retainAll(current.value.outbox.mapTo(HashSet()) { it.event.id }) }
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The phone is away. The event stays in the outbox and is sent again later.
        }
    }
}

@Serializable
private data class WatchStateWire(
    val watchId: String,
    val snapshot: String? = null,
    val outbox: List<OutboxWire> = emptyList(),
    val erased: List<String> = emptyList(),
    val session: SessionWire? = null,
)

@Serializable
private data class OutboxWire(val datasetId: String, val event: EventWire)

@Serializable
private data class SessionWire(val datasetId: String, val habitId: String, val cravingId: String, val endsAtMs: Long)

private val stateJson = Json { ignoreUnknownKeys = true; explicitNulls = false }

fun encodeWatchState(state: WatchState): String = stateJson.encodeToString(
    WatchStateWire(
        state.watchId,
        state.snapshot?.let(::encodeMessage),
        state.outbox.map { OutboxWire(it.datasetId, it.event.toWire()) },
        state.erasedDatasetIds,
        state.session?.let { SessionWire(it.datasetId, it.habitId, it.cravingId, it.endsAt.toEpochMilliseconds()) },
    ),
)

/** Returns null if the file is damaged. The caller should keep the damaged file aside, not overwrite it silently. */
fun decodeWatchState(text: String): WatchState? = try {
    val wire = stateJson.decodeFromString<WatchStateWire>(text)
    WatchState(
        wire.watchId,
        wire.snapshot?.let { decodeMessage(it) as? Snapshot },
        wire.outbox.map { OutboxItem(it.datasetId, it.event.toEvent()) },
        wire.erased,
        wire.session?.let { CravingSession(it.datasetId, it.habitId, it.cravingId, Instant.fromEpochMilliseconds(it.endsAtMs)) },
    )
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
