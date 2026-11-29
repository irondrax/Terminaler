package de.irondrax.terminaler.mobile.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import de.irondrax.terminaler.mobile.R

val LocalAppTheme = staticCompositionLocalOf { Themes.app[0] }

/** Zugriff auf die Farben des aktiven Designs: `AppColors.current.accent` */
object AppColors {
    val current: AppThemeSpec
        @Composable get() = LocalAppTheme.current
}

val MonoFont = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

val MonoStyle = TextStyle(fontFamily = MonoFont, fontSize = 14.sp)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TerminalerTheme(appThemeId: String, content: @Composable () -> Unit) {
    val t = Themes.appTheme(appThemeId)
    val scheme = if (t.dark) {
        darkColorScheme(
            primary = t.accent, onPrimary = t.onAccent,
            primaryContainer = t.accentSoft, onPrimaryContainer = t.accentHover,
            secondary = t.accent2, onSecondary = Color.White,
            tertiary = t.accent3, onTertiary = Color.Black,
            background = t.bg, onBackground = t.text,
            surface = t.bgElev, onSurface = t.text,
            surfaceVariant = t.bgElev2, onSurfaceVariant = t.textMuted,
            surfaceContainerLowest = t.bg, surfaceContainerLow = t.bgElev,
            surfaceContainer = t.bgElev, surfaceContainerHigh = t.bgElev2, surfaceContainerHighest = t.bgHover,
            outline = t.borderStrong, outlineVariant = t.border,
            error = t.danger, onError = Color.White, errorContainer = t.dangerSoft, onErrorContainer = t.danger,
            inverseSurface = t.text, inverseOnSurface = t.bg, inversePrimary = t.accent,
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = t.accent, onPrimary = t.onAccent,
            primaryContainer = t.accentSoft, onPrimaryContainer = t.accentHover,
            secondary = t.accent2, onSecondary = Color.White,
            tertiary = t.accent3, onTertiary = Color.White,
            background = t.bg, onBackground = t.text,
            surface = t.bgElev, onSurface = t.text,
            surfaceVariant = t.bgElev2, onSurfaceVariant = t.textMuted,
            surfaceContainerLowest = t.bgElev, surfaceContainerLow = t.bgElev,
            surfaceContainer = t.bgElev, surfaceContainerHigh = t.bgElev2, surfaceContainerHighest = t.bgHover,
            outline = t.borderStrong, outlineVariant = t.border,
            error = t.danger, onError = Color.White, errorContainer = t.dangerSoft, onErrorContainer = t.danger,
            inverseSurface = t.text, inverseOnSurface = t.bg, inversePrimary = t.accent,
            scrim = Color.Black,
        )
    }
    CompositionLocalProvider(LocalAppTheme provides t) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes) {
            // Standard-Textfarbe für alles, was nicht in einer Surface liegt
            CompositionLocalProvider(LocalContentColor provides t.text, content = content)
        }
    }
}

/** Hintergrund mit zwei weichen Farbschimmern – wie in der Desktop-Version. */
@Composable
fun GlowBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t = AppColors.current
    val alpha = if (t.dark) 0.20f else 0.16f
    Box(
        modifier
            .fillMaxSize()
            .background(t.bg)
            .drawBehind {
                if (!t.glow) return@drawBehind
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(t.glow1.copy(alpha = alpha), Color.Transparent),
                        center = Offset(size.width * 0.05f, size.height * 0.02f),
                        radius = size.maxDimension * 0.55f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(t.glow2.copy(alpha = alpha * 0.9f), Color.Transparent),
                        center = Offset(size.width * 1.0f, size.height * 0.35f),
                        radius = size.maxDimension * 0.5f,
                    ),
                )
            },
        content = content,
    )
}

/** Verlauf aus Akzentfarbe und zweiter Akzentfarbe (z. B. für Hauptknöpfe). */
@Composable
fun accentGradient(): Brush {
    val t = AppColors.current
    return Brush.linearGradient(listOf(t.accent, t.accent2))
}
