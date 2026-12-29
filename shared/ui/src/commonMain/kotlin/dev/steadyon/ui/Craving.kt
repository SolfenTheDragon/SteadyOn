package dev.steadyon.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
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
import org.jetbrains.compose.resources.stringResource

private enum class Tool { Breathe, Notice, Reasons, Plan }

private const val IN_MS = 4000
private const val OUT_MS = 6000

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
    var tool by rememberSaveable { mutableStateOf(Tool.Breathe) }

    Page(
        stringResource(Res.string.craving_title),
        bottom = {
            BigButton(stringResource(Res.string.it_passed), enabled = session != null) { model.change { passed()?.let { passedId = it } } }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                QuietButton(stringResource(Res.string.still_here), Modifier.weight(1f)) {
                    again = true
                    model.change { stillHere() }
                }
                QuietButton(stringResource(Res.string.i_smoked), Modifier.weight(1f), onSmoked)
            }
        },
    ) {
        if (left > Duration.ZERO) {
            Text(stringResource(Res.string.time_left, formatCountdown(left)), style = MaterialTheme.typography.displaySmall)
        } else {
            Text(
                stringResource(Res.string.time_done), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        Text(stringResource(if (again) Res.string.still_here_note else Res.string.craving_fact))
        ToolPicker(tool) { tool = it }
        when (tool) {
            Tool.Breathe -> Breathing(lessMotion)
            Tool.Notice -> Text(stringResource(Res.string.notice_text))
            Tool.Reasons -> {
                val reasons by model.repository.reasons.collectAsState(emptyList())
                if (reasons.isEmpty()) Text(stringResource(Res.string.no_reasons))
                reasons.forEach { Text(it.text, style = MaterialTheme.typography.titleLarge) }
            }
            Tool.Plan -> {
                val plans by model.repository.plans.collectAsState(emptyList())
                if (plans.isEmpty()) Text(stringResource(Res.string.no_plan))
                plans.forEach { Text(stringResource(Res.string.plan_sentence, triggerName(it.trigger), it.response)) }
            }
        }
        TextButton({
            model.change { stopTimer() }
            onLeave()
        }) { Text(stringResource(Res.string.stop_timer)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolPicker(chosen: Tool, onChoose: (Tool) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(
        Tool.Breathe to Res.string.tool_breathe, Tool.Notice to Res.string.tool_notice,
        Tool.Reasons to Res.string.tool_reasons, Tool.Plan to Res.string.tool_plan,
    ).forEach { (tool, name) -> Choice(stringResource(name), tool == chosen) { onChoose(tool) } }
}

/** The words alone are enough, so the guide still works with motion turned off. */
@Composable
private fun Breathing(lessMotion: Boolean) {
    val size = remember { Animatable(0.4f) }
    var breathingIn by remember { mutableStateOf(true) }
    LaunchedEffect(lessMotion) {
        while (true) {
            breathingIn = true
            if (lessMotion) delay(IN_MS.toLong()) else size.animateTo(1f, tween(IN_MS, easing = LinearEasing))
            breathingIn = false
            if (lessMotion) delay(OUT_MS.toLong()) else size.animateTo(0.4f, tween(OUT_MS, easing = LinearEasing))
        }
    }
    val color = MaterialTheme.colorScheme.primaryContainer
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (breathingIn) Res.string.breathe_in else Res.string.breathe_out), style = MaterialTheme.typography.titleLarge)
        if (!lessMotion) Canvas(Modifier.size(160.dp)) { drawCircle(color, radius = this.size.minDimension / 2 * size.value) }
    }
}

@Composable
private fun Passed(model: AppModel, cravingId: String, onDone: () -> Unit) {
    var trigger by rememberSaveable { mutableStateOf<String?>(null) }
    var strength by rememberSaveable { mutableStateOf<Int?>(null) }
    Page(
        stringResource(Res.string.passed_title),
        bottom = {
            BigButton(stringResource(Res.string.done)) {
                if (trigger != null || strength != null) model.change { correct(cravingId, trigger = trigger, strength = strength) }
                onDone()
            }
        },
    ) {
        Text(stringResource(Res.string.details_title))
        Details(trigger, { trigger = it }, strength, { strength = it })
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
