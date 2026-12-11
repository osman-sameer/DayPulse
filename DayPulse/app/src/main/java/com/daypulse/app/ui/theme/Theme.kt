/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.daypulse.app.data.model.CustomThemePreset
import com.daypulse.app.data.model.ThemeMode

val IndigoPrimary = Color(0xFF3B5BDB)
val IndigoPrimaryLight = Color(0xFF748FFC)
val TealActive = Color(0xFF0CA678)
val AmberPaused = Color(0xFFF59F00)
val EmeraldCompleted = Color(0xFF2B8A3E)
val RoseEnd = Color(0xFFE03131)

val TaskAccentColors = listOf(
    Color(0xFF3B5BDB), // Indigo
    Color(0xFF0CA678), // Teal
    Color(0xFF7950F2), // Violet
    Color(0xFFF76707), // Tangerine
    Color(0xFFE64980), // Berry
    Color(0xFF1098AD)  // Cyan
)

fun taskAccentColor(index: Int): Color =
    TaskAccentColors[index.mod(TaskAccentColors.size)]

private fun contrastOnColor(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF0F172A) else Color.White

private fun buildLightColorScheme(preset: CustomThemePreset): ColorScheme {
    val primary = Color(preset.primaryArgb)
    val secondary = Color(preset.secondaryArgb)
    val tertiary = Color(preset.tertiaryArgb)

    return lightColorScheme(
        primary = primary,
        onPrimary = contrastOnColor(primary),
        primaryContainer = lerp(primary, Color.White, 0.80f),
        onPrimaryContainer = lerp(primary, Color.Black, 0.55f),
        secondary = secondary,
        onSecondary = contrastOnColor(secondary),
        secondaryContainer = lerp(secondary, Color.White, 0.80f),
        onSecondaryContainer = lerp(secondary, Color.Black, 0.55f),
        tertiary = tertiary,
        onTertiary = contrastOnColor(tertiary),
        tertiaryContainer = lerp(tertiary, Color.White, 0.80f),
        onTertiaryContainer = lerp(tertiary, Color.Black, 0.55f),
        background = Color(0xFFF6F8FC),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFEFF3F9),
        onSurfaceVariant = Color(0xFF475569),
        outline = Color(0xFFCBD5E1),
        outlineVariant = Color(0xFFE2E8F0)
    )
}

private fun buildDarkColorScheme(preset: CustomThemePreset): ColorScheme {
    val rawPrimary = Color(preset.primaryArgb)
    val rawSecondary = Color(preset.secondaryArgb)
    val rawTertiary = Color(preset.tertiaryArgb)

    val darkPrimary = lerp(rawPrimary, Color.White, 0.28f)
    val darkSecondary = lerp(rawSecondary, Color.White, 0.25f)
    val darkTertiary = lerp(rawTertiary, Color.White, 0.25f)

    return darkColorScheme(
        primary = darkPrimary,
        onPrimary = contrastOnColor(darkPrimary),
        primaryContainer = lerp(rawPrimary, Color.Black, 0.42f),
        onPrimaryContainer = lerp(rawPrimary, Color.White, 0.82f),
        secondary = darkSecondary,
        onSecondary = contrastOnColor(darkSecondary),
        secondaryContainer = lerp(rawSecondary, Color.Black, 0.42f),
        onSecondaryContainer = lerp(rawSecondary, Color.White, 0.82f),
        tertiary = darkTertiary,
        onTertiary = contrastOnColor(darkTertiary),
        tertiaryContainer = lerp(rawTertiary, Color.Black, 0.42f),
        onTertiaryContainer = lerp(rawTertiary, Color.White, 0.82f),
        background = Color(0xFF0B1120),
        onBackground = Color(0xFFF1F5F9),
        surface = Color(0xFF131C31),
        onSurface = Color(0xFFF1F5F9),
        surfaceVariant = Color(0xFF1E293B),
        onSurfaceVariant = Color(0xFF94A3B8),
        outline = Color(0xFF334155),
        outlineVariant = Color(0xFF1E293B)
    )
}

private val DayPulseTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun DayPulseTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themePreset: CustomThemePreset = CustomThemePreset.DEFAULT_CLASSIC,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DAY -> false
        ThemeMode.NIGHT -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = if (darkTheme) buildDarkColorScheme(themePreset) else buildLightColorScheme(themePreset),
        typography = DayPulseTypography,
        content = content
    )
}
