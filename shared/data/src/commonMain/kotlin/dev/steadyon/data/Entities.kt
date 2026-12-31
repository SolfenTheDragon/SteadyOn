package dev.steadyon.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "habit")
@Serializable
data class HabitRow(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val goal: String,
    val unit: String,
    val baselineUnitsPerDay: Double?,
    val costPerUnitMicros: Long?,
    val currency: String,
    val quitDate: String?,
    val contentPackId: String,
)

/** Append-only. The DAO has no update, and deletes only when erasing everything. */
@Entity(tableName = "event", indices = [Index("habitId", "occurredAtMs"), Index("targetId")])
@Serializable
data class EventRow(
    @PrimaryKey val id: String,
    val habitId: String,
    val kind: String,
    val occurredAtMs: Long,
    val zoneId: String,
    val source: String,
    val schemaVersion: Int,
    val quantity: Double?,
    val strength: Int?,
    @ColumnInfo(name = "triggerId") val trigger: String?,
    val note: String?,
    val outcome: String?,
    val targetId: String?,
    val newOccurredAtMs: Long?,
    val newZoneId: String?,
    /** When this phone stored the event. Shows when a watch clock was wrong. */
    val receivedAtMs: Long,
)

@Entity(tableName = "plan")
@Serializable
data class PlanRow(
    @PrimaryKey val id: String,
    val habitId: String,
    @ColumnInfo(name = "triggerId") val trigger: String,
    val response: String,
    val position: Int,
)

@Entity(tableName = "reason")
@Serializable
data class ReasonRow(@PrimaryKey val id: String, val habitId: String, val text: String, val position: Int)

@Entity(tableName = "alert")
@Serializable
data class AlertRow(
    @PrimaryKey val id: String,
    val habitId: String,
    val minuteOfDay: Int,
    /** Bit 0 is Monday, bit 6 is Sunday. */
    val days: Int,
    val enabled: Boolean,
    val ignoredCount: Int,
    @ColumnInfo(defaultValue = "0") val asked: Boolean,
)

/**
 * One step of a cutting-down schedule: the day's number from [fromDate] until the next step. Null ends the schedule.
 * Stored, not worked out again, so changing next week never changes what last week was measured against.
 */
@Entity(tableName = "daily_limit", primaryKeys = ["habitId", "fromDate"])
@Serializable
data class DailyLimitRow(val habitId: String, val fromDate: String, val perDay: Int?)

/** The craving timer running on this phone. At most one row. Storing the end time lets it survive a restart. */
@Entity(tableName = "craving_session")
data class CravingSessionRow(@PrimaryKey val id: Int = 0, val cravingId: String, val endsAtMs: Long)

@Entity(tableName = "setting")
data class SettingRow(@PrimaryKey val key: String, val value: String)

@Entity(tableName = "dataset")
data class DatasetRow(@PrimaryKey val id: String, val status: String) {
    companion object {
        const val CURRENT = "current"
        const val ACCEPTED = "accepted"

        /** A random ID with no personal meaning, kept so an old watch can't bring erased data back. */
        const val ERASED = "erased"
    }
}

/** Events from an unknown dataset, waiting for the person to add or discard them. */
@Entity(tableName = "held_event")
data class HeldEventRow(@PrimaryKey val id: String, val datasetId: String, val message: String, val receivedAtMs: Long)

@Entity(tableName = "receipt")
data class ReceiptRow(@PrimaryKey val eventId: String, val revision: Long)

@Entity(tableName = "sync_state")
data class SyncStateRow(@PrimaryKey val id: Int = 0, val revision: Long)
