package dev.steadyon.wear

import android.media.AudioAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.LocalReduceMotion
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.pager.VerticalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.VerticalPagerScaffold
import dev.steadyon.domain.Goal
import dev.steadyon.protocol.CRAVING_TIMER
import dev.steadyon.protocol.CravingSession
import dev.steadyon.protocol.LogReceipt
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.protocol.WatchView
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toJavaLocalTime
import kotlinx.coroutines.delay

private val TIMER = CRAVING_TIMER
private const val IN_MS = 4000
private const val OUT_MS = 6000
private const val SMALLEST = 0.6f
private const val SHOWN_TRIGGERS = 3
private const val LONGEST_PLAN = 90
private val HALF_BUTTON = 24.dp
private val CLOCK = 30.dp

/** The phone app's dark colors. */
private val colors = ColorScheme(
    primary = Color(0xFF9BD1CA), onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF1F4540), onPrimaryContainer = Color(0xFFD3E9E4),
    secondaryContainer = Color(0xFF1F4540), onSecondaryContainer = Color(0xFFD3E9E4),
)

/**
 * Three places: status, timer and result, with one optional question afterwards. [change] runs work that must outlive
 * the screen. [openings] counts taps on the tile or watch face, which return to a running timer even from the result.
 */
@Composable
fun WatchApp(
    view: WatchView,
    session: CravingSession?,
    opening: Boolean,
    openings: Int,
    nextFits: LocalTime? = null,
    footer: ScalingLazyListScope.() -> Unit = {},
    change: (suspend WatchEngine.() -> Unit) -> Unit,
) = MaterialTheme(colors) {
    var answering by rememberSaveable(session?.cravingId, session?.endsAt?.toEpochMilliseconds(), openings) { mutableStateOf(false) }
    val tools = Tool.entries.filter { it != Tool.Plan || view.planPrompt != null }
    var tool by rememberSaveable(session?.cravingId) { mutableStateOf(Tool.Breathe) }
    var busy by remember { mutableStateOf(false) }
    // True while the answer to a craving is saved, so the status screen doesn't flash by.
    var leaving by remember { mutableStateOf(false) }
    // Ignores taps while one is being saved, so a double tap logs one thing.
    val once = { block: suspend WatchEngine.() -> Unit ->
        if (!busy) {
            busy = true
            change {
                try {
                    block()
                } finally {
                    leaving = false
                    busy = false
                }
            }
        }
    }
    val answer = { block: suspend WatchEngine.() -> Unit ->
        if (!busy) {
            leaving = true
            once(block)
        }
    }
    var recent by remember { mutableStateOf<Recent?>(null) }
    var question by remember { mutableStateOf<Recent?>(null) }
    LaunchedEffect(session != null) {
        // A new craving matters more than a question about the last one.
        if (session != null) {
            recent = null
            question = null
        }
    }
    LaunchedEffect(recent) {
        if (recent != null) {
            delay(15.seconds)
            recent = null
        }
    }
    LaunchedEffect(question) {
        if (question != null) {
            delay(60.seconds)
            question = null
        }
    }
    val asked = question
    AppScaffold {
        when {
            !view.configured -> Message(stringResource(R.string.open_phone_app))
            session == null && (opening || leaving) -> Unit
            session == null && asked != null -> TriggerQuestion(view, asked, once) { question = null }
            session == null -> Status(view, nextFits, recent, { recent = it }, { question = it }, footer, once)
            answering -> Result(view.vaping, answer, { recent = it }, { question = it }) {
                // What was tried didn't help enough, so offer the next thing.
                tool = tools[(tools.indexOf(tool) + 1) % tools.size]
            }
            else -> Timer(session, view, tools, tool, { tool = it }) { answering = true }
        }
    }
}

enum class Kind { Craving, Passed, Slip, Medication }

/** The last thing logged, while it can still be undone or explained. */
class Recent(val kind: Kind, val log: LogReceipt)

@Composable
private fun Message(text: String) = Box(Modifier.fillMaxSize().padding(28.dp), Alignment.Center) { Text(text, textAlign = TextAlign.Center) }

/**
 * Margins grow with the screen, so a round edge doesn't cut the buttons. Opens with item [startAt] in the middle, or
 * lower on a small screen, where the item [above] it would be hidden by the clock.
 */
@Composable
private fun Screen(startAt: Int = 1, above: Dp = 0.dp, content: ScalingLazyListScope.() -> Unit) = BoxWithConstraints {
    val room = maxHeight / 2 - HALF_BUTTON - above - CLOCK
    val offset = with(LocalDensity.current) { room.coerceAtMost(0.dp).roundToPx() }
    ScalingLazyColumn(
        Modifier.fillMaxSize(), state = rememberScalingLazyListState(startAt, offset),
        contentPadding = PaddingValues(horizontal = maxWidth * 0.14f, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content,
    )
}

@Composable
private fun Status(
    view: WatchView,
    nextFits: LocalTime?,
    recent: Recent?,
    onRecent: (Recent?) -> Unit,
    onAsk: (Recent) -> Unit,
    footer: ScalingLazyListScope.() -> Unit,
    change: (suspend WatchEngine.() -> Unit) -> Unit,
) {
    val haptics = rememberHaptics()
    val slip = recent?.takeIf { it.kind == Kind.Slip }
    fun undo(item: Recent) = change {
        undo(item.log)
        haptics.confirm()
        onRecent(null)
    }
    // Starts again from the top of what matters when the message appears or goes.
    key(slip != null) { Screen(startAt = if (slip != null) 0 else 1, above = if (slip != null) 0.dp else 64.dp) {
        if (slip != null) {
            item { Text(loggedText(view), textAlign = TextAlign.Center) }
            item { Choice(stringResource(R.string.undo), main = false) { undo(slip) } }
            item { Choice(stringResource(R.string.what_set_it_off), main = false) { onAsk(slip) } }
        } else {
            item { if (view.usedToday != null) Today(view, view.usedToday!!, nextFits) else Days(view) }
        }
        item { Choice(stringResource(R.string.craving), main = true) { change { startCraving() } } }
        // Below the button just tapped, so a double tap can't undo by mistake.
        if (recent?.kind == Kind.Craving) item { Choice(stringResource(R.string.undo_craving), main = false) { undo(recent) } }
        if (slip == null) {
            val label = if (view.days != null && view.goal == Goal.Stop) R.string.slipped else if (view.vaping) R.string.i_vaped else R.string.i_smoked
            item {
                Choice(stringResource(label), main = false) {
                    change {
                        slipped()?.let {
                            haptics.confirm()
                            onRecent(Recent(Kind.Slip, it))
                        }
                    }
                }
            }
        }
        val medication = recent?.takeIf { it.kind == Kind.Medication }
        item {
            Choice(stringResource(if (medication != null) R.string.medication_logged else R.string.medication), main = false) {
                // Ignored while the confirmation shows, so a double tap logs one.
                if (medication == null) {
                    change {
                        usedMedication()?.let {
                            haptics.confirm()
                            onRecent(Recent(Kind.Medication, it))
                        }
                    }
                }
            }
        }
        if (medication != null) item { Choice(stringResource(R.string.undo), main = false) { undo(medication) } }
        if (view.usedToday != null && view.days != null) item { Small(stringResource(R.string.days_without_total, view.days!!)) }
        item { Small(stringResource(R.string.cravings_passed, view.cravingsPassed)) }
        if (view.waitingToSync) item { Small(stringResource(R.string.waiting_to_sync)) }
        footer()
    } }
}

@Composable
private fun Small(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)

fun dayLabel(view: WatchView) = if (view.goal == Goal.CutDown) {
    if (view.vaping) R.string.days_cut_down_vape else R.string.days_cut_down
} else {
    if (view.vaping) R.string.days_stop_vape else R.string.days_stop
}

@Composable
private fun Days(view: WatchView) {
    val days = view.days
    if (days == null) Text(stringResource(R.string.practice), style = MaterialTheme.typography.titleMedium)
    else Figure(days.toString(), stringResource(dayLabel(view)))
}

/** For cutting down. Says what was used and never what is "left", which would sound like something to use up. */
@Composable
private fun Today(view: WatchView, used: Double, nextFits: LocalTime?) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Figure(
        amountText(used),
        view.limit?.let { stringResource(R.string.of_today, it) }
            ?: view.usualPerDay?.let { stringResource(R.string.today_usually, amountText(it)) } ?: stringResource(R.string.smoked_today),
    )
    if (nextFits != null) {
        val format = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hm")
        Small(stringResource(R.string.next_fits, DateTimeFormatter.ofPattern(format).format(nextFits.toJavaLocalTime())))
    }
}

/** Someone cutting down hasn't slipped, so this only says what was logged. */
@Composable
private fun loggedText(view: WatchView): String {
    val used = amountText(view.usedToday ?: return stringResource(R.string.slip_logged))
    return view.limit?.let { stringResource(R.string.logged_of, used, it) } ?: stringResource(R.string.logged_today, used)
}

@Composable
private fun Figure(number: String, label: String) = Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(number, style = MaterialTheme.typography.displayMedium)
    Small(label)
}

/** Whole numbers without a decimal, as on the phone. */
private fun amountText(amount: Double): String = NumberFormat.getInstance().apply { maximumFractionDigits = 1 }.format(amount)

enum class Tool { Breathe, Plan, Move }

/** One tool per page. The ring and the button stay in place while the pages move. */
@Composable
private fun Timer(session: CravingSession, view: WatchView, tools: List<Tool>, tool: Tool, onTool: (Tool) -> Unit, onAnswer: () -> Unit) {
    val haptics = rememberHaptics()
    val screen = LocalView.current
    // The screen stays on for the three minutes at most, so the breathing guide isn't cut off.
    DisposableEffect(screen) {
        screen.keepScreenOn = true
        onDispose { screen.keepScreenOn = false }
    }
    fun timeLeft() = (session.endsAt - AndroidDevice.now()).coerceIn(Duration.ZERO, TIMER)
    val left by produceState(timeLeft(), session.endsAt) {
        while (true) {
            value = timeLeft()
            if (value == Duration.ZERO) break
            delay(250)
        }
    }
    LaunchedEffect(left == Duration.ZERO) {
        if (left == Duration.ZERO) {
            haptics.confirm()
            onAnswer()
        }
    }
    val pages = rememberPagerState(tools.indexOf(tool).coerceAtLeast(0)) { tools.size }
    LaunchedEffect(pages.currentPage, tools) { tools.getOrNull(pages.currentPage)?.let(onTool) }
    val breathing = tools.getOrNull(pages.currentPage) == Tool.Breathe
    val still = LocalReduceMotion.current
    val size = remember { Animatable(SMALLEST) }
    var phase by remember { mutableStateOf(R.string.let_it_pass) }
    LaunchedEffect(session.endsAt, breathing, still) {
        // Pulses would only confuse someone reading their plan or walking.
        if (!breathing) return@LaunchedEffect
        phase = R.string.let_it_pass
        size.snapTo(SMALLEST)
        delay(3.seconds)
        while (true) {
            phase = R.string.breathe_in
            haptics.breatheIn()
            if (still) delay(IN_MS.toLong()) else size.animateTo(1f, tween(IN_MS, easing = LinearEasing))
            phase = R.string.breathe_out
            haptics.breatheOut()
            if (still) delay(OUT_MS.toLong()) else size.animateTo(SMALLEST, tween(OUT_MS, easing = LinearEasing))
        }
    }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        VerticalPagerScaffold(pages) {
            VerticalPager(pages) { page ->
                // Clear of the clock above and the button below.
                Box(Modifier.fillMaxSize().padding(start = 26.dp, top = 28.dp, end = 26.dp, bottom = 62.dp), Alignment.Center) {
                    when (tools[page]) {
                        Tool.Breathe -> Breathing(left, phase) { if (still) 1f else size.value }
                        Tool.Plan -> Advice(stringResource(R.string.your_plan), planText(view))
                        Tool.Move -> Advice(stringResource(R.string.move_title), stringResource(R.string.move_text))
                    }
                }
            }
        }
        // The gap at the top leaves room for the clock.
        CircularProgressIndicator(
            progress = { (left / TIMER).toFloat() }, modifier = Modifier.fillMaxSize().padding(4.dp).clearAndSetSemantics {},
            startAngle = 295f, endAngle = 245f, strokeWidth = 4.dp,
        )
        CompactButton(onAnswer, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), colors = ButtonDefaults.filledTonalButtonColors()) {
            Text(stringResource(R.string.answer))
        }
    }
}

/** The moving circle is the guide. The words alone are enough, so it still works with motion off. */
@Composable
private fun Breathing(left: Duration, phase: Int, size: () -> Float) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    val fill = MaterialTheme.colorScheme.primaryContainer
    Canvas(Modifier.fillMaxSize()) { drawCircle(fill, radius = this.size.minDimension / 2 * size()) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(phase), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        val seconds = (left.inWholeMilliseconds + 999) / 1000
        Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.bodyMedium)
    }
}

/** Shrinks long text instead of cutting it, because a plan is the person's own words. */
@Composable
private fun Advice(title: String, text: String) = Column(
    Modifier.fillMaxSize().semantics(mergeDescendants = true) {}, Arrangement.Center, Alignment.CenterHorizontally,
) {
    Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    BasicText(
        text, Modifier.weight(1f, fill = false),
        style = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, lineHeight = 1.15.em),
        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 18.sp, stepSize = 1.sp),
    )
}

@Composable
private fun planText(view: WatchView): String {
    val response = view.planPrompt.orEmpty()
    val trigger = view.planTrigger ?: return response
    val whole = stringResource(R.string.plan_short, midSentence(triggerName(trigger)), midSentence(response))
    // On a small screen with large text only this much fits, and in a craving what to do matters most.
    return if (whole.length <= LONGEST_PLAN) whole else response.replaceFirstChar { it.uppercase() }
}

/** The phone's wording rule: a capital from a list or keyboard looks wrong inside a sentence, but "I" and "TV" don't. */
private fun midSentence(text: String) =
    if (!text.startsWith('I') && text.getOrNull(1)?.isLowerCase() == true) text.replaceFirstChar { it.lowercase() } else text

/** The phone's stored IDs, which never change. */
private val triggers = linkedMapOf(
    "coffee" to R.string.trigger_coffee, "meal" to R.string.trigger_meal, "stress" to R.string.trigger_stress,
    "boredom" to R.string.trigger_boredom, "driving" to R.string.trigger_driving, "social" to R.string.trigger_social,
    "drinks" to R.string.trigger_drinks, "waking" to R.string.trigger_waking,
    "low" to R.string.trigger_low, "nearby" to R.string.trigger_nearby,
)

/** An unknown ID is the person's own words, or comes from a newer phone app. */
@Composable
private fun triggerName(id: String) = triggers[id]?.let { stringResource(it) } ?: id

/** Credit first, then one question that can be skipped. A form would go unanswered on a watch. */
@Composable
private fun TriggerQuestion(view: WatchView, about: Recent, change: (suspend WatchEngine.() -> Unit) -> Unit, onDone: () -> Unit) {
    val haptics = rememberHaptics()
    val choices = (view.triggers + triggers.keys).distinct()
    var all by remember { mutableStateOf(false) }
    val passed = about.kind == Kind.Passed
    Screen(startAt = if (passed) 1 else 0, above = 52.dp) {
        if (passed) item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.passed_title), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
                Small(pluralStringResource(R.plurals.passed_total, view.cravingsPassed, view.cravingsPassed))
            }
        }
        item { Text(stringResource(R.string.what_set_it_off), textAlign = TextAlign.Center) }
        items(if (all) choices.size else SHOWN_TRIGGERS) { index ->
            Choice(triggerName(choices[index]), main = false) {
                change {
                    nameTrigger(about.log, choices[index])
                    haptics.confirm()
                    onDone()
                }
            }
        }
        if (!all) item { Choice(stringResource(R.string.more), main = false) { all = true } }
        item { Choice(stringResource(R.string.skip), main = false, onDone) }
    }
}

@Composable
private fun Result(
    vaping: Boolean,
    change: (suspend WatchEngine.() -> Unit) -> Unit,
    onRecent: (Recent) -> Unit,
    onAsk: (Recent) -> Unit,
    onStillHere: () -> Unit,
) {
    val haptics = rememberHaptics()
    Screen(above = 52.dp) {
        item {
            Choice(stringResource(R.string.it_passed), main = true) {
                change {
                    passed()?.let {
                        haptics.confirm()
                        onAsk(Recent(Kind.Passed, it))
                    }
                }
            }
        }
        item {
            Choice(stringResource(R.string.still_here), main = false) {
                change {
                    onStillHere()
                    stillHere()
                }
            }
        }
        item {
            Choice(stringResource(if (vaping) R.string.i_vaped else R.string.i_smoked), main = false) {
                change {
                    usedDuringCraving()?.let {
                        haptics.confirm()
                        onRecent(Recent(Kind.Slip, it))
                    }
                }
            }
        }
        // For a timer opened by accident, or no wish to answer. The craving stays logged unless it is undone next.
        item { Choice(stringResource(R.string.stop_timer), main = false) { change { stopTimer()?.let { onRecent(Recent(Kind.Craving, it)) } } } }
    }
}

/** The main choice has a solid fill, as on the phone; the others only a thin border. */
@Composable
private fun Choice(text: String, main: Boolean, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(12.dp, 6.dp),
    colors = if (main) {
        ButtonDefaults.buttonColors(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
    } else {
        ButtonDefaults.outlinedButtonColors()
    },
    border = if (main) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
) { Text(text, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }

/** Breathing in is one longer pulse and out is two short ones, so the guide works without looking. */
private class Haptics(private val vibrator: Vibrator?) {
    fun breatheIn() = guide(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
    fun breatheOut() = guide(VibrationEffect.createWaveform(longArrayOf(0, 80, 120, 80), -1))
    fun confirm() {
        vibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // Not touch feedback, which some people turn off. The newer call for this needs Android 13.
    @Suppress("DEPRECATION")
    private fun guide(effect: VibrationEffect) {
        vibrator?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
    }
}

@Composable
private fun rememberHaptics(): Haptics {
    val context = LocalContext.current
    return remember(context) { Haptics(context.getSystemService(Vibrator::class.java)) }
}
