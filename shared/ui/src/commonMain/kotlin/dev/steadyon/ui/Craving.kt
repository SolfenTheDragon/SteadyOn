package dev.steadyon.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.WinKind
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class Tool { Breathe, Notice, Reasons, Plan }

private val exercises = listOf(Res.string.notice_text, Res.string.notice_wave, Res.string.notice_senses, Res.string.notice_thought)

private const val IN_MS = 4000
private const val OUT_MS = 6000
private const val SMALL = 0.64f

@Composable
fun Craving(model: AppModel, lessMotion: Boolean, onLeave: () -> Unit, onSmoked: () -> Unit) {
    val session by model.repository.session.collectAsState(null)
    var passedId by rememberSaveable { mutableStateOf<String?>(null) }
    var started by rememberSaveable { mutableStateOf(false) }
    var again by rememberSaveable { mutableStateOf(false) }
    // Starting is safe to repeat: a running timer is kept.
    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            model.change { startCraving() }
        }
    }

    passedId?.let {
        Passed(model, it, onLeave)
        return
    }

    val endsAt = session?.let { Instant.fromEpochMilliseconds(it.endsAtMs) }
    val left by produceState(3.minutes, endsAt) {
        while (endsAt != null) {
            value = (endsAt - model.device.now()).coerceIn(Duration.ZERO, 3.minutes)
            if (value == Duration.ZERO) break
            delay(200)
        }
    }
    var picked by rememberSaveable { mutableStateOf<Tool?>(null) }
    val settings by model.repository.settings.collectAsState(emptyMap())
    val reasons by model.repository.reasons.collectAsState(emptyList())
    val plans by model.repository.plans.collectAsState(emptyList())
    val log by remember { model.history }.collectAsState(null)
    val events = log.orEmpty()
    val helped = helpedBefore(events)
    // An empty tool would only disappoint at a hard moment.
    val tools = Tool.entries.filter { (it != Tool.Reasons || reasons.isNotEmpty()) && (it != Tool.Plan || plans.isNotEmpty() || helped.isNotEmpty()) }
    // Opens on what helped this person most often, so it is there without looking for it.
    val best = mapOf(
        stringResource(Res.string.helped_breathing) to Tool.Breathe, stringResource(Res.string.helped_waiting) to Tool.Notice,
        stringResource(Res.string.helped_reasons) to Tool.Reasons, stringResource(Res.string.helped_moving) to Tool.Plan, stringResource(Res.string.helped_talking) to Tool.Plan,
    )[helped.firstOrNull()]
    val tool = picked ?: best?.takeIf { it in tools } ?: Tool.Breathe
    // A different one each time, and again with "Another one".
    var skipped by rememberSaveable { mutableStateOf(0) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(LocalScene.current.sky)))
    Page(
        null, centered = true,
        top = {
            TextButton({
                model.change { stopTimer() }
                onLeave()
            }, Modifier.align(Alignment.End).padding(horizontal = 8.dp)) { Text(stringResource(Res.string.stop_timer)) }
        },
        bottom = {
            BigButton(stringResource(Res.string.it_passed), enabled = session != null) { model.change { passed()?.let { passedId = it } } }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                QuietButton(stringResource(Res.string.still_here), Modifier.weight(1f)) {
                    again = true
                    // What was tried didn't help enough, so offer the next thing.
                    picked = tools[(tools.indexOf(tool) + 1) % tools.size]
                    model.change { stillHere() }
                }
                QuietButton(words(Res.string.i_smoked, Res.string.i_vaped), Modifier.weight(1f), onSmoked)
            }
        },
    ) {
        Text(
            stringResource(Res.string.craving_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
        )
        Text(
            stringResource(if (again) Res.string.still_here_note else Res.string.craving_fact),
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        // Until the log is read, the best tool isn't known, and changing it would move the buttons.
        if (log == null) return@Page
        TimerRing(left, breathing = tool == Tool.Breathe, lessMotion)
        ToolPicker(tools, tool) { picked = it }
        when (tool) {
            Tool.Breathe -> Unit
            Tool.Notice -> Panel {
                Text(stringResource(exercises[(events.count { it.kind == EventKind.Craving && it.id != session?.cravingId } + skipped) % exercises.size]), style = MaterialTheme.typography.bodyLarge)
                QuietButton(stringResource(Res.string.notice_another)) { skipped++ }
            }
            Tool.Reasons -> Panel {
                reasons.forEach { Text(it.text, style = MaterialTheme.typography.titleLarge) }
            }
            Tool.Plan -> Panel {
                plans.forEach { PlanText(it) }
                if (helped.isNotEmpty()) {
                    Label(stringResource(Res.string.helped_before))
                    helped.forEach { Text(it, style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
        // Only for someone who said they use these. Never how much or how often.
        if (settings[Settings.MEDICINE] == "yes" && settings[Settings.MEDICINE_FAST] == "true") Label(stringResource(Res.string.craving_medicine))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolPicker(tools: List<Tool>, chosen: Tool, onChoose: (Tool) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(
        Triple(Tool.Breathe, Res.string.tool_breathe, Icons.Breath), Triple(Tool.Notice, Res.string.tool_notice, Icons.Eye),
        Triple(Tool.Reasons, Res.string.tool_reasons, Icons.Heart), Triple(Tool.Plan, Res.string.tool_plan, Icons.Flag),
    ).filter { it.first in tools }.forEach { (tool, name, icon) -> Choice(stringResource(name), tool == chosen, icon) { onChoose(tool) } }
}

/** The time left and the breathing guide in one place. The words alone are enough, so it still works with motion off. */
@Composable
private fun TimerRing(left: Duration, breathing: Boolean, lessMotion: Boolean) {
    val size = remember { Animatable(SMALL) }
    var breathingIn by remember { mutableStateOf(true) }
    val running = breathing && left > Duration.ZERO
    LaunchedEffect(lessMotion, running) {
        while (running) {
            breathingIn = true
            if (lessMotion) delay(IN_MS.toLong()) else size.animateTo(1f, tween(IN_MS, easing = LinearEasing))
            breathingIn = false
            if (lessMotion) delay(OUT_MS.toLong()) else size.animateTo(SMALL, tween(OUT_MS, easing = LinearEasing))
        }
    }
    val colors = MaterialTheme.colorScheme
    val layers = LocalScene.current.breath
    // Smaller beside text, so the advice fits above the buttons.
    val width = if (breathing) 260.dp else 180.dp
    Box(Modifier.widthIn(max = 260.dp).fillMaxWidth().heightIn(min = width), Alignment.Center) {
        Canvas(Modifier.size(width)) {
            val line = 10.dp.toPx()
            val inset = Offset(line / 2, line / 2)
            val area = Size(this.size.width - line, this.size.height - line)
            // Three soft layers that open one after the other, like a breath.
            if (running) listOf(1f to .22f, .84f to .30f, .68f to .45f).forEach { (part, alpha) ->
                drawCircle(layers.copy(alpha = alpha), radius = (area.width / 2 - line) * if (lessMotion) part else part * size.value)
            }
            drawArc(colors.onSurface.copy(alpha = .10f), 0f, 360f, false, inset, area, style = Stroke(line))
            drawArc(colors.primary, -90f, 360f * (left / 3.minutes).toFloat(), false, inset, area, style = Stroke(line, cap = StrokeCap.Round))
        }
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (left > Duration.ZERO) {
                if (breathing) Text(stringResource(if (breathingIn) Res.string.breathe_in else Res.string.breathe_out), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(Res.string.time_left, formatCountdown(left)), style = MaterialTheme.typography.displayMedium)
            } else {
                Text(
                    stringResource(Res.string.time_done), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Passed(model: AppModel, cravingId: String, onDone: () -> Unit) {
    var trigger by rememberSaveable { mutableStateOf<String?>(null) }
    var strength by rememberSaveable { mutableStateOf<Int?>(null) }
    var helped by rememberSaveable { mutableStateOf<String?>(null) }
    val events by remember { model.history }.collectAsState(emptyList())
    val stats by remember { model.stats }.collectAsState(null)
    Page(
        null,
        bottom = {
            BigButton(stringResource(Res.string.done)) {
                val count = stats?.cravingsPassed
                model.change {
                    if (trigger != null || strength != null || helped != null) correct(cravingId, trigger = trigger, note = helped, strength = strength)
                    // Said here already, so Today doesn't repeat it.
                    if (count != null) saveSetting(Settings.SEEN_CRAVINGS, count.toString())
                }
                onDone()
            }
        },
    ) {
        SkyBand(model.hour)
        Heading(stringResource(Res.string.passed_title))
        Text(stringResource(Res.string.passed_note))
        stats?.let { Text(winText(WinKind.CravingsPassed, it.cravingsPassed), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall) }
        // This craving's own trigger isn't saved until Done.
        val before = timesPassed(events, trigger)
        trigger?.takeIf { before > 0 }?.let {
            Text(pluralStringResource(Res.plurals.passed_trigger, before + 1, before + 1, triggerName(it)), style = MaterialTheme.typography.titleMedium)
        }
        Panel {
            Label(stringResource(Res.string.details_title))
            Subheading(stringResource(Res.string.helped_title))
            HelpedChoices(helped) { helped = it }
            Details(trigger, { trigger = it }, strength, { strength = it })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Details(trigger: String?, onTrigger: (String) -> Unit, strength: Int?, onStrength: (Int) -> Unit) {
    Subheading(stringResource(Res.string.details_trigger))
    TriggerChoices(setOfNotNull(trigger), onTrigger)
    Subheading(stringResource(Res.string.details_strength))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (1..5).forEach { value -> Choice(value.toString(), strength == value) { onStrength(value) } }
    }
}
