/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daypulse.app.DayPulseApp
import com.daypulse.app.MainActivity
import com.daypulse.app.R
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.MessageActionState
import com.daypulse.app.data.model.SharedMediaPayload
import com.daypulse.app.reminder.TaskReminderScheduler
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Rich, modern notification renderer for DayPulse messaging, media, notes, tasks, reminders, and calls.
 * Clearly shows:
 * - WHO sent the item (with a colorful circular avatar badge as LargeIcon)
 * - WHAT kind of item arrived via a color-coded category subText pill (Text, Note, Task, Reminder, Photo, Video, Voice Note, File)
 * - SHORT, scannable details + expandable BigTextStyle or BigPictureStyle photo thumbnail
 */
object DayPulseNotificationHelper {

    const val CHAT_TAG_PREFIX = "dp_chat_"

    fun peerNotificationTag(peerId: String): String = "${CHAT_TAG_PREFIX}peer:$peerId"

    fun groupNotificationTag(groupId: String): String = "${CHAT_TAG_PREFIX}group:$groupId"

    fun peerNotificationId(peerId: String): Int = 30_000 + (peerId.hashCode() and 0xFFFF)

    fun groupNotificationId(groupId: String): Int = 40_000 + (groupId.hashCode() and 0xFFFF)

    fun cancelPeerNotification(context: Context, peerId: String) {
        val nm = NotificationManagerCompat.from(context)
        val id = peerNotificationId(peerId)
        runCatching { nm.cancel(peerNotificationTag(peerId), id) }
        runCatching { nm.cancel(id) }
    }

    fun cancelGroupNotification(context: Context, groupId: String) {
        val nm = NotificationManagerCompat.from(context)
        val id = groupNotificationId(groupId)
        runCatching { nm.cancel(groupNotificationTag(groupId), id) }
        runCatching { nm.cancel(id) }
    }

    fun cancelAllChatNotifications(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            for (sbn in nm.activeNotifications) {
                val tag = sbn.tag
                val isTaggedChat = tag != null && tag.startsWith(CHAT_TAG_PREFIX)
                val isLegacyUntaggedChat = tag == null && sbn.notification.category == Notification.CATEGORY_MESSAGE
                if (isTaggedChat || isLegacyUntaggedChat) {
                    nm.cancel(tag, sbn.id)
                }
            }
        }
    }

    data class RichContentDescriptor(
        val categoryBadge: String,
        val headline: String,
        val shortPreview: String,
        val expandedPreview: String,
        val accentColorArgb: Int,
        val previewImagePath: String? = null
    )

    fun describeIncomingChatMessage(
        senderName: String,
        chatType: ChatMessageType,
        plainBodyText: String,
        plainPayloadJson: String,
        actionState: MessageActionState = MessageActionState.NONE,
        groupName: String? = null
    ): RichContentDescriptor {
        val fromHeader = if (!groupName.isNullOrBlank()) {
            "$senderName • $groupName"
        } else {
            "From $senderName"
        }
        val groupPrefix = if (!groupName.isNullOrBlank()) "👥 $groupName • " else ""

        return when (chatType) {
            ChatMessageType.TEXT -> {
                val clean = plainBodyText.trim().ifBlank { "New message" }
                val shortText = "💬 Text: ${clean.take(110)}"
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}💬 Text Message",
                    headline = fromHeader,
                    shortPreview = shortText,
                    expandedPreview = "Received text from $senderName:\n$clean",
                    accentColorArgb = 0xFF3B5BDB.toInt()
                )
            }

            ChatMessageType.SHARED_NOTE -> {
                val note = MeshProtocol.decodeSharedNote(plainPayloadJson)
                val noteTitle = note?.title?.trim().orEmpty().ifBlank { "Untitled Note" }
                val snippet = note?.contentText?.trim().orEmpty()
                    .replace(Regex("\\s+"), " ")
                    .take(120)
                val shortLine = if (snippet.isNotBlank()) {
                    "📝 Note: \"$noteTitle\" — $snippet"
                } else {
                    "📝 Received Rich Note: \"$noteTitle\""
                }
                val expanded = buildString {
                    append("Received Rich Note from ").append(senderName).append('\n')
                    append("Title: ").append(noteTitle)
                    if (!note?.label.isNullOrBlank()) append(" [").append(note?.label).append(']')
                    if (snippet.isNotBlank()) append("\nPreview: ").append(snippet)
                }
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}📝 Received Note",
                    headline = fromHeader,
                    shortPreview = shortLine,
                    expandedPreview = expanded,
                    accentColorArgb = 0xFF7950F2.toInt()
                )
            }

            ChatMessageType.SHARED_TASK -> {
                val task = MeshProtocol.decodeSharedTask(plainPayloadJson)
                val taskTitle = task?.title?.trim().orEmpty().ifBlank { plainBodyText.ifBlank { "Shared Task" } }
                val whenLabel = if (task != null) {
                    "${formatShortDate(task.scheduledDateEpochDay)} at ${formatTimeMinutes(task.startTimeMinutes)}"
                } else {
                    ""
                }
                val isVipAuto = actionState == MessageActionState.AUTO_ADDED
                val badge = if (isVipAuto) "${groupPrefix}★ VIP Task Auto-Added" else "${groupPrefix}✅ Received Task"
                val shortLine = if (isVipAuto) {
                    "★ Auto-added task: \"$taskTitle\"${if (whenLabel.isNotBlank()) " ($whenLabel)" else ""}"
                } else {
                    "✅ Task: \"$taskTitle\"${if (whenLabel.isNotBlank()) " ($whenLabel)" else ""} • Tap to add"
                }
                val expanded = buildString {
                    append(if (isVipAuto) "VIP task auto-added to your calendar" else "Received ${task?.taskType?.displayName ?: "Task"} from $senderName")
                    append('\n').append("Task: ").append(taskTitle)
                    if (whenLabel.isNotBlank()) append("\nScheduled: ").append(whenLabel)
                    if (!task?.label.isNullOrBlank()) append("\nLabel: ").append(task?.label)
                }
                RichContentDescriptor(
                    categoryBadge = badge,
                    headline = fromHeader,
                    shortPreview = shortLine,
                    expandedPreview = expanded,
                    accentColorArgb = 0xFF0CA678.toInt()
                )
            }

            ChatMessageType.FRIEND_REMINDER -> {
                val rem = MeshProtocol.decodeFriendReminder(plainPayloadJson)
                val remTitle = rem?.title?.trim().orEmpty().ifBlank { plainBodyText.ifBlank { "Reminder" } }
                val whenLabel = if (rem != null) MeshProtocol.summarizeReminder(rem) else ""
                val isVipAuto = actionState == MessageActionState.AUTO_ADDED
                val badge = if (isVipAuto) "${groupPrefix}★ VIP Reminder Auto-Added" else "${groupPrefix}⏰ Received Reminder"
                val shortLine = if (isVipAuto) {
                    "★ Reminder auto-scheduled: \"$remTitle\"${if (whenLabel.isNotBlank()) " ($whenLabel)" else ""}"
                } else {
                    "⏰ Reminder: \"$remTitle\"${if (whenLabel.isNotBlank()) " ($whenLabel)" else ""} • Tap to accept"
                }
                val expanded = buildString {
                    append(if (isVipAuto) "VIP reminder scheduled automatically" else "$senderName set a reminder for you")
                    append('\n').append("Reminder: ").append(remTitle)
                    if (whenLabel.isNotBlank()) append("\nWhen: ").append(whenLabel)
                    if (!rem?.note.isNullOrBlank()) append("\nDetails: ").append(rem?.note)
                }
                RichContentDescriptor(
                    categoryBadge = badge,
                    headline = fromHeader,
                    shortPreview = shortLine,
                    expandedPreview = expanded,
                    accentColorArgb = 0xFFF59F00.toInt()
                )
            }

            ChatMessageType.SHARED_LOCATION -> {
                val loc = MeshProtocol.decodeSharedLocation(plainPayloadJson)
                val isLive = loc?.isLive == true
                val placeName = loc?.label?.trim().orEmpty().ifBlank {
                    if (isLive) "Live Location" else "Pinned Location"
                }
                val coords = loc?.let { MeshProtocol.formatCoordinates(it.latitude, it.longitude) }.orEmpty()
                val badge = if (isLive) "${groupPrefix}🔴 Live Location" else "${groupPrefix}📍 Location Marker"
                val shortLine = if (isLive) {
                    "🔴 Sharing Live Location: $placeName${if (coords.isNotBlank()) " ($coords)" else ""}"
                } else {
                    "📍 Location Pin: $placeName${if (coords.isNotBlank()) " ($coords)" else ""}"
                }
                val expanded = buildString {
                    append(if (isLive) "$senderName started sharing live location" else "$senderName shared a location marker")
                    append('\n').append("Place: ").append(placeName)
                    if (coords.isNotBlank()) append("\nCoordinates: ").append(coords)
                    if (!loc?.note.isNullOrBlank()) append("\nNote: ").append(loc?.note)
                }
                RichContentDescriptor(
                    categoryBadge = badge,
                    headline = fromHeader,
                    shortPreview = shortLine,
                    expandedPreview = expanded,
                    accentColorArgb = if (isLive) 0xFFEF4444.toInt() else 0xFF0EA5E9.toInt()
                )
            }

            ChatMessageType.SHARED_TRIP -> {
                val trip = MeshProtocol.decodeTripPlan(plainPayloadJson)
                val title = trip?.tripTitle?.ifBlank { "Group Trip Plan" } ?: "Group Trip Plan"
                val stopCount = trip?.stops?.size ?: 0
                val dist = trip?.let { MeshProtocol.formatDistance(MeshProtocol.totalTripDistanceKm(it.stops)) }.orEmpty()
                val shortLine = "🗺️ Trip Map: \"$title\" ($stopCount stops${if (stopCount >= 2) " • $dist" else ""})"
                val expanded = buildString {
                    append("$senderName shared a Trip Map")
                    append('\n').append("Trip: ").append(title)
                    if (!trip?.tripDateText.isNullOrBlank()) append(" (${trip?.tripDateText})")
                    append("\nStops: ").append(stopCount)
                    if (stopCount >= 2) append(" • Total distance: ").append(dist)
                }
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}🗺️ Trip Map Plan",
                    headline = fromHeader,
                    shortPreview = shortLine,
                    expandedPreview = expanded,
                    accentColorArgb = 0xFF10B981.toInt()
                )
            }

            else -> {
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}💬 New Message",
                    headline = fromHeader,
                    shortPreview = plainBodyText.take(120),
                    expandedPreview = plainBodyText,
                    accentColorArgb = 0xFF3B5BDB.toInt()
                )
            }
        }
    }

    fun describeIncomingMedia(
        senderName: String,
        mediaType: ChatMessageType,
        meta: SharedMediaPayload,
        groupName: String? = null
    ): RichContentDescriptor {
        val fromHeader = if (!groupName.isNullOrBlank()) {
            "$senderName • $groupName"
        } else {
            "From $senderName"
        }
        val groupPrefix = if (!groupName.isNullOrBlank()) "👥 $groupName • " else ""
        val sizeText = MeshProtocol.formatFileSize(meta.fileSizeBytes)
        val cleanName = meta.fileName.ifBlank { "Attachment" }

        return when (mediaType) {
            ChatMessageType.SHARED_IMAGE -> {
                val isGif = meta.isGif
                val kind = if (isGif) "GIF" else "Photo"
                val icon = if (isGif) "🎞️" else "🖼️"
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}$icon Received $kind",
                    headline = fromHeader,
                    shortPreview = "$icon Received $kind • $cleanName ($sizeText)",
                    expandedPreview = "$senderName sent you a $kind ($cleanName • $sizeText). Tap to view.",
                    accentColorArgb = 0xFF0EA5E9.toInt(),
                    previewImagePath = meta.localPath.takeIf { it.isNotBlank() && !isGif }
                )
            }

            ChatMessageType.SHARED_VIDEO -> {
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}🎬 Received Video",
                    headline = fromHeader,
                    shortPreview = "🎬 Received Video • $cleanName ($sizeText)",
                    expandedPreview = "$senderName sent you a Video ($cleanName • $sizeText). Tap to play.",
                    accentColorArgb = 0xFFE64980.toInt()
                )
            }

            ChatMessageType.SHARED_VOICE_NOTE -> {
                val dur = MeshProtocol.formatDuration(meta.durationMs)
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}🎤 Received Voice Note",
                    headline = fromHeader,
                    shortPreview = "🎤 Received Voice Note • $dur",
                    expandedPreview = "$senderName sent you a Voice Note ($dur). Tap to listen.",
                    accentColorArgb = 0xFF10B981.toInt()
                )
            }

            else -> {
                val ext = cleanName.substringAfterLast('.', "").uppercase().take(6)
                val extTag = if (ext.isNotBlank()) "$ext File" else "File"
                RichContentDescriptor(
                    categoryBadge = "${groupPrefix}📎 Received $extTag",
                    headline = fromHeader,
                    shortPreview = "📎 Received $extTag • $cleanName ($sizeText)",
                    expandedPreview = "$senderName sent you a file: $cleanName ($sizeText). Tap to open.",
                    accentColorArgb = 0xFF475569.toInt()
                )
            }
        }
    }

    fun postChatNotification(
        context: Context,
        channelId: String,
        notifId: Int,
        senderName: String,
        descriptor: RichContentDescriptor,
        peerId: String? = null,
        groupId: String? = null
    ) {
        if (!TaskReminderScheduler.canPostNotifications(context)) return

        val lockSettings = (context.applicationContext as? DayPulseApp)?.userPreferences?.settings?.value?.appLock
        val hideContentForPrivacy = lockSettings != null && (
            lockSettings.isAppLockActive ||
                (!peerId.isNullOrBlank() && lockSettings.isChatLocked(peerId))
        )
        val effectiveDescriptor = if (hideContentForPrivacy) {
            RichContentDescriptor(
                categoryBadge = "🔒 Locked Message",
                headline = if (!peerId.isNullOrBlank() && lockSettings?.isChatLocked(peerId) == true) {
                    "Locked Chat"
                } else {
                    "DayPulse"
                },
                shortPreview = "New encrypted message • Unlock to view",
                expandedPreview = "New encrypted message • Unlock DayPulse to view content.",
                accentColorArgb = descriptor.accentColorArgb,
                previewImagePath = null
            )
        } else {
            descriptor
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_INITIAL_TAB, MainActivity.TAB_CHAT)
            if (!groupId.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_GROUP_ID, groupId)
            } else if (!peerId.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_PEER_ID, peerId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val avatarBitmap = createInitialsAvatar(
            name = if (hideContentForPrivacy) "DP" else senderName,
            accentColor = effectiveDescriptor.accentColorArgb,
            isGroup = !hideContentForPrivacy && !groupId.isNullOrBlank()
        )
        val photoPreview = effectiveDescriptor.previewImagePath?.let { decodeThumbnailSafe(it) }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notif_daypulse)
            .setLargeIcon(avatarBitmap)
            .setColor(effectiveDescriptor.accentColorArgb)
            .setColorized(false)
            .setSubText(effectiveDescriptor.categoryBadge)
            .setContentTitle(effectiveDescriptor.headline)
            .setContentText(effectiveDescriptor.shortPreview)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (photoPreview != null) {
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(photoPreview)
                    .bigLargeIcon(avatarBitmap)
                    .setBigContentTitle(effectiveDescriptor.headline)
                    .setSummaryText(effectiveDescriptor.shortPreview)
            )
        } else {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(effectiveDescriptor.headline)
                    .setSummaryText(effectiveDescriptor.categoryBadge)
                    .bigText(effectiveDescriptor.expandedPreview)
            )
        }

        val tag = when {
            !groupId.isNullOrBlank() -> groupNotificationTag(groupId)
            !peerId.isNullOrBlank() -> peerNotificationTag(peerId)
            else -> "${CHAT_TAG_PREFIX}misc"
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(tag, notifId, builder.build())
        }
    }

    fun createInitialsAvatar(name: String, accentColor: Int, isGroup: Boolean = false): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val secondary = blendWithWhite(accentColor, 0.22f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                accentColor, secondary, Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)

        // Subtle inner ring for funky polish
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = 0x44FFFFFF
        }
        canvas.drawCircle(size / 2f, size / 2f, (size / 2f) - 4f, ringPaint)

        val label = extractInitials(name, isGroup)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = if (label.length >= 2) 48f else 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val bounds = Rect()
        textPaint.getTextBounds(label, 0, label.length, bounds)
        val y = (size / 2f) + (bounds.height() / 2f) - bounds.bottom
        canvas.drawText(label, size / 2f, y, textPaint)
        return bmp
    }

    private fun extractInitials(raw: String, isGroup: Boolean): String {
        val parts = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val initials = when {
            parts.isEmpty() -> if (isGroup) "GR" else "DP"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
        return initials
    }

    private fun blendWithWhite(argb: Int, ratio: Float): Int {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val nr = (r + ((255 - r) * ratio)).toInt().coerceIn(0, 255)
        val ng = (g + ((255 - g) * ratio)).toInt().coerceIn(0, 255)
        val nb = (b + ((255 - b) * ratio)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
    }

    private fun formatShortDate(epochDay: Long): String = runCatching {
        LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
    }.getOrDefault("")

    private fun formatTimeMinutes(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        val h24 = clamped / 60
        val min = clamped % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.getDefault(), "%d:%02d %s", h12, min, amPm)
    }

    private fun decodeThumbnailSafe(path: String): Bitmap? = runCatching {
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return@runCatching null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
        var sample = 1
        val maxDim = maxOf(opts.outWidth, opts.outHeight)
        while (maxDim / sample > 720) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(path, decodeOpts)
    }.getOrNull()
}
