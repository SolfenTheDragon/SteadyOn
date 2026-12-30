package dev.steadyon.ui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun History(model: AppModel) {
    val events by remember { model.history }.collectAsState(emptyList())
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Heading(stringResource(Res.string.tab_history)) }
        if (events.isEmpty()) item { Text(stringResource(Res.string.history_empty)) } else item { Patterns(events) }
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
                        ListRow(eventName(event), details.joinToString(" · ")) { editingId = event.id }
                    }
                }
            }
        }
    }
    events.firstOrNull { it.id == editingId }?.let { event -> EditDialog(model, event) { editingId = null } }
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
    else -> stringResource(Res.string.event_check_in)
}

@Composable
private fun Patterns(events: List<Event>) = Panel {
    Subheading(stringResource(Res.string.patterns_title))
    val patterns = remember(events) { cravingPatterns(events) }
    if (patterns == null) {
        Text(stringResource(Res.string.patterns_wait, events.count { it.kind == EventKind.Craving }))
        return@Panel
    }
    val parts = listOf(Res.string.time_night, Res.string.time_morning, Res.string.time_afternoon, Res.string.time_evening)
    val counts = patterns.byHour.chunked(6).map { it.sum() }
    // Said in words only when one part of the day clearly leads.
    if (counts.count { it == counts.max() } == 1) {
        Text(stringResource(Res.string.most_often, stringResource(parts[counts.indexOf(counts.max())])), style = MaterialTheme.typography.titleLarge)
    }
    Label(stringResource(Res.string.by_time))
    parts.zip(counts).forEach { (name, count) -> Bar(stringResource(name), count, counts.max()) }
    if (patterns.byTrigger.isNotEmpty()) {
        Label(stringResource(Res.string.by_trigger))
        patterns.byTrigger.forEach { (id, count) -> Bar(triggerName(id), count, patterns.byTrigger.first().second) }
    }
}

/** The number is always written out, so the bar is only an aid. */
@Composable
private fun Bar(name: String, count: Int, most: Int) = Column {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(count.toString(), style = MaterialTheme.typography.bodyMedium)
    }
    if (count > 0) {
        Surface(Modifier.fillMaxWidth(count.toFloat() / most).height(8.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primary) {}
    }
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
