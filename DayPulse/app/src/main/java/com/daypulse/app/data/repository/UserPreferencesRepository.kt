package com.daypulse.app.data.repository

import android.content.Context
import com.daypulse.app.data.model.AppLockSettings
import com.daypulse.app.data.model.ChatPrivacySettings
import com.daypulse.app.data.model.ChatWallpaperSettings
import com.daypulse.app.data.model.CloudRelayConfig
import com.daypulse.app.data.model.CustomThemePreset
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.NotificationSoundSettings
import com.daypulse.app.data.model.ThemeMode
import com.daypulse.app.data.model.ThemeSettingsReducer
import com.daypulse.app.data.model.UserAccount
import com.daypulse.app.data.model.UserProfile
import com.daypulse.app.data.model.UserSettings
import com.daypulse.app.messaging.ChatAtRestCrypto
import com.daypulse.app.messaging.EcIdentityKeys
import com.daypulse.app.messaging.MeshCryptoEngine
import com.daypulse.app.reminder.NotificationSoundManager
import com.daypulse.app.reminder.TaskReminderScheduler
import com.daypulse.app.security.AppLockManager
import com.daypulse.app.widget.DayPulseWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class UserPreferencesRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    fun updateProfile(profile: UserProfile) {
        val currentPhotoPath = profile.photoPath ?: _settings.value.profile.photoPath
        val cleaned = profile.copy(
            name = profile.name.trim(),
            email = profile.email.trim(),
            dailyGoal = profile.dailyGoal.trim(),
            manualAge = profile.manualAge?.coerceIn(0, 150),
            photoPath = currentPhotoPath
        )
        prefs.edit().apply {
            putString(KEY_NAME, cleaned.name)
            putString(KEY_EMAIL, cleaned.email)
            putString(KEY_DAILY_GOAL, cleaned.dailyGoal)
            if (cleaned.birthdayEpochDay != null) {
                putLong(KEY_BIRTHDAY_EPOCH_DAY, cleaned.birthdayEpochDay)
            } else {
                remove(KEY_BIRTHDAY_EPOCH_DAY)
            }
            if (cleaned.manualAge != null) {
                putInt(KEY_MANUAL_AGE, cleaned.manualAge)
            } else {
                remove(KEY_MANUAL_AGE)
            }
            if (cleaned.photoPath != null) {
                putString(KEY_PHOTO_PATH, cleaned.photoPath)
            } else {
                remove(KEY_PHOTO_PATH)
            }
        }.apply()
        _settings.value = _settings.value.copy(profile = cleaned)
    }

    fun saveAccount(displayName: String, rawHandle: String): UserAccount {
        val existingId = _settings.value.account.userId.ifBlank { UUID.randomUUID().toString() }
        val normalizedHandle = MeshProtocol.normalizeHandle(rawHandle).ifEmpty {
            val fallback = displayName.trim().lowercase().filter { it.isLetterOrDigit() }.take(12).ifEmpty { "user" }
            "@${fallback}_${existingId.take(4).lowercase()}"
        }
        val cleanDisplay = displayName.trim().ifEmpty { normalizedHandle.removePrefix("@") }
        val updatedAccount = _settings.value.account.copy(
            userId = existingId,
            handle = normalizedHandle,
            displayName = cleanDisplay,
            isSignedIn = true
        )
        prefs.edit()
            .putString(KEY_ACCOUNT_USER_ID, updatedAccount.userId)
            .putString(KEY_ACCOUNT_HANDLE, updatedAccount.handle)
            .putString(KEY_ACCOUNT_DISPLAY_NAME, updatedAccount.displayName)
            .putBoolean(KEY_ACCOUNT_SIGNED_IN, true)
            .apply()
        val updatedProfile = if (_settings.value.profile.name.isBlank()) {
            _settings.value.profile.copy(name = cleanDisplay).also {
                prefs.edit().putString(KEY_NAME, cleanDisplay).apply()
            }
        } else {
            _settings.value.profile
        }
        _settings.value = _settings.value.copy(
            account = updatedAccount,
            profile = updatedProfile
        )
        return updatedAccount
    }

    fun signOutAccount() {
        prefs.edit()
            .putBoolean(KEY_ACCOUNT_SIGNED_IN, false)
            .apply()
        _settings.value = _settings.value.copy(
            account = _settings.value.account.copy(isSignedIn = false)
        )
    }

    fun setLocalMeshEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_MESH_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(
            account = _settings.value.account.copy(localMeshEnabled = enabled)
        )
    }

    fun selectChatWallpaperPreset(presetId: String) {
        val validId = when {
            presetId == ChatWallpaperSettings.DEFAULT_NONE_ID -> ChatWallpaperSettings.DEFAULT_NONE_ID
            ChatWallpaperSettings.findPreset(presetId) != null -> presetId
            else -> ChatWallpaperSettings.DEFAULT_NONE_ID
        }
        prefs.edit()
            .putString(KEY_CHAT_WALLPAPER_PRESET_ID, validId)
            .apply()
        _settings.value = _settings.value.copy(
            chatWallpaper = _settings.value.chatWallpaper.copy(presetId = validId)
        )
    }

    fun setCustomChatWallpaper(imagePath: String) {
        prefs.edit()
            .putString(KEY_CHAT_WALLPAPER_PRESET_ID, ChatWallpaperSettings.CUSTOM_IMAGE_ID)
            .putString(KEY_CHAT_WALLPAPER_CUSTOM_PATH, imagePath)
            .apply()
        _settings.value = _settings.value.copy(
            chatWallpaper = ChatWallpaperSettings(
                presetId = ChatWallpaperSettings.CUSTOM_IMAGE_ID,
                customImagePath = imagePath
            )
        )
    }

    fun clearCustomChatWallpaper() {
        prefs.edit()
            .putString(KEY_CHAT_WALLPAPER_PRESET_ID, ChatWallpaperSettings.DEFAULT_NONE_ID)
            .remove(KEY_CHAT_WALLPAPER_CUSTOM_PATH)
            .apply()
        _settings.value = _settings.value.copy(
            chatWallpaper = ChatWallpaperSettings(
                presetId = ChatWallpaperSettings.DEFAULT_NONE_ID,
                customImagePath = null
            )
        )
    }

    fun setVipWallpaperSyncEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_VIP_WALLPAPER_SYNC_ENABLED, enabled)
            .apply()
        _settings.value = _settings.value.copy(vipWallpaperSyncEnabled = enabled)
    }

    fun updateCloudRelayConfig(
        enabled: Boolean,
        serverUrl: String,
        passcode: String,
        backupServerUrl: String = _settings.value.cloudRelay.backupServerUrl
    ) {
        val cleanedUrl = serverUrl.trim().trimEnd('/')
        val cleanedBackupUrl = backupServerUrl.trim().trimEnd('/')
        val cleanedPass = passcode.trim()
        val encPass = if (cleanedPass.isNotEmpty()) ChatAtRestCrypto.encryptField(cleanedPass) else ""
        prefs.edit()
            .putBoolean(KEY_CLOUD_RELAY_ENABLED, enabled)
            .putString(KEY_CLOUD_RELAY_URL, cleanedUrl)
            .putString(KEY_CLOUD_RELAY_BACKUP_URL, cleanedBackupUrl)
            .putString(KEY_CLOUD_RELAY_PASSCODE_ENC, encPass)
            .apply()
        _settings.value = _settings.value.copy(
            cloudRelay = CloudRelayConfig(
                enabled = enabled,
                serverUrl = cleanedUrl,
                backupServerUrl = cleanedBackupUrl,
                passcode = cleanedPass
            )
        )
    }

    fun updateChatNotificationSound(useAndroidSound: Boolean, uri: String? = _settings.value.notificationSounds.chatSoundUri, title: String = _settings.value.notificationSounds.chatSoundTitle) {
        val current = _settings.value.notificationSounds
        val nextVersion = current.chatChannelVersion + 1
        val updated = current.copy(
            useAndroidChatSound = useAndroidSound,
            chatSoundUri = uri,
            chatSoundTitle = title.trim(),
            chatChannelVersion = nextVersion
        )
        persistNotificationSounds(updated)
    }

    fun updateActivityNotificationSound(useAndroidSound: Boolean, uri: String? = _settings.value.notificationSounds.activitySoundUri, title: String = _settings.value.notificationSounds.activitySoundTitle) {
        val current = _settings.value.notificationSounds
        val nextVersion = current.activityChannelVersion + 1
        val updated = current.copy(
            useAndroidActivitySound = useAndroidSound,
            activitySoundUri = uri,
            activitySoundTitle = title.trim(),
            activityChannelVersion = nextVersion
        )
        persistNotificationSounds(updated)
    }

    fun updateCallRingtoneSound(useAndroidSound: Boolean, uri: String? = _settings.value.notificationSounds.callSoundUri, title: String = _settings.value.notificationSounds.callSoundTitle) {
        val current = _settings.value.notificationSounds
        val nextVersion = current.callChannelVersion + 1
        val updated = current.copy(
            useAndroidCallSound = useAndroidSound,
            callSoundUri = uri,
            callSoundTitle = title.trim(),
            callChannelVersion = nextVersion
        )
        persistNotificationSounds(updated)
    }

    private fun persistNotificationSounds(sounds: NotificationSoundSettings) {
        prefs.edit().apply {
            putBoolean(KEY_SOUND_USE_ANDROID_CHAT, sounds.useAndroidChatSound)
            if (sounds.chatSoundUri != null) putString(KEY_SOUND_CHAT_URI, sounds.chatSoundUri) else remove(KEY_SOUND_CHAT_URI)
            putString(KEY_SOUND_CHAT_TITLE, sounds.chatSoundTitle)
            putInt(KEY_SOUND_CHAT_VER, sounds.chatChannelVersion)

            putBoolean(KEY_SOUND_USE_ANDROID_ACTIVITY, sounds.useAndroidActivitySound)
            if (sounds.activitySoundUri != null) putString(KEY_SOUND_ACTIVITY_URI, sounds.activitySoundUri) else remove(KEY_SOUND_ACTIVITY_URI)
            putString(KEY_SOUND_ACTIVITY_TITLE, sounds.activitySoundTitle)
            putInt(KEY_SOUND_ACTIVITY_VER, sounds.activityChannelVersion)

            putBoolean(KEY_SOUND_USE_ANDROID_CALL, sounds.useAndroidCallSound)
            if (sounds.callSoundUri != null) putString(KEY_SOUND_CALL_URI, sounds.callSoundUri) else remove(KEY_SOUND_CALL_URI)
            putString(KEY_SOUND_CALL_TITLE, sounds.callSoundTitle)
            putInt(KEY_SOUND_CALL_VER, sounds.callChannelVersion)
        }.apply()
        _settings.value = _settings.value.copy(notificationSounds = sounds)
        NotificationSoundManager.ensureChannels(appContext, sounds)
    }

    fun updateProfilePhoto(photoPath: String?) {
        prefs.edit().apply {
            if (photoPath != null) {
                putString(KEY_PHOTO_PATH, photoPath)
            } else {
                remove(KEY_PHOTO_PATH)
            }
        }.apply()
        _settings.value = _settings.value.copy(
            profile = _settings.value.profile.copy(photoPath = photoPath)
        )
    }

    fun updateDailySummary(enabled: Boolean, timeMinutes: Int) {
        val safeMinutes = timeMinutes.coerceIn(0, 24 * 60 - 1)
        prefs.edit()
            .putBoolean(KEY_DAILY_SUMMARY_ENABLED, enabled)
            .putInt(KEY_DAILY_SUMMARY_MINUTES, safeMinutes)
            .apply()
        _settings.value = _settings.value.copy(
            dailySummaryEnabled = enabled,
            dailySummaryTimeMinutes = safeMinutes
        )
        TaskReminderScheduler.syncDailySummaryAlarm(appContext, enabled, safeMinutes)
    }

    fun setThemeMode(themeMode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, themeMode.name).apply()
        _settings.value = _settings.value.copy(themeMode = themeMode)
        DayPulseWidgetUpdater.triggerAsyncThemeRefresh(appContext)
    }

    fun createAndApplyCustomTheme(
        name: String,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        saveAsDefault: Boolean
    ): Boolean {
        val updated = ThemeSettingsReducer.addUserTheme(
            current = _settings.value,
            name = name,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb,
            tertiaryArgb = tertiaryArgb,
            saveAsDefault = saveAsDefault
        ) ?: return false
        persistThemes(updated)
        _settings.value = updated
        DayPulseWidgetUpdater.triggerAsyncThemeRefresh(appContext)
        return true
    }

    fun selectTheme(themeId: String) {
        val updated = ThemeSettingsReducer.selectTheme(_settings.value, themeId)
        persistThemes(updated)
        _settings.value = updated
        DayPulseWidgetUpdater.triggerAsyncThemeRefresh(appContext)
    }

    fun setDefaultTheme(themeId: String) {
        val updated = ThemeSettingsReducer.setDefaultTheme(_settings.value, themeId)
        persistThemes(updated)
        _settings.value = updated
        DayPulseWidgetUpdater.triggerAsyncThemeRefresh(appContext)
    }

    fun updateAppLockPin(newPin: String): Boolean {
        if (!AppLockManager.isValidPin(newPin)) return false
        val (salt, hash) = AppLockManager.hashPin(newPin)
        val updated = _settings.value.appLock.copy(
            pinSaltBase64 = salt,
            pinHashBase64 = hash
        )
        persistAppLock(updated)
        return true
    }

    fun verifyAppLockPin(candidatePin: String): Boolean {
        val lock = _settings.value.appLock
        return AppLockManager.verifyPin(candidatePin, lock.pinSaltBase64, lock.pinHashBase64)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        val current = _settings.value.appLock
        if (enabled && !current.hasPin) return
        persistAppLock(current.copy(appLockEnabled = enabled))
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        persistAppLock(_settings.value.appLock.copy(biometricEnabled = enabled))
    }

    fun setAutoLockTimeoutSeconds(seconds: Int) {
        val safe = if (seconds in AppLockSettings.TIMEOUT_OPTIONS) seconds else 0
        persistAppLock(_settings.value.appLock.copy(autoLockTimeoutSeconds = safe))
    }

    fun setChatLocked(peerId: String, locked: Boolean) {
        val current = _settings.value.appLock
        if (locked && !current.hasPin) return
        val nextSet = if (locked) current.lockedPeerIds + peerId else current.lockedPeerIds - peerId
        persistAppLock(current.copy(lockedPeerIds = nextSet))
    }

    fun setShareLastSeen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRIVACY_SHARE_LAST_SEEN, enabled).apply()
        _settings.value = _settings.value.copy(
            chatPrivacy = _settings.value.chatPrivacy.copy(shareLastSeen = enabled)
        )
    }

    fun setReadReceiptsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRIVACY_READ_RECEIPTS, enabled).apply()
        _settings.value = _settings.value.copy(
            chatPrivacy = _settings.value.chatPrivacy.copy(readReceiptsEnabled = enabled)
        )
    }

    private fun persistAppLock(lock: AppLockSettings) {
        val lockedJson = JSONArray().apply {
            lock.lockedPeerIds.forEach { put(it) }
        }.toString()
        prefs.edit()
            .putBoolean(KEY_LOCK_APP_ENABLED, lock.appLockEnabled)
            .putBoolean(KEY_LOCK_BIOMETRIC_ENABLED, lock.biometricEnabled)
            .putString(KEY_LOCK_PIN_SALT, lock.pinSaltBase64)
            .putString(KEY_LOCK_PIN_HASH, lock.pinHashBase64)
            .putInt(KEY_LOCK_AUTO_TIMEOUT_SEC, lock.autoLockTimeoutSeconds)
            .putString(KEY_LOCK_PEER_IDS_JSON, lockedJson)
            .apply()
        _settings.value = _settings.value.copy(appLock = lock)
    }

    fun deleteUserTheme(themeId: String) {
        val updated = ThemeSettingsReducer.deleteUserTheme(_settings.value, themeId)
        persistThemes(updated)
        _settings.value = updated
        DayPulseWidgetUpdater.triggerAsyncThemeRefresh(appContext)
    }

    private fun persistThemes(settings: UserSettings) {
        val jsonArray = JSONArray()
        settings.userThemes.take(CustomThemePreset.MAX_USER_THEMES).forEach { theme ->
            jsonArray.put(
                JSONObject().apply {
                    put("id", theme.id)
                    put("name", theme.name)
                    put("primaryArgb", theme.primaryArgb)
                    put("secondaryArgb", theme.secondaryArgb)
                    put("tertiaryArgb", theme.tertiaryArgb)
                    put("isUserCreated", theme.isUserCreated)
                }
            )
        }
        prefs.edit()
            .putString(KEY_USER_THEMES_JSON, jsonArray.toString())
            .putString(KEY_ACTIVE_THEME_ID, settings.activeThemeId)
            .putString(KEY_DEFAULT_THEME_ID, settings.defaultThemeId)
            .apply()
    }

    private fun readSettings(): UserSettings {
        val name = prefs.getString(KEY_NAME, "").orEmpty()
        val email = prefs.getString(KEY_EMAIL, "").orEmpty()
        val dailyGoal = prefs.getString(KEY_DAILY_GOAL, "").orEmpty()
        val photoPath = prefs.getString(KEY_PHOTO_PATH, null)?.takeIf { it.isNotBlank() }
        val birthday = if (prefs.contains(KEY_BIRTHDAY_EPOCH_DAY)) {
            prefs.getLong(KEY_BIRTHDAY_EPOCH_DAY, 0L)
        } else {
            null
        }
        val manualAge = if (prefs.contains(KEY_MANUAL_AGE)) {
            prefs.getInt(KEY_MANUAL_AGE, -1).takeIf { it >= 0 }
        } else {
            null
        }
        val themeMode = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
            ?: ThemeMode.SYSTEM

        val userThemes = parseUserThemes(prefs.getString(KEY_USER_THEMES_JSON, null))
        val defaultThemeId = prefs.getString(KEY_DEFAULT_THEME_ID, CustomThemePreset.BUILTIN_CLASSIC_ID)
            ?: CustomThemePreset.BUILTIN_CLASSIC_ID
        val activeThemeId = prefs.getString(KEY_ACTIVE_THEME_ID, defaultThemeId)
            ?: defaultThemeId

        val dailySummaryEnabled = prefs.getBoolean(KEY_DAILY_SUMMARY_ENABLED, false)
        val dailySummaryMinutes = prefs.getInt(
            KEY_DAILY_SUMMARY_MINUTES,
            UserSettings.DEFAULT_DAILY_SUMMARY_MINUTES
        ).coerceIn(0, 24 * 60 - 1)

        val accountUserId = prefs.getString(KEY_ACCOUNT_USER_ID, "").orEmpty()
        val accountHandle = prefs.getString(KEY_ACCOUNT_HANDLE, "").orEmpty()
        val accountDisplayName = prefs.getString(KEY_ACCOUNT_DISPLAY_NAME, name).orEmpty()
        val accountSignedIn = prefs.getBoolean(KEY_ACCOUNT_SIGNED_IN, false) &&
            accountUserId.isNotBlank() && accountHandle.isNotBlank()
        val localMeshEnabled = prefs.getBoolean(KEY_LOCAL_MESH_ENABLED, true)
        val wallpaperPresetId = prefs.getString(
            KEY_CHAT_WALLPAPER_PRESET_ID,
            ChatWallpaperSettings.DEFAULT_NONE_ID
        ) ?: ChatWallpaperSettings.DEFAULT_NONE_ID
        val wallpaperCustomPath = prefs.getString(KEY_CHAT_WALLPAPER_CUSTOM_PATH, null)
            ?.takeIf { it.isNotBlank() }
        val vipWallpaperSyncEnabled = prefs.getBoolean(KEY_VIP_WALLPAPER_SYNC_ENABLED, false)
        val cloudRelayEnabled = prefs.getBoolean(KEY_CLOUD_RELAY_ENABLED, false)
        val cloudRelayUrl = prefs.getString(KEY_CLOUD_RELAY_URL, "").orEmpty()
        val cloudRelayBackupUrl = prefs.getString(KEY_CLOUD_RELAY_BACKUP_URL, "").orEmpty()
        val cloudRelayPassEnc = prefs.getString(KEY_CLOUD_RELAY_PASSCODE_ENC, "").orEmpty()
        val cloudRelayPass = if (cloudRelayPassEnc.isNotBlank()) ChatAtRestCrypto.decryptField(cloudRelayPassEnc) else ""
        val sounds = NotificationSoundSettings(
            useAndroidChatSound = prefs.getBoolean(KEY_SOUND_USE_ANDROID_CHAT, false),
            chatSoundUri = prefs.getString(KEY_SOUND_CHAT_URI, null)?.takeIf { it.isNotBlank() },
            chatSoundTitle = prefs.getString(KEY_SOUND_CHAT_TITLE, "").orEmpty(),
            chatChannelVersion = prefs.getInt(KEY_SOUND_CHAT_VER, 1).coerceAtLeast(1),
            useAndroidActivitySound = prefs.getBoolean(KEY_SOUND_USE_ANDROID_ACTIVITY, false),
            activitySoundUri = prefs.getString(KEY_SOUND_ACTIVITY_URI, null)?.takeIf { it.isNotBlank() },
            activitySoundTitle = prefs.getString(KEY_SOUND_ACTIVITY_TITLE, "").orEmpty(),
            activityChannelVersion = prefs.getInt(KEY_SOUND_ACTIVITY_VER, 1).coerceAtLeast(1),
            useAndroidCallSound = prefs.getBoolean(KEY_SOUND_USE_ANDROID_CALL, true),
            callSoundUri = prefs.getString(KEY_SOUND_CALL_URI, null)?.takeIf { it.isNotBlank() },
            callSoundTitle = prefs.getString(KEY_SOUND_CALL_TITLE, "").orEmpty(),
            callChannelVersion = prefs.getInt(KEY_SOUND_CALL_VER, 1).coerceAtLeast(1)
        )

        return UserSettings(
            profile = UserProfile(
                name = name,
                birthdayEpochDay = birthday,
                manualAge = manualAge,
                email = email,
                dailyGoal = dailyGoal,
                photoPath = photoPath
            ),
            account = UserAccount(
                userId = accountUserId,
                handle = accountHandle,
                displayName = accountDisplayName,
                isSignedIn = accountSignedIn,
                localMeshEnabled = localMeshEnabled
            ),
            themeMode = themeMode,
            userThemes = userThemes,
            activeThemeId = activeThemeId,
            defaultThemeId = defaultThemeId,
            dailySummaryEnabled = dailySummaryEnabled,
            dailySummaryTimeMinutes = dailySummaryMinutes,
            chatWallpaper = ChatWallpaperSettings(
                presetId = wallpaperPresetId,
                customImagePath = wallpaperCustomPath
            ),
            vipWallpaperSyncEnabled = vipWallpaperSyncEnabled,
            cloudRelay = CloudRelayConfig(
                enabled = cloudRelayEnabled,
                serverUrl = cloudRelayUrl,
                backupServerUrl = cloudRelayBackupUrl,
                passcode = cloudRelayPass
            ),
            notificationSounds = sounds,
            appLock = AppLockSettings(
                appLockEnabled = prefs.getBoolean(KEY_LOCK_APP_ENABLED, false),
                biometricEnabled = prefs.getBoolean(KEY_LOCK_BIOMETRIC_ENABLED, true),
                pinSaltBase64 = prefs.getString(KEY_LOCK_PIN_SALT, "").orEmpty(),
                pinHashBase64 = prefs.getString(KEY_LOCK_PIN_HASH, "").orEmpty(),
                autoLockTimeoutSeconds = prefs.getInt(KEY_LOCK_AUTO_TIMEOUT_SEC, 0),
                lockedPeerIds = parseStringSet(prefs.getString(KEY_LOCK_PEER_IDS_JSON, null))
            ),
            chatPrivacy = ChatPrivacySettings(
                shareLastSeen = prefs.getBoolean(KEY_PRIVACY_SHARE_LAST_SEEN, true),
                readReceiptsEnabled = prefs.getBoolean(KEY_PRIVACY_READ_RECEIPTS, true)
            )
        )
    }

    private fun parseStringSet(rawJson: String?): Set<String> {
        if (rawJson.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    @Synchronized
    fun getOrCreateIdentityKeys(): EcIdentityKeys {
        val storedPub = prefs.getString(KEY_E2EE_PUBLIC_KEY, "").orEmpty()
        val storedPrivEnc = prefs.getString(KEY_E2EE_PRIVATE_KEY_ENC, "").orEmpty()
        if (storedPub.isNotBlank() && storedPrivEnc.isNotBlank()) {
            val decryptedPriv = ChatAtRestCrypto.decryptField(storedPrivEnc)
            if (decryptedPriv.isNotBlank()) {
                return EcIdentityKeys(publicKeyBase64 = storedPub, privateKeyBase64 = decryptedPriv)
            }
        }
        val fresh = MeshCryptoEngine.generateIdentityKeyPair()
        val wrappedPriv = ChatAtRestCrypto.encryptField(fresh.privateKeyBase64)
        prefs.edit()
            .putString(KEY_E2EE_PUBLIC_KEY, fresh.publicKeyBase64)
            .putString(KEY_E2EE_PRIVATE_KEY_ENC, wrappedPriv)
            .apply()
        return fresh
    }

    private fun parseUserThemes(rawJson: String?): List<CustomThemePreset> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(rawJson)
            buildList {
                for (i in 0 until minOf(array.length(), CustomThemePreset.MAX_USER_THEMES)) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").ifBlank { "Custom Theme ${i + 1}" }
                    add(
                        CustomThemePreset(
                            id = id,
                            name = name,
                            primaryArgb = obj.optInt("primaryArgb", CustomThemePreset.DEFAULT_CLASSIC.primaryArgb),
                            secondaryArgb = obj.optInt("secondaryArgb", CustomThemePreset.DEFAULT_CLASSIC.secondaryArgb),
                            tertiaryArgb = obj.optInt("tertiaryArgb", CustomThemePreset.DEFAULT_CLASSIC.tertiaryArgb),
                            isUserCreated = obj.optBoolean("isUserCreated", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "daypulse_user_settings"
        private const val KEY_NAME = "profile_name"
        private const val KEY_EMAIL = "profile_email"
        private const val KEY_DAILY_GOAL = "profile_daily_goal"
        private const val KEY_PHOTO_PATH = "profile_photo_path"
        private const val KEY_BIRTHDAY_EPOCH_DAY = "profile_birthday_epoch_day"
        private const val KEY_MANUAL_AGE = "profile_manual_age"
        private const val KEY_THEME_MODE = "appearance_theme_mode"
        private const val KEY_USER_THEMES_JSON = "custom_user_themes_json"
        private const val KEY_ACTIVE_THEME_ID = "active_theme_id"
        private const val KEY_DEFAULT_THEME_ID = "default_theme_id"
        private const val KEY_DAILY_SUMMARY_ENABLED = "daily_summary_enabled"
        private const val KEY_DAILY_SUMMARY_MINUTES = "daily_summary_time_minutes"
        private const val KEY_ACCOUNT_USER_ID = "account_user_id"
        private const val KEY_ACCOUNT_HANDLE = "account_handle"
        private const val KEY_ACCOUNT_DISPLAY_NAME = "account_display_name"
        private const val KEY_ACCOUNT_SIGNED_IN = "account_signed_in"
        private const val KEY_LOCAL_MESH_ENABLED = "account_local_mesh_enabled"
        private const val KEY_E2EE_PUBLIC_KEY = "e2ee_identity_public_key_v1"
        private const val KEY_E2EE_PRIVATE_KEY_ENC = "e2ee_identity_private_key_ks1"
        private const val KEY_CHAT_WALLPAPER_PRESET_ID = "chat_wallpaper_preset_id"
        private const val KEY_CHAT_WALLPAPER_CUSTOM_PATH = "chat_wallpaper_custom_path"
        private const val KEY_VIP_WALLPAPER_SYNC_ENABLED = "vip_wallpaper_sync_enabled"
        private const val KEY_CLOUD_RELAY_ENABLED = "cloud_relay_enabled"
        private const val KEY_CLOUD_RELAY_URL = "cloud_relay_url"
        private const val KEY_CLOUD_RELAY_BACKUP_URL = "cloud_relay_backup_url"
        private const val KEY_CLOUD_RELAY_PASSCODE_ENC = "cloud_relay_passcode_enc"
        private const val KEY_SOUND_USE_ANDROID_CHAT = "sound_use_android_chat"
        private const val KEY_SOUND_CHAT_URI = "sound_chat_uri"
        private const val KEY_SOUND_CHAT_TITLE = "sound_chat_title"
        private const val KEY_SOUND_CHAT_VER = "sound_chat_channel_ver"
        private const val KEY_SOUND_USE_ANDROID_ACTIVITY = "sound_use_android_activity"
        private const val KEY_SOUND_ACTIVITY_URI = "sound_activity_uri"
        private const val KEY_SOUND_ACTIVITY_TITLE = "sound_activity_title"
        private const val KEY_SOUND_ACTIVITY_VER = "sound_activity_channel_ver"
        private const val KEY_SOUND_USE_ANDROID_CALL = "sound_use_android_call"
        private const val KEY_SOUND_CALL_URI = "sound_call_uri"
        private const val KEY_SOUND_CALL_TITLE = "sound_call_title"
        private const val KEY_SOUND_CALL_VER = "sound_call_channel_ver"
        private const val KEY_LOCK_APP_ENABLED = "lock_app_enabled"
        private const val KEY_LOCK_BIOMETRIC_ENABLED = "lock_biometric_enabled"
        private const val KEY_LOCK_PIN_SALT = "lock_pin_salt_b64"
        private const val KEY_LOCK_PIN_HASH = "lock_pin_hash_b64"
        private const val KEY_LOCK_AUTO_TIMEOUT_SEC = "lock_auto_timeout_sec"
        private const val KEY_LOCK_PEER_IDS_JSON = "lock_peer_ids_json"
        private const val KEY_PRIVACY_SHARE_LAST_SEEN = "privacy_share_last_seen"
        private const val KEY_PRIVACY_READ_RECEIPTS = "privacy_read_receipts"
    }
}
