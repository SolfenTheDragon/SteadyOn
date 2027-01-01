package dev.steadyon.ui

import dev.steadyon.domain.Alert
import dev.steadyon.ui.resources.*
import org.jetbrains.compose.resources.getString

/** Wording for notifications, which are shown when no screen is open. */
data class AlertTexts(val startTimer: String, val allGood: String, val notToday: String, val channel: String, val taken: String)

suspend fun alertText(discreet: Boolean, alert: Alert): String = when {
    alert.isMedicine -> getString(if (discreet) Res.string.alert_medicine_discreet else Res.string.alert_medicine_open)
    discreet -> getString(Res.string.alert_text_discreet)
    else -> getString(Res.string.alert_text_open)
}

suspend fun alertTexts() = AlertTexts(
    getString(Res.string.alert_start_timer), getString(Res.string.alert_all_good), getString(Res.string.alert_not_today),
    getString(Res.string.alert_channel), getString(Res.string.alert_taken),
)
