package dev.steadyon.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Text so large for this screen that fixed buttons would leave little room for the page itself. */
@Composable
fun isCramped(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() / fontScale } < 420.dp

/** A scrolling page, so nothing is cut off at large text sizes. */
@Composable
fun Page(
    title: String?, onBack: (() -> Unit)? = null, centered: Boolean = false, top: @Composable ColumnScope.() -> Unit = {},
    bottom: (@Composable ColumnScope.() -> Unit)? = null, messages: SnackbarHostState? = null, content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding().safeDrawingPadding()) {
        if (onBack != null) TextButton(onBack, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(Res.string.back)) }
        top()
        BoxWithConstraints(Modifier.weight(1f)) {
            val full = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = if (centered) full else 0.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                Arrangement.spacedBy(16.dp, if (centered) Alignment.CenterVertically else Alignment.Top),
                if (centered) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                if (title != null) Heading(title)
                content()
            }
            // Above the buttons, never on them: the next tap on the same button must not land on Undo.
            if (messages != null) SnackbarHost(messages, Modifier.align(Alignment.BottomCenter))
        }
        if (bottom != null) Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = bottom)
    }
}

@Composable
fun Heading(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)

@Composable
fun Subheading(text: String, style: TextStyle = MaterialTheme.typography.titleMedium) = Text(text, Modifier.semantics { heading() }, style = style)

private val corners = RoundedCornerShape(20.dp)
private val panelCorners = RoundedCornerShape(28.dp)

/** The main action on a screen: the only solid fill, so it is the first thing seen. */
@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 64.dp), enabled, panelCorners) {
        if (icon != null && LocalDensity.current.fontScale < 1.3f) {
            Icon(icon, null, Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }

/** A light tint, so it never competes with the main button. */
@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    FilledTonalButton(onClick, modifier.heightIn(min = 52.dp), shape = corners, contentPadding = PaddingValues(16.dp, 8.dp)) { Text(text, textAlign = TextAlign.Center) }

/** Two lesser actions side by side, or one above the other when large text would break words. */
@Composable
fun ButtonPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) =
    if (LocalDensity.current.fontScale < 1.3f) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        first(Modifier.fillMaxWidth())
        second(Modifier.fillMaxWidth())
    }

/** An entry with something at its end, which moves below the entry when large text would break words. */
@Composable
fun EntryRow(entry: @Composable (Modifier) -> Unit, end: @Composable () -> Unit) =
    if (LocalDensity.current.fontScale < 1.3f) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        entry(Modifier.weight(1f))
        end()
    } else Column(Modifier.fillMaxWidth()) {
        entry(Modifier)
        end()
    }

/** For a button repeated in a list: [spoken] tells a screen reader which entry it acts on. */
@Composable
fun EntryButton(text: String, spoken: String, onClick: () -> Unit) =
    TextButton(onClick) { Text(text, Modifier.semantics { contentDescription = spoken }) }

/** Keeps things that belong together in one card. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), panelCorners, MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }

@Composable
fun PanelButton(onClick: () -> Unit, icon: ImageVector? = null, warm: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Surface(onClick, Modifier.fillMaxWidth(), shape = panelCorners, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(20.dp, 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            RowBadge(icon, warm)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), content = content)
            Chevron()
        }
    }

/** Left out when large text needs the width. */
@Composable
private fun RowBadge(icon: ImageVector?, warm: Boolean = false) {
    if (icon != null && LocalDensity.current.fontScale < 1.3f) Badge(icon, warm)
}

@Composable
fun Label(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Decoration only, so screen readers skip it. */
@Composable
fun Chevron() = Text("›", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A titled card of rows with thin lines between them. */
@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Subheading(title)
    Surface(Modifier.fillMaxWidth(), panelCorners, MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 8.dp), content = content)
    }
}

@Composable
fun ListRow(title: String, note: String? = null, icon: ImageVector? = null, onClick: () -> Unit) =
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(20.dp, 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        RowBadge(icon)
        Column(Modifier.weight(1f)) {
            Text(title)
            if (note != null) Label(note)
        }
        Chevron()
    }

/** One of several answers, where only one can be chosen. */
@Composable
fun OptionRow(text: String, note: String?, selected: Boolean, onClick: () -> Unit) =
    Surface(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick), corners,
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.heightIn(min = 60.dp).padding(16.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RadioButton(selected, null)
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleMedium)
                if (note != null) Label(note)
            }
        }
    }

/** Ready-made answers that fill in the text, so typing is optional. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Ideas(ideas: List<StringResource>, text: String, onPick: (String) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ideas.map { stringResource(it) }.forEach { idea -> Choice(idea, idea == text) { onPick(idea) } }
    }

/** The whole row is the switch, for a large target and one clear announcement. */
@Composable
fun SwitchRow(text: String, note: String?, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(20.dp, 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text)
            if (note != null) Label(note)
        }
        Switch(checked, null)
    }

/** The check mark, not only the color, shows what is chosen. */
@Composable
fun Choice(text: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) = FilterChip(
    selected, onClick, { Text(text) }, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp),
    leadingIcon = if (selected) ({ Text("✓") }) else icon?.let { { Icon(it, null, Modifier.size(18.dp)) } },
    colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
)

/** The usual ones, then the person's own, then a way to add another. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TriggerChoices(selected: Set<String>, onToggle: (String) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val all = (SmokingPack.triggers.keys + LocalOwnTriggers.current + selected).distinct()
    val names = all.associateWith { triggerName(it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEach { (id, name) -> Choice(name, id in selected) { onToggle(id) } }
        Choice(stringResource(Res.string.trigger_other), false) { adding = true }
    }
    if (adding) {
        var text by rememberSaveable { mutableStateOf("") }
        // A comma separates triggers where several are stored, and the watch leaves out longer ones.
        val typed = text.replace(',', ' ').trim()
        FormDialog(stringResource(Res.string.trigger_other), typed.isNotEmpty() && typed.length <= MAX_OWN_TRIGGER, { adding = false }, onSave = {
            val id = names.entries.firstOrNull { it.value.equals(typed, ignoreCase = true) }?.key ?: typed
            if (id !in selected) onToggle(id)
        }, onDelete = null) {
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.trigger_own)) }, singleLine = true,
                isError = typed.length > MAX_OWN_TRIGGER, supportingText = { Text(stringResource(Res.string.trigger_own_note, MAX_OWN_TRIGGER)) },
            )
        }
    }
}

/** A line of text inside a [Group]. */
@Composable
fun ListNote(text: String) = Text(text, Modifier.padding(20.dp, 4.dp))

@Composable
fun NumberField(text: String, label: String, note: String? = null, onChange: (String) -> Unit) {
    val wrong = text.isNotBlank() && parseAmount(text) == null
    OutlinedTextField(
        text, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, isError = wrong, singleLine = true,
        supportingText = (if (wrong) stringResource(Res.string.number_error) else note)?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(start: LocalDate, onDismiss: () -> Unit, onChosen: (LocalDate) -> Unit) {
    // The picker works in UTC days, so the conversion must too.
    val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())
    DatePickerDialog(
        onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onChosen(Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date) }
                onDismiss()
            }) { Text(stringResource(Res.string.done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    ) { DatePicker(state) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(start: LocalTime, onDismiss: () -> Unit, onChosen: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(start.hour, start.minute, is24Hour = false)
    AlertDialog(
        onDismiss,
        confirmButton = {
            TextButton({
                onChosen(LocalTime(state.hour, state.minute))
                onDismiss()
            }) { Text(stringResource(Res.string.done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
        // The dial, because typing into the text version jumps to the minutes unless the hour is deleted first.
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state) } },
    )
}
