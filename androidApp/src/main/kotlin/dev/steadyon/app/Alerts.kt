package dev.steadyon.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.steadyon.data.Repository
import dev.steadyon.domain.EventKind
import dev.steadyon.domain.nextAfter
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.ui.Settings
import dev.steadyon.ui.alertText
import dev.steadyon.ui.alertTexts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime

private const val CHANNEL = "check_ins"
private const val ACTION_SHOW = "dev.steadyon.app.SHOW_ALERT"
private const val ACTION_SHOW_ASLEEP = "dev.steadyon.app.SHOW_ALERT_ASLEEP"
private const val ACTION_ALL_GOOD = "dev.steadyon.app.ALL_GOOD"
private const val ACTION_NOT_TODAY = "dev.steadyon.app.NOT_TODAY"
private const val QUIET_DATE = "alerts_quiet_date"
private fun shownKey(alertId: String) = "alert_shown_$alertId"
private const val WINDOW_MS = 10 * 60_000L
private const val SAME_ALERT_MS = 2 * 60 * 60_000L

private fun waitingKey(alertId: String) = "alert_waiting_$alertId"

/**
 * Schedules each alert's next time only, with inexact alarms, so no exact-alarm permission is needed.
 *
 * Two alarms per alert: one within ten minutes, which Android holds back while the phone sleeps deeply, and one that
 * works then but may be up to an hour late. Whichever comes first shows the alert and moves both to the next time.
 */
class AlertScheduler(private val context: Context, private val repository: Repository) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val saved = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    /** Safe to repeat. Called after any change, restart, app update, and clock or time zone change. */
    suspend fun reschedule() {
        val zone = timeZoneOrUtc(AndroidDevice.zoneId())
        val due = repository.alerts.first().mapNotNull { alert ->
            alert.nextAfter(AndroidDevice.now(), zone)?.let { alert.id to it.toEpochMilliseconds() }
        }.toMap()
        for (id in saved.getStringSet("ids", emptySet()).orEmpty() - due.keys) {
            alarms.cancel(broadcast(context, ACTION_SHOW, id))
            alarms.cancel(broadcast(context, ACTION_SHOW_ASLEEP, id))
        }
        for ((id, at) in due) {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, broadcast(context, ACTION_SHOW, id))
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, broadcast(context, ACTION_SHOW_ASLEEP, id))
        }
        saved.edit().putStringSet("ids", due.keys).apply()
    }
}

/** The data URI makes each alert's intent distinct, so one never replaces another. */
private fun broadcast(context: Context, action: String, alertId: String): PendingIntent = PendingIntent.getBroadcast(
    context, 0, Intent(action, Uri.parse("steadyon:$alertId"), context, AlertReceiver::class.java),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
    (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as SteadyOnApplication
        val result = goAsync()
        app.scope.launch {
            try {
                handle(app, intent)
            } finally {
                result.finish()
            }
        }
    }

    private suspend fun handle(app: SteadyOnApplication, intent: Intent) {
        val alertId = intent.data?.schemeSpecificPart
        when (intent.action) {
            ACTION_SHOW, ACTION_SHOW_ASLEEP -> if (alertId != null) show(app, alertId)
            ACTION_ALL_GOOD -> if (alertId != null) {
                answer(app, alertId)
                app.repository.logNow(EventKind.CheckIn)
            }
            ACTION_NOT_TODAY -> if (alertId != null) {
                answer(app, alertId)
                app.repository.saveSetting(QUIET_DATE, today())
            }
        }
        // Every other action is a restart, app update, or clock or time zone change.
        app.onDataChanged()
    }

    @SuppressLint("MissingPermission") // canNotify checks it.
    private suspend fun show(app: SteadyOnApplication, alertId: String) {
        val settings = app.repository.settings.first()
        val alert = app.repository.alerts.first().firstOrNull { it.id == alertId && it.enabled } ?: return
        if (settings[QUIET_DATE] == today() || !canNotify(app)) return
        // Both alarms can arrive together when the phone wakes.
        val now = AndroidDevice.now().toEpochMilliseconds()
        val lastShown = settings[shownKey(alertId)]?.toLongOrNull()
        if (lastShown != null && now - lastShown in 0 until SAME_ALERT_MS) return
        app.repository.saveSetting(shownKey(alertId), now.toString())
        // Still unanswered since last time: that one was ignored.
        if (settings[waitingKey(alertId)] == "true") app.repository.alertIgnored(alertId)
        app.repository.saveSetting(waitingKey(alertId), "true")

        val texts = alertTexts()
        val text = alertText(discreet = settings[Settings.DISCREET] != "false", alert.time)
        val manager = NotificationManagerCompat.from(app)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName(texts.channel).build(),
        )
        val timer = openTimer(app, alertId)
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text)
            .setStyle(NotificationCompat.BigTextStyle())
            .setContentIntent(timer)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, texts.startTimer, timer)
            .addAction(0, texts.allGood, broadcast(app, ACTION_ALL_GOOD, alert.id))
            .addAction(0, texts.notToday, broadcast(app, ACTION_NOT_TODAY, alert.id))
            .build()
        manager.notify(alertId, NOTIFICATION_ID, notification)
    }

    private fun today() = AndroidDevice.now().toLocalDateTime(timeZoneOrUtc(AndroidDevice.zoneId())).date.toString()

    companion object {
        private const val NOTIFICATION_ID = 1
        const val EXTRA_ALERT = "alert"

        private fun openTimer(context: Context, alertId: String): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setData(Uri.parse("steadyon:$alertId")).putExtra(EXTRA_ALERT, alertId)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        suspend fun answer(app: SteadyOnApplication, alertId: String) {
            NotificationManagerCompat.from(app).cancel(alertId, NOTIFICATION_ID)
            app.repository.saveSetting(waitingKey(alertId), "false")
            app.repository.alertAnswered(alertId)
        }
    }
}
