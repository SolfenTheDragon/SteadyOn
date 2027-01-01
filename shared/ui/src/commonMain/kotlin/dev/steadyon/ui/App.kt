package dev.steadyon.ui

import androidx.compose.foundation.layout.Box as Stack
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.steadyon.domain.Event
import dev.steadyon.domain.Habit
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.savedstate.read
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.stringResource

object Routes {
    const val TODAY = "today"
    const val PLAN = "plan"
    const val HISTORY = "history"
    const val CRAVING = "craving"
    const val SLIP = "slip"
    const val SETTINGS = "settings"
    const val HELP = "help"
    const val SCHEDULE = "schedule"
    const val WINS = "wins"
    const val EXPORT = "export"
    const val IMPORT = "import"
    const val PRIVACY = "privacy"
    const val LICENSES = "licenses"
    const val LICENSE = "license"
    const val DAYS = "days"
    const val READY = "ready"
    const val MEDICINE = "medicine"
}

/** [openCraving] rises each time an alert or tile asks for the timer. */
@Composable
fun App(model: AppModel, openCraving: Int = 0) {
    val loaded by remember { model.habit }.collectAsState(null)
    val settings by model.repository.settings.collectAsState(emptyMap())
    SteadyTheme(largerText = settings[Settings.LARGER_TEXT] == "true") {
        val habit = loaded
        when {
            // Shown for an instant while the database opens.
            habit == null -> Stack(Modifier.fillMaxSize())
            habit.value == null -> Onboarding(model)
            else -> {
                val own by remember { model.ownTriggers }.collectAsState(emptyList())
                CompositionLocalProvider(LocalVaping provides habit.value.vaping, LocalOwnTriggers provides own) {
                    Main(model, habit.value, settings[Settings.LESS_MOTION] == "true", openCraving)
                }
            }
        }
    }
}

@Composable
private fun Main(model: AppModel, habit: Habit, lessMotion: Boolean, openCraving: Int) {
    val nav = rememberNavController()
    var slip by remember { mutableStateOf(emptyList<Event>()) }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val home: () -> Unit = { nav.popBackStack(Routes.TODAY, inclusive = false) }
    val open = { target: String -> if (target == Routes.PLAN) nav.toTab(target) else nav.navigate(target) { launchSingleTop = true } }
    val showSlip = { events: List<Event> ->
        slip = events
        nav.navigate(Routes.SLIP) { popUpTo(Routes.TODAY) }
    }
    val scope = rememberCoroutineScope()

    LaunchedEffect(openCraving) { if (openCraving > 0) nav.navigate(Routes.CRAVING) { launchSingleTop = true } }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (route == null || route in tabs.keys) {
                Tabs(route) { nav.toTab(it) }
            }
        },
    ) { padding ->
        NavHost(nav, Routes.TODAY, Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable(Routes.TODAY) {
                Today(model, habit, open) { model.slip(duringCraving = false) { scope.launch { showSlip(it) } } }
            }
            composable(Routes.PLAN) { Plan(model, habit, open) }
            composable(Routes.HISTORY) { History(model, habit) }
            composable(Routes.CRAVING) {
                Craving(model, lessMotion, home) { model.slip(duringCraving = true) { scope.launch { showSlip(it) } } }
            }
            composable(Routes.SLIP) { Slip(model, habit, slip, open, home) }
            composable(Routes.SETTINGS) { SettingsPage(model, habit, open) { nav.popBackStack() } }
            composable(Routes.SCHEDULE) { SchedulePage(model, habit) { nav.popBackStack() } }
            composable(Routes.WINS) { WinsPage(model, habit) { nav.popBackStack() } }
            composable(Routes.HELP) { HelpPage(model, habit) { nav.popBackStack() } }
            composable(Routes.DAYS) { DaysPage(model, habit, open) { nav.popBackStack() } }
            composable(Routes.READY) { ReadyPage(model, habit, open) { nav.popBackStack() } }
            composable(Routes.MEDICINE) { MedicinePage(model, habit, open) { nav.popBackStack() } }
            composable(Routes.EXPORT) { ExportPage(model) { nav.popBackStack() } }
            composable(Routes.IMPORT) { ImportPage(model) { nav.popBackStack() } }
            composable(Routes.PRIVACY) { PrivacyPage { nav.popBackStack() } }
            composable(Routes.LICENSES) { LicensesPage(open) { nav.popBackStack() } }
            composable("${Routes.LICENSE}/{index}") { entry ->
                LicensePage(entry.arguments?.read { getStringOrNull("index") }?.toIntOrNull() ?: 0) { nav.popBackStack() }
            }
        }
    }
}

private val tabs = linkedMapOf(Routes.TODAY to Res.string.tab_today, Routes.PLAN to Res.string.tab_plan, Routes.HISTORY to Res.string.tab_history)

/** Words only. The current tab is shown by bold text and a shape, not only by color. */
@Composable
private fun Tabs(current: String?, onOpen: (String) -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()) {
        tabs.forEach { (route, name) ->
            val selected = route == current
            Column(
                Modifier.weight(1f).selectable(selected, role = Role.Tab) { onOpen(route) }.heightIn(min = 60.dp).padding(4.dp, 8.dp),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(50), color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                ) { Text(
                    stringResource(name), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontWeight = if (selected) FontWeight.SemiBold else null,
                    // Three tabs share the width, so very large text shrinks to fit instead of breaking inside a word.
                    maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 16.sp, stepSize = 0.5.sp),
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                ) }
            }
        }
    }
}

private fun NavHostController.toTab(route: String) = navigate(route) {
    popUpTo(Routes.TODAY) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
