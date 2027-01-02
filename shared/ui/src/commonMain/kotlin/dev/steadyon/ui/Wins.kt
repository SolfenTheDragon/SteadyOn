package dev.steadyon.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.steadyon.domain.*
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val helpedIdeas = listOf(
    Res.string.helped_breathing, Res.string.helped_waiting, Res.string.helped_moving, Res.string.helped_reasons, Res.string.helped_talking,
)

/** Saved as the craving's note, so it can be edited, exported and deleted like any other. */
@Composable
fun HelpedChoices(chosen: String?, onChoose: (String) -> Unit) = Ideas(helpedIdeas, chosen.orEmpty(), onChoose)

/** What this person said worked, most often first. Notes in their own words stay out: they may be about anything. */
@Composable
fun helpedBefore(events: List<Event>): List<String> {
    val known = helpedIdeas.map { stringResource(it) }
    return remember(events, known) {
        events.filter { it.kind == EventKind.Craving && it.outcome == CravingOutcome.Passed }.mapNotNull { it.note }.filter { it in known }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(2).map { it.key }
    }
}

fun timesPassed(events: List<Event>, trigger: String?): Int =
    if (trigger == null) 0 else events.count { it.kind == EventKind.Craving && it.outcome == CravingOutcome.Passed && it.trigger == trigger }

@Composable
fun winText(kind: WinKind, count: Int): String = pluralStringResource(
    when (kind) {
        WinKind.DaysWithout -> if (LocalVaping.current) Res.plurals.win_days_vape else Res.plurals.win_days
        WinKind.DaysUnderUsual -> Res.plurals.win_days_under
        WinKind.DaysWithinNumber -> Res.plurals.win_days_within
        WinKind.CravingsPassed -> Res.plurals.win_cravings
    },
    count, count,
)

private fun seenKey(kind: WinKind) = when (kind) {
    WinKind.CravingsPassed -> Settings.SEEN_CRAVINGS
    // Apart from the days without smoking, so the first of those is still marked after weeks of cutting down.
    WinKind.DaysWithinNumber -> Settings.SEEN_WITHIN
    else -> Settings.SEEN_DAYS
}

fun AppModel.markSeen(win: Win) = change { saveSetting(seenKey(win.kind), win.count.toString()) }

/** The largest one not shown yet. Older ones are passed over, so a week away never brings a pile of messages. */
fun unseenWin(wins: List<Win>, settings: Map<String, String>): Win? =
    WinKind.entries.firstNotNullOfOrNull { kind ->
        wins.filter { it.kind == kind }.maxByOrNull { it.count }?.takeIf { it.count > (settings[seenKey(kind)]?.toIntOrNull() ?: 0) }
    }

/** States the fact and gives the person the credit. Plain on purpose: no confetti, badges or points. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WinCard(model: AppModel, win: Win, onSeeAll: () -> Unit) =
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.tertiaryContainer) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            if (!isCramped()) Badge(Icons.Hills)
            Text(winText(win.kind, win.count), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(Res.string.win_note), style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton(stringResource(Res.string.win_thanks)) { model.markSeen(win) }
                TellSomeone(model, win)
                TextButton({
                    model.markSeen(win)
                    onSeeAll()
                }, Modifier.heightIn(min = 52.dp)) { Text(stringResource(Res.string.win_see_all), color = MaterialTheme.colorScheme.onTertiaryContainer) }
            }
        }
    }

@Composable
private fun TellSomeone(model: AppModel, win: Win) {
    val message = stringResource(Res.string.win_message, winText(win.kind, win.count))
    QuietButton(stringResource(Res.string.win_tell)) { model.platform.composeMessage(message) }
}

@Composable
fun WinsPage(model: AppModel, habit: Habit, onBack: () -> Unit) {
    // An unread log would look like one without slips, and show too many days for a moment.
    val events = remember { model.history }.collectAsState(null).value ?: return Page(stringResource(Res.string.wins_title), onBack) {}
    val limits = model.repository.limits.collectAsState(null).value ?: return Page(stringResource(Res.string.wins_title), onBack) {}
    val stats by remember { model.stats }.collectAsState(null)
    val today = model.today
    val wins = remember(habit, events, limits, today) { wins(habit, events, model.device.now(), model.zone, limits) }
    Page(stringResource(Res.string.wins_title), onBack) {
        val largest = wins.distinctBy { it.kind }
        if (largest.isEmpty()) Text(stringResource(Res.string.wins_empty)) else Panel {
            largest.forEach { win ->
                Column {
                    Text(winText(win.kind, win.count), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
                    Label(formatDate(win.on))
                }
            }
            TellSomeone(model, largest.first())
        }
        SavingFor(model, stats?.savings)
        val helped = helpedBefore(events)
        if (helped.isNotEmpty()) Panel {
            Subheading(stringResource(Res.string.helped_before))
            helped.forEach { Text(it) }
        }
        val passed = remember(events) { passedByTrigger(events) }
        if (passed.isNotEmpty()) Panel { GotThrough(passed) }
        val earlier = wins - largest.toSet()
        if (earlier.isNotEmpty()) Panel {
            Subheading(stringResource(Res.string.wins_reached))
            earlier.forEach { win ->
                EntryRow({ Text(winText(win.kind, win.count), it) }) { Label(formatDate(win.on)) }
            }
        }
        val scheduled = limitOn(habit, limits, today) != null
        if (stats?.days != null || scheduled) {
            val kind = if (scheduled) WinKind.DaysWithinNumber else if (habit.countsUnderUsual) WinKind.DaysUnderUsual else WinKind.DaysWithout
            Label(stringResource(Res.string.wins_next, winText(kind, nextDayStep(wins.filter { it.kind == kind }.maxOfOrNull { it.count } ?: 0))))
        }
        if (wins.isNotEmpty()) Label(stringResource(Res.string.wins_kept))
    }
}

/** Used here and in History, so both always say the same. */
@Composable
fun GotThrough(passed: List<Pair<String, Int>>) {
    Subheading(stringResource(Res.string.wins_by_trigger))
    passed.forEach { (trigger, count) -> CountRow(triggerName(trigger), count) }
}

@Composable
fun CountRow(name: String, count: Int) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
    Text(name, Modifier.weight(1f))
    Text(count.toString())
}

/** The person's own reward from the person's own money. The app gives nothing for logging. */
@Composable
private fun SavingFor(model: AppModel, savings: Savings?) {
    val settings by model.repository.settings.collectAsState(emptyMap())
    var editing by rememberSaveable { mutableStateOf(false) }
    if (savings !is Savings.Saved) return
    val name = settings[Settings.SAVING_FOR].orEmpty()
    val price = settings[Settings.SAVING_PRICE]?.let(::parseAmount)?.takeIf { it > 0 }
    Panel {
        Subheading(stringResource(Res.string.saving_title))
        if (name.isEmpty() || price == null) {
            Text(stringResource(Res.string.saving_ask, formatMoneyShort(savings.micros, savings.currency)))
            QuietButton(stringResource(Res.string.saving_choose)) { editing = true }
        } else {
            val target = (price * 1_000_000).toLong()
            Text(name, style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator({ (savings.micros.toFloat() / target).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp), color = LocalScene.current.bar, drawStopIndicator = {})
            Text(
                if (savings.micros >= target) stringResource(Res.string.saving_reached)
                else stringResource(Res.string.saving_progress, formatMoneyShort(savings.micros, savings.currency), formatMoneyShort(target, savings.currency)),
            )
            QuietButton(stringResource(Res.string.saving_change)) { editing = true }
        }
    }
    if (editing) {
        var newName by rememberSaveable { mutableStateOf(name) }
        var newPrice by rememberSaveable { mutableStateOf(settings[Settings.SAVING_PRICE].orEmpty()) }
        FormDialog(
            stringResource(Res.string.saving_title), newName.isNotBlank() && (parseAmount(newPrice) ?: 0.0) > 0, { editing = false },
            onSave = { model.savingFor(newName.trim(), newPrice) }, onDelete = if (name.isEmpty()) null else ({ model.savingFor("", "") }),
        ) {
            OutlinedTextField(newName, { newName = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.saving_name)) }, singleLine = true)
            NumberField(newPrice, stringResource(Res.string.saving_price, savings.currency)) { newPrice = it }
        }
    }
}
