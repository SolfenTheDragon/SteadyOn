package dev.steadyon.wear

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import dev.steadyon.protocol.ANSWER_WINDOW
import dev.steadyon.protocol.CRAVING_TIMER
import dev.steadyon.protocol.CravingSession
import dev.steadyon.protocol.activeSession

/**
 * While a timer runs and the app isn't on screen, the system shows a small icon on the watch face that leads back.
 * It only says "Timer", because others can see a watch face. It never vibrates or makes a sound.
 */
object RunningTimer {
    private const val CHANNEL = "timer"
    private const val ID = 1
    private const val ASKED = "asked"

    private fun Context.notifications() = getSystemService(NotificationManager::class.java)

    private fun Context.settings() = getSharedPreferences("timer_notice", Context.MODE_PRIVATE)

    /** Older watches need no permission. Asked once at most, so a "no" is final. */
    fun canAsk(context: Context) = Build.VERSION.SDK_INT >= 33 && !context.settings().getBoolean(ASKED, false) &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun asked(context: Context) = context.settings().edit().putBoolean(ASKED, true).apply()

    fun show(context: Context, session: CravingSession) {
        val left = session.endsAt - AndroidDevice.now()
        val state = (context.applicationContext as WearApplication).engine.state.value
        if (state.activeSession(AndroidDevice.now()) == null) return
        context.notifications().createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.timer_channel), NotificationManager.IMPORTANCE_LOW),
        )
        // A plain opening, not a new craving: the app shows the timer that is still running.
        val back = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_timer).setContentTitle(context.getString(R.string.timer_running)).setContentIntent(back)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH).setOngoing(true).setSilent(true).setLocalOnly(true)
            // The system removes it when an unanswered timer lapses, also if the app is no longer running.
            .setTimeoutAfter((left + ANSWER_WINDOW).inWholeMilliseconds.coerceAtLeast(1))
        val ends = SystemClock.elapsedRealtime() + left.inWholeMilliseconds
        val status = if (left.isPositive() && left <= CRAVING_TIMER) Status.Builder().addPart("time", Status.TimerPart(ends)).build()
        else Status.Builder().addPart("text", Status.TextPart(context.getString(R.string.timer_running))).build()
        OngoingActivity.Builder(context, ID, notice).setStaticIcon(R.drawable.ic_timer).setTouchIntent(back).setStatus(status)
            .build().apply(context)
        // Without permission the system simply drops it.
        context.notifications().notify(ID, notice.build())
    }

    fun hide(context: Context) = context.notifications().cancel(ID)
}
