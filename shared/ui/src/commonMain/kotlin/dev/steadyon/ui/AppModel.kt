package dev.steadyon.ui

import dev.steadyon.data.ImportResult
import dev.steadyon.data.PlanRow
import dev.steadyon.data.ReasonRow
import dev.steadyon.data.Repository
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.effectiveEvents
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.DeviceContext
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

object Settings {
    const val DISCREET = "discreet"
    const val LARGER_TEXT = "larger_text"
    const val LESS_MOTION = "less_motion"
    const val COMMON_TRIGGERS = "common_triggers"
    /** What was typed, because the habit itself stores only the cost of one unit. */
    const val PRICE = "price"
    const val PRICE_COVERS = "price_covers"
    const val SAVING_FOR = "saving_for"
    const val SAVING_PRICE = "saving_price"
    /** The largest total already shown on Today. */
    const val SEEN_DAYS = "seen_days"
    const val SEEN_CRAVINGS = "seen_cravings"
    const val EXPORT_REMINDER_FROM = "export_reminder_from"
    /** The day the person answered an alert with "Not today". */
    const val ALERTS_QUIET_DATE = "alerts_quiet_date"
}

/** Tells "no habit yet" apart from "still reading the database". */
data class Loaded<T>(val value: T)

data class OnboardingAnswers(
    val goal: Goal = Goal.Stop,
    val amounts: Amounts = Amounts(),
    val triggers: Set<String> = emptySet(),
    val reason: String = "",
    val quitDate: LocalDate? = null,
)

/**
 * Behind every screen. Changes run in [scope], which outlives the screens, so a tap is saved even if the person
 * leaves at once.
 */
class AppModel(val repository: Repository, val device: DeviceContext, val platform: Platform, private val scope: CoroutineScope) {
    private val ticks = flow {
        while (true) {
            emit(Unit)
            delay(20.seconds)
        }
    }

    val zone: TimeZone get() = timeZoneOrUtc(device.zoneId())
    val today: LocalDate get() = device.now().toLocalDateTime(zone).date

    val habit: Flow<Loaded<Habit?>> = repository.habit.map { Loaded(it) }
    val stats = repository.stats(ticks)
    val history: Flow<List<Event>> = repository.events.map { effectiveEvents(it).asReversed() }

    /** Two weeks after setup or after the last copy. */
    val exportDue: Flow<Boolean> = combine(repository.settings, ticks) { settings, _ ->
        val from = settings[Settings.EXPORT_REMINDER_FROM]?.toLongOrNull() ?: return@combine false
        device.now() - Instant.fromEpochMilliseconds(from) >= 14.days
    }

    fun change(block: suspend Repository.() -> Unit) {
        scope.launch {
            repository.block()
            platform.onDataChanged()
        }
    }

    fun setting(key: String, value: Boolean) = change { saveSetting(key, value.toString()) }

    fun restartExportReminder() = change {
        saveSetting(Settings.EXPORT_REMINDER_FROM, device.now().toEpochMilliseconds().toString())
    }

    fun finishOnboarding(answers: OnboardingAnswers, name: String) = change {
        val habit = Habit(
            device.newId(), name, "smoking", answers.goal, answers.amounts.unit, answers.amounts.baseline,
            answers.amounts.costPerUnit, answers.amounts.currency, answers.quitDate, SmokingPack.ID,
        )
        saveAmountTexts(answers.amounts)
        saveSetting(Settings.COMMON_TRIGGERS, answers.triggers.joinToString(","))
        saveSetting(Settings.EXPORT_REMINDER_FROM, device.now().toEpochMilliseconds().toString())
        saveHabit(habit)
        if (answers.reason.isNotBlank()) saveReason(ReasonRow(device.newId(), habit.id, answers.reason.trim(), 0))
    }

    private suspend fun Repository.saveAmountTexts(amounts: Amounts) {
        saveSetting(Settings.PRICE, amounts.price)
        saveSetting(Settings.PRICE_COVERS, amounts.covers)
    }

    fun saveGoal(habit: Habit, goal: Goal, amounts: Amounts) = change {
        saveAmountTexts(amounts)
        // A price in the old currency would be wrong.
        if (amounts.currency != habit.currency) saveSetting(Settings.SAVING_PRICE, "")
        saveHabit(
            habit.copy(
                goal = goal, unit = amounts.unit, baselineUnitsPerDay = amounts.baseline, costPerUnitMicros = amounts.costPerUnit,
                currency = amounts.currency,
            ),
        )
    }

    fun savePlan(existing: PlanRow?, habitId: String, trigger: String, response: String, position: Int) = change {
        savePlan(PlanRow(existing?.id ?: device.newId(), habitId, trigger, response.trim(), existing?.position ?: position))
    }

    fun savingFor(name: String, price: String) = change {
        saveSetting(Settings.SAVING_FOR, name)
        saveSetting(Settings.SAVING_PRICE, price)
    }

    fun addReason(habitId: String, text: String, position: Int) = change {
        saveReason(ReasonRow(device.newId(), habitId, text.trim(), position))
    }

    /** [done] runs once the file has been merged or refused. */
    fun restore(file: ByteArray, passphrase: String, done: (ImportResult) -> Unit) {
        scope.launch {
            val result = repository.import(file, passphrase)
            if (result is ImportResult.Imported && Settings.EXPORT_REMINDER_FROM !in repository.settings.first()) {
                repository.saveSetting(Settings.EXPORT_REMINDER_FROM, device.now().toEpochMilliseconds().toString())
            }
            platform.onDataChanged()
            done(result)
            // Restored alerts would otherwise stay silent on a new phone, with nothing to say why.
            if (result is ImportResult.Imported && repository.alerts.first().any { it.enabled }) platform.requestNotificationPermission()
        }
    }

    /** [done] runs after the events are saved, never before. */
    fun slip(duringCraving: Boolean, done: (List<Event>) -> Unit) = change {
        val events = if (duringCraving) usedDuringCraving() else logNow(EventKind.Use)?.let(::listOf)
        if (events != null) done(events)
    }
}
