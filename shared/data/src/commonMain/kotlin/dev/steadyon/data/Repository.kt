package dev.steadyon.data

import androidx.room3.executeSQL
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import dev.steadyon.domain.Alert
import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Habit
import dev.steadyon.domain.Stats
import dev.steadyon.domain.calculateStats
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.DeviceContext
import dev.steadyon.protocol.EventMessage
import dev.steadyon.protocol.MAX_ACKNOWLEDGED_IDS
import dev.steadyon.protocol.Snapshot
import dev.steadyon.protocol.decodeMessage
import dev.steadyon.protocol.encodeMessage
import dev.steadyon.protocol.snapshotHabit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.toLocalDateTime

enum class ReceiveResult {
    /** Stored, or already here. Acknowledged in the next snapshot. */
    Stored,

    /** Unknown dataset: kept apart until the person decides. Also acknowledged. */
    Held,

    /** From data the person erased. The next snapshot tells the watch to erase its copy. */
    Erased,
}

sealed interface ImportResult {
    data class Imported(val newEvents: Int) : ImportResult

    data object WrongPassphraseOrDamaged : ImportResult

    data object NotAnExport : ImportResult

    data object MadeByNewerApp : ImportResult
}

/** The only full copy of the data. Every change raises the snapshot revision in the same transaction. */
class Repository(private val db: SteadyOnDatabase, private val device: DeviceContext) {
    private val dao = db.dao()

    val habit: Flow<Habit?> = dao.watchHabit().map { it?.toHabit() }.distinctUntilChanged()
    val heldCount: Flow<Int> = dao.watchHeldCount().distinctUntilChanged()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val events: Flow<List<Event>> = habit.flatMapLatest { h ->
        if (h == null) flowOf(emptyList()) else dao.watchEvents(h.id).map { rows -> rows.mapNotNull { it.toEvent() } }
    }

    /** [ticks] should emit when the time or time zone changes enough to matter. */
    fun stats(ticks: Flow<Unit>): Flow<Stats?> = combine(habit, events, ticks) { h, e, _ ->
        h?.let { calculateStats(it, e, device.now(), timeZoneOrUtc(device.zoneId())) }
    }

    suspend fun saveHabit(habit: Habit) = write { dao.saveHabit(habit.toRow()) }

    suspend fun savePlan(plan: PlanRow) = write { dao.savePlan(plan) }

    suspend fun saveSetting(key: String, value: String) = write { dao.saveSetting(SettingRow(key, value)) }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun <T> forHabit(rows: (String) -> Flow<List<T>>): Flow<List<T>> =
        habit.map { it?.id }.distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(emptyList()) else rows(id) }

    val plans: Flow<List<PlanRow>> = forHabit(dao::watchPlans)
    val reasons: Flow<List<ReasonRow>> = forHabit(dao::watchReasons)
    val alerts: Flow<List<Alert>> = dao.watchAlerts().map { rows -> rows.map { it.toAlert() } }
    val session: Flow<CravingSessionRow?> = dao.watchSession()
    val settings: Flow<Map<String, String>> = dao.watchSettings().map { rows -> rows.associate { it.key to it.value } }

    suspend fun deletePlan(id: String) = write { dao.deletePlan(id) }

    suspend fun saveReason(reason: ReasonRow) = write { dao.saveReason(reason) }

    suspend fun deleteReason(id: String) = write { dao.deleteReason(id) }

    suspend fun saveAlert(alert: Alert) = write { dao.saveAlert(alert.toRow()) }

    suspend fun deleteAlert(id: String) = write { dao.deleteAlert(id) }

    suspend fun alertIgnored(id: String) = write {
        dao.alert(id)?.let { dao.saveAlert(it.copy(ignoredCount = it.ignoredCount + 1)) }
    }

    /** Any response, including "Not today", means the alert was noticed. */
    suspend fun alertAnswered(id: String) = write { dao.alert(id)?.let { dao.saveAlert(it.copy(ignoredCount = 0)) } }

    /**
     * Logs the craving when the timer starts, so it counts even if the person walks away. If a timer is already
     * running, for example after a double tap, it keeps going and nothing is added.
     */
    suspend fun startCraving(length: Duration = 3.minutes): Boolean = write {
        val habit = dao.habit() ?: return@write false
        if (dao.session() == null) {
            val craving = newEvent(habit.id, EventKind.Craving)
            store(craving)
            dao.saveSession(CravingSessionRow(cravingId = craving.id, endsAtMs = (device.now() + length).toEpochMilliseconds()))
        }
        true
    }

    /** Leaves the craving in history without an outcome. */
    suspend fun stopTimer() = write { dao.clearSession() }

    /** Records the answer and restarts the timer for the same craving. */
    suspend fun stillHere(length: Duration = 3.minutes) = answer(CravingOutcome.StillHere) { session ->
        dao.saveSession(session.copy(endsAtMs = (device.now() + length).toEpochMilliseconds()))
    }

    /** Returns the craving's ID so trigger and strength can be added, or null if it was already answered. */
    suspend fun passed(): String? = answer(CravingOutcome.Passed) { dao.clearSession() }?.targetId

    /** Returns what to undo, or null if the craving was already answered, so a double tap logs one use. */
    suspend fun usedDuringCraving(): List<Event>? = write {
        val session = dao.session() ?: return@write null
        val habit = dao.habit() ?: return@write null
        val outcome = newEvent(habit.id, EventKind.Correction).copy(targetId = session.cravingId, outcome = CravingOutcome.Used)
        val use = newEvent(habit.id, EventKind.Use)
        store(outcome)
        store(use)
        dao.clearSession()
        listOf(outcome, use)
    }

    /** For a slip, medication or check-in. Returns the event so it can be undone. */
    suspend fun logNow(kind: EventKind, quantity: Double? = null): Event? = write {
        require(!kind.refersToAnother)
        dao.habit()?.let { habit -> newEvent(habit.id, kind).copy(quantity = quantity).also { store(it) } }
    }

    /** Hides events by adding deletions. The originals stay stored. */
    suspend fun delete(events: List<Event>) = write {
        for (event in events) store(newEvent(event.habitId, EventKind.Deletion).copy(targetId = event.id))
    }

    /** Adds a correction with only the given fields. An empty [trigger] or [note] clears it. */
    suspend fun correct(
        eventId: String,
        trigger: String? = null,
        note: String? = null,
        strength: Int? = null,
        quantity: Double? = null,
        occurredAt: Instant? = null,
    ) = write {
        require(strength == null || strength in 1..5)
        val habit = dao.habit() ?: return@write
        store(
            newEvent(habit.id, EventKind.Correction).copy(
                targetId = eventId, trigger = trigger, note = note, strength = strength, quantity = quantity,
                newOccurredAt = occurredAt,
            ),
        )
    }

    private suspend fun answer(outcome: CravingOutcome, then: suspend (CravingSessionRow) -> Unit): Event? = write {
        val session = dao.session() ?: return@write null
        val habit = dao.habit() ?: return@write null
        val event = newEvent(habit.id, EventKind.Correction).copy(targetId = session.cravingId, outcome = outcome)
        store(event)
        then(session)
        event
    }

    private suspend fun store(event: Event) {
        dao.insertEvent(event.toRow(device.now()))
    }

    private fun newEvent(habitId: String, kind: EventKind) =
        Event(device.newId(), habitId, kind, device.now(), device.zoneId(), "phone")

    /** For events logged on this phone. */
    suspend fun log(events: List<Event>) = write { events.forEach { dao.insertEvent(it.toRow(device.now())) } }

    suspend fun receive(message: EventMessage): ReceiveResult = write { revision ->
        val status = dao.datasetStatus(message.datasetId)
        val habit = dao.habit()
        when {
            status == DatasetRow.ERASED -> ReceiveResult.Erased
            status == DatasetRow.CURRENT || (status == DatasetRow.ACCEPTED && habit != null) -> {
                // An accepted dataset used another habit ID. Version 1 has one habit, so its events belong there.
                val event = if (status == DatasetRow.ACCEPTED) message.event.copy(habitId = habit!!.id) else message.event
                dao.insertEvent(event.toRow(device.now()))
                acknowledge(event.id, revision)
                ReceiveResult.Stored
            }
            else -> {
                val now = device.now().toEpochMilliseconds()
                dao.holdEvent(HeldEventRow(message.event.id, message.datasetId, encodeMessage(message), now))
                acknowledge(message.event.id, revision)
                ReceiveResult.Held
            }
        }
    }

    /** Adds held events to the current habit. Their IDs stay the same, so nothing is counted twice. */
    suspend fun addHeldEvents(): Boolean = write {
        val habit = dao.habit() ?: return@write false
        for (row in dao.heldEvents()) {
            val message = decodeMessage(row.message) as? EventMessage ?: continue
            dao.insertEvent(message.event.copy(habitId = habit.id).toRow(device.now()))
            dao.saveDataset(DatasetRow(message.datasetId, DatasetRow.ACCEPTED))
        }
        dao.clearHeldEvents()
        true
    }

    /** Also refuses later events from the same old data, so the person is asked only once. */
    suspend fun discardHeldEvents() = write { refuseHeldDatasets() }

    private suspend fun refuseHeldDatasets() {
        dao.heldEvents().map { it.datasetId }.distinct().forEach { dao.saveDataset(DatasetRow(it, DatasetRow.ERASED)) }
        dao.clearHeldEvents()
    }

    suspend fun snapshot(): Snapshot = write(raiseRevision = false) { revision ->
        val habit = dao.habit()?.toHabit()
        val today = device.now().toLocalDateTime(timeZoneOrUtc(device.zoneId())).date
        Snapshot(
            datasetId = requireNotNull(dao.currentDatasetId()),
            revision = revision,
            habit = habit?.let { h ->
                val prompt = dao.plans(h.id).firstOrNull()?.response
                snapshotHabit(h, dao.events(h.id).mapNotNull { it.toEvent() }, today, prompt)
            },
            ackedEventIds = dao.recentReceipts(MAX_ACKNOWLEDGED_IDS),
            erasedDatasetIds = dao.erasedDatasetIds(),
        )
    }

    /** One encrypted file with the full history. The passphrase is never stored. */
    suspend fun export(passphrase: String): ByteArray {
        val content = write(raiseRevision = false) {
            val habit = dao.habit()
            val id = habit?.id.orEmpty()
            ExportContent(
                datasetIds = dao.ownDatasetIds(), habit = habit, events = dao.events(id), plans = dao.plans(id),
                reasons = dao.reasons(id), alerts = dao.alerts(id),
            )
        }
        return ExportFile.seal(content, passphrase)
    }

    /** Merges by ID. The file is fully checked first, and one transaction applies all of it or nothing. */
    suspend fun import(file: ByteArray, passphrase: String): ImportResult =
        when (val opened = ExportFile.open(file, passphrase)) {
            OpenResult.WrongPassphraseOrDamaged -> ImportResult.WrongPassphraseOrDamaged
            OpenResult.NotAnExport -> ImportResult.NotAnExport
            OpenResult.MadeByNewerApp -> ImportResult.MadeByNewerApp
            is OpenResult.Opened -> ImportResult.Imported(merge(opened.content))
        }

    private suspend fun merge(content: ExportContent): Int = write {
        // This phone's settings win. Without any, the file's are used.
        val habit = dao.habit() ?: content.habit?.also { dao.saveHabit(it) } ?: return@write 0
        val added = content.events.count { dao.insertEvent(it.copy(habitId = habit.id)) != -1L }
        dao.addPlans(content.plans.map { it.copy(habitId = habit.id) })
        dao.addReasons(content.reasons.map { it.copy(habitId = habit.id) })
        dao.addAlerts(content.alerts.map { it.copy(habitId = habit.id) })
        for (id in content.datasetIds) {
            if (dao.datasetStatus(id) != DatasetRow.CURRENT) dao.saveDataset(DatasetRow(id, DatasetRow.ACCEPTED))
        }
        // Watch events that were waiting for a decision belong to this data after all.
        val held = dao.heldEvents().filter { it.datasetId in content.datasetIds }
        for (row in held) {
            val message = decodeMessage(row.message) as? EventMessage ?: continue
            dao.insertEvent(message.event.copy(habitId = habit.id).toRow(Instant.fromEpochMilliseconds(row.receivedAtMs)))
            dao.deleteHeldEvent(row.id)
        }
        added
    }

    /** Erases every table, then rewrites the file so nothing can be recovered from its free space. */
    suspend fun deleteEverything() {
        write {
            dao.eraseEvents()
            dao.eraseHabits()
            dao.erasePlans()
            dao.eraseReasons()
            dao.eraseAlerts()
            dao.eraseSettings()
            dao.clearSession()
            dao.eraseReceipts()
            refuseHeldDatasets()
            dao.markDatasetsErased()
        }
        db.useWriterConnection {
            it.executeSQL("VACUUM")
            it.usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { statement -> statement.step() }
        }
    }

    private suspend fun acknowledge(eventId: String, revision: Long) {
        dao.saveReceipt(ReceiptRow(eventId, revision))
        dao.trimReceipts(MAX_ACKNOWLEDGED_IDS)
    }

    private suspend fun <T> write(raiseRevision: Boolean = true, block: suspend (revision: Long) -> T): T =
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                val stored = dao.revision()
                val revision = (stored ?: 0) + if (raiseRevision || stored == null) 1 else 0
                if (revision != stored) dao.saveSyncState(SyncStateRow(revision = revision))
                if (dao.currentDatasetId() == null) dao.saveDataset(DatasetRow(device.newId(), DatasetRow.CURRENT))
                block(revision)
            }
        }
}
