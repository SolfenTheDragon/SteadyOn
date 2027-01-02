package dev.steadyon.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import dev.steadyon.domain.DailyLimit
import dev.steadyon.domain.DayMark
import dev.steadyon.domain.formatMoneyShort
import dev.steadyon.domain.lastWeek
import dev.steadyon.domain.wins
import dev.steadyon.domain.localDate
import dev.steadyon.domain.slipYesterday
import kotlinx.datetime.LocalDate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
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
fun Today(model: AppModel, habit: Habit, open: (String) -> Unit, onSlip: () -> Unit) {
    val stats by remember { model.stats }.collectAsState(null)
    val storedPlans by model.repository.plans.collectAsState(null)
    val session by model.repository.session.collectAsState(null)
    val held by model.repository.heldCount.collectAsState(0)
    val exportDue by remember { model.exportDue }.collectAsState(false)
    val storedAlerts by model.repository.alerts.collectAsState(null)
    val settings by model.repository.settings.collectAsState(null)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val medicationLogged = stringResource(Res.string.medication_logged)
    val undo = stringResource(Res.string.undo)
    val useLogged = stringResource(Res.string.use_logged)
    val picture by remember { model.schedule }.collectAsState(null)
    val logWithUndo = { kind: EventKind, message: String ->
        model.change {
            val logged = logNow(kind) ?: return@change
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val result = snackbar.showSnackbar(message, undo, duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) model.change { delete(listOf(logged)) }
            }
        }
    }

    // Null until read. An empty log would look like one without slips, and show too many days for a moment.
    val events by remember { model.history }.collectAsState(null)
    val cramped = isCramped()
    val day by remember { model.day }.collectAsState(model.today)
    val lesserActions = @Composable {
        // Not from the totals, which load a moment later and would change the button under the finger.
        val started = habit.goal == Goal.Stop && habit.quitDate?.let { it <= day } == true
        ButtonPair(
            { QuietButton(if (started) stringResource(Res.string.i_slipped) else words(Res.string.i_smoked, Res.string.i_vaped), it) {
                // Within a schedule or with a wait this is tapped many times a day, so it doesn't open a page each time.
                if (picture?.today != null || picture?.waits == true) logWithUndo(EventKind.Use, useLogged) else onSlip()
            } },
            {
                QuietButton(stringResource(Res.string.used_medication), it) { logWithUndo(EventKind.Medication, medicationLogged) }
            },
        )
    }

    Page(
        title = null,
        top = {
            FlowRow(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(formatDay(day), style = MaterialTheme.typography.titleMedium)
                Row {
                    TextButton({ open(Routes.HELP) }) { Text(stringResource(Res.string.help_title)) }
                    TextButton({ open(Routes.SETTINGS) }) { Text(stringResource(Res.string.settings)) }
                }
            }
        },
        bottom = {
            BigButton(stringResource(if (session == null) Res.string.craving_now else Res.string.craving_resume), Modifier.heightIn(min = 72.dp), icon = Icons.Wave) {
                // The timer screen opens at once and starts the timer itself.
                open(Routes.CRAVING)
            }
            if (!cramped) lesserActions()
        },
        messages = snackbar,
    ) {
        // Everything appears together, so nothing moves just as it is tapped.
        val log = events ?: return@Page
        val totals = stats ?: return@Page
        val cutting = picture ?: return@Page
        val plans = storedPlans ?: return@Page
        val alerts = storedAlerts ?: return@Page
        val known = settings ?: return@Page
        // Follows midnight while the screen stays open.
        val today = day
        val reached = remember(habit, log, cutting.limits, today) { wins(habit, log, model.device.now(), model.zone, cutting.limits) }
        val newWin = unseenWin(reached, known)
        val asking = alerts.firstOrNull { it.shouldAskToChange }
        val slip = slipYesterday(habit, log, today)?.takeIf { known[Settings.SLIP_SEEN] != it.localDate.toString() }
        val review = checkInToReview(habit, alerts, known, today)
        // One question at a time. The day's card waits until there is none.
        var quiet = false
        if (held > 0) {
            Panel {
                Subheading(stringResource(Res.string.held_title))
                Text(stringResource(Res.string.held_body, held))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton(stringResource(Res.string.add)) { model.change { addHeldEvents() } }
                    QuietButton(stringResource(Res.string.discard)) { model.change { discardHeldEvents() } }
                }
            }
        } else if (cutting.askAbout != null) {
            AskAboutDay(model, habit, cutting.askAbout)
        } else if (cutting.offerToStay(habit, today, known[Settings.STAY_ASKED])) {
            OfferToStay(model, habit, cutting, cutting.today!!.limit)
        } else if (slip != null) {
            AfterSlip(model, habit, slip, plans, open)
        } else if (newWin != null) {
            WinCard(model, newWin) { open(Routes.WINS) }
        } else if (asking != null) {
            AskAboutAlert(model, asking)
        } else if (shouldAskForDate(habit, known, today)) {
            AskForDate(model, habit, open)
        } else if (review != null) {
            ReviewCheckIn(model, review)
        } else if (exportDue) {
            Panel {
                Text(stringResource(Res.string.export_reminder))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton(stringResource(Res.string.export_now)) { open(Routes.EXPORT) }
                    QuietButton(stringResource(Res.string.not_now)) { model.restartExportReminder() }
                }
            }
        } else quiet = true

        val scheduled = cutting.today
        if (scheduled != null) ScheduleHero(model.hour, habit, cutting, scheduled) { open(Routes.SCHEDULE) }
        else if (habit.vaping && habit.isCuttingToStop(cutting.limits, cutting.settings, today)) SkyPanel(model.hour) {
            Heading(stringResource(Res.string.schedule_title))
            Text(stringResource(Res.string.schedule_stop_day, formatDate(habit.quitDate!!)))
            QuietButton(stringResource(Res.string.schedule_see)) { open(Routes.SCHEDULE) }
        } else Hero(model.hour, habit, totals, lastWeek(habit, log, model.device.now(), model.zone), cutting.startsOn(today).takeIf { !habit.vaping }, known[Settings.WANTS_SCHEDULE] == "true", cutting.loggedPerDay) { open(Routes.SCHEDULE) }
        // Only the later of the two, so there is one time to look at.
        if (cutting.waitUntil != null) PanelButton({ open(Routes.SCHEDULE) }, Icons.Clock) {
            Text(stringResource(Res.string.wait_until, formatTime(cutting.waitUntil)), style = MaterialTheme.typography.titleMedium)
            Label(stringResource(Res.string.wait_until_note))
        } else cutting.freeUntil?.let { Text(words(Res.string.free_until, Res.string.free_until_vape, formatTime(it)), style = MaterialTheme.typography.titleMedium) }
        if (cramped) lesserActions()
        val card = if (quiet) cardToShow(habit, today, known) else null
        if (card != null) TodayCard(model, habit, card, open)
        if (gettingReady(habit, today) && (card == null || !dayCards.getValue(card).leadsToReady)) ReadyButton(known, open)
        Tiles(totals) { open(Routes.SETTINGS) }
        val plan = plans.firstOrNull()
        PanelButton({ open(Routes.PLAN) }, Icons.Flag) {
            Label(stringResource(Res.string.plan_label))
            if (plan == null) Text(stringResource(Res.string.no_plan), style = MaterialTheme.typography.titleMedium) else PlanText(plan)
        }
        if (newWin == null) reached.firstOrNull()?.let {
            PanelButton({ open(Routes.WINS) }, Icons.Hills, warm = true) {
                Label(stringResource(Res.string.wins_title))
                Text(winText(it.kind, it.count), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (totals.days != null || scheduled != null) HowCounted(scheduled != null)
    }
}

@Composable
private fun Hero(
    hour: Int, habit: Habit, stats: Stats, week: List<Pair<LocalDate, DayMark>>, firstStep: DailyLimit?, wantsSchedule: Boolean, loggedPerDay: Double?, onSchedule: () -> Unit,
) = SkyPanel(hour) {
    val days = stats.days
    if (days == null) {
        if (firstStep?.perDay != null) {
            Heading(stringResource(Res.string.schedule_title))
            Text(stringResource(Res.string.schedule_starts, formatDate(firstStep.from), firstStep.perDay!!))
            QuietButton(stringResource(Res.string.schedule_see), onClick = onSchedule)
            return@SkyPanel
        }
        Heading(stringResource(Res.string.practice_title))
        if (wantsSchedule) {
            Text(if (loggedPerDay == null) stringResource(Res.string.schedule_log_first) else stringResource(Res.string.schedule_suggest, formatAmount(loggedPerDay)))
            if (loggedPerDay != null) QuietButton(stringResource(Res.string.schedule_see), onClick = onSchedule)
            return@SkyPanel
        }
        Text(habit.quitDate?.let { stringResource(if (habit.goal == Goal.Stop) Res.string.practice_stops else Res.string.practice_starts, formatDate(it)) } ?: stringResource(if (habit.goal == Goal.Stop) Res.string.practice_unset_stop else Res.string.practice_unset))
        if (habit.quitDate == null) QuietButton(stringResource(Res.string.date_choose), onClick = onSchedule)
        return@SkyPanel
    }
    if (days.completed == 0) {
        // A large zero would be a poor welcome to a day that takes effort.
        Heading(stringResource(Res.string.first_day))
        if (week.last().second != DayMark.Used) Text(stringResource(Res.string.first_day_note))
    } else
    // Read out as one item: "Smoke-free days, 12".
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(if (habit.goal == Goal.Stop) words(Res.string.days_stop, Res.string.days_stop_vape) else words(Res.string.days_cut_down, Res.string.days_cut_down_vape), style = MaterialTheme.typography.titleMedium)
        // The second line stands beside the number while there is room, so more of the page is seen.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(days.withoutUse.toString(), Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.displayLarge)
            if (days.withoutUse < days.completed) Text(
                stringResource(Res.string.days_of, days.completed), Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Week(week)
    stats.cutDown?.let { progress ->
        Text(words(Res.string.cut_down_today, Res.string.cut_down_today_vape, formatAmount(progress.usedToday)))
        val usual = progress.usual
        // The totals cover full days only, so there is nothing to compare on the first.
        if (days.completed > 0) Label(
            if (usual == null) words(Res.string.cut_down_total_only, Res.string.cut_down_total_only_vape, formatAmount(progress.used))
            else stringResource(Res.string.cut_down_total, formatAmount(progress.used), formatAmount(usual)),
        )
    }
    stats.runToShow?.let { Label(stringResource(Res.string.current_run, formatRun(it))) }
}

/** The last seven days, so one slip is seen beside the other days. Marks differ in shape, not only in color. */
@Composable
private fun Week(week: List<Pair<LocalDate, DayMark>>) {
    val readOut = words(Res.string.week_read_out, Res.string.week_read_out_vape, week.count { it.second == DayMark.WithoutUse })
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = readOut }, Arrangement.SpaceBetween) {
        week.forEach { (date, mark) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    Modifier.size(32.dp), CircleShape, if (mark == DayMark.WithoutUse) colors.primary else Color.Transparent,
                    border = when (mark) {
                        DayMark.WithoutUse -> null
                        DayMark.Today -> BorderStroke(2.dp, colors.primary)
                        DayMark.Used -> BorderStroke(1.dp, colors.outline)
                        DayMark.NotStarted -> BorderStroke(1.dp, colors.outlineVariant)
                    },
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val middle = size.width / 2
                        val line = 2.dp.toPx()
                        if (mark == DayMark.WithoutUse) {
                            drawLine(colors.onPrimary, Offset(size.width * .30f, size.width * .52f), Offset(size.width * .44f, size.width * .66f), line, StrokeCap.Round)
                            drawLine(colors.onPrimary, Offset(size.width * .44f, size.width * .66f), Offset(size.width * .71f, size.width * .37f), line, StrokeCap.Round)
                        }
                        if (mark == DayMark.Used) drawLine(colors.onSurfaceVariant, Offset(size.width * .35f, middle), Offset(size.width * .65f, middle), line, StrokeCap.Round)
                    }
                }
                Text(formatDay(date).take(1), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Tiles(stats: Stats, onAddCosts: () -> Unit) {
    val passed = @Composable { modifier: Modifier -> Tile(Icons.Wave, stats.cravingsPassed.toString(), stringResource(Res.string.passed_label), modifier) }
    val money = @Composable { modifier: Modifier ->
        when (val savings = stats.savings) {
            is Savings.Saved -> Tile(Icons.Coins, formatMoneyShort(savings.micros, savings.currency), stringResource(Res.string.saved_label), modifier)
            Savings.NotStarted -> Tile(Icons.Coins, stringResource(Res.string.not_started), stringResource(Res.string.money_label), modifier, small = true)
            Savings.Unknown -> Tile(Icons.Coins, stringResource(Res.string.money_unknown), stringResource(Res.string.money_label), modifier, small = true, onAddCosts)
        }
    }
    if (LocalDensity.current.fontScale < 1.3f) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            passed(Modifier.weight(1f).fillMaxHeight())
            money(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        passed(Modifier)
        money(Modifier)
    }
}

@Composable
private fun Tile(icon: ImageVector, value: String, label: String, modifier: Modifier, small: Boolean = false, onClick: (() -> Unit)? = null) =
    Panel(if (onClick == null) modifier.semantics(mergeDescendants = true) {} else modifier.clickable(role = Role.Button, onClick = onClick)) {
        if (!isCramped()) Badge(icon, warm = icon == Icons.Coins)
        Column {
            Text(value, style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium)
            Label(label)
        }
    }

@Composable
private fun HowCounted(scheduled: Boolean) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(Res.string.counts_title)) }
    if (open) AlertDialog(
        { open = false },
        confirmButton = { TextButton({ open = false }) { Text(stringResource(Res.string.done)) } },
        title = { Text(stringResource(Res.string.counts_title)) },
        text = { Text(if (scheduled) stringResource(Res.string.counts_body_schedule) else words(Res.string.counts_body, Res.string.counts_body_vape), Modifier.verticalScroll(rememberScrollState())) },
    )
}

@Composable
private fun formatRun(run: Duration): String =
    if (run.inWholeDays > 0) stringResource(Res.string.run_days, run.inWholeDays, run.inWholeHours % 24)
    else stringResource(Res.string.run_hours, run.inWholeHours, run.inWholeMinutes % 60)
