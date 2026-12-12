package com.daypulse.app.data.model

import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.domain.TaskScheduleEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class FriendStatus {
    PENDING_OUTGOING,
    PENDING_INCOMING,
    ACCEPTED,
    BLOCKED
}

enum class VipStatus {
    NONE,
    PENDING_OUTGOING,
    PENDING_INCOMING,
    VIP
}

enum class MessageDirection {
    OUTGOING,
    INCOMING
}

enum class ChatMessageType {
    TEXT,
    SHARED_TASK,
    SHARED_NOTE,
    FRIEND_REMINDER,
    SHARED_IMAGE,
    SHARED_VIDEO,
    SHARED_FILE,
    SHARED_VOICE_NOTE,
    SHARED_LOCATION,
    SHARED_TRIP
}

enum class DeliveryStatus {
    PENDING,
    SENT,
    DELIVERED,
    READ,
    FAILED
}

enum class MessageActionState {
    NONE,
    ACCEPTED,
    DECLINED,
    AUTO_ADDED
}

enum class MeshTransportType(val label: String) {
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth"),
    WIFI_AND_BLUETOOTH("Wi-Fi & Bluetooth"),
    CLOUD_RELAY("PC Cloud"),
    OFFLINE("Offline")
}

data class NearbyPeer(
    val peerId: String,
    val handle: String,
    val displayName: String,
    val transport: MeshTransportType,
    val host: String? = null,
    val port: Int? = null,
    val bluetoothAddress: String? = null,
    val bluetoothIsBle: Boolean = false,
    val discoveredAtEpochMs: Long = System.currentTimeMillis()
)

data class SharedTaskPayload(
    val title: String,
    val description: String,
    val taskType: TaskType,
    val label: String,
    val scheduledDateEpochDay: Long,
    val startTimeMinutes: Int,
    val endTimeMinutes: Int,
    val repeatType: RepeatType,
    val repeatDaysMask: Int,
    val accentColorIndex: Int,
    val reminderTimesCsv: String
) {
    companion object {
        fun fromEntity(task: TaskEntity): SharedTaskPayload = SharedTaskPayload(
            title = task.title,
            description = task.description,
            taskType = task.taskType,
            label = task.normalizedLabel,
            scheduledDateEpochDay = task.scheduledDateEpochDay,
            startTimeMinutes = task.startTimeMinutes,
            endTimeMinutes = task.endTimeMinutes,
            repeatType = task.repeatType,
            repeatDaysMask = task.repeatDaysMask,
            accentColorIndex = task.accentColorIndex,
            reminderTimesCsv = task.reminderTimesCsv
        )
    }
}

data class SharedNotePayload(
    val title: String,
    val contentText: String,
    val spansJson: String,
    val label: String,
    val accentColorIndex: Int
) {
    companion object {
        fun fromEntity(note: NoteEntity): SharedNotePayload = SharedNotePayload(
            title = note.title,
            contentText = note.contentText,
            spansJson = note.spansJson,
            label = note.normalizedLabel,
            accentColorIndex = note.accentColorIndex
        )
    }
}

data class FriendReminderPayload(
    val title: String,
    val note: String,
    val dateEpochDay: Long,
    val reminderTimeMinutes: Int,
    val label: String,
    val repeatType: RepeatType
)

data class SharedMediaPayload(
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val localPath: String = "",
    val thumbnailPath: String = "",
    val durationMs: Long = 0L,
    val caption: String = ""
) {
    val isGif: Boolean
        get() = mimeType.equals("image/gif", ignoreCase = true) ||
            fileName.endsWith(".gif", ignoreCase = true)

    val isWebp: Boolean
        get() = mimeType.equals("image/webp", ignoreCase = true) ||
            fileName.endsWith(".webp", ignoreCase = true)

    val isAnimatedCapable: Boolean
        get() = isGif || isWebp

    val isSticker: Boolean
        get() = caption.equals("STICKER", ignoreCase = true) ||
            fileName.startsWith("sticker_", ignoreCase = true) ||
            isWebp
}

data class CallSignalPayload(
    val callId: String,
    val udpAudioPort: Int = 0,
    val transport: String = "WIFI",
    val isVideo: Boolean = false,
    val tcpVideoPort: Int = 0,
    val btL2capPsm: Int = 0
)

data class VipWallpaperSyncPayload(
    val presetId: String,
    val imageBase64: String = ""
)

data class GroupMember(
    val peerId: String,
    val handle: String,
    val displayName: String,
    val publicKeyBase64: String = ""
)

data class GroupMetaPayload(
    val groupId: String,
    val name: String,
    val creatorId: String,
    val members: List<GroupMember>,
    val action: String = "CREATE"
)

data class GroupMessageInnerPayload(
    val groupId: String,
    val groupName: String,
    val bodyText: String,
    val payloadJson: String = "",
    val membersJson: String = ""
)

enum class CallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    ENDED
}

data class ActiveCallState(
    val callId: String = "",
    val peerId: String = "",
    val peerName: String = "",
    val peerHandle: String = "",
    val phase: CallPhase = CallPhase.IDLE,
    val isVideoCall: Boolean = false,
    val transportLabel: String = "Wi-Fi",
    val isEncrypted: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val audioRouteLabel: String = "Earpiece",
    val isCameraEnabled: Boolean = true,
    val isFrontCamera: Boolean = true,
    val isScreenSharing: Boolean = false,
    val remoteCameraActive: Boolean = false,
    val remoteScreenSharing: Boolean = false,
    val remoteVideoWidth: Int = 480,
    val remoteVideoHeight: Int = 640,
    val remoteVideoRotation: Int = 0,
    val remoteVideoMirrored: Boolean = false,
    val connectedAtEpochMs: Long = 0L,
    val statusNote: String = ""
) {
    val isVisible: Boolean
        get() = phase != CallPhase.IDLE
}

data class ChatEditPayload(
    val targetMessageId: String,
    val newBodyText: String,
    val editedAtEpochMs: Long,
    val groupId: String = ""
)

data class SharedLocationPayload(
    val latitude: Double,
    val longitude: Double,
    val label: String = "",
    val note: String = "",
    val isLive: Boolean = false,
    val expiresAtEpochMs: Long = 0L,
    val lastUpdatedEpochMs: Long = System.currentTimeMillis(),
    val isStopped: Boolean = false
) {
    fun isCurrentlyLive(nowMs: Long = System.currentTimeMillis()): Boolean =
        isLive && !isStopped && expiresAtEpochMs > nowMs
}

data class LiveLocationUpdatePayload(
    val targetMessageId: String,
    val latitude: Double,
    val longitude: Double,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val isStopped: Boolean = false,
    val groupId: String = ""
)

data class TripStopNote(
    val id: String,
    val authorName: String,
    val text: String,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class TripStopLink(
    val id: String,
    val title: String,
    val url: String,
    val addedByName: String = ""
)

data class TripStopMedia(
    val id: String,
    val caption: String = "",
    val mimeType: String = "image/jpeg",
    val localPath: String = "",
    val previewBase64: String = "",
    val addedByName: String = "",
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class TripStop(
    val id: String,
    val name: String,
    val category: String = "Stop",
    val latitude: Double,
    val longitude: Double,
    val address: String = "",
    val note: String = "",
    val timeText: String = "",
    val addedByName: String = "",
    val lastEditedByName: String = "",
    val updatedAtEpochMs: Long = 0L,
    val notes: List<TripStopNote> = emptyList(),
    val links: List<TripStopLink> = emptyList(),
    val media: List<TripStopMedia> = emptyList()
)

data class TripPlanPayload(
    val groupId: String,
    val tripTitle: String,
    val tripDateText: String = "",
    val tripNotes: String = "",
    val stops: List<TripStop> = emptyList(),
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val updatedByName: String = ""
)

data class ActiveLiveLocationShare(
    val messageId: String,
    val targetId: String,
    val isGroup: Boolean,
    val label: String,
    val startedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val lastLat: Double,
    val lastLng: Double,
    val lastUpdatedEpochMs: Long
)

enum class MeshEnvelopeType {
    HELLO,
    FRIEND_REQUEST,
    FRIEND_ACCEPT,
    FRIEND_DECLINE,
    VIP_REQUEST,
    VIP_ACCEPT,
    VIP_DECLINE,
    VIP_REVOKE,
    VIP_WALLPAPER_SYNC,
    VIP_WALLPAPER_SYNC_PREF,
    GROUP_META,
    GROUP_MESSAGE,
    GROUP_MESSAGE_EDIT,
    GROUP_MEDIA_TRANSFER,
    GROUP_TRIP_UPDATE,
    CHAT_MESSAGE,
    CHAT_EDIT,
    LIVE_LOCATION_UPDATE,
    MEDIA_TRANSFER,
    CALL_OFFER,
    CALL_ACCEPT,
    CALL_DECLINE,
    CALL_END,
    CALL_BUSY,
    DELIVERY_RECEIPT,
    READ_RECEIPT,
    PRIVACY_PREF,
    ACK
}

data class MeshEnvelope(
    val envelopeType: MeshEnvelopeType,
    val messageId: String,
    val senderId: String,
    val senderHandle: String,
    val senderName: String,
    val targetPeerId: String = "",
    val chatType: ChatMessageType = ChatMessageType.TEXT,
    val bodyText: String = "",
    val payloadJson: String = "",
    val senderPort: Int = 0,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val senderPublicKey: String = "",
    val isEncrypted: Boolean = false
)

/**
 * Zero-dependency pure-Kotlin JSON codec for DayPulse P2P Wi-Fi & Bluetooth envelopes and payloads.
 * Runs identically on Android runtime and pure JVM unit tests with zero reflection or R8 fragility.
 */
object MeshProtocol {

    /**
     * Outgoing chat text messages remain editable for 5 full minutes (exceeding the 3-minute minimum).
     */
    const val MESSAGE_EDIT_WINDOW_MS: Long = 5 * 60 * 1000L

    fun canEditMessage(
        direction: MessageDirection,
        messageType: ChatMessageType,
        createdAtEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (direction != MessageDirection.OUTGOING || messageType != ChatMessageType.TEXT) return false
        val ageMs = nowEpochMs - createdAtEpochMs
        return ageMs <= MESSAGE_EDIT_WINDOW_MS && ageMs >= -60_000L
    }

    fun remainingEditMs(
        createdAtEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Long {
        val elapsed = (nowEpochMs - createdAtEpochMs).coerceAtLeast(0L)
        return (MESSAGE_EDIT_WINDOW_MS - elapsed).coerceAtLeast(0L)
    }

    fun formatRemainingEditTime(remainingMs: Long): String {
        val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return if (mins > 0L) "${mins}m ${secs}s" else "${secs}s"
    }

    fun encodeChatEdit(p: ChatEditPayload): String = buildJsonObject(
        "tmid" to jsonStr(p.targetMessageId),
        "nb" to jsonStr(p.newBodyText),
        "ea" to p.editedAtEpochMs.toString(),
        "gid" to jsonStr(p.groupId)
    )

    fun decodeChatEdit(raw: String): ChatEditPayload? {
        val m = parseFlatJsonObject(raw) ?: return null
        val tmid = m["tmid"]?.takeIf { it.isNotBlank() } ?: return null
        val nb = m["nb"] ?: return null
        return ChatEditPayload(
            targetMessageId = tmid,
            newBodyText = nb,
            editedAtEpochMs = m["ea"]?.toLongOrNull() ?: System.currentTimeMillis(),
            groupId = m["gid"].orEmpty()
        )
    }

    fun encodeSharedLocation(p: SharedLocationPayload): String = buildJsonObject(
        "lat" to p.latitude.toString(),
        "lng" to p.longitude.toString(),
        "lb" to jsonStr(p.label),
        "nt" to jsonStr(p.note),
        "lv" to if (p.isLive) "1" else "0",
        "ex" to p.expiresAtEpochMs.toString(),
        "lu" to p.lastUpdatedEpochMs.toString(),
        "st" to if (p.isStopped) "1" else "0"
    )

    fun decodeSharedLocation(raw: String): SharedLocationPayload? {
        val m = parseFlatJsonObject(raw) ?: return null
        val lat = m["lat"]?.toDoubleOrNull() ?: return null
        val lng = m["lng"]?.toDoubleOrNull() ?: return null
        return SharedLocationPayload(
            latitude = lat,
            longitude = lng,
            label = m["lb"].orEmpty(),
            note = m["nt"].orEmpty(),
            isLive = m["lv"] == "1",
            expiresAtEpochMs = m["ex"]?.toLongOrNull() ?: 0L,
            lastUpdatedEpochMs = m["lu"]?.toLongOrNull() ?: System.currentTimeMillis(),
            isStopped = m["st"] == "1"
        )
    }

    fun encodeLiveLocationUpdate(p: LiveLocationUpdatePayload): String = buildJsonObject(
        "tmid" to jsonStr(p.targetMessageId),
        "lat" to p.latitude.toString(),
        "lng" to p.longitude.toString(),
        "ua" to p.updatedAtEpochMs.toString(),
        "st" to if (p.isStopped) "1" else "0",
        "gid" to jsonStr(p.groupId)
    )

    fun decodeLiveLocationUpdate(raw: String): LiveLocationUpdatePayload? {
        val m = parseFlatJsonObject(raw) ?: return null
        val tmid = m["tmid"]?.takeIf { it.isNotBlank() } ?: return null
        val lat = m["lat"]?.toDoubleOrNull() ?: return null
        val lng = m["lng"]?.toDoubleOrNull() ?: return null
        return LiveLocationUpdatePayload(
            targetMessageId = tmid,
            latitude = lat,
            longitude = lng,
            updatedAtEpochMs = m["ua"]?.toLongOrNull() ?: System.currentTimeMillis(),
            isStopped = m["st"] == "1",
            groupId = m["gid"].orEmpty()
        )
    }

    fun normalizeExternalUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("geo:", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun splitJsonArrayObjects(raw: String): List<Map<String, String>> {
        val s = raw.trim()
        if (s.length < 2 || s.first() != '[' || s.last() != ']') return emptyList()
        val result = mutableListOf<Map<String, String>>()
        var i = 1
        val end = s.length - 1
        while (i < end) {
            while (i < end && (s[i].isWhitespace() || s[i] == ',')) i++
            if (i >= end || s[i] != '{') break
            val start = i
            var depth = 0
            var inString = false
            var escaped = false
            while (i < end) {
                val c = s[i++]
                if (inString) {
                    if (escaped) escaped = false
                    else if (c == '\\') escaped = true
                    else if (c == '"') inString = false
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) break
                        }
                    }
                }
            }
            parseFlatJsonObject(s.substring(start, i))?.let { result += it }
        }
        return result
    }

    fun encodeTripStopNotes(notes: List<TripStopNote>): String = buildString {
        append('[')
        notes.forEachIndexed { idx, n ->
            if (idx > 0) append(',')
            append(
                buildJsonObject(
                    "id" to jsonStr(n.id),
                    "au" to jsonStr(n.authorName),
                    "tx" to jsonStr(n.text),
                    "ts" to n.createdAtEpochMs.toString()
                )
            )
        }
        append(']')
    }

    fun decodeTripStopNotes(raw: String): List<TripStopNote> =
        splitJsonArrayObjects(raw).mapNotNull { m ->
            val id = m["id"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val text = m["tx"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TripStopNote(
                id = id,
                authorName = m["au"].orEmpty().ifBlank { "Member" },
                text = text,
                createdAtEpochMs = m["ts"]?.toLongOrNull() ?: 0L
            )
        }

    fun encodeTripStopLinks(links: List<TripStopLink>): String = buildString {
        append('[')
        links.forEachIndexed { idx, l ->
            if (idx > 0) append(',')
            append(
                buildJsonObject(
                    "id" to jsonStr(l.id),
                    "ti" to jsonStr(l.title),
                    "u" to jsonStr(l.url),
                    "by" to jsonStr(l.addedByName)
                )
            )
        }
        append(']')
    }

    fun decodeTripStopLinks(raw: String): List<TripStopLink> =
        splitJsonArrayObjects(raw).mapNotNull { m ->
            val id = m["id"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val url = m["u"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TripStopLink(
                id = id,
                title = m["ti"].orEmpty().ifBlank { url.removePrefix("https://").removePrefix("http://").take(32) },
                url = url,
                addedByName = m["by"].orEmpty()
            )
        }

    fun encodeTripStopMedia(media: List<TripStopMedia>): String = buildString {
        append('[')
        media.forEachIndexed { idx, item ->
            if (idx > 0) append(',')
            append(
                buildJsonObject(
                    "id" to jsonStr(item.id),
                    "cp" to jsonStr(item.caption),
                    "mt" to jsonStr(item.mimeType),
                    "lp" to jsonStr(item.localPath),
                    "pb" to jsonStr(item.previewBase64),
                    "by" to jsonStr(item.addedByName),
                    "ts" to item.createdAtEpochMs.toString()
                )
            )
        }
        append(']')
    }

    fun decodeTripStopMedia(raw: String): List<TripStopMedia> =
        splitJsonArrayObjects(raw).mapNotNull { m ->
            val id = m["id"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TripStopMedia(
                id = id,
                caption = m["cp"].orEmpty(),
                mimeType = m["mt"].orEmpty().ifBlank { "image/jpeg" },
                localPath = m["lp"].orEmpty(),
                previewBase64 = m["pb"].orEmpty(),
                addedByName = m["by"].orEmpty(),
                createdAtEpochMs = m["ts"]?.toLongOrNull() ?: 0L
            )
        }

    fun encodeTripStops(stops: List<TripStop>): String = buildString {
        append('[')
        stops.forEachIndexed { idx, s ->
            if (idx > 0) append(',')
            append(
                buildJsonObject(
                    "id" to jsonStr(s.id),
                    "n" to jsonStr(s.name),
                    "c" to jsonStr(s.category),
                    "lat" to s.latitude.toString(),
                    "lng" to s.longitude.toString(),
                    "addr" to jsonStr(s.address),
                    "nt" to jsonStr(s.note),
                    "tm" to jsonStr(s.timeText),
                    "by" to jsonStr(s.addedByName),
                    "eb" to jsonStr(s.lastEditedByName),
                    "ua" to s.updatedAtEpochMs.toString(),
                    "ns" to jsonStr(encodeTripStopNotes(s.notes)),
                    "lk" to jsonStr(encodeTripStopLinks(s.links)),
                    "md" to jsonStr(encodeTripStopMedia(s.media))
                )
            )
        }
        append(']')
    }

    fun decodeTripStops(raw: String): List<TripStop> =
        splitJsonArrayObjects(raw).mapNotNull { map ->
            val id = map["id"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val lat = map["lat"]?.toDoubleOrNull() ?: return@mapNotNull null
            val lng = map["lng"]?.toDoubleOrNull() ?: return@mapNotNull null
            TripStop(
                id = id,
                name = map["n"].orEmpty().ifBlank { "Trip Stop" },
                category = map["c"].orEmpty().ifBlank { "Stop" },
                latitude = lat,
                longitude = lng,
                address = map["addr"].orEmpty(),
                note = map["nt"].orEmpty(),
                timeText = map["tm"].orEmpty(),
                addedByName = map["by"].orEmpty(),
                lastEditedByName = map["eb"].orEmpty(),
                updatedAtEpochMs = map["ua"]?.toLongOrNull() ?: 0L,
                notes = decodeTripStopNotes(map["ns"].orEmpty()),
                links = decodeTripStopLinks(map["lk"].orEmpty()),
                media = decodeTripStopMedia(map["md"].orEmpty())
            )
        }

    fun encodeTripPlan(p: TripPlanPayload): String = buildJsonObject(
        "gid" to jsonStr(p.groupId),
        "tt" to jsonStr(p.tripTitle),
        "dt" to jsonStr(p.tripDateText),
        "tn" to jsonStr(p.tripNotes),
        "st" to jsonStr(encodeTripStops(p.stops)),
        "ua" to p.updatedAtEpochMs.toString(),
        "by" to jsonStr(p.updatedByName)
    )

    fun decodeTripPlan(raw: String): TripPlanPayload? {
        if (raw.isBlank()) return null
        val m = parseFlatJsonObject(raw) ?: return null
        val gid = m["gid"]?.takeIf { it.isNotBlank() } ?: return null
        return TripPlanPayload(
            groupId = gid,
            tripTitle = m["tt"].orEmpty().ifBlank { "Group Trip" },
            tripDateText = m["dt"].orEmpty(),
            tripNotes = m["tn"].orEmpty(),
            stops = decodeTripStops(m["st"].orEmpty()),
            updatedAtEpochMs = m["ua"]?.toLongOrNull() ?: System.currentTimeMillis(),
            updatedByName = m["by"].orEmpty()
        )
    }

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = kotlin.math.sin(dLat / 2.0) * kotlin.math.sin(dLat / 2.0) +
            kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
            kotlin.math.sin(dLng / 2.0) * kotlin.math.sin(dLng / 2.0)
        return 2.0 * r * kotlin.math.asin(kotlin.math.sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun totalTripDistanceKm(stops: List<TripStop>): Double {
        if (stops.size < 2) return 0.0
        var sum = 0.0
        for (idx in 0 until stops.lastIndex) {
            sum += haversineKm(stops[idx].latitude, stops[idx].longitude, stops[idx + 1].latitude, stops[idx + 1].longitude)
        }
        return sum
    }

    fun formatCoordinates(lat: Double, lng: Double): String {
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lng >= 0) "E" else "W"
        return String.format(java.util.Locale.US, "%.5f° %s, %.5f° %s", kotlin.math.abs(lat), ns, kotlin.math.abs(lng), ew)
    }

    fun formatDistance(km: Double): String {
        val miles = km * 0.621371
        return if (km < 1.0) {
            "${(km * 1000).toInt()} m"
        } else {
            String.format(java.util.Locale.US, "%.1f km (%.1f mi)", km, miles)
        }
    }

    fun encodeEnvelope(e: MeshEnvelope): String = buildJsonObject(
        "et" to jsonStr(e.envelopeType.name),
        "mid" to jsonStr(e.messageId),
        "sid" to jsonStr(e.senderId),
        "sh" to jsonStr(e.senderHandle),
        "sn" to jsonStr(e.senderName),
        "tid" to jsonStr(e.targetPeerId),
        "ct" to jsonStr(e.chatType.name),
        "b" to jsonStr(e.bodyText),
        "p" to jsonStr(e.payloadJson),
        "sp" to e.senderPort.toString(),
        "ts" to e.timestampEpochMs.toString(),
        "pk" to jsonStr(e.senderPublicKey),
        "enc" to if (e.isEncrypted) "1" else "0"
    )

    fun decodeEnvelope(raw: String): MeshEnvelope? {
        val map = parseFlatJsonObject(raw) ?: return null
        val typeName = map["et"] ?: return null
        val envelopeType = runCatching { MeshEnvelopeType.valueOf(typeName) }.getOrNull() ?: return null
        val senderId = map["sid"]?.takeIf { it.isNotBlank() } ?: return null
        val chatType = map["ct"]?.let { runCatching { ChatMessageType.valueOf(it) }.getOrNull() }
            ?: ChatMessageType.TEXT
        return MeshEnvelope(
            envelopeType = envelopeType,
            messageId = map["mid"].orEmpty(),
            senderId = senderId,
            senderHandle = map["sh"].orEmpty(),
            senderName = map["sn"].orEmpty(),
            targetPeerId = map["tid"].orEmpty(),
            chatType = chatType,
            bodyText = map["b"].orEmpty(),
            payloadJson = map["p"].orEmpty(),
            senderPort = map["sp"]?.toIntOrNull() ?: 0,
            timestampEpochMs = map["ts"]?.toLongOrNull() ?: System.currentTimeMillis(),
            senderPublicKey = map["pk"].orEmpty(),
            isEncrypted = map["enc"] == "1" || map["enc"].equals("true", ignoreCase = true)
        )
    }

    fun encodeInnerChatPayload(bodyText: String, payloadJson: String): String = buildJsonObject(
        "b" to jsonStr(bodyText),
        "p" to jsonStr(payloadJson)
    )

    fun decodeInnerChatPayload(raw: String): Pair<String, String>? {
        val map = parseFlatJsonObject(raw) ?: return null
        if (!map.containsKey("b") && !map.containsKey("p")) return null
        return map["b"].orEmpty() to map["p"].orEmpty()
    }

    fun encodeSharedTask(p: SharedTaskPayload): String = buildJsonObject(
        "t" to jsonStr(p.title),
        "d" to jsonStr(p.description),
        "tt" to jsonStr(p.taskType.name),
        "l" to jsonStr(p.label),
        "sd" to p.scheduledDateEpochDay.toString(),
        "sm" to p.startTimeMinutes.toString(),
        "em" to p.endTimeMinutes.toString(),
        "rt" to jsonStr(p.repeatType.name),
        "rm" to p.repeatDaysMask.toString(),
        "ci" to p.accentColorIndex.toString(),
        "rc" to jsonStr(p.reminderTimesCsv)
    )

    fun decodeSharedTask(raw: String): SharedTaskPayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        val title = map["t"] ?: return null
        return SharedTaskPayload(
            title = title,
            description = map["d"].orEmpty(),
            taskType = map["tt"]?.let { runCatching { TaskType.valueOf(it) }.getOrNull() } ?: TaskType.SIMPLE,
            label = map["l"].orEmpty().ifBlank { "General" },
            scheduledDateEpochDay = map["sd"]?.toLongOrNull() ?: LocalDate.now().toEpochDay(),
            startTimeMinutes = map["sm"]?.toIntOrNull() ?: (9 * 60),
            endTimeMinutes = map["em"]?.toIntOrNull() ?: (10 * 60),
            repeatType = map["rt"]?.let { runCatching { RepeatType.valueOf(it) }.getOrNull() } ?: RepeatType.NONE,
            repeatDaysMask = map["rm"]?.toIntOrNull() ?: 0,
            accentColorIndex = map["ci"]?.toIntOrNull() ?: 0,
            reminderTimesCsv = map["rc"].orEmpty()
        )
    }

    fun encodeSharedNote(p: SharedNotePayload): String = buildJsonObject(
        "t" to jsonStr(p.title),
        "c" to jsonStr(p.contentText),
        "s" to jsonStr(p.spansJson),
        "l" to jsonStr(p.label),
        "ci" to p.accentColorIndex.toString()
    )

    fun decodeSharedNote(raw: String): SharedNotePayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        val title = map["t"] ?: return null
        return SharedNotePayload(
            title = title,
            contentText = map["c"].orEmpty(),
            spansJson = map["s"].orEmpty().ifBlank { "[]" },
            label = map["l"].orEmpty().ifBlank { "General" },
            accentColorIndex = map["ci"]?.toIntOrNull() ?: 0
        )
    }

    fun encodeFriendReminder(p: FriendReminderPayload): String = buildJsonObject(
        "t" to jsonStr(p.title),
        "n" to jsonStr(p.note),
        "d" to p.dateEpochDay.toString(),
        "tm" to p.reminderTimeMinutes.toString(),
        "l" to jsonStr(p.label),
        "rt" to jsonStr(p.repeatType.name)
    )

    fun decodeFriendReminder(raw: String): FriendReminderPayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        val title = map["t"] ?: return null
        return FriendReminderPayload(
            title = title,
            note = map["n"].orEmpty(),
            dateEpochDay = map["d"]?.toLongOrNull() ?: LocalDate.now().toEpochDay(),
            reminderTimeMinutes = map["tm"]?.toIntOrNull() ?: (9 * 60),
            label = map["l"].orEmpty().ifBlank { "Personal" },
            repeatType = map["rt"]?.let { runCatching { RepeatType.valueOf(it) }.getOrNull() } ?: RepeatType.NONE
        )
    }

    fun encodeSharedMedia(p: SharedMediaPayload): String = buildJsonObject(
        "fn" to jsonStr(p.fileName),
        "mt" to jsonStr(p.mimeType),
        "sz" to p.fileSizeBytes.toString(),
        "lp" to jsonStr(p.localPath),
        "tp" to jsonStr(p.thumbnailPath),
        "dur" to p.durationMs.toString(),
        "cap" to jsonStr(p.caption)
    )

    fun decodeSharedMedia(raw: String): SharedMediaPayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        val fileName = map["fn"]?.takeIf { it.isNotBlank() } ?: return null
        return SharedMediaPayload(
            fileName = fileName,
            mimeType = map["mt"].orEmpty().ifBlank { "application/octet-stream" },
            fileSizeBytes = map["sz"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            localPath = map["lp"].orEmpty(),
            thumbnailPath = map["tp"].orEmpty(),
            durationMs = map["dur"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            caption = map["cap"].orEmpty()
        )
    }

    fun encodeCallSignal(p: CallSignalPayload): String = buildJsonObject(
        "cid" to jsonStr(p.callId),
        "up" to p.udpAudioPort.toString(),
        "tr" to jsonStr(p.transport),
        "vid" to if (p.isVideo) "1" else "0",
        "vp" to p.tcpVideoPort.toString(),
        "psm" to p.btL2capPsm.toString()
    )

    fun decodeCallSignal(raw: String): CallSignalPayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        val callId = map["cid"]?.takeIf { it.isNotBlank() } ?: return null
        return CallSignalPayload(
            callId = callId,
            udpAudioPort = map["up"]?.toIntOrNull() ?: 0,
            transport = map["tr"].orEmpty().ifBlank { "WIFI" },
            isVideo = map["vid"] == "1" || map["vid"].equals("true", ignoreCase = true),
            tcpVideoPort = map["vp"]?.toIntOrNull() ?: 0,
            btL2capPsm = map["psm"]?.toIntOrNull() ?: 0
        )
    }

    fun encodeVipWallpaperSync(p: VipWallpaperSyncPayload): String = buildJsonObject(
        "wp" to jsonStr(p.presetId),
        "img" to jsonStr(p.imageBase64)
    )

    fun decodeVipWallpaperSync(raw: String): VipWallpaperSyncPayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        if (!map.containsKey("wp") && !map.containsKey("img")) return null
        return VipWallpaperSyncPayload(
            presetId = map["wp"].orEmpty(),
            imageBase64 = map["img"].orEmpty()
        )
    }

    fun encodeGroupMembers(members: List<GroupMember>): String = buildString {
        append('[')
        members.forEachIndexed { idx, m ->
            if (idx > 0) append(',')
            append(
                buildJsonObject(
                    "id" to jsonStr(m.peerId),
                    "h" to jsonStr(m.handle),
                    "n" to jsonStr(m.displayName),
                    "pk" to jsonStr(m.publicKeyBase64)
                )
            )
        }
        append(']')
    }

    fun decodeGroupMembers(raw: String): List<GroupMember> {
        val s = raw.trim()
        if (s.length < 2 || s.first() != '[' || s.last() != ']') return emptyList()
        val result = mutableListOf<GroupMember>()
        var i = 1
        val end = s.length - 1
        while (i < end) {
            while (i < end && (s[i].isWhitespace() || s[i] == ',')) i++
            if (i >= end || s[i] != '{') break
            val start = i
            var depth = 0
            var inString = false
            var escaped = false
            while (i < end) {
                val c = s[i++]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (c == '\\') {
                        escaped = true
                    } else if (c == '"') {
                        inString = false
                    }
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) break
                        }
                    }
                }
            }
            val objStr = s.substring(start, i)
            val map = parseFlatJsonObject(objStr) ?: continue
            val peerId = map["id"]?.takeIf { it.isNotBlank() } ?: continue
            result.add(
                GroupMember(
                    peerId = peerId,
                    handle = map["h"].orEmpty(),
                    displayName = map["n"].orEmpty().ifBlank { map["h"].orEmpty().removePrefix("@").ifBlank { "Member" } },
                    publicKeyBase64 = map["pk"].orEmpty()
                )
            )
        }
        return result
    }

    fun encodeGroupMeta(p: GroupMetaPayload): String = buildJsonObject(
        "gid" to jsonStr(p.groupId),
        "gn" to jsonStr(p.name),
        "cid" to jsonStr(p.creatorId),
        "m" to jsonStr(encodeGroupMembers(p.members)),
        "act" to jsonStr(p.action)
    )

    fun decodeGroupMeta(raw: String): GroupMetaPayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        val gid = map["gid"]?.takeIf { it.isNotBlank() } ?: return null
        return GroupMetaPayload(
            groupId = gid,
            name = map["gn"].orEmpty().ifBlank { "Group Chat" },
            creatorId = map["cid"].orEmpty(),
            members = decodeGroupMembers(map["m"].orEmpty()),
            action = map["act"].orEmpty().ifBlank { "CREATE" }
        )
    }

    fun encodeGroupMessageInner(p: GroupMessageInnerPayload): String = buildJsonObject(
        "gid" to jsonStr(p.groupId),
        "gn" to jsonStr(p.groupName),
        "b" to jsonStr(p.bodyText),
        "p" to jsonStr(p.payloadJson),
        "m" to jsonStr(p.membersJson)
    )

    fun decodeGroupMessageInner(raw: String): GroupMessageInnerPayload? {
        val map = parseFlatJsonObject(raw) ?: return null
        val gid = map["gid"]?.takeIf { it.isNotBlank() } ?: return null
        return GroupMessageInnerPayload(
            groupId = gid,
            groupName = map["gn"].orEmpty().ifBlank { "Group Chat" },
            bodyText = map["b"].orEmpty(),
            payloadJson = map["p"].orEmpty(),
            membersJson = map["m"].orEmpty()
        )
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(java.util.Locale.US, "%.2f GB", gb)
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun normalizeHandle(raw: String): String {
        val stripped = raw.trim().removePrefix("@")
            .lowercase()
            .filter { it.isLetterOrDigit() || it == '_' || it == '.' }
            .take(24)
        return if (stripped.isEmpty()) "" else "@$stripped"
    }

    fun summarizeReminder(p: FriendReminderPayload): String {
        val time = TaskScheduleEngine.formatTime(p.reminderTimeMinutes)
        val date = LocalDate.ofEpochDay(p.dateEpochDay)
        val repeat = TaskScheduleEngine.formatRepeatBadge(p.repeatType, 0)
        return "$time • $date • $repeat"
    }

    private fun buildJsonObject(vararg entries: Pair<String, String>): String = buildString {
        append('{')
        entries.forEachIndexed { idx, (k, v) ->
            if (idx > 0) append(',')
            append(jsonStr(k))
            append(':')
            append(v)
        }
        append('}')
    }

    private fun jsonStr(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append(String.format("\\u%04x", ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }

    private fun parseFlatJsonObject(raw: String): Map<String, String>? {
        val s = raw.trim()
        if (s.length < 2 || s.first() != '{' || s.last() != '}') return null
        val result = mutableMapOf<String, String>()
        var i = 1
        val end = s.length - 1

        fun skipWs() {
            while (i < end && s[i].isWhitespace()) i++
        }

        fun readQuotedString(): String? {
            if (i >= end || s[i] != '"') return null
            i++ // skip opening quote
            val sb = StringBuilder()
            while (i < end) {
                val c = s[i++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    if (i >= end) return null
                    when (val esc = s[i++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 > end) return null
                            val hex = s.substring(i, i + 4)
                            sb.append(hex.toInt(16).toChar())
                            i += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return null
        }

        fun readPrimitive(): String? {
            val start = i
            while (i < end && s[i] != ',' && s[i] != '}' && !s[i].isWhitespace()) i++
            return if (i > start) s.substring(start, i) else null
        }

        while (i < end) {
            skipWs()
            if (i >= end) break
            val key = readQuotedString() ?: return null
            skipWs()
            if (i >= end || s[i] != ':') return null
            i++
            skipWs()
            val value = if (i < end && s[i] == '"') readQuotedString() else readPrimitive()
            if (value == null) return null
            result[key] = value
            skipWs()
            if (i < end && s[i] == ',') i++
        }
        return result
    }

    fun formatLastSeen(lastSeenEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): String {
        if (lastSeenEpochMs <= 0L) return ""
        val diffMs = (nowEpochMs - lastSeenEpochMs).coerceAtLeast(0L)
        if (diffMs < 60_000L) return "Last seen just now"
        val diffMin = diffMs / 60_000L
        if (diffMin < 60L) return "Last seen ${diffMin}m ago"
        val zone = ZoneId.systemDefault()
        val seenDt = Instant.ofEpochMilli(lastSeenEpochMs).atZone(zone)
        val nowDt = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        val timeText = seenDt.format(timeFmt)
        return when {
            seenDt.toLocalDate() == nowDt.toLocalDate() -> "Last seen today at $timeText"
            seenDt.toLocalDate() == nowDt.toLocalDate().minusDays(1) -> "Last seen yesterday at $timeText"
            else -> {
                val dateFmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
                "Last seen ${seenDt.format(dateFmt)} at $timeText"
            }
        }
    }
}
