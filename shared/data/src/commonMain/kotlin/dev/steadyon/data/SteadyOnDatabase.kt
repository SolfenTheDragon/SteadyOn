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
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.Flow

const val DATABASE_FILE_NAME = "steadyon.db"

@Database(
    entities = [
        HabitRow::class, EventRow::class, PlanRow::class, ReasonRow::class, AlertRow::class, SettingRow::class,
        DatasetRow::class, HeldEventRow::class, ReceiptRow::class, SyncStateRow::class,
        CravingSessionRow::class, DailyLimitRow::class,
    ],
    version = 3,
)
@ConstructedBy(SteadyOnDatabaseConstructor::class)
abstract class SteadyOnDatabase : RoomDatabase() {
    abstract fun dao(): SteadyOnDao
}

@Suppress("KotlinNoActualForExpect")
expect object SteadyOnDatabaseConstructor : RoomDatabaseConstructor<SteadyOnDatabase> {
    override fun initialize(): SteadyOnDatabase
}

/** Adds the phone's own craving timer and remembers which alerts were already asked about. */
object Migration1To2 : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `alert` ADD COLUMN `asked` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `craving_session` " +
                "(`id` INTEGER NOT NULL, `cravingId` TEXT NOT NULL, `endsAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/** Adds the steps of a cutting-down schedule. */
object Migration2To3 : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_limit` " +
                "(`habitId` TEXT NOT NULL, `fromDate` TEXT NOT NULL, `perDay` INTEGER, PRIMARY KEY(`habitId`, `fromDate`))",
        )
    }
}

/** On an iPhone, SQLite's usual wait ends while data is still in the drive's own memory. Other systems ignore this. */
private class DurableDriver(private val bundled: BundledSQLiteDriver = BundledSQLiteDriver()) : SQLiteDriver by bundled {
    override fun open(fileName: String): SQLiteConnection =
        bundled.open(fileName).also { it.execSQL("PRAGMA fullfsync = 1") }
}

fun RoomDatabase.Builder<SteadyOnDatabase>.buildSteadyOn(context: CoroutineContext): SteadyOnDatabase =
    setDriver(DurableDriver())
        // Room's default can lose the newest entries when the battery dies, after the watch was told they arrived and
        // deleted its own copy. In this mode every entry is on the disk before saving counts as done.
        .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
        .setQueryCoroutineContext(context)
        .addMigrations(Migration1To2, Migration2To3)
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

    @Query("SELECT * FROM daily_limit WHERE habitId = :habitId ORDER BY fromDate")
    suspend fun limits(habitId: String): List<DailyLimitRow>

    @Query("SELECT * FROM daily_limit WHERE habitId = :habitId ORDER BY fromDate")
    fun watchLimits(habitId: String): Flow<List<DailyLimitRow>>

    @Upsert
    suspend fun saveLimits(limits: List<DailyLimitRow>)

    /** Dates are stored as YYYY-MM-DD, which sort as text. */
    @Query("DELETE FROM daily_limit WHERE habitId = :habitId AND fromDate >= :from")
    suspend fun deleteLimitsFrom(habitId: String, from: String)

    @Query("DELETE FROM daily_limit")
    suspend fun eraseLimits()

    @Upsert
    suspend fun savePlan(plan: PlanRow)

    @Query("SELECT * FROM plan WHERE habitId = :habitId ORDER BY position, id")
    suspend fun plans(habitId: String): List<PlanRow>

    @Query("SELECT * FROM plan WHERE habitId = :habitId ORDER BY position, id")
    fun watchPlans(habitId: String): Flow<List<PlanRow>>

    @Query("DELETE FROM plan WHERE id = :id")
    suspend fun deletePlan(id: String)

    @Upsert
    suspend fun saveReason(reason: ReasonRow)

    @Query("SELECT * FROM reason WHERE habitId = :habitId ORDER BY position, id")
    fun watchReasons(habitId: String): Flow<List<ReasonRow>>

    @Query("DELETE FROM reason WHERE id = :id")
    suspend fun deleteReason(id: String)

    @Upsert
    suspend fun saveAlert(alert: AlertRow)

    @Query("SELECT * FROM alert WHERE id = :id")
    suspend fun alert(id: String): AlertRow?

    @Query("SELECT * FROM alert ORDER BY minuteOfDay, id")
    fun watchAlerts(): Flow<List<AlertRow>>

    @Query("SELECT * FROM reason WHERE habitId = :habitId ORDER BY position, id")
    suspend fun reasons(habitId: String): List<ReasonRow>

    @Query("SELECT * FROM alert WHERE habitId = :habitId ORDER BY minuteOfDay, id")
    suspend fun alerts(habitId: String): List<AlertRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPlans(plans: List<PlanRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addReasons(reasons: List<ReasonRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAlerts(alerts: List<AlertRow>)

    @Query("SELECT id FROM dataset WHERE status IN ('current', 'accepted')")
    suspend fun ownDatasetIds(): List<String>

    @Query("DELETE FROM held_event WHERE id = :id")
    suspend fun deleteHeldEvent(id: String)

    @Query("DELETE FROM alert WHERE id = :id")
    suspend fun deleteAlert(id: String)

    @Upsert
    suspend fun saveSession(session: CravingSessionRow)

    @Query("SELECT * FROM craving_session WHERE id = 0")
    suspend fun session(): CravingSessionRow?

    @Query("SELECT * FROM craving_session WHERE id = 0")
    fun watchSession(): Flow<CravingSessionRow?>

    @Query("DELETE FROM craving_session")
    suspend fun clearSession()

    @Query("SELECT * FROM setting")
    fun watchSettings(): Flow<List<SettingRow>>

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
