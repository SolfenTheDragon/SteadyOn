package dev.steadyon.wear

import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import dev.steadyon.domain.Goal
import dev.steadyon.protocol.CravingSession
import dev.steadyon.protocol.SlipReceipt
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.protocol.WatchView
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

private val TIMER = 3.minutes
private const val IN_MS = 4000L
private const val OUT_MS = 6000L

/** The phone app's dark colors. */
private val colors = ColorScheme(
    primary = Color(0xFF9BD1CA), onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF1F4540), onPrimaryContainer = Color(0xFFD3E9E4),
    secondaryContainer = Color(0xFF1F4540), onSecondaryContainer = Color(0xFFD3E9E4),
)

/** At most three screens: status, timer and result. [change] runs work that must outlive the screen. */
@Composable
fun WatchApp(view: WatchView, session: CravingSession?, change: (suspend WatchEngine.() -> Unit) -> Unit) = MaterialTheme(colors) {
    var answering by rememberSaveable(session?.cravingId, session?.endsAt?.toEpochMilliseconds()) { mutableStateOf(false) }
    var slip by remember { mutableStateOf<SlipReceipt?>(null) }
    AppScaffold {
        when {
            !view.configured -> Message(stringResource(R.string.open_phone_app))
            session == null -> Status(view, slip, { slip = it }, change)
            answering -> Result(view.vaping, change) { slip = it }
            else -> Timer(session) { answering = true }
        }
    }
}

@Composable
private fun Message(text: String) = Box(Modifier.fillMaxSize().padding(28.dp), Alignment.Center) { Text(text, textAlign = TextAlign.Center) }

/** Margins grow with the screen, so a round edge doesn't cut the buttons. */
@Composable
private fun Screen(startAt: Int = 1, content: ScalingLazyListScope.() -> Unit) = BoxWithConstraints {
    ScalingLazyColumn(
        Modifier.fillMaxSize(), state = rememberScalingLazyListState(initialCenterItemIndex = startAt),
        contentPadding = PaddingValues(horizontal = maxWidth * 0.14f, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content,
    )
}

@Composable
private fun Status(view: WatchView, slip: SlipReceipt?, onSlip: (SlipReceipt?) -> Unit, change: (suspend WatchEngine.() -> Unit) -> Unit) {
    val haptics = rememberHaptics()
    var medicationLogged by remember { mutableStateOf(false) }
    LaunchedEffect(slip) {
        if (slip != null) {
            delay(15.seconds)
            onSlip(null)
        }
    }
    LaunchedEffect(medicationLogged) {
        if (medicationLogged) {
            delay(4.seconds)
            medicationLogged = false
        }
    }
    Screen {
        if (slip != null) {
            item { Text(stringResource(R.string.slip_logged), textAlign = TextAlign.Center) }
            item {
                Choice(stringResource(R.string.undo), main = false) {
                    onSlip(null)
                    change { undo(slip) }
                }
            }
        } else {
            item { Days(view) }
        }
        item { Choice(stringResource(R.string.craving), main = true) { change { startCraving() } } }
        if (slip == null) {
            val label = if (view.days != null && view.goal == Goal.Stop) R.string.slipped else if (view.vaping) R.string.i_vaped else R.string.i_smoked
            item {
                Choice(stringResource(label), main = false) {
                    change {
                        slipped()?.let {
                            haptics.confirm()
                            onSlip(it)
                        }
                    }
                }
            }
        }
        item {
            Choice(stringResource(if (medicationLogged) R.string.medication_logged else R.string.medication), main = false) {
                // Ignored while the confirmation shows, so a double tap logs one.
                if (!medicationLogged) {
                    medicationLogged = true
                    change { if (usedMedication()) haptics.confirm() }
                }
            }
        }
        item { Text(stringResource(R.string.cravings_passed, view.cravingsPassed), style = MaterialTheme.typography.bodySmall) }
        if (view.waitingToSync) item { Text(stringResource(R.string.waiting_to_sync), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Days(view: WatchView) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val days = view.days
    if (days == null) {
        Text(stringResource(R.string.practice), style = MaterialTheme.typography.titleMedium)
    } else {
        Text(days.toString(), style = MaterialTheme.typography.displayMedium)
        Text(
            stringResource(
                if (view.goal == Goal.CutDown) {
                    if (view.vaping) R.string.days_cut_down_vape else R.string.days_cut_down
                } else {
                    if (view.vaping) R.string.days_stop_vape else R.string.days_stop
                },
            ),
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Timer(session: CravingSession, onAnswer: () -> Unit) {
    val haptics = rememberHaptics()
    val view = LocalView.current
    // The screen stays on for the three minutes at most, so the breathing guide isn't cut off.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val left by produceState(TIMER, session.endsAt) {
        while (true) {
            value = (session.endsAt - AndroidDevice.now()).coerceIn(Duration.ZERO, TIMER)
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
    var phase by remember { mutableStateOf(R.string.let_it_pass) }
    LaunchedEffect(session.endsAt) {
        delay(3.seconds)
        while (true) {
            phase = R.string.breathe_in
            haptics.breatheIn()
            delay(IN_MS)
            phase = R.string.breathe_out
            haptics.breatheOut()
            delay(OUT_MS)
        }
    }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        // The gap at the top leaves room for the clock.
        CircularProgressIndicator(
            progress = { (left / TIMER).toFloat() }, modifier = Modifier.fillMaxSize().padding(4.dp), startAngle = 295f, endAngle = 245f, strokeWidth = 4.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val seconds = (left.inWholeMilliseconds + 999) / 1000
            Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.displayMedium)
            Text(stringResource(phase))
            CompactButton(onAnswer, colors = ButtonDefaults.filledTonalButtonColors()) { Text(stringResource(R.string.answer)) }
        }
    }
}

@Composable
private fun Result(vaping: Boolean, change: (suspend WatchEngine.() -> Unit) -> Unit, onSlip: (SlipReceipt?) -> Unit) {
    val haptics = rememberHaptics()
    Screen {
        item {
            Choice(stringResource(R.string.it_passed), main = true) {
                change {
                    passed()
                    haptics.confirm()
                }
            }
        }
        item { Choice(stringResource(R.string.still_here), main = false) { change { stillHere() } } }
        item {
            Choice(stringResource(if (vaping) R.string.i_vaped else R.string.i_smoked), main = false) {
                change {
                    usedDuringCraving()?.let {
                        haptics.confirm()
                        onSlip(it)
                    }
                }
            }
        }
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
    fun breatheIn() = play(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
    fun breatheOut() = play(VibrationEffect.createWaveform(longArrayOf(0, 80, 120, 80), -1))
    fun confirm() = play(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
    private fun play(effect: VibrationEffect) {
        vibrator?.vibrate(effect)
    }
}

@Composable
private fun rememberHaptics(): Haptics {
    val context = LocalContext.current
    return remember(context) { Haptics(context.getSystemService(Vibrator::class.java)) }
}
