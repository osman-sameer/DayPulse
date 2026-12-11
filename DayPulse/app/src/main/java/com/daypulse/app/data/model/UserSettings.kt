package com.daypulse.app.data.model

import java.time.LocalDate
import java.time.Period
import java.util.UUID

enum class ThemeMode(val displayName: String) {
    SYSTEM("System"),
    DAY("Day"),
    NIGHT("Night")
}

data class CustomThemePreset(
    val id: String,
    val name: String,
    val primaryArgb: Int,
    val secondaryArgb: Int,
    val tertiaryArgb: Int,
    val isUserCreated: Boolean = true
) {
    companion object {
        const val BUILTIN_CLASSIC_ID = "builtin_classic"
        const val MAX_USER_THEMES = 4

        val DEFAULT_CLASSIC = CustomThemePreset(
            id = BUILTIN_CLASSIC_ID,
            name = "DayPulse Classic",
            primaryArgb = 0xFF3B5BDB.toInt(),
            secondaryArgb = 0xFF0CA678.toInt(),
            tertiaryArgb = 0xFFF59F00.toInt(),
            isUserCreated = false
        )
    }
}

data class UserProfile(
    val name: String = "",
    val birthdayEpochDay: Long? = null,
    val manualAge: Int? = null,
    val email: String = "",
    val dailyGoal: String = "",
    val photoPath: String? = null
) {
    val birthday: LocalDate?
        get() = birthdayEpochDay?.let { LocalDate.ofEpochDay(it) }

    val firstName: String?
        get() = name.trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotBlank() }

    val initials: String
        get() {
            val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> "DP"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts.first().first()}${parts.last().first()}".uppercase()
            }
        }

    fun resolvedAge(today: LocalDate = LocalDate.now()): Int? {
        val bday = birthday
        return if (bday != null) {
            computeAge(bday, today)
        } else {
            manualAge?.takeIf { it in 0..150 }
        }
    }

    companion object {
        fun computeAge(birthday: LocalDate, today: LocalDate = LocalDate.now()): Int {
            if (birthday.isAfter(today)) return 0
            return Period.between(birthday, today).years.coerceAtLeast(0)
        }
    }
}

data class UserAccount(
    val userId: String = "",
    val handle: String = "",
    val displayName: String = "",
    val isSignedIn: Boolean = false,
    val localMeshEnabled: Boolean = true
) {
    val connectCode: String
        get() = if (userId.length >= 4) "DP-${userId.take(4).uppercase()}" else "DP-0000"

    val effectiveDisplayName: String
        get() = displayName.trim().ifEmpty { handle.removePrefix("@").ifEmpty { "DayPulse User" } }
}

enum class ChatWallpaperPattern {
    NONE,
    SOFT_ORBS,
    BOTANICAL_ARCS,
    GEOMETRIC_DOTS,
    AURORA_WAVES
}

data class ChatWallpaperPreset(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val topColorArgb: Int,
    val midColorArgb: Int,
    val bottomColorArgb: Int,
    val accentColorArgb: Int,
    val pattern: ChatWallpaperPattern
)

data class ChatWallpaperSettings(
    val presetId: String = DEFAULT_NONE_ID,
    val customImagePath: String? = null
) {
    val isCustomImage: Boolean
        get() = presetId == CUSTOM_IMAGE_ID && !customImagePath.isNullOrBlank()

    val activePreset: ChatWallpaperPreset?
        get() = findPreset(presetId)

    companion object {
        const val DEFAULT_NONE_ID = "default_none"
        const val CUSTOM_IMAGE_ID = "custom_image"

        val LIGHT_PRESETS: List<ChatWallpaperPreset> = listOf(
            ChatWallpaperPreset(
                id = "light_morning_mist",
                name = "Morning Mist",
                isDark = false,
                topColorArgb = 0xFFEEF2FF.toInt(),
                midColorArgb = 0xFFF8FAFC.toInt(),
                bottomColorArgb = 0xFFE0F2FE.toInt(),
                accentColorArgb = 0xFF6366F1.toInt(),
                pattern = ChatWallpaperPattern.SOFT_ORBS
            ),
            ChatWallpaperPreset(
                id = "light_sage_bloom",
                name = "Sage Bloom",
                isDark = false,
                topColorArgb = 0xFFECFDF5.toInt(),
                midColorArgb = 0xFFF7FEE7.toInt(),
                bottomColorArgb = 0xFFD1FAE5.toInt(),
                accentColorArgb = 0xFF10B981.toInt(),
                pattern = ChatWallpaperPattern.BOTANICAL_ARCS
            ),
            ChatWallpaperPreset(
                id = "light_warm_sand",
                name = "Warm Sand",
                isDark = false,
                topColorArgb = 0xFFFFFBEB.toInt(),
                midColorArgb = 0xFFFFF7ED.toInt(),
                bottomColorArgb = 0xFFFEE2E2.toInt(),
                accentColorArgb = 0xFFF59E0B.toInt(),
                pattern = ChatWallpaperPattern.GEOMETRIC_DOTS
            ),
            ChatWallpaperPreset(
                id = "light_lavender_sky",
                name = "Lavender Sky",
                isDark = false,
                topColorArgb = 0xFFF5F3FF.toInt(),
                midColorArgb = 0xFFFDF2F8.toInt(),
                bottomColorArgb = 0xFFE0E7FF.toInt(),
                accentColorArgb = 0xFF8B5CF6.toInt(),
                pattern = ChatWallpaperPattern.AURORA_WAVES
            )
        )

        val DARK_PRESETS: List<ChatWallpaperPreset> = listOf(
            ChatWallpaperPreset(
                id = "dark_midnight_nebula",
                name = "Midnight Nebula",
                isDark = true,
                topColorArgb = 0xFF090D1A.toInt(),
                midColorArgb = 0xFF111827.toInt(),
                bottomColorArgb = 0xFF1E1B4B.toInt(),
                accentColorArgb = 0xFF818CF8.toInt(),
                pattern = ChatWallpaperPattern.SOFT_ORBS
            ),
            ChatWallpaperPreset(
                id = "dark_deep_forest",
                name = "Deep Forest",
                isDark = true,
                topColorArgb = 0xFF041310.toInt(),
                midColorArgb = 0xFF06201B.toInt(),
                bottomColorArgb = 0xFF0F2922.toInt(),
                accentColorArgb = 0xFF34D399.toInt(),
                pattern = ChatWallpaperPattern.BOTANICAL_ARCS
            ),
            ChatWallpaperPreset(
                id = "dark_obsidian_gold",
                name = "Obsidian Gold",
                isDark = true,
                topColorArgb = 0xFF111113.toInt(),
                midColorArgb = 0xFF1C1917.toInt(),
                bottomColorArgb = 0xFF292018.toInt(),
                accentColorArgb = 0xFFFBBF24.toInt(),
                pattern = ChatWallpaperPattern.GEOMETRIC_DOTS
            ),
            ChatWallpaperPreset(
                id = "dark_aurora_dusk",
                name = "Aurora Dusk",
                isDark = true,
                topColorArgb = 0xFF0B1120.toInt(),
                midColorArgb = 0xFF1E1030.toInt(),
                bottomColorArgb = 0xFF0F172A.toInt(),
                accentColorArgb = 0xFF2DD4BF.toInt(),
                pattern = ChatWallpaperPattern.AURORA_WAVES
            )
        )

        val ALL_PRESETS: List<ChatWallpaperPreset> = LIGHT_PRESETS + DARK_PRESETS

        fun findPreset(id: String): ChatWallpaperPreset? = ALL_PRESETS.firstOrNull { it.id == id }
    }
}

data class CloudRelayConfig(
    val enabled: Boolean = false,
    val serverUrl: String = "",
    val backupServerUrl: String = "",
    val passcode: String = ""
) {
    val normalizedBaseUrl: String
        get() = normalizeUrl(serverUrl)

    val normalizedBackupBaseUrl: String
        get() = normalizeUrl(backupServerUrl)

    val candidateUrls: List<String>
        get() = listOf(normalizedBaseUrl, normalizedBackupBaseUrl)
            .filter { it.isNotBlank() }
            .distinct()

    val hasBackup: Boolean
        get() = normalizedBackupBaseUrl.isNotBlank() && normalizedBackupBaseUrl != normalizedBaseUrl

    val isConfigured: Boolean
        get() = enabled && candidateUrls.isNotEmpty()

    companion object {
        fun normalizeUrl(rawInput: String): String {
            val raw = rawInput.trim().trimEnd('/')
            if (raw.isEmpty()) return ""
            return if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                raw
            } else {
                "http://$raw"
            }
        }
    }
}

data class NotificationSoundSettings(
    val useAndroidChatSound: Boolean = false,
    val chatSoundUri: String? = null,
    val chatSoundTitle: String = "",
    val chatChannelVersion: Int = 1,
    val useAndroidActivitySound: Boolean = false,
    val activitySoundUri: String? = null,
    val activitySoundTitle: String = "",
    val activityChannelVersion: Int = 1,
    val useAndroidCallSound: Boolean = true,
    val callSoundUri: String? = null,
    val callSoundTitle: String = "",
    val callChannelVersion: Int = 1
) {
    val chatDisplayLabel: String
        get() = when {
            !useAndroidChatSound -> "DayPulse Chat Pop (Distinct)"
            chatSoundUri == SILENT_URI -> "Android • Silent"
            chatSoundTitle.isNotBlank() -> "Android • $chatSoundTitle"
            else -> "Android Default Notification"
        }

    val activityDisplayLabel: String
        get() = when {
            !useAndroidActivitySound -> "DayPulse Calm Bell (Distinct)"
            activitySoundUri == SILENT_URI -> "Android • Silent"
            activitySoundTitle.isNotBlank() -> "Android • $activitySoundTitle"
            else -> "Android Default Notification"
        }

    val callDisplayLabel: String
        get() = when {
            !useAndroidCallSound -> "DayPulse Tone"
            callSoundUri == SILENT_URI -> "Android • Silent"
            callSoundTitle.isNotBlank() -> "Android • $callSoundTitle"
            else -> "Android Default Ringtone"
        }

    companion object {
        const val SILENT_URI = "silent"
    }
}

data class AppLockSettings(
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = true,
    val pinSaltBase64: String = "",
    val pinHashBase64: String = "",
    val autoLockTimeoutSeconds: Int = 0,
    val lockedPeerIds: Set<String> = emptySet()
) {
    val hasPin: Boolean
        get() = pinSaltBase64.isNotBlank() && pinHashBase64.isNotBlank()

    val isAppLockActive: Boolean
        get() = appLockEnabled && hasPin

    fun isChatLocked(peerId: String): Boolean = hasPin && peerId in lockedPeerIds

    val autoLockLabel: String
        get() = when (autoLockTimeoutSeconds) {
            0 -> "Immediately"
            60 -> "After 1 min"
            300 -> "After 5 min"
            else -> "${autoLockTimeoutSeconds}s"
        }

    companion object {
        val TIMEOUT_OPTIONS = listOf(0, 60, 300)
    }
}

data class ChatPrivacySettings(
    val shareLastSeen: Boolean = true,
    val readReceiptsEnabled: Boolean = true
)

data class UserSettings(
    val profile: UserProfile = UserProfile(),
    val account: UserAccount = UserAccount(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val userThemes: List<CustomThemePreset> = emptyList(),
    val activeThemeId: String = CustomThemePreset.BUILTIN_CLASSIC_ID,
    val defaultThemeId: String = CustomThemePreset.BUILTIN_CLASSIC_ID,
    val dailySummaryEnabled: Boolean = false,
    val dailySummaryTimeMinutes: Int = DEFAULT_DAILY_SUMMARY_MINUTES,
    val chatWallpaper: ChatWallpaperSettings = ChatWallpaperSettings(),
    val vipWallpaperSyncEnabled: Boolean = false,
    val cloudRelay: CloudRelayConfig = CloudRelayConfig(),
    val notificationSounds: NotificationSoundSettings = NotificationSoundSettings(),
    val appLock: AppLockSettings = AppLockSettings(),
    val chatPrivacy: ChatPrivacySettings = ChatPrivacySettings()
) {
    companion object {
        const val DEFAULT_DAILY_SUMMARY_MINUTES = 8 * 60 // 8:00 AM
    }
    val allThemes: List<CustomThemePreset>
        get() = listOf(CustomThemePreset.DEFAULT_CLASSIC) + userThemes

    val activeTheme: CustomThemePreset
        get() = allThemes.firstOrNull { it.id == activeThemeId }
            ?: allThemes.firstOrNull { it.id == defaultThemeId }
            ?: CustomThemePreset.DEFAULT_CLASSIC

    val defaultTheme: CustomThemePreset
        get() = allThemes.firstOrNull { it.id == defaultThemeId }
            ?: CustomThemePreset.DEFAULT_CLASSIC

    val canCreateMoreThemes: Boolean
        get() = userThemes.size < CustomThemePreset.MAX_USER_THEMES
}

object ThemeSettingsReducer {

    fun addUserTheme(
        current: UserSettings,
        name: String,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        saveAsDefault: Boolean,
        generatedId: String = "user_theme_${UUID.randomUUID()}"
    ): UserSettings? {
        if (!current.canCreateMoreThemes) return null
        val cleanName = name.trim().ifEmpty { "Custom Theme ${current.userThemes.size + 1}" }
        val newPreset = CustomThemePreset(
            id = generatedId,
            name = cleanName,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb,
            tertiaryArgb = tertiaryArgb,
            isUserCreated = true
        )
        val updatedList = current.userThemes + newPreset
        return current.copy(
            userThemes = updatedList,
            activeThemeId = newPreset.id,
            defaultThemeId = if (saveAsDefault) newPreset.id else current.defaultThemeId
        )
    }

    fun selectTheme(current: UserSettings, themeId: String): UserSettings {
        val exists = current.allThemes.any { it.id == themeId }
        val resolvedId = if (exists) themeId else CustomThemePreset.BUILTIN_CLASSIC_ID
        return current.copy(activeThemeId = resolvedId)
    }

    fun setDefaultTheme(current: UserSettings, themeId: String): UserSettings {
        val exists = current.allThemes.any { it.id == themeId }
        val resolvedId = if (exists) themeId else CustomThemePreset.BUILTIN_CLASSIC_ID
        return current.copy(
            defaultThemeId = resolvedId,
            activeThemeId = resolvedId
        )
    }

    fun deleteUserTheme(current: UserSettings, themeId: String): UserSettings {
        val updatedList = current.userThemes.filterNot { it.id == themeId }
        val nextDefault = if (current.defaultThemeId == themeId) {
            CustomThemePreset.BUILTIN_CLASSIC_ID
        } else {
            current.defaultThemeId
        }
        val nextActive = if (current.activeThemeId == themeId) {
            nextDefault
        } else {
            current.activeThemeId
        }
        return current.copy(
            userThemes = updatedList,
            activeThemeId = nextActive,
            defaultThemeId = nextDefault
        )
    }
}
