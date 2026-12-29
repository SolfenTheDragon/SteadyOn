package dev.steadyon.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import dev.steadyon.data.PlanRow
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.Savings
import dev.steadyon.domain.Stats
import kotlin.time.Duration
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun Today(model: AppModel, habit: Habit, snackbar: SnackbarHostState, open: (String) -> Unit, onSlip: () -> Unit) {
    val stats by remember { model.stats }.collectAsState(null)
    val plans by model.repository.plans.collectAsState(emptyList())
    val session by model.repository.session.collectAsState(null)
    val held by model.repository.heldCount.collectAsState(0)
    val exportDue by remember { model.exportDue }.collectAsState(false)
    val alerts by model.repository.alerts.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val medicationLogged = stringResource(Res.string.medication_logged)
    val undo = stringResource(Res.string.undo)

    // At large text sizes the plan scrolls with the page, so the buttons never crowd it out.
    val pinPlan = LocalDensity.current.fontScale < 1.3f
    Page(
        title = null, centered = true,
        top = { TextButton({ open(Routes.SETTINGS) }, Modifier.align(Alignment.End)) { Text(stringResource(Res.string.settings)) } },
        bottom = {
            BigButton(stringResource(if (session == null) Res.string.craving_now else Res.string.craving_resume)) {
                // The timer screen opens at once and starts the timer itself.
                open(Routes.CRAVING)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                val started = stats?.days != null && habit.goal == Goal.Stop
                QuietButton(stringResource(if (started) Res.string.i_slipped else Res.string.i_smoked_one), Modifier.weight(1f), onSlip)
                QuietButton(stringResource(Res.string.used_medication), Modifier.weight(1f)) {
                    model.change {
                        val logged = logNow(EventKind.Medication) ?: return@change
                        scope.launch {
                            val result = snackbar.showSnackbar(medicationLogged, undo, duration = SnackbarDuration.Short)
                            if (result == SnackbarResult.ActionPerformed) model.change { delete(listOf(logged)) }
                        }
                    }
                }
            }
            if (pinPlan) PlanStrip(plans.firstOrNull()) { open(Routes.PLAN) }
        },
    ) {
        stats?.let { Numbers(habit, it) }

        val asking = alerts.firstOrNull { it.shouldAskToChange }
        if (held > 0) {
            Box {
                Subheading(stringResource(Res.string.held_title))
                Text(stringResource(Res.string.held_body, held))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton(stringResource(Res.string.add)) { model.change { addHeldEvents() } }
                    QuietButton(stringResource(Res.string.discard)) { model.change { discardHeldEvents() } }
                }
            }
        } else if (asking != null) {
            AskAboutAlert(model, asking)
        } else if (exportDue) {
            Box {
                Text(stringResource(Res.string.export_reminder))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton(stringResource(Res.string.export_now)) { open(Routes.EXPORT) }
                    QuietButton(stringResource(Res.string.not_now)) { model.restartExportReminder() }
                }
            }
        }

        if (!pinPlan) PlanStrip(plans.firstOrNull()) { open(Routes.PLAN) }
    }
}

/** One if-then plan the person wrote. Opens the Plan tab. */
@Composable
private fun PlanStrip(plan: PlanRow?, onClick: () -> Unit) =
    Surface(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(
            if (plan == null) stringResource(Res.string.no_plan)
            else stringResource(Res.string.plan_short, midSentence(triggerName(plan.trigger)), midSentence(plan.response)),
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp), textAlign = TextAlign.Center,
        )
    }

@Composable
private fun Numbers(habit: Habit, stats: Stats) = Column(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    val days = stats.days
    if (days == null) {
        Heading(stringResource(Res.string.practice_title))
        Quiet(habit.quitDate?.let { stringResource(Res.string.practice_starts, formatDate(it)) } ?: stringResource(Res.string.practice_unset))
    } else {
        // Read out as one item: "Smoke-free days, 12".
        Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(if (habit.goal == Goal.Stop) Res.string.days_stop else Res.string.days_cut_down), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(days.withoutUse.toString(), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.SemiBold)
        }
    }
    when (val savings = stats.savings) {
        is Savings.Saved -> Quiet(stringResource(Res.string.passed_and_saved, stats.cravingsPassed, formatMoneyShort(savings.micros, savings.currency)))
        else -> {
            Quiet(stringResource(Res.string.passed_only, stats.cravingsPassed))
            Quiet(stringResource(if (savings == Savings.NotStarted) Res.string.not_started else Res.string.money_unknown))
        }
    }
    stats.cutDown?.let { progress ->
        Quiet(stringResource(Res.string.cut_down_today, formatAmount(progress.usedToday)))
        val usual = progress.usual
        Quiet(
            if (usual == null) stringResource(Res.string.cut_down_total_only, formatAmount(progress.used))
            else stringResource(Res.string.cut_down_total, formatAmount(progress.used), formatAmount(usual)),
        )
    }
    stats.currentRun?.let { Quiet(stringResource(Res.string.current_run, formatRun(it))) }
}

@Composable
private fun Quiet(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

@Composable
private fun formatRun(run: Duration): String =
    if (run.inWholeDays > 0) stringResource(Res.string.run_days, run.inWholeDays, run.inWholeHours % 24)
    else stringResource(Res.string.run_hours, run.inWholeHours, run.inWholeMinutes % 60)
