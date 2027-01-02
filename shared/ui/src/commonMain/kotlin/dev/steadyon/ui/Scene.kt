package dev.steadyon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Hills under a sun, or a moon in dark mode, that follows the [hour]. Decoration only: it never stands for progress. */
@Composable
fun Landscape(hour: Int, modifier: Modifier = Modifier) {
    val colors = LocalScene.current
    Canvas(modifier) {
        // From left to right between 6 AM and 7 PM, highest in the middle. Low over the hills outside those hours.
        val along = (if (hour < 5) 13 else hour - 6).coerceIn(0, 13) / 13f
        val radius = size.height * .17f
        val middle = Offset(size.width * (.14f + .72f * along), size.height * (.52f - .28f * sin(along * PI).toFloat()))
        if (!colors.night) drawCircle(colors.light.copy(alpha = .28f), radius * 1.55f, middle)
        drawCircle(colors.light, radius * if (colors.night) .8f else 1f, middle)
        if (colors.night) listOf(.12f to .30f, .30f to .12f, .47f to .34f, .62f to .10f, .92f to .44f).forEach { (x, y) ->
            drawCircle(colors.light.copy(alpha = .7f), 1.3.dp.toPx(), Offset(size.width * x, size.height * y))
        }
        hill(colors.hills[0], listOf(.66f, .36f, .62f, .44f))
        hill(colors.hills[1], listOf(.58f, .78f, .52f, .74f))
        hill(colors.hills[2], listOf(.90f, .70f, .92f, .76f))
    }
}

/** A soft line through four heights, filled down to the bottom. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.hill(color: Color, heights: List<Float>) = drawPath(Path().apply {
    val step = size.width / (heights.size - 1)
    moveTo(0f, size.height * heights[0])
    for (i in 1 until heights.size) {
        val from = size.height * heights[i - 1]
        val to = size.height * heights[i]
        cubicTo(step * (i - .5f), from, step * (i - .5f), to, step * i, to)
    }
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}, color)

/** The main card of a page: text on the sky, with the landscape below it and never behind it. */
@Composable
fun SkyPanel(hour: Int, content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge, Color.Transparent) {
        Column(Modifier.background(Brush.verticalGradient(LocalScene.current.sky))) {
            Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
            // With very large text the room is needed for reading.
            if (isCramped()) Spacer(Modifier.height(8.dp)) else Landscape(hour, Modifier.fillMaxWidth().height(60.dp))
        }
    }

/** The landscape alone, at the top of a page. */
@Composable
fun SkyBand(hour: Int, height: Dp = 112.dp) {
    if (isCramped()) return
    Landscape(hour, Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.extraLarge).background(Brush.verticalGradient(LocalScene.current.sky)))
}

/** Our own line icons. They always stand beside words, so screen readers skip them. */
object Icons {
    val Sun = icon("M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8 M12 2.5v2 M12 19.5v2 M2.5 12h2 M19.5 12h2 M5.3 5.3l1.4 1.4 M17.3 17.3l1.4 1.4 M5.3 18.7l1.4-1.4 M17.3 6.7l1.4-1.4")
    val Flag = icon("M6 21V4 M6 5h12l-3 4l3 4H6")
    val Calendar = icon("M7 5h10a3 3 0 0 1 3 3v9a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z M4 10h16 M8.5 3v4 M15.5 3v4")
    val Wave = icon("M3 9.5c3-4 6-4 9 0s6 4 9 0 M3 16c3-4 6-4 9 0s6 4 9 0")
    val Coins = icon("M5 7a7 3 0 1 0 14 0a7 3 0 1 0-14 0 M5 7v5c0 1.7 3.1 3 7 3s7-1.3 7-3V7 M5 12v5c0 1.7 3.1 3 7 3s7-1.3 7-3v-5")
    val Hills = icon("M3 19l6-10l4 6l2.5-4L21 19z")
    val Clock = icon("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17 M12 7.5V12l3 2")
    val Breath = icon("M3 9h9.5a2.75 2.75 0 1 0-2.75-2.75 M3 13h14.5a2.75 2.75 0 1 1-2.75 2.75 M3 17h6.5a2 2 0 1 1-2 2")
    val Eye = icon("M2.5 12S6 6 12 6s9.5 6 9.5 6S18 18 12 18S2.5 12 2.5 12z M12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5")
    val Heart = icon("M12 20S4 15 4 9.3A4.3 4.3 0 0 1 12 7.2A4.3 4.3 0 0 1 20 9.3C20 15 12 20 12 20z")
    val Pill = icon("M7 11.5l4.5-4.5a4.2 4.2 0 0 1 6 6L13 17.5a4.2 4.2 0 0 1-6-6z M10 8.8l5.7 5.7")
    val Check = icon("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17 M8.3 12.3l2.6 2.6l4.9-5.4")
    val Dot = icon("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17 M8.5 12h7")

    private fun icon(path: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()
}

/** An icon on a round tint. [warm] is the second color, for money and milestones. */
@Composable
fun Badge(icon: ImageVector, warm: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(40.dp).background(if (warm) colors.tertiaryContainer else colors.primaryContainer, CircleShape), Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (warm) colors.tertiary else colors.primary)
    }
}
