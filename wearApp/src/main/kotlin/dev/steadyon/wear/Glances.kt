package dev.steadyon.wear

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.protolayout.ActionBuilders.AndroidActivity
import androidx.wear.protolayout.ActionBuilders.AndroidBooleanExtra
import androidx.wear.protolayout.ActionBuilders.LaunchAction
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.Layout
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.TimelineBuilders.TimeInterval as TileInterval
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.protolayout.TimelineBuilders.TimelineEntry as TileEntry
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.Material3TileService
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import dev.steadyon.domain.timeZoneOrUtc
import dev.steadyon.protocol.WatchState
import dev.steadyon.protocol.WatchView
import dev.steadyon.protocol.view
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/** What the tile and the watch face show now and after the next midnight, when the count moves on without the phone. */
data class Glance(val now: WatchView, val tomorrow: WatchView)

// Neither shows cravings or the sync mark, so those don't cause a redraw.
fun WatchState.glance(today: LocalDate) = Glance(glanceView(today), glanceView(today.plus(1, DateTimeUnit.DAY)))

private fun WatchState.glanceView(day: LocalDate) = view(day).copy(
    cravingsPassed = 0, planPrompt = null, waitingToSync = false, planTrigger = null, triggers = emptyList(), usedToday = null, usualPerDay = null,
    limit = null, lastToday = null, hours = null,
)

private fun Context.glance() = (applicationContext as WearApplication).engine.state.value.glance(AndroidDevice.today())

private fun nextMidnight(): Instant = Instant.ofEpochMilli(
    AndroidDevice.today().plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZoneOrUtc(AndroidDevice.zoneId())).toEpochMilliseconds(),
)

fun Context.refreshGlances() {
    // A broadcast receiver's own context may not connect to the tile service, and doing so crashes.
    val app = applicationContext
    TileService.getUpdater(app).requestUpdate(CravingTile::class.java)
    ComplicationDataSourceUpdateRequester.create(app, ComponentName(app, DaysComplication::class.java)).requestUpdateAll()
}

class ClockChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.refreshGlances()
}

/** The day count and one button, readable in a few seconds. */
class CravingTile : Material3TileService(
    allowDynamicTheme = false,
    defaultColorScheme = ColorScheme(
        primary = 0xFF9BD1CA.toInt().argb, onPrimary = 0xFF003733.toInt().argb,
        primaryDim = 0xFF9BD1CA.toInt().argb,
    ),
    serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    override suspend fun MaterialScope.tileResponse(requestParams: TileRequest): Tile {
        val glance = glance()
        val midnight = nextMidnight().toEpochMilli()
        val today = TileEntry.Builder().setLayout(layout(glance.now))
            .setValidity(TileInterval.Builder().setEndMillis(midnight).build()).build()
        val tomorrow = TileEntry.Builder().setLayout(layout(glance.tomorrow)).build()
        return Tile.Builder()
            .setTileTimeline(Timeline.Builder().addTimelineEntry(today).addTimelineEntry(tomorrow).build())
            .setFreshnessIntervalMillis((midnight - System.currentTimeMillis()).coerceAtLeast(60_000))
            .build()
    }

    private fun MaterialScope.layout(view: WatchView) = Layout.Builder().setRoot(content(view)).build()

    private fun MaterialScope.content(view: WatchView): LayoutElement {
        if (!view.configured) {
            return primaryLayout(mainSlot = { text(getString(R.string.open_phone_app).layoutString, typography = Typography.BODY_MEDIUM, color = colorScheme.onBackground, maxLines = 4) })
        }
        val launch = LaunchAction.Builder().setAndroidActivity(
            AndroidActivity.Builder().setPackageName(packageName).setClassName(MainActivity::class.java.name)
                .addKeyToExtraMapping(MainActivity.CRAVING, AndroidBooleanExtra.Builder().setValue(true).build()).build(),
        ).build()
        return primaryLayout(
            titleSlot = { text(getString(R.string.app_name).layoutString) },
            mainSlot = {
                val days = view.days
                if (days == null) {
                    text(getString(R.string.practice).layoutString, typography = Typography.TITLE_MEDIUM, color = colorScheme.onBackground, maxLines = 2)
                } else {
                    Column.Builder()
                        .addContent(text(days.toString().layoutString, typography = Typography.NUMERAL_MEDIUM, color = colorScheme.onBackground))
                        .addContent(text(getString(dayLabel(view)).layoutString, typography = Typography.BODY_MEDIUM, color = colorScheme.onBackground, maxLines = 2))
                        .build()
                }
            },
            bottomSlot = { textEdgeButton(onClick = clickable(launch, id = "craving")) { text(getString(R.string.craving).layoutString) } },
        )
    }
}

/** Others can see a watch face, so it shows a bare number and never says what is being counted. */
class DaysComplication : SuspendingTimelineComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? = data(type, 12)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        val glance = glance()
        val today = data(request.complicationType, glance.now.days) ?: return null
        val tomorrow = data(request.complicationType, glance.tomorrow.days) ?: return null
        return ComplicationDataTimeline(tomorrow, listOf(TimelineEntry(TimeInterval(Instant.EPOCH, nextMidnight()), today)))
    }

    private fun data(type: ComplicationType, days: Int?): ComplicationData? {
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_timer)).build()
        val description = PlainComplicationText.Builder(
            if (days == null) getString(R.string.complication_open) else resources.getQuantityString(R.plurals.complication_days, days, days),
        ).build()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.CRAVING, true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                PlainComplicationText.Builder(days?.toString() ?: getString(R.string.complication_timer)).build(), description,
            ).setMonochromaticImage(icon).setTapAction(open).build()
            ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(icon, description).setTapAction(open).build()
            else -> null
        }
    }
}
