package dev.steadyon.ui

import dev.steadyon.data.IosDevice
import dev.steadyon.data.Repository
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.domain.upcoming
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

private const val CATEGORY = "check_in"
private const val MEDICINE_CATEGORY = "medicine"
private const val TAKEN = "taken"
private const val START = "start_timer"
private const val ALL_GOOD = "all_good"
private const val NOT_TODAY = "not_today"

/** iOS keeps at most 64 waiting notifications and silently drops the rest. */
private const val MOST_WAITING = 60

/**
 * One request per date by wall-clock time, so the system itself handles restarts, time zones and daylight saving, and
 * "Not today" can leave out one day. A repeating request can't skip a date. The requests cover about a month with two
 * alerts a day and are renewed whenever the app runs, so alerts stop if it isn't opened for that long.
 *
 * iOS doesn't run the app when a notification appears, so unlike Android it can't count every ignored one. Alerts
 * still sitting in Notification Center when the app opens are counted instead.
 */
class IosAlerts(private val repository: Repository, private val scope: CoroutineScope, private val openTimer: () -> Unit) {
    private val center = UNUserNotificationCenter.currentNotificationCenter()

    private val scheduling = Mutex()

    // The center holds its delegate weakly, so this property keeps it alive.
    private val delegate = Delegate()

    /** Must run before the app finishes launching, or a tap that launched it is lost. */
    fun attach() {
        center.delegate = delegate
    }

    suspend fun requestPermission(): Boolean = suspendCancellableCoroutine { done ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ -> done.resume(granted) }
    }

    suspend fun reschedule() = scheduling.withLock {
        val settings = repository.settings.first()
        val texts = alertTexts()
        val discreet = settings[Settings.DISCREET] != "false"
        val actions = listOf(
            UNNotificationAction.actionWithIdentifier(START, texts.startTimer, UNNotificationActionOptionForeground),
            UNNotificationAction.actionWithIdentifier(ALL_GOOD, texts.allGood, 0u),
            UNNotificationAction.actionWithIdentifier(NOT_TODAY, texts.notToday, 0u),
        )
        val taken = listOf(UNNotificationAction.actionWithIdentifier(TAKEN, texts.taken, 0u))
        center.setNotificationCategories(
            setOf(
                UNNotificationCategory.categoryWithIdentifier(CATEGORY, actions, emptyList<String>(), 0u),
                UNNotificationCategory.categoryWithIdentifier(MEDICINE_CATEGORY, taken, emptyList<String>(), 0u),
            ),
        )
        center.removeAllPendingNotificationRequests()
        val quiet = settings[Settings.ALERTS_QUIET_DATE]?.let(LocalDate::parse)
        for ((alert, at) in upcoming(repository.alerts.first(), IosDevice.now(), timeZoneOrUtc(IosDevice.zoneId()), quiet, MOST_WAITING)) {
            val content = UNMutableNotificationContent()
            content.setTitle(alertText(discreet, alert))
            content.setCategoryIdentifier(if (alert.isMedicine) MEDICINE_CATEGORY else CATEGORY)
            content.setSound(UNNotificationSound.defaultSound)
            val on = NSDateComponents()
            // Phones set to another calendar, such as the Buddhist one, would read 2026 as a year long gone. Others
            // are left alone, because a calendar also carries a time zone and the alert should follow the phone's.
            if (NSCalendar.currentCalendar.calendarIdentifier != NSCalendarIdentifierGregorian) {
                on.calendar = NSCalendar.calendarWithIdentifier(NSCalendarIdentifierGregorian)
            }
            on.year = at.year.toLong()
            on.month = at.month.number.toLong()
            on.day = at.day.toLong()
            on.hour = at.hour.toLong()
            on.minute = at.minute.toLong()
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(on, repeats = false)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("${alert.id}/${at.date}", content, trigger), null)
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
        ) = withCompletionHandler(UNNotificationPresentationOptionBanner)

        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            didReceiveNotificationResponse: UNNotificationResponse,
            withCompletionHandler: () -> Unit,
        ) {
            val alertId = didReceiveNotificationResponse.notification.request.identifier.substringBefore('/')
            val action = didReceiveNotificationResponse.actionIdentifier
            // A daily check-in is not always a craving, so a plain tap only opens the app.
            if (action == START) openTimer()
            scope.launch {
                try {
                    repository.alertAnswered(alertId)
                    if (action == ALL_GOOD) repository.logNow(EventKind.CheckIn)
                    if (action == TAKEN) repository.logNow(EventKind.Medication)
                    if (action == NOT_TODAY) {
                        val today = IosDevice.now().toLocalDateTime(timeZoneOrUtc(IosDevice.zoneId())).date
                        repository.saveSetting(Settings.ALERTS_QUIET_DATE, today.toString())
                    }
                    reschedule()
                } finally {
                    // iOS stops the app if this is called on any other thread.
                    withContext(Dispatchers.Main) { withCompletionHandler() }
                }
            }
        }
    }
}
