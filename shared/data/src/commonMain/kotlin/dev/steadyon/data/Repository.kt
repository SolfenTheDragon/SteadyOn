package dev.steadyon.data

import androidx.room3.executeSQL
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import dev.steadyon.domain.Event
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

    /** Erases every table, then rewrites the file so nothing can be recovered from its free space. */
    suspend fun deleteEverything() {
        write {
            dao.eraseEvents()
            dao.eraseHabits()
            dao.erasePlans()
            dao.eraseReasons()
            dao.eraseAlerts()
            dao.eraseSettings()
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
