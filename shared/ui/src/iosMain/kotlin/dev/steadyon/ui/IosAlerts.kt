package dev.steadyon.ui

import dev.steadyon.data.IosDevice
import dev.steadyon.data.Repository
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.timeZoneOrUtc
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

private const val CATEGORY = "check_in"
private const val START = "start_timer"
private const val ALL_GOOD = "all_good"
private const val NOT_TODAY = "not_today"
private const val QUIET_DATE = "alerts_quiet_date"

/**
 * Repeating weekly requests by wall-clock time, so the system itself handles restarts, time zones and daylight saving.
 *
 * iOS doesn't run the app when a notification appears, so unlike Android it can't count every ignored one. Alerts
 * still sitting in Notification Center when the app opens are counted instead.
 */
class IosAlerts(private val repository: Repository, private val scope: CoroutineScope, private val openTimer: () -> Unit) {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    // The center holds its delegate weakly, so this property keeps it alive.
    private val delegate = Delegate()

    /** Must run before the app finishes launching, or a tap that launched it is lost. */
    fun attach() {
        center.delegate = delegate
    }

    suspend fun requestPermission(): Boolean = suspendCancellableCoroutine { done ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ -> done.resume(granted) }
    }

    suspend fun reschedule() {
        val settings = repository.settings.first()
        val texts = alertTexts()
        val discreet = settings[Settings.DISCREET] != "false"
        val actions = listOf(
            UNNotificationAction.actionWithIdentifier(START, texts.startTimer, UNNotificationActionOptionForeground),
            UNNotificationAction.actionWithIdentifier(ALL_GOOD, texts.allGood, 0u),
            UNNotificationAction.actionWithIdentifier(NOT_TODAY, texts.notToday, 0u),
        )
        center.setNotificationCategories(setOf(UNNotificationCategory.categoryWithIdentifier(CATEGORY, actions, emptyList<String>(), 0u)))
        center.removeAllPendingNotificationRequests()
        for (alert in repository.alerts.first().filter { it.enabled }) {
            val text = alertText(discreet, alert.time)
            for (day in alert.days) {
                val content = UNMutableNotificationContent()
                content.setTitle(text)
                content.setCategoryIdentifier(CATEGORY)
                val at = NSDateComponents()
                // Apple counts Sunday as 1; ISO counts Monday as 1.
                at.weekday = (day.isoDayNumber % 7 + 1).toLong()
                at.hour = alert.time.hour.toLong()
                at.minute = alert.time.minute.toLong()
                val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(at, repeats = true)
                center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("${alert.id}/${day.isoDayNumber}", content, trigger), null)
            }
        }
    }

    /** Call when the app opens. */
    fun countIgnored() = center.getDeliveredNotificationsWithCompletionHandler { delivered ->
        val ids = delivered.orEmpty().map { (it as UNNotification).request.identifier.substringBefore('/') }
        center.removeAllDeliveredNotifications()
        scope.launch { ids.forEach { repository.alertIgnored(it) } }
    }

    private inner class Delegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            willPresentNotification: UNNotification,
            withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
        ) {
            scope.launch {
                val today = IosDevice.now().toLocalDateTime(timeZoneOrUtc(IosDevice.zoneId())).date.toString()
                val quiet = repository.settings.first()[QUIET_DATE] == today
                withCompletionHandler(if (quiet) 0u else UNNotificationPresentationOptionBanner)
            }
        }

        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            didReceiveNotificationResponse: UNNotificationResponse,
            withCompletionHandler: () -> Unit,
        ) {
            val alertId = didReceiveNotificationResponse.notification.request.identifier.substringBefore('/')
            val action = didReceiveNotificationResponse.actionIdentifier
            if (action == START || action == UNNotificationDefaultActionIdentifier) openTimer()
            scope.launch {
                repository.alertAnswered(alertId)
                if (action == ALL_GOOD) repository.logNow(EventKind.CheckIn)
                withCompletionHandler()
            }
        }
    }
}
