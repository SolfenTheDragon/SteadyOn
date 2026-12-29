package dev.steadyon.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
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

private val light = lightColorScheme(
    primary = Color(0xFF1F5C57), onPrimary = Color.White, primaryContainer = Color(0xFFCDE8E3), onPrimaryContainer = Color(0xFF0B2F2C),
    secondary = Color(0xFF4A625F), secondaryContainer = Color(0xFFD5E6E2), onSecondaryContainer = Color(0xFF12201E),
    background = Color(0xFFFAFBFA), surface = Color(0xFFFAFBFA), onSurface = Color(0xFF191C1B),
    onSurfaceVariant = Color(0xFF3F4947), surfaceVariant = Color(0xFFE3EAE8), surfaceContainerLow = Color(0xFFF0F4F2),
    surfaceContainer = Color(0xFFEBF0EE), surfaceContainerHigh = Color(0xFFE6ECEA), surfaceContainerHighest = Color(0xFFE1E8E5),
    outline = Color(0xFF6F7977), outlineVariant = Color(0xFFBFC9C6), tertiary = Color(0xFF456179), tertiaryContainer = Color(0xFFCBE6FF),
)
private val dark = darkColorScheme(
    primary = Color(0xFF9BD1CA), onPrimary = Color(0xFF003733), primaryContainer = Color(0xFF1F4F4A), onPrimaryContainer = Color(0xFFCDE8E3),
    secondary = Color(0xFFB4CBC7), secondaryContainer = Color(0xFF354B48), onSecondaryContainer = Color(0xFFD5E6E2),
    background = Color(0xFF111413), surface = Color(0xFF111413), onSurface = Color(0xFFE1E3E1),
    onSurfaceVariant = Color(0xFFBFC9C6), surfaceVariant = Color(0xFF3F4947), surfaceContainerLow = Color(0xFF191D1C),
    surfaceContainer = Color(0xFF1D2221), surfaceContainerHigh = Color(0xFF272C2B), surfaceContainerHighest = Color(0xFF323736),
    outline = Color(0xFF899391), outlineVariant = Color(0xFF3F4947), tertiary = Color(0xFFADCAE5), tertiaryContainer = Color(0xFF2D4960),
)

@Composable
fun SteadyTheme(largerText: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    // Added on top of the size chosen in the phone's own settings.
    val scale = density.fontScale * if (largerText) 1.2f else 1f
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) { Surface(content = content) }
    }
}

/** A scrolling page, so nothing is cut off at large text sizes. */
@Composable
fun Page(
    title: String?, onBack: (() -> Unit)? = null, centered: Boolean = false, top: @Composable ColumnScope.() -> Unit = {},
    bottom: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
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
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = bottom)
    }
}

@Composable
fun Heading(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)

@Composable
fun Subheading(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

private val corners = RoundedCornerShape(8.dp)

/** The main action on a screen: a tinted fill with a strong border. */
@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(
        onClick, modifier.fillMaxWidth().heightIn(min = 64.dp), enabled, corners,
        ButtonDefaults.buttonColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer),
        border = if (enabled) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) { Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), shape = corners, contentPadding = PaddingValues(12.dp, 8.dp)) {
        Text(text, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
    }

@Composable
fun Box(content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth(), corners, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }

/** The whole row is the switch, for a large target and one clear announcement. */
@Composable
fun SwitchRow(text: String, note: String?, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, null)
    }

/** The check mark, not only the color, shows what is chosen. */
@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit) =
    FilterChip(selected, onClick, { Text(text) }, Modifier.heightIn(min = 48.dp), leadingIcon = if (selected) ({ Text("✓") }) else null)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TriggerChoices(selected: Set<String>, onToggle: (String) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmokingPack.triggers.keys.forEach { id -> Choice(triggerName(id), id in selected) { onToggle(id) } }
    }

@Composable
fun NumberField(text: String, label: String, onChange: (String) -> Unit) {
    val wrong = text.isNotBlank() && parseAmount(text) == null
    OutlinedTextField(
        text, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, isError = wrong, singleLine = true,
        supportingText = if (wrong) ({ Text(stringResource(Res.string.number_error)) }) else null,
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
