package dev.steadyon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.steadyon.ui.resources.Res
import dev.steadyon.ui.resources.figtree
import org.jetbrains.compose.resources.Font

// Two colors only: teal, and a warm one for money and milestones. Why: "A prettier look" in docs/UX_RESEARCH.md.
val lightColors = lightColorScheme(
    primary = Color(0xFF17524C), onPrimary = Color.White, primaryContainer = Color(0xFFD3E9E4), onPrimaryContainer = Color(0xFF0B2F2C),
    secondary = Color(0xFF4A625F), secondaryContainer = Color(0xFFDCEDE9), onSecondaryContainer = Color(0xFF0B2F2C),
    background = Color(0xFFF1F6F4), surface = Color(0xFFF1F6F4), onSurface = Color(0xFF161D1B), onBackground = Color(0xFF161D1B),
    onSurfaceVariant = Color(0xFF46514E), surfaceVariant = Color(0xFFE0E8E5), surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF8FAF9), surfaceContainerHigh = Color(0xFFF8FAF9), surfaceContainerHighest = Color(0xFFE4EBE8),
    outline = Color(0xFF6F7977), outlineVariant = Color(0xFFCBD5D2),
    tertiary = Color(0xFF8A4A1E), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFE6D1), onTertiaryContainer = Color(0xFF4A2408),
)
val darkColors = darkColorScheme(
    primary = Color(0xFF9BD1CA), onPrimary = Color(0xFF003733), primaryContainer = Color(0xFF1F4540), onPrimaryContainer = Color(0xFFD3E9E4),
    secondary = Color(0xFFB4CBC7), secondaryContainer = Color(0xFF27453F), onSecondaryContainer = Color(0xFFD3E9E4),
    background = Color(0xFF0E1211), surface = Color(0xFF0E1211), onSurface = Color(0xFFE3E8E6), onBackground = Color(0xFFE3E8E6),
    onSurfaceVariant = Color(0xFFB5C1BD), surfaceVariant = Color(0xFF313B39), surfaceContainerLow = Color(0xFF1A201F),
    surfaceContainer = Color(0xFF1E2524), surfaceContainerHigh = Color(0xFF222A28), surfaceContainerHighest = Color(0xFF313B39),
    outline = Color(0xFF899391), outlineVariant = Color(0xFF3A4543),
    tertiary = Color(0xFFF2BC94), onTertiary = Color(0xFF4A2408), tertiaryContainer = Color(0xFF4B3323), onTertiaryContainer = Color(0xFFFFE6D1),
)

/** Colors of the landscape, the [breath] circle and the warm [bar] of savings. Text may stand anywhere on [sky], never on the hills. */
class SceneColors(val sky: List<Color>, val hills: List<Color>, val light: Color, val page: List<Color>, val breath: Color, val bar: Color, val night: Boolean)

val lightScene = SceneColors(
    listOf(Color(0xFFD5ECE7), Color(0xFFEAF2EA), Color(0xFFFFEBD9)), listOf(Color(0xFFB4D9D0), Color(0xFF86BDB2), Color(0xFF579A8F)),
    Color(0xFFF7B883), listOf(Color(0xFFF1F6F4), Color(0xFFFAF6F1)), breath = Color(0xFF86BDB2), bar = Color(0xFFC46E34), night = false,
)
val darkScene = SceneColors(
    listOf(Color(0xFF12292B), Color(0xFF1A3436), Color(0xFF2B3B39)), listOf(Color(0xFF2A5751), Color(0xFF1F443F), Color(0xFF16322F)),
    Color(0xFFF1E3CB), listOf(Color(0xFF0E1211), Color(0xFF131817)), breath = Color(0xFF467F77), bar = Color(0xFFF2BC94), night = true,
)
val LocalScene = staticCompositionLocalOf { lightScene }

private val shapes = Shapes(
    small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
)

@Composable
private fun steadyType(): Typography {
    val family = FontFamily(
        Font(Res.font.figtree, FontWeight.Normal), Font(Res.font.figtree, FontWeight.Medium),
        Font(Res.font.figtree, FontWeight.SemiBold), Font(Res.font.figtree, FontWeight.Bold),
    )
    return remember(family) {
        Typography().run {
            copy(
                // Digits of equal width, so the running timer doesn't shake.
                displayLarge = displayLarge.copy(fontFamily = family, fontSize = 76.sp, lineHeight = 80.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp),
                displayMedium = displayMedium.copy(fontFamily = family, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, fontFeatureSettings = "tnum"),
                displaySmall = displaySmall.copy(fontFamily = family, fontWeight = FontWeight.SemiBold),
                headlineLarge = headlineLarge.copy(fontFamily = family, fontWeight = FontWeight.Bold),
                headlineMedium = headlineMedium.copy(fontFamily = family, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
                headlineSmall = headlineSmall.copy(fontFamily = family, fontWeight = FontWeight.SemiBold),
                titleLarge = titleLarge.copy(fontFamily = family, fontWeight = FontWeight.SemiBold),
                titleMedium = titleMedium.copy(fontFamily = family, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
                titleSmall = titleSmall.copy(fontFamily = family, fontWeight = FontWeight.SemiBold),
                bodyLarge = bodyLarge.copy(fontFamily = family, letterSpacing = 0.1.sp),
                bodyMedium = bodyMedium.copy(fontFamily = family, letterSpacing = 0.1.sp),
                bodySmall = bodySmall.copy(fontFamily = family, letterSpacing = 0.2.sp),
                labelLarge = labelLarge.copy(fontFamily = family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                labelMedium = labelMedium.copy(fontFamily = family),
                labelSmall = labelSmall.copy(fontFamily = family),
            )
        }
    }
}

@Composable
fun SteadyTheme(largerText: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    // Added on top of the size chosen in the phone's own settings.
    val scale = density.fontScale * if (largerText) 1.2f else 1f
    val dark = isSystemInDarkTheme()
    val scene = if (dark) darkScene else lightScene
    MaterialTheme(if (dark) darkColors else lightColors, shapes, steadyType()) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, scale), LocalScene provides scene) {
            Surface { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(scene.page))) { content() } }
        }
    }
}
