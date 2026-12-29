package dev.steadyon.data

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.Upsert
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.Flow

const val DATABASE_FILE_NAME = "steadyon.db"

@Database(
    entities = [
        HabitRow::class, EventRow::class, PlanRow::class, ReasonRow::class, AlertRow::class, SettingRow::class,
        DatasetRow::class, HeldEventRow::class, ReceiptRow::class, SyncStateRow::class,
    ],
    version = 1,
)
@ConstructedBy(SteadyOnDatabaseConstructor::class)
abstract class SteadyOnDatabase : RoomDatabase() {
    abstract fun dao(): SteadyOnDao
}

@Suppress("KotlinNoActualForExpect")
expect object SteadyOnDatabaseConstructor : RoomDatabaseConstructor<SteadyOnDatabase> {
    override fun initialize(): SteadyOnDatabase
}

fun RoomDatabase.Builder<SteadyOnDatabase>.buildSteadyOn(context: CoroutineContext): SteadyOnDatabase =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(context)
        .build()

@Dao
interface SteadyOnDao {
    /** Returns -1 when the ID is already stored. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvent(event: EventRow): Long

    @Query("SELECT * FROM event WHERE habitId = :habitId")
    suspend fun events(habitId: String): List<EventRow>

    @Query("SELECT * FROM event WHERE habitId = :habitId")
    fun watchEvents(habitId: String): Flow<List<EventRow>>

    @Upsert
    suspend fun saveHabit(habit: HabitRow)

    /** Version 1 has a single habit. */
    @Query("SELECT * FROM habit ORDER BY id LIMIT 1")
    suspend fun habit(): HabitRow?

    @Query("SELECT * FROM habit ORDER BY id LIMIT 1")
    fun watchHabit(): Flow<HabitRow?>

    @Upsert
    suspend fun savePlan(plan: PlanRow)

    @Query("SELECT * FROM plan WHERE habitId = :habitId ORDER BY position, id")
    suspend fun plans(habitId: String): List<PlanRow>

    @Upsert
    suspend fun saveSetting(setting: SettingRow)

    @Query("SELECT value FROM setting WHERE `key` = :key")
    suspend fun setting(key: String): String?

    @Upsert
    suspend fun saveDataset(dataset: DatasetRow)

    @Query("SELECT status FROM dataset WHERE id = :id")
    suspend fun datasetStatus(id: String): String?

    @Query("SELECT id FROM dataset WHERE status = 'current'")
    suspend fun currentDatasetId(): String?

    @Query("SELECT id FROM dataset WHERE status = 'erased' ORDER BY rowid DESC LIMIT 20")
    suspend fun erasedDatasetIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun holdEvent(event: HeldEventRow): Long

    @Query("SELECT * FROM held_event ORDER BY receivedAtMs, id")
    suspend fun heldEvents(): List<HeldEventRow>

    @Query("SELECT COUNT(*) FROM held_event")
    fun watchHeldCount(): Flow<Int>

    @Query("DELETE FROM held_event")
    suspend fun clearHeldEvents()

    @Upsert
    suspend fun saveReceipt(receipt: ReceiptRow)

    @Query("SELECT eventId FROM receipt ORDER BY revision DESC, eventId LIMIT :limit")
    suspend fun recentReceipts(limit: Int): List<String>

    @Query("DELETE FROM receipt WHERE eventId NOT IN (SELECT eventId FROM receipt ORDER BY revision DESC, eventId LIMIT :keep)")
    suspend fun trimReceipts(keep: Int)

    @Upsert
    suspend fun saveSyncState(state: SyncStateRow)

    @Query("SELECT revision FROM sync_state WHERE id = 0")
    suspend fun revision(): Long?

    @Query("DELETE FROM event")
    suspend fun eraseEvents()

    @Query("DELETE FROM habit")
    suspend fun eraseHabits()

    @Query("DELETE FROM plan")
    suspend fun erasePlans()

    @Query("DELETE FROM reason")
    suspend fun eraseReasons()

    @Query("DELETE FROM alert")
    suspend fun eraseAlerts()

    @Query("DELETE FROM setting")
    suspend fun eraseSettings()

    @Query("DELETE FROM receipt")
    suspend fun eraseReceipts()

    @Query("UPDATE dataset SET status = 'erased'")
    suspend fun markDatasetsErased()
}
