package dev.steadyon.protocol

import dev.steadyon.domain.CravingOutcome
import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.WakingHours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

const val PROTOCOL_VERSION = 1
const val MAX_ACKNOWLEDGED_IDS = 200
const val MAX_PLAN_PROMPT_LENGTH = 120
const val MAX_TRIGGER_LENGTH = 40

/** See docs/PROTOCOL.md. The Swift app has its own copy of these types. */
sealed interface Message

data class EventMessage(val watchId: String, val datasetId: String, val event: Event) : Message

data class HelloMessage(val watchId: String) : Message

data class Snapshot(
    val datasetId: String,
    val revision: Long,
    val habit: SnapshotHabit?,
    val ackedEventIds: List<String> = emptyList(),
    val erasedDatasetIds: List<String> = emptyList(),
) : Message

/** Present once onboarding is finished. */
data class SnapshotHabit(
    val habitId: String,
    val goal: Goal,
    val quitDate: LocalDate?,
    val useDaysBefore: Int,
    val recentFrom: LocalDate?,
    val recentUseDates: List<LocalDate>,
    val cravingsPassed: Int,
    val planPrompt: String?,
    val vaping: Boolean = false,
    /** The plan's trigger: a stored ID, or the person's own words. */
    val planTrigger: String? = null,
    /** The person's own, most used first. The watch adds the standard ones after them. */
    val triggers: List<String> = emptyList(),
    /** Only when cutting down on cigarettes, or before a stop day with a schedule. Null means there is no amount to show. */
    val recentAmounts: List<DayAmount>? = null,
    val usualPerDay: Double? = null,
    /** The step that applies when the snapshot is made, and the later ones. */
    val limits: List<DailyLimit> = emptyList(),
    /** Null when the person doesn't want to see the next time. */
    val hours: WakingHours? = null,
)

/** [lastMs] is when the day's last one was logged. */
@Serializable
data class DayAmount(val date: LocalDate, val amount: Double, val lastMs: Long? = null)

@Serializable
private data class LimitWire(val from: LocalDate, val perDay: Int? = null)

@Serializable
private data class HoursWire(val wake: Int, val bed: Int)

private const val MINUTES_A_DAY = 1440

private fun time(minute: Int): LocalTime {
    require(minute in 0..<MINUTES_A_DAY) { "Bad time" }
    return LocalTime(minute / 60, minute % 60)
}

private fun LocalTime.minuteOfDay() = hour * 60 + minute

private val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

@Serializable
internal data class EventWire(
    val id: String,
    val habitId: String,
    val kind: String,
    val occurredAtMs: Long,
    val zone: String,
    val source: String,
    val schema: Int,
    val quantity: Double? = null,
    val strength: Int? = null,
    val trigger: String? = null,
    val outcome: String? = null,
    val targetId: String? = null,
    val newOccurredAtMs: Long? = null,
    val newZone: String? = null,
)

@Serializable
private data class EventMessageWire(
    val v: Int,
    val type: String,
    val watchId: String,
    val datasetId: String,
    val event: EventWire,
)

@Serializable
private data class HelloWire(val v: Int, val type: String, val watchId: String)

@Serializable
private data class SnapshotWire(
    val v: Int,
    val type: String,
    val datasetId: String,
    val revision: Long,
    val configured: Boolean,
    val habitId: String? = null,
    val goal: String? = null,
    val quitDate: String? = null,
    val useDaysBefore: Int? = null,
    val recentFrom: String? = null,
    val recentUseDates: List<String>? = null,
    val cravingsPassed: Int? = null,
    val planPrompt: String? = null,
    val vaping: Boolean? = null,
    val planTrigger: String? = null,
    val triggers: List<String>? = null,
    val recentAmounts: List<DayAmount>? = null,
    val usualPerDay: Double? = null,
    val limits: List<LimitWire>? = null,
    val hours: HoursWire? = null,
    @SerialName("ackedEventIds") val acked: List<String>? = null,
    @SerialName("erasedDatasetIds") val erased: List<String>? = null,
)

/** Notes never travel, so they are left out here on purpose. */
internal fun Event.toWire() = EventWire(
    id, habitId, kind.wire, occurredAt.toEpochMilliseconds(), zoneId, source, schemaVersion, quantity, strength,
    trigger, outcome?.wire, targetId, newOccurredAt?.toEpochMilliseconds(), newZoneId,
)

private val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

private fun requireUuid(value: String) = value.also { require(uuid.matches(it)) { "Not a UUID" } }

internal fun EventWire.toEvent(): Event {
    val eventKind = requireNotNull(EventKind.fromWire(kind)) { "Unknown kind" }
    require(eventKind.refersToAnother == (targetId != null)) { "Target does not match the kind" }
    require(eventKind == EventKind.Correction || (newOccurredAtMs == null && newZone == null)) { "Only corrections move" }
    require(strength == null || strength in 1..5) { "Strength out of range" }
    require(quantity == null || (quantity >= 0 && quantity.isFinite())) { "Bad quantity" }
    return Event(
        id = requireUuid(id),
        habitId = requireUuid(habitId),
        kind = eventKind,
        occurredAt = Instant.fromEpochMilliseconds(occurredAtMs),
        zoneId = zone,
        source = source,
        schemaVersion = schema,
        quantity = quantity,
        strength = strength,
        trigger = trigger,
        outcome = outcome?.let { requireNotNull(CravingOutcome.fromWire(it)) { "Unknown outcome" } },
        targetId = targetId?.let(::requireUuid),
        newOccurredAt = newOccurredAtMs?.let(Instant::fromEpochMilliseconds),
        newZoneId = newZone,
    )
}

fun encodeMessage(message: Message): String = when (message) {
    is EventMessage ->
        json.encodeToString(EventMessageWire(PROTOCOL_VERSION, "event", message.watchId, message.datasetId, message.event.toWire()))
    is HelloMessage -> json.encodeToString(HelloWire(PROTOCOL_VERSION, "hello", message.watchId))
    is Snapshot -> json.encodeToString(message.toWire())
}

private fun Snapshot.toWire() = SnapshotWire(
    v = PROTOCOL_VERSION,
    type = "snapshot",
    datasetId = datasetId,
    revision = revision,
    configured = habit != null,
    habitId = habit?.habitId,
    goal = habit?.goal?.wire,
    quitDate = habit?.quitDate?.toString(),
    useDaysBefore = habit?.useDaysBefore,
    recentFrom = habit?.recentFrom?.toString(),
    recentUseDates = habit?.recentUseDates?.map { it.toString() },
    cravingsPassed = habit?.cravingsPassed,
    planPrompt = habit?.planPrompt,
    // Left out for cigarettes, so older watch apps see nothing new.
    vaping = habit?.vaping?.takeIf { it },
    planTrigger = habit?.planTrigger,
    triggers = habit?.triggers?.takeIf { it.isNotEmpty() },
    recentAmounts = habit?.recentAmounts,
    usualPerDay = habit?.usualPerDay,
    limits = habit?.limits?.takeIf { it.isNotEmpty() }?.map { LimitWire(it.from, it.perDay) },
    hours = habit?.hours?.let { HoursWire(it.wake.minuteOfDay(), it.bed.minuteOfDay()) },
    acked = ackedEventIds,
    erased = erasedDatasetIds,
)

/** Returns null for anything damaged, unknown or newer than this app. Callers must not acknowledge those. */
fun decodeMessage(text: String): Message? = try {
    val root = json.parseToJsonElement(text) as? JsonObject
    val version = (root?.get("v") as? JsonPrimitive)?.intOrNull
    if (root == null || version == null || version !in 1..PROTOCOL_VERSION) {
        null
    } else {
        when ((root["type"] as? JsonPrimitive)?.content) {
            "event" -> json.decodeFromJsonElement(EventMessageWire.serializer(), root)
                .let { EventMessage(requireUuid(it.watchId), requireUuid(it.datasetId), it.event.toEvent()) }
            "hello" -> HelloMessage(requireUuid(json.decodeFromJsonElement(HelloWire.serializer(), root).watchId))
            "snapshot" -> json.decodeFromJsonElement(SnapshotWire.serializer(), root).toSnapshot()
            else -> null
        }
    }
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

private fun SnapshotWire.toSnapshot() = Snapshot(
    datasetId = requireUuid(datasetId),
    revision = revision,
    habit = if (configured) {
        SnapshotHabit(
            habitId = requireUuid(requireNotNull(habitId)),
            goal = requireNotNull(goal?.let(Goal::fromWire)),
            quitDate = quitDate?.let(LocalDate::parse),
            useDaysBefore = useDaysBefore ?: 0,
            recentFrom = recentFrom?.let(LocalDate::parse),
            recentUseDates = recentUseDates.orEmpty().map(LocalDate::parse),
            cravingsPassed = cravingsPassed ?: 0,
            planPrompt = planPrompt,
            vaping = vaping == true,
            planTrigger = planTrigger,
            triggers = triggers.orEmpty(),
            recentAmounts = recentAmounts?.onEach { require(it.amount.isFinite() && it.amount >= 0) { "Bad amount" } },
            usualPerDay = usualPerDay?.also { require(it.isFinite() && it >= 0) { "Bad amount" } },
            limits = limits.orEmpty().map { step ->
                require(step.perDay == null || step.perDay >= 0) { "Bad number" }
                DailyLimit(step.from, step.perDay)
            },
            hours = hours?.let { WakingHours(time(it.wake), time(it.bed)) },
        )
    } else {
        null
    },
    ackedEventIds = acked.orEmpty(),
    erasedDatasetIds = erased.orEmpty(),
)
