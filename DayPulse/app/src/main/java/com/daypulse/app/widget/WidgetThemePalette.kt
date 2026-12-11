/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import com.daypulse.app.data.model.CustomThemePreset
import com.daypulse.app.data.model.ThemeMode

data class WidgetThemePalette(
    val surfaceBg: GlanceColorProvider,
    val cardBg: GlanceColorProvider,
    val cardCompletedBg: GlanceColorProvider,
    val headerBg: GlanceColorProvider,
    val onHeader: GlanceColorProvider,
    val headerSubtitle: GlanceColorProvider,
    val headerActionBg: GlanceColorProvider,
    val textPrimary: GlanceColorProvider,
    val textSecondary: GlanceColorProvider,
    val primary: GlanceColorProvider,
    val onPrimary: GlanceColorProvider,
    val primaryContainer: GlanceColorProvider,
    val secondary: GlanceColorProvider,
    val onSecondary: GlanceColorProvider,
    val secondaryContainer: GlanceColorProvider,
    val tertiary: GlanceColorProvider,
    val onTertiary: GlanceColorProvider,
    val completedGreen: GlanceColorProvider,
    val endRed: GlanceColorProvider,
    val mutedBg: GlanceColorProvider,
    val mutedIcon: GlanceColorProvider,
    val trackBg: GlanceColorProvider
) {
    companion object {
        private fun contrastOn(bg: Color): Color =
            if (bg.luminance() > 0.45f) Color(0xFF0F172A) else Color.White

        private fun resolve(mode: ThemeMode, day: Color, night: Color): GlanceColorProvider =
            when (mode) {
                ThemeMode.DAY -> ColorProvider(day = day, night = day)
                ThemeMode.NIGHT -> ColorProvider(day = night, night = night)
                ThemeMode.SYSTEM -> ColorProvider(day = day, night = night)
            }

        fun from(themeMode: ThemeMode, preset: CustomThemePreset): WidgetThemePalette {
            val rawPrimary = Color(preset.primaryArgb)
            val rawSecondary = Color(preset.secondaryArgb)
            val rawTertiary = Color(preset.tertiaryArgb)

            // Day colors
            val daySurface = Color(0xFFF6F8FC)
            val dayCard = Color(0xFFFFFFFF)
            val dayCardDone = lerp(rawSecondary, Color.White, 0.88f)
            val dayHeader = rawPrimary
            val dayOnHeader = contrastOn(dayHeader)
            val dayHeaderSub = dayOnHeader.copy(alpha = 0.82f)
            val dayHeaderActionBg = dayOnHeader.copy(alpha = 0.18f)
            val dayTextPrimary = Color(0xFF0F172A)
            val dayTextSecondary = Color(0xFF64748B)
            val dayPrimaryContainer = lerp(rawPrimary, Color.White, 0.84f)
            val daySecondaryContainer = lerp(rawSecondary, Color.White, 0.84f)
            val dayMutedBg = Color(0xFFE2E8F0)
            val dayMutedIcon = Color(0xFF64748B)
            val dayTrackBg = Color(0xFFE2E8F0)

            // Night colors
            val nightSurface = Color(0xFF0B1120)
            val nightCard = Color(0xFF131C31)
            val nightCardDone = lerp(rawSecondary, nightCard, 0.78f)
            val nightHeader = lerp(rawPrimary, Color(0xFF0F172A), 0.42f)
            val nightOnHeader = Color(0xFFF8FAFC)
            val nightHeaderSub = Color(0xFFCBD5E1)
            val nightHeaderActionBg = Color(0xFF1E293B)
            val nightTextPrimary = Color(0xFFF1F5F9)
            val nightTextSecondary = Color(0xFF94A3B8)
            val nightPrimary = lerp(rawPrimary, Color.White, 0.26f)
            val nightSecondary = lerp(rawSecondary, Color.White, 0.24f)
            val nightTertiary = lerp(rawTertiary, Color.White, 0.22f)
            val nightPrimaryContainer = lerp(rawPrimary, nightCard, 0.65f)
            val nightSecondaryContainer = lerp(rawSecondary, nightCard, 0.65f)
            val nightMutedBg = Color(0xFF1E293B)
            val nightMutedIcon = Color(0xFF94A3B8)
            val nightTrackBg = Color(0xFF1E293B)

            return WidgetThemePalette(
                surfaceBg = resolve(themeMode, daySurface, nightSurface),
                cardBg = resolve(themeMode, dayCard, nightCard),
                cardCompletedBg = resolve(themeMode, dayCardDone, nightCardDone),
                headerBg = resolve(themeMode, dayHeader, nightHeader),
                onHeader = resolve(themeMode, dayOnHeader, nightOnHeader),
                headerSubtitle = resolve(themeMode, dayHeaderSub, nightHeaderSub),
                headerActionBg = resolve(themeMode, dayHeaderActionBg, nightHeaderActionBg),
                textPrimary = resolve(themeMode, dayTextPrimary, nightTextPrimary),
                textSecondary = resolve(themeMode, dayTextSecondary, nightTextSecondary),
                primary = resolve(themeMode, rawPrimary, nightPrimary),
                onPrimary = resolve(themeMode, contrastOn(rawPrimary), contrastOn(nightPrimary)),
                primaryContainer = resolve(themeMode, dayPrimaryContainer, nightPrimaryContainer),
                secondary = resolve(themeMode, rawSecondary, nightSecondary),
                onSecondary = resolve(themeMode, contrastOn(rawSecondary), contrastOn(nightSecondary)),
                secondaryContainer = resolve(themeMode, daySecondaryContainer, nightSecondaryContainer),
                tertiary = resolve(themeMode, rawTertiary, nightTertiary),
                onTertiary = resolve(themeMode, contrastOn(rawTertiary), contrastOn(nightTertiary)),
                completedGreen = resolve(themeMode, Color(0xFF2B8A3E), Color(0xFF37B24D)),
                endRed = resolve(themeMode, Color(0xFFDC2626), Color(0xFFEF4444)),
                mutedBg = resolve(themeMode, dayMutedBg, nightMutedBg),
                mutedIcon = resolve(themeMode, dayMutedIcon, nightMutedIcon),
                trackBg = resolve(themeMode, dayTrackBg, nightTrackBg)
            )
        }
    }
}
