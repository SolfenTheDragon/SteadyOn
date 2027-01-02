package dev.steadyon.ui

import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import dev.steadyon.domain.*
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun History(model: AppModel, habit: Habit) {
    val events by remember { model.history }.collectAsState(emptyList())
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Heading(stringResource(Res.string.tab_history)) }
        if (events.isEmpty()) item { Text(stringResource(Res.string.history_empty)) } else item { Cravings(model, habit, events) }
        events.groupBy { it.localDate }.entries.sortedByDescending { it.key }.forEach { (date, ofDay) ->
            item(key = date.toString()) {
                Group(formatDay(date)) {
                    ofDay.forEachIndexed { index, event ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        val details = listOfNotNull(
                            formatTime(localTime(event.occurredAt, timeZoneOrUtc(event.zoneId)).time), event.trigger?.let { triggerName(it) },
                            event.strength?.let { stringResource(Res.string.strength_value, it) }, event.note,
                            if (event.occurredAt > model.device.now() + 5.minutes) stringResource(Res.string.future_event) else null,
                        )
                        ListRow(eventName(event), details.joinToString(" · "), eventIcon(event.kind)) { editingId = event.id }
                    }
                }
            }
        }
    }
    events.firstOrNull { it.id == editingId }?.let { event -> EditDialog(model, event) { editingId = null } }
}

private fun eventIcon(kind: EventKind) = when (kind) {
    EventKind.Craving -> Icons.Wave
    EventKind.Use -> Icons.Dot
    EventKind.Medication -> Icons.Pill
    else -> Icons.Check
}

@Composable
private fun eventName(event: Event): String = when (event.kind) {
    EventKind.Craving -> when (event.outcome) {
        CravingOutcome.Passed -> stringResource(Res.string.event_craving_passed)
        CravingOutcome.Used -> words(Res.string.event_craving_used, Res.string.event_craving_used_vape)
        else -> stringResource(Res.string.event_craving)
    }
    EventKind.Use -> words(Res.string.event_use, Res.string.event_use_vape, formatAmount(event.unitsUsed))
    EventKind.Medication -> stringResource(Res.string.event_medication)
    else -> stringResource(if (event.saysNoneUsed) Res.string.event_none_used else Res.string.event_check_in)
}

/** What the person got through comes first, then when cravings come and one step to take. See docs/STATS_RESEARCH.md. */
@Composable
private fun Cravings(model: AppModel, habit: Habit, events: List<Event>) = Panel {
    val patterns = remember(events) { cravingPatterns(events) }
    val logged = events.count { it.kind == EventKind.Craving }
    val passed = events.count { it.kind == EventKind.Craving && it.outcome == CravingOutcome.Passed }
    Subheading(
        when {
            passed > 0 -> pluralStringResource(Res.plurals.got_through, passed, passed)
            patterns != null -> stringResource(Res.string.cravings_logged, logged)
            else -> stringResource(Res.string.patterns_title)
        },
        MaterialTheme.typography.headlineSmall,
    )
    if (patterns == null) {
        Text(stringResource(Res.string.patterns_wait, logged))
        return@Panel
    }
    val part = patterns.clearPart
    if (part != null) Text(stringResource(mostly.getValue(part)))
    patterns.timeToCheckIn()?.let { CheckInBefore(model, habit, it) }
    patterns.clearTrigger?.let { TriggerStep(model, habit, it) }
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({ open = !open }, Modifier.heightIn(min = 52.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
        Text(stringResource(if (open) Res.string.pattern_details_hide else Res.string.pattern_details))
    }
    if (open) {
        val byTrigger = remember(events) { passedByTrigger(events) }
        if (byTrigger.isNotEmpty()) {
            GotThrough(byTrigger)
            Spacer(Modifier.height(4.dp))
        }
        Subheading(stringResource(Res.string.by_time))
        HourChart(patterns.byHour)
        patterns.byPart.forEach { (name, count) -> CountRow(stringResource(partNames.getValue(name)), count) }
    }
}

private val mostly = mapOf(
    DayPart.Night to Res.string.mostly_night, DayPart.Morning to Res.string.mostly_morning,
    DayPart.Afternoon to Res.string.mostly_afternoon, DayPart.Evening to Res.string.mostly_evening,
)
private val partNames = mapOf(
    DayPart.Night to Res.string.time_night, DayPart.Morning to Res.string.time_morning,
    DayPart.Afternoon to Res.string.time_afternoon, DayPart.Evening to Res.string.time_evening,
)

/** A check-in shortly before the hardest hour. Only offered, and not beside two others or one close by. */
@Composable
private fun CheckInBefore(model: AppModel, habit: Habit, time: LocalTime) {
    val alerts = model.repository.alerts.collectAsState(null).value ?: return
    val scope = rememberCoroutineScope()
    var denied by rememberSaveable { mutableStateOf(false) }
    if (alerts.covers(time) || alerts.count { it.enabled && !it.isMedicine } >= SUGGESTED_MAX_ALERTS) return
    QuietButton(stringResource(Res.string.pattern_check_in, formatTime(time))) {
        scope.launch {
            denied = !model.platform.requestNotificationPermission()
            if (!denied) model.change { saveAlert(Alert(model.device.newId(), habit.id, time, DayOfWeek.entries.toSet(), enabled = true)) }
        }
    }
    Label(stringResource(if (denied) Res.string.alert_denied else Res.string.pattern_check_in_note))
}

/** The plan for this trigger, or an offer to make one. */
@Composable
private fun TriggerStep(model: AppModel, habit: Habit, trigger: String) {
    val plans = model.repository.plans.collectAsState(null).value
    var planning by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(Res.string.common_trigger, triggerName(trigger)))
    if (plans == null) return
    val plan = plans.firstOrNull { it.trigger == trigger }
    if (plan != null) Column {
        Label(stringResource(Res.string.plan_label))
        Text(plan.response, style = MaterialTheme.typography.titleMedium)
    } else QuietButton(stringResource(Res.string.pattern_plan)) { planning = true }
    if (planning) PlanDialog(
        null, trigger, onDismiss = { planning = false }, onDelete = {},
        onSave = { chosen, response -> model.savePlan(null, habit.id, chosen, response, plans.size) },
    )
}

/** Only a picture of the shape of the day. The same numbers follow in words, so screen readers skip it. */
@Composable
private fun HourChart(byHour: List<Int>) = Column(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(4.dp)) {
    // A few cravings stay low, so one or two never look like a peak.
    val most = byHour.max().coerceAtLeast(4)
    Row(Modifier.fillMaxWidth().height(72.dp), Arrangement.spacedBy(2.dp), Alignment.Bottom) {
        byHour.forEach { count ->
            Box(
                Modifier.weight(1f).fillMaxHeight(count.toFloat() / most)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    // Large text has room for only two of the times.
    val times = if (LocalDensity.current.fontScale < 1.3f) listOf(Res.string.hour_0, Res.string.hour_6, Res.string.hour_12, Res.string.hour_18)
    else listOf(Res.string.hour_0, Res.string.hour_12)
    Row(Modifier.fillMaxWidth()) { times.forEach { time -> Box(Modifier.weight(1f)) { Label(stringResource(time)) } } }
}

@Composable
private fun EditDialog(model: AppModel, event: Event, onDismiss: () -> Unit) {
    val zone = timeZoneOrUtc(event.zoneId)
    val before = localTime(event.occurredAt, zone)
    var at by rememberSaveable { mutableStateOf(before.toString()) }
    var trigger by rememberSaveable { mutableStateOf(event.trigger) }
    var strength by rememberSaveable { mutableStateOf(event.strength) }
    var note by rememberSaveable { mutableStateOf(event.note.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(formatAmount(event.unitsUsed)) }
    var picking by rememberSaveable { mutableStateOf(0) }
    val time = LocalDateTime.parse(at)
    val isUse = event.kind == EventKind.Use
    FormDialog(
        stringResource(Res.string.edit_title), canSave = !isUse || (parseAmount(amount) ?: 0.0) > 0, onDismiss,
        onSave = {
            val newTrigger = trigger.takeIf { it != event.trigger }
            val newStrength = strength.takeIf { it != event.strength }
            val newNote = note.trim().takeIf { it != event.note.orEmpty() }
            val newAmount = parseAmount(amount).takeIf { isUse && amount != formatAmount(event.unitsUsed) }
            val newTime = if (time == before) null else moved(time, zone)
            if (listOf(newTrigger, newStrength, newNote, newAmount, newTime).any { it != null }) {
                model.change { correct(event.id, newTrigger, newNote, newStrength, newAmount, newTime) }
            }
        },
        onDelete = { model.change { delete(listOf(event)) } },
    ) {
        Text("${formatDate(time.date)}, ${formatTime(time.time)}")
        QuietButton(stringResource(Res.string.edit_time)) { picking = 1 }
        if (isUse) NumberField(amount, words(Res.string.amount_label, Res.string.amount_label_vape)) { amount = it }
        if (event.kind == EventKind.Craving) {
            Details(trigger, { trigger = it }, strength, { strength = it })
        } else if (isUse) {
            TriggerChoices(setOfNotNull(trigger)) { trigger = it }
        }
        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.note_label)) })
    }
    if (picking == 1) DateDialog(time.date, { if (picking == 1) picking = 0 }) { date ->
        at = LocalDateTime(date, time.time).toString()
        picking = 2
    }
    if (picking == 2) TimeDialog(time.time, { picking = 0 }) { at = LocalDateTime(time.date, it).toString() }
}

private fun moved(time: LocalDateTime, zone: TimeZone) = time.toInstant(zone)

@Composable
fun FormDialog(
    title: String, canSave: Boolean, onDismiss: () -> Unit, onSave: () -> Unit, onDelete: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit,
) = AlertDialog(
    onDismiss,
    title = { Text(title) },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) },
    confirmButton = {
        TextButton({
            onSave()
            onDismiss()
        }, enabled = canSave) { Text(stringResource(Res.string.save)) }
    },
    dismissButton = {
        FlowRow {
            if (onDelete != null) {
                TextButton({
                    onDelete()
                    onDismiss()
                }) { Text(stringResource(Res.string.delete)) }
            }
            TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
        }
    },
)
