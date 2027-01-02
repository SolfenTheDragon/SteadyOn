package dev.steadyon.ui

import dev.steadyon.data.ImportResult
import dev.steadyon.data.PlanRow
import dev.steadyon.data.ReasonRow
import dev.steadyon.data.Repository
import dev.steadyon.data.ScheduleSettings
import dev.steadyon.domain.DAYS_OVER_BEFORE_ASKING
import dev.steadyon.domain.Alert
import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.Event
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.FreeTime
import dev.steadyon.domain.Habit
import dev.steadyon.domain.ScheduleToday
import dev.steadyon.domain.Wait
import dev.steadyon.domain.WakingHours
import dev.steadyon.domain.dayToAskAbout
import dev.steadyon.domain.daysOver
import dev.steadyon.domain.effectiveEvents
import dev.steadyon.domain.freeUntil
import dev.steadyon.domain.usesFreeTimes
import dev.steadyon.domain.usualGap
import dev.steadyon.domain.waitUntil
import dev.steadyon.domain.loggedPerDay
import dev.steadyon.domain.scheduleStart
import dev.steadyon.domain.scheduleToday
import dev.steadyon.domain.stayLonger
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.DeviceContext
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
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
    const val SEEN_WITHIN = "seen_within"
    /** Chose to cut down before knowing the usual amount, so a schedule is offered once the log shows it. */
    const val WANTS_SCHEDULE = "wants_schedule"
    /** The day the person last answered whether to stay at a number longer. */
    const val STAY_ASKED = "stay_asked"
    const val EXPORT_REMINDER_FROM = "export_reminder_from"
    /** The day the person answered an alert with "Not today". */
    const val ALERTS_QUIET_DATE = "alerts_quiet_date"
    /** The day the person chose no stop or start day yet. Emptied once they were asked again. */
    const val UNDATED_SINCE = "undated_since"
    /** The check-in added in setup and its day, as "id/date". Emptied once the person said how to go on. */
    const val CHECK_IN_ADDED = "check_in_added"
    /** The last day card put away, as "stop day/card", so a moved stop day starts the cards again. */
    const val CARD_SEEN = "card_seen"
    const val READY_DONE = "ready_done"
    /** The day of a slip whose card was put away. */
    const val SLIP_SEEN = "slip_seen"
    const val MEDICINE = "medicine"
    const val MEDICINE_FAST = "medicine_fast"
}

/** Tells "no habit yet" apart from "still reading the database". */
data class Loaded<T>(val value: T)

/** Everything the screens need to know about cutting down. */
data class SchedulePicture(
    val limits: List<DailyLimit>,
    /** Null when no number applies today. */
    val today: ScheduleToday?,
    val settings: ScheduleSettings,
    val askAbout: LocalDate?,
    val daysOver: Int,
    val loggedPerDay: Double?,
    /** When the free time running now ends. */
    val freeUntil: LocalTime? = null,
    /** The person chose to wait between one time vaping and the next. */
    val waits: Boolean = false,
    /** When that wait ends, while it runs and lasts longer than the free time. */
    val waitUntil: LocalTime? = null,
    /** Minutes between one logged use and the next, once the log shows it. */
    val usualGap: Int? = null,
) {
    /** The first step, while it is still to come. */
    fun startsOn(date: LocalDate): DailyLimit? = scheduleStart(limits)?.takeIf { it > date }?.let { start -> limits.first { it.from == start } }

    /** Staying longer changes nothing once the last step is reached and no stop day is set. */
    fun canStay(habit: Habit, date: LocalDate): Boolean = today != null && (today.nextStep != null || (habit.goal == Goal.Stop && habit.quitDate?.let { it > date } == true))

    fun offerToStay(habit: Habit, date: LocalDate, asked: String?): Boolean =
        daysOver >= DAYS_OVER_BEFORE_ASKING && canStay(habit, date) && (asked == null || LocalDate.parse(asked).daysUntil(date) >= 7)
}

data class OnboardingAnswers(
    val schedule: ScheduleDraft = ScheduleDraft(Way.StopOnDay),
    val amounts: Amounts = Amounts(),
    val triggers: Set<String> = emptySet(),
    val reason: String = "",
    /** What to do when the first trigger comes. */
    val plan: String = "",
    val checkIn: Boolean = false,
)

/** When most of a day is behind you. In a trial, a message at this time was often opened. See docs/EFFECTIVENESS_RESEARCH.md. */
val CHECK_IN_TIME = LocalTime(20, 0)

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
    val hour: Int get() = device.now().toLocalDateTime(zone).hour

    val habit: Flow<Loaded<Habit?>> = repository.habit.map { Loaded(it) }
    /** Moves on at midnight, for a screen that stays open. */
    val day: Flow<LocalDate> = ticks.map { today }.distinctUntilChanged()
    val stats = repository.stats(ticks)
    val history: Flow<List<Event>> = repository.events.map { effectiveEvents(it).asReversed() }

    /** Follows the clock too, so the next time disappears by itself. */
    val schedule: Flow<SchedulePicture> = combine(repository.habit, repository.events, repository.limits, repository.scheduleSettings, ticks) { habit, events, limits, settings, _ ->
        if (habit == null) return@combine SchedulePicture(limits, null, settings, null, 0, null)
        val date = today
        val now = device.now()
        val free = if (usesFreeTimes(habit, date)) settings.freeTimes else emptyList()
        val freeEnd = freeUntil(free, now, zone)
        // Cigarettes have daily numbers, which already say when the next one fits.
        val wait = settings.wait?.takeIf { habit.vaping && usesFreeTimes(habit, date) }
        val waitEnd = wait?.let { waitUntil(it, habit, events, free, now, zone) }?.takeIf { freeEnd == null || it > freeEnd }
        SchedulePicture(
            limits, scheduleToday(habit, limits, events, now, zone, settings.hours, settings.freeTimes), settings,
            dayToAskAbout(habit, limits, events, date), daysOver(habit, limits, events, date), loggedPerDay(habit, events, date),
            freeEnd?.toLocalDateTime(zone)?.time, wait != null, waitEnd?.toLocalDateTime(zone)?.time,
            if (habit.vaping) usualGap(habit, effectiveEvents(events), date) else null,
        )
    }.distinctUntilChanged()

    /** Triggers in the person's own words, newest first, so they can be chosen again without typing. */
    val ownTriggers: Flow<List<String>> = combine(history, repository.plans, repository.settings) { events, plans, settings ->
        (events.mapNotNull { it.trigger } + plans.map { it.trigger } + settings[Settings.COMMON_TRIGGERS].orEmpty().split(','))
            .filter { it.isNotBlank() && it !in SmokingPack.triggers }.distinct().take(6)
    }.distinctUntilChanged()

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
            device.newId(), name, "smoking", Goal.Stop, answers.amounts.unit, answers.amounts.baseline,
            answers.amounts.costPerUnit, answers.amounts.currency, null, SmokingPack.ID,
        )
        saveAmountTexts(answers.amounts)
        saveSetting(Settings.COMMON_TRIGGERS, answers.triggers.joinToString(","))
        saveSetting(Settings.EXPORT_REMINDER_FROM, device.now().toEpochMilliseconds().toString())
        apply(habit, answers.schedule.copy(now = answers.amounts.perDay))
        if (answers.reason.isNotBlank()) saveReason(ReasonRow(device.newId(), habit.id, answers.reason.trim(), 0))
        val trigger = answers.triggers.firstOrNull()
        if (trigger != null && answers.plan.isNotBlank()) savePlan(PlanRow(device.newId(), habit.id, trigger, answers.plan.trim(), 0))
        // Last, because the phone's own question waits for an answer and everything else is saved by then.
        if (answers.checkIn && platform.requestNotificationPermission()) {
            val alert = Alert(device.newId(), habit.id, CHECK_IN_TIME, DayOfWeek.entries.toSet(), enabled = true)
            saveAlert(alert)
            saveSetting(Settings.CHECK_IN_ADDED, "${alert.id}/$today")
        }
    }

    private suspend fun Repository.saveAmountTexts(amounts: Amounts) {
        saveSetting(Settings.PRICE, amounts.price)
        saveSetting(Settings.PRICE_COVERS, amounts.covers)
    }

    fun saveSchedule(habit: Habit, draft: ScheduleDraft) = change { apply(habit, draft) }

    private suspend fun Repository.apply(habit: Habit, draft: ScheduleDraft) {
        val date = today
        val start = ScheduleDraft.firstDay(date)
        val steps = if (draft.usesNumbers(habit.vaping)) draft.steps(date, habit.baselineUnitsPerDay) else emptyList()
        val growing = draft.growsToStop(habit.vaping)
        val quitDate = when {
            growing -> draft.lastDay(date)
            draft.way == Way.CutThenStop -> if (steps.isEmpty()) null else draft.lastDay(date)
            // Totals already counted from an earlier start stay.
            steps.isNotEmpty() -> habit.quitDate?.takeIf { it <= date } ?: start
            else -> draft.date
        }
        val changed = habit.copy(
            goal = if (draft.way == Way.CutDown) Goal.CutDown else Goal.Stop, quitDate = quitDate,
            baselineUnitsPerDay = habit.baselineUnitsPerDay ?: draft.amount.takeIf { steps.isNotEmpty() },
        )
        val wanted = draft.way == Way.CutThenStop && !growing && steps.isEmpty()
        saveSetting(Settings.WANTS_SCHEDULE, wanted.toString())
        saveSetting(Settings.UNDATED_SINCE, if (quitDate == null && !wanted) date.toString() else "")
        val before = scheduleSettings.first()
        val hours = draft.hours ?: before.hours
        if (growing) saveScheduleSettings(draft.growingSettings(before.copy(hours = hours), date))
        // For vapes, free times before a stop day are what "cut down, then stop" means.
        else if (habit.vaping && draft.way == Way.StopOnDay) saveScheduleSettings(before.copy(freeTimes = emptyList(), wait = null))
        else if (steps.isNotEmpty() && hours != before.hours) saveScheduleSettings(before.copy(hours = hours))
        if (steps.isNotEmpty()) saveSchedule(changed, start, steps)
        // A stop day that has come ends the schedule by itself, and the money saved on the way there stays counted.
        else if (changed.goal == Goal.Stop && quitDate != null && quitDate <= date) saveSchedule(changed, date, emptyList())
        else saveSchedule(changed, date, if (limits.first().isEmpty()) emptyList() else listOf(DailyLimit(date, null)))
    }

    fun stayLonger(habit: Habit, limits: List<DailyLimit>) = change {
        val date = today
        val (changed, moved) = stayLonger(habit, limits, date)
        saveSchedule(changed, date.plus(1, DateTimeUnit.DAY), moved.filter { it.from > date })
    }

    /** Steps from the stop day on go. An earlier day brings the stop closer, and a later one keeps the last number until then. */
    fun setStopDay(habit: Habit, limits: List<DailyLimit>, chosen: LocalDate) = change {
        val date = today
        val stop = maxOf(chosen, date)
        saveSchedule(habit.copy(goal = Goal.Stop, quitDate = stop), date, limits.filter { it.from >= date && it.from < stop })
    }

    /** A step already running changes from today on, never for the days behind. */
    fun changeStep(habit: Habit, limits: List<DailyLimit>, step: DailyLimit, perDay: Int) = change {
        val date = today
        val from = maxOf(step.from, date)
        saveSchedule(habit, date, limits.filter { it.from >= date && it.from != from } + DailyLimit(from, perDay))
    }

    fun saveFreeTimes(times: List<FreeTime>, hours: WakingHours? = null) =
        change { scheduleSettings.first().let { saveScheduleSettings(it.copy(hours = hours ?: it.hours, freeTimes = times)) } }

    fun saveWait(wait: Wait?) = change { saveScheduleSettings(scheduleSettings.first().copy(wait = wait)) }

    fun answeredOffer() = change { saveSetting(Settings.STAY_ASKED, today.toString()) }

    fun confirmNone(habit: Habit, date: LocalDate) = change { log(listOf(eventOn(date, habit, EventKind.CheckIn, 0.0))) }

    fun addForDay(habit: Habit, date: LocalDate, amount: Double) = change { log(listOf(eventOn(date, habit, EventKind.Use, amount))) }

    /** Noon, because the real time isn't known. */
    private fun eventOn(date: LocalDate, habit: Habit, kind: EventKind, amount: Double) =
        Event(device.newId(), habit.id, kind, date.atTime(LocalTime(12, 0)).toInstant(zone), zone.id, "phone", quantity = amount)

    fun saveAmounts(habit: Habit, amounts: Amounts) = change {
        saveAmountTexts(amounts)
        // A price in the old currency would be wrong.
        if (amounts.currency != habit.currency) saveSetting(Settings.SAVING_PRICE, "")
        saveHabit(
            habit.copy(
                unit = amounts.unit, baselineUnitsPerDay = amounts.baseline, costPerUnitMicros = amounts.costPerUnit,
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
