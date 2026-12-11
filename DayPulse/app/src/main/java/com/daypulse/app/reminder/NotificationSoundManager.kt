/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.daypulse.app.R
import com.daypulse.app.data.model.NotificationSoundSettings

/**
 * Manages separate Android notification channels and distinct sounds for:
 * 1. Chats (text messages, photos, videos, voice notes, files, friend/group alerts)
 * 2. Activities (task reminders, daily summary, shared tasks, shared notes, friend reminders)
 * 3. Calls (incoming voice & video call ringtone)
 *
 * On Android 8+ (API 26+), channel sounds are immutable once created; incrementing the channel
 * version deletes the old channel and registers a fresh one so sound changes apply immediately.
 */
object NotificationSoundManager {

    private const val CHAT_CHANNEL_PREFIX = "daypulse_chats_v"
    private const val ACTIVITY_CHANNEL_PREFIX = "daypulse_activities_v"
    private const val CALL_CHANNEL_PREFIX = "daypulse_calls_v"

    // Legacy channel IDs from earlier versions (cleaned up on upgrade so OS settings stay tidy)
    private val LEGACY_CHANNEL_IDS = listOf(
        "daypulse_local_messages",
        "daypulse_task_reminders",
        "daypulse_daily_summary"
    )

    private var previewRingtone: Ringtone? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stopPreviewRunnable = Runnable { stopPreview() }

    fun chatChannelId(sounds: NotificationSoundSettings): String =
        "$CHAT_CHANNEL_PREFIX${sounds.chatChannelVersion.coerceAtLeast(1)}"

    fun activityChannelId(sounds: NotificationSoundSettings): String =
        "$ACTIVITY_CHANNEL_PREFIX${sounds.activityChannelVersion.coerceAtLeast(1)}"

    fun callChannelId(sounds: NotificationSoundSettings): String =
        "$CALL_CHANNEL_PREFIX${sounds.callChannelVersion.coerceAtLeast(1)}"

    fun builtInChatToneUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.daypulse_chat_tone}")

    fun builtInActivityToneUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.daypulse_activity_tone}")

    fun resolveChatSoundUri(context: Context, sounds: NotificationSoundSettings): Uri? {
        return if (sounds.useAndroidChatSound) {
            when {
                sounds.chatSoundUri == NotificationSoundSettings.SILENT_URI -> null
                !sounds.chatSoundUri.isNullOrBlank() -> runCatching { Uri.parse(sounds.chatSoundUri) }.getOrNull()
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
        } else {
            builtInChatToneUri(context)
        }
    }

    fun resolveActivitySoundUri(context: Context, sounds: NotificationSoundSettings): Uri? {
        return if (sounds.useAndroidActivitySound) {
            when {
                sounds.activitySoundUri == NotificationSoundSettings.SILENT_URI -> null
                !sounds.activitySoundUri.isNullOrBlank() -> runCatching { Uri.parse(sounds.activitySoundUri) }.getOrNull()
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
        } else {
            builtInActivityToneUri(context)
        }
    }

    fun resolveCallRingtoneUri(context: Context, sounds: NotificationSoundSettings): Uri? {
        return if (sounds.useAndroidCallSound) {
            when {
                sounds.callSoundUri == NotificationSoundSettings.SILENT_URI -> null
                !sounds.callSoundUri.isNullOrBlank() -> runCatching { Uri.parse(sounds.callSoundUri) }.getOrNull()
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
        } else {
            builtInChatToneUri(context)
        }
    }

    fun resolveSoundTitle(context: Context, uri: Uri?, fallback: String): String {
        if (uri == null) return "Silent"
        return runCatching {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: fallback
    }

    fun ensureChannels(context: Context, sounds: NotificationSoundSettings) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val chatId = chatChannelId(sounds)
        val activityId = activityChannelId(sounds)
        val callId = callChannelId(sounds)

        // Clean up superseded channel versions so Android notification settings stay clean
        runCatching {
            for (ch in manager.notificationChannels) {
                val id = ch.id
                val isStaleChat = id.startsWith(CHAT_CHANNEL_PREFIX) && id != chatId
                val isStaleAct = id.startsWith(ACTIVITY_CHANNEL_PREFIX) && id != activityId
                val isStaleCall = id.startsWith(CALL_CHANNEL_PREFIX) && id != callId
                if (isStaleChat || isStaleAct || isStaleCall || id in LEGACY_CHANNEL_IDS) {
                    manager.deleteNotificationChannel(id)
                }
            }
        }

        val notifAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val callAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (manager.getNotificationChannel(chatId) == null) {
            val chatChannel = NotificationChannel(
                chatId,
                "Chat Messages & Media",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming 1-on-1 & group texts, photos, videos, voice notes, and files"
                setSound(resolveChatSoundUri(context, sounds), notifAudioAttrs)
                enableVibration(true)
            }
            manager.createNotificationChannel(chatChannel)
        }

        if (manager.getNotificationChannel(activityId) == null) {
            val activityChannel = NotificationChannel(
                activityId,
                "Reminders, Tasks & Notes",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Task reminders, daily summaries, shared tasks, shared notes, and friend reminders"
                setSound(resolveActivitySoundUri(context, sounds), notifAudioAttrs)
                enableVibration(true)
            }
            manager.createNotificationChannel(activityChannel)
        }

        if (manager.getNotificationChannel(callId) == null) {
            val callChannel = NotificationChannel(
                callId,
                "Incoming Voice & Video Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming E2EE DayPulse voice and video call alerts"
                // LocalVoiceCallEngine plays the looping ringtone directly so channel stays silent to avoid double-ringing
                setSound(null, callAudioAttrs)
                enableVibration(true)
            }
            manager.createNotificationChannel(callChannel)
        }
    }

    fun previewSound(context: Context, uri: Uri?, isRingtone: Boolean = false) {
        stopPreview()
        if (uri == null) return
        runCatching {
            val rt = RingtoneManager.getRingtone(context.applicationContext, uri) ?: return
            rt.audioAttributes = AudioAttributes.Builder()
                .setUsage(if (isRingtone) AudioAttributes.USAGE_NOTIFICATION_RINGTONE else AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            previewRingtone = rt
            rt.play()
            mainHandler.removeCallbacks(stopPreviewRunnable)
            mainHandler.postDelayed(stopPreviewRunnable, if (isRingtone) 2_800L else 1_800L)
        }
    }

    fun stopPreview() {
        mainHandler.removeCallbacks(stopPreviewRunnable)
        runCatching { previewRingtone?.stop() }
        previewRingtone = null
    }
}
