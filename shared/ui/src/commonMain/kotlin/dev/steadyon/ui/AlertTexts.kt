package dev.steadyon.ui

import dev.steadyon.ui.resources.*
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.getString

/** Wording for notifications, which are shown when no screen is open. */
data class AlertTexts(val startTimer: String, val allGood: String, val notToday: String, val channel: String)

/** The person chose [time] as one that is usually hard. */
suspend fun alertText(discreet: Boolean, time: LocalTime): String =
    if (discreet) getString(Res.string.alert_text_discreet) else getString(Res.string.alert_text_open, formatTime(time))

suspend fun alertTexts() = AlertTexts(
    getString(Res.string.alert_start_timer), getString(Res.string.alert_all_good), getString(Res.string.alert_not_today),
    getString(Res.string.alert_channel),
)
