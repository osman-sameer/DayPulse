/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.content.Context
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.model.CloudRelayConfig
import com.daypulse.app.data.model.MeshEnvelope
import com.daypulse.app.data.model.MeshEnvelopeType
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.UserAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

data class CloudDirectoryUser(
    val userId: String,
    val handle: String,
    val displayName: String,
    val connectCode: String,
    val publicKeyBase64: String,
    val online: Boolean,
    val shareLastSeen: Boolean = true,
    val lastSeenMs: Long = 0L
)

data class CloudPeerPresence(
    val online: Boolean,
    val shareLastSeen: Boolean,
    val lastSeenMs: Long
)

data class CloudCallSignalResult(
    val ok: Boolean,
    val deliveredLive: Boolean,
    val recipientOnline: Boolean
)

/**
 * Zero-dependency Android client for the self-hosted DayPulse Node.js Personal Cloud Relay Server:
 * - Real-time SSE push stream (`GET /api/events`) with automatic reconnect
 * - Offline store-and-forward delivery (`POST /api/send` + `POST /api/ack`)
 * - Raw streaming encrypted media upload/download (`POST /api/media/upload`, `GET /api/media/:id`)
 * - Remote `@handle` / `DP-XXXX` directory search (`GET /api/directory`)
 */
class CloudRelayTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onEnvelopeReceived: suspend (MeshEnvelope) -> MeshEnvelope?,
    private val onMediaReceived: suspend (MeshEnvelope, File) -> MeshEnvelope?,
    private val onStatusChanged: () -> Unit = {}
) {
    private var sseJob: Job? = null
    private var primaryRecoveryJob: Job? = null
    @Volatile
    private var activeSseConn: HttpURLConnection? = null

    @Volatile
    private var currentAccount: UserAccount? = null
    @Volatile
    private var currentPublicKey: String = ""
    @Volatile
    private var currentConfig: CloudRelayConfig = CloudRelayConfig()
    @Volatile
    private var currentShareLastSeen: Boolean = true

    @Volatile
    private var activeEndpointUrl: String = ""

    @Volatile
    var isConnected: Boolean = false
        private set

    @Volatile
    var usingBackupServer: Boolean = false
        private set

    @Volatile
    var isEnabled: Boolean = false
        private set

    @Volatile
    var lastError: String = ""
        private set

    val activeServerBaseUrl: String
        get() = activeEndpointUrl.ifBlank { currentConfig.candidateUrls.firstOrNull().orEmpty() }

    val activePasscode: String
        get() = currentConfig.passcode

    val isConfigured: Boolean
        get() = currentConfig.isConfigured

    fun start(
        account: UserAccount,
        publicKeyBase64: String,
        config: CloudRelayConfig,
        shareLastSeen: Boolean = true
    ) {
        currentAccount = account
        currentPublicKey = publicKeyBase64
        currentConfig = config
        currentShareLastSeen = shareLastSeen
        isEnabled = config.isConfigured

        if (!account.isSignedIn || !config.isConfigured) {
            stop()
            return
        }

        if (sseJob?.isActive == true) {
            // Re-register in case display name / handle changed
            val targetUrl = activeServerBaseUrl
            if (targetUrl.isNotBlank()) {
                scope.launch(Dispatchers.IO) { registerPresence(targetUrl) }
            }
            return
        }

        sseJob = scope.launch(Dispatchers.IO) {
            var backoffMs = 2_000L
            while (isActive && currentConfig.isConfigured) {
                val cfg = currentConfig
                val candidates = cfg.candidateUrls
                if (candidates.isEmpty()) break

                var connectedAny = false
                for (candidateUrl in candidates) {
                    if (!isActive || !currentConfig.isConfigured) break
                    val isBackup = cfg.normalizedBaseUrl.isNotBlank() && candidateUrl != cfg.normalizedBaseUrl
                    if (registerPresence(candidateUrl)) {
                        connectedAny = true
                        activeEndpointUrl = candidateUrl
                        backoffMs = 2_000L
                        if (isBackup && cfg.normalizedBaseUrl.isNotBlank()) {
                            startPrimaryRecoveryProbe(cfg.normalizedBaseUrl, cfg.passcode)
                        } else {
                            stopPrimaryRecoveryProbe()
                        }
                        runSseLoop(candidateUrl, isBackup)
                        stopPrimaryRecoveryProbe()
                        break
                    }
                }

                if (!isActive || !currentConfig.isConfigured) break

                if (!connectedAny) {
                    setConnectedState(false, lastError.ifBlank { "Server unreachable" }, onBackup = false)
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
                } else {
                    setConnectedState(false, "Reconnecting...", onBackup = false)
                    delay(1_000L)
                }
            }
            stopPrimaryRecoveryProbe()
            setConnectedState(false, "", onBackup = false)
        }
    }

    private fun startPrimaryRecoveryProbe(primaryUrl: String, passcode: String) {
        stopPrimaryRecoveryProbe()
        primaryRecoveryJob = scope.launch(Dispatchers.IO) {
            while (isActive && currentConfig.isConfigured && usingBackupServer) {
                delay(60_000L)
                if (!isActive || !usingBackupServer) break
                if (probeServerHealth(primaryUrl, passcode)) {
                    // Primary server is back online — close backup SSE so outer loop fails back cleanly
                    runCatching { activeSseConn?.disconnect() }
                    break
                }
            }
        }
    }

    private fun stopPrimaryRecoveryProbe() {
        primaryRecoveryJob?.cancel()
        primaryRecoveryJob = null
    }

    private fun probeServerHealth(baseUrl: String, passcode: String): Boolean = runCatching {
        val conn = openConnection("$baseUrl/api/health", "GET", passcode.trim(), connectTimeoutMs = 4_000, readTimeoutMs = 4_000)
        try {
            if (conn.responseCode !in 200..299) return@runCatching false
            val json = JSONObject(readStreamSafe(conn.inputStream))
            json.optBoolean("ok", false)
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    fun restart(
        account: UserAccount,
        publicKeyBase64: String,
        config: CloudRelayConfig,
        shareLastSeen: Boolean = true
    ) {
        stop()
        start(account, publicKeyBase64, config, shareLastSeen)
    }

    fun updateShareLastSeen(enabled: Boolean) {
        currentShareLastSeen = enabled
        val targetUrl = activeServerBaseUrl
        if (currentAccount?.isSignedIn == true && currentConfig.isConfigured && targetUrl.isNotBlank()) {
            scope.launch(Dispatchers.IO) { registerPresence(targetUrl) }
        }
    }

    fun stop() {
        isEnabled = currentConfig.isConfigured
        stopPrimaryRecoveryProbe()
        sseJob?.cancel()
        sseJob = null
        runCatching { activeSseConn?.disconnect() }
        activeSseConn = null
        activeEndpointUrl = ""
        setConnectedState(false, "", onBackup = false)
    }

    suspend fun testConnection(serverUrl: String, passcode: String): Result<String> = withContext(Dispatchers.IO) {
        val base = CloudRelayConfig(enabled = true, serverUrl = serverUrl, passcode = passcode).normalizedBaseUrl
        if (base.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter your PC server URL (e.g., http://192.168.1.50:8787)"))
        }
        val startMs = System.currentTimeMillis()
        runCatching {
            val conn = openConnection("$base/api/health", "GET", passcode.trim(), connectTimeoutMs = 5_000, readTimeoutMs = 5_000)
            try {
                val code = conn.responseCode
                val body = readStreamSafe(if (code in 200..299) conn.inputStream else conn.errorStream)
                if (code == 401) {
                    error("Invalid server passcode")
                }
                if (code !in 200..299) {
                    error("Server error (HTTP $code)")
                }
                val json = JSONObject(body)
                if (!json.optBoolean("ok", false)) {
                    error(json.optString("error", "Unexpected server response"))
                }
                val rtt = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val online = json.optInt("onlineUsers", 0)
                "Connected (${rtt}ms • $online phone${if (online == 1) "" else "s"} online)"
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun searchDirectory(query: String, excludeUserId: String): Result<List<CloudDirectoryUser>> =
        withContext(Dispatchers.IO) {
            val cfg = currentConfig
            val base = activeServerBaseUrl
            if (!cfg.isConfigured || base.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Personal Cloud Server is not enabled"))
            }
            runCatching {
                val qEnc = URLEncoder.encode(query.trim(), "UTF-8")
                val exEnc = URLEncoder.encode(excludeUserId, "UTF-8")
                val url = "$base/api/directory?q=$qEnc&excludeUserId=$exEnc"
                val conn = openConnection(url, "GET", cfg.passcode, connectTimeoutMs = 6_000, readTimeoutMs = 8_000)
                try {
                    val code = conn.responseCode
                    if (code == 401) error("Invalid server passcode")
                    if (code !in 200..299) error("Server returned HTTP $code")
                    val json = JSONObject(readStreamSafe(conn.inputStream))
                    val arr = json.optJSONArray("users")
                    buildList {
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val u = arr.optJSONObject(i) ?: continue
                                val uid = u.optString("userId").takeIf { it.isNotBlank() } ?: continue
                                add(
                                    CloudDirectoryUser(
                                        userId = uid,
                                        handle = u.optString("handle"),
                                        displayName = u.optString("displayName").ifBlank { u.optString("handle").removePrefix("@") },
                                        connectCode = u.optString("connectCode"),
                                        publicKeyBase64 = u.optString("publicKeyBase64"),
                                        online = u.optBoolean("online", false),
                                        shareLastSeen = u.optBoolean("shareLastSeen", true),
                                        lastSeenMs = u.optLong("lastSeenMs", 0L)
                                    )
                                )
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun fetchPresence(requesterUserId: String, peerIds: List<String>): Map<String, CloudPeerPresence> =
        withContext(Dispatchers.IO) {
            val cfg = currentConfig
            val base = activeServerBaseUrl
            if (!cfg.isConfigured || base.isBlank() || peerIds.isEmpty()) return@withContext emptyMap()
            runCatching {
                val reqEnc = URLEncoder.encode(requesterUserId, "UTF-8")
                val idsEnc = URLEncoder.encode(peerIds.joinToString(","), "UTF-8")
                val url = "$base/api/presence?requesterUserId=$reqEnc&ids=$idsEnc"
                val conn = openConnection(url, "GET", cfg.passcode, connectTimeoutMs = 5_000, readTimeoutMs = 6_000)
                try {
                    if (conn.responseCode !in 200..299) return@runCatching emptyMap()
                    val json = JSONObject(readStreamSafe(conn.inputStream))
                    val presObj = json.optJSONObject("presence") ?: return@runCatching emptyMap()
                    buildMap {
                        val keys = presObj.keys()
                        while (keys.hasNext()) {
                            val uid = keys.next()
                            val p = presObj.optJSONObject(uid) ?: continue
                            put(
                                uid,
                                CloudPeerPresence(
                                    online = p.optBoolean("online", false),
                                    shareLastSeen = p.optBoolean("shareLastSeen", true),
                                    lastSeenMs = p.optLong("lastSeenMs", 0L)
                                )
                            )
                        }
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(emptyMap())
        }

    suspend fun sendEnvelope(targetPeerId: String, envelope: MeshEnvelope): MeshEnvelope? =
        withContext(Dispatchers.IO) {
            val cfg = currentConfig
            if (!cfg.isConfigured || targetPeerId.isBlank()) return@withContext null
            postSendRequest(
                cfg = cfg,
                targetPeerId = targetPeerId,
                envelope = envelope,
                mediaId = ""
            )
        }

    /**
     * Sends an ephemeral real-time call signal (`CALL_OFFER`, `CALL_ACCEPT`, `CALL_END`, etc.)
     * directly over the Personal Cloud Server without storing it in the 14-day offline queue.
     */
    suspend fun sendCallSignal(targetPeerId: String, envelope: MeshEnvelope): CloudCallSignalResult =
        withContext(Dispatchers.IO) {
            val cfg = currentConfig
            val base = activeServerBaseUrl
            if (!cfg.isConfigured || base.isBlank() || targetPeerId.isBlank()) {
                return@withContext CloudCallSignalResult(ok = false, deliveredLive = false, recipientOnline = false)
            }
            runCatching {
                val payload = JSONObject().apply {
                    put("targetUserId", targetPeerId)
                    put("envelopeRaw", MeshProtocol.encodeEnvelope(envelope))
                    put("relayId", "${envelope.messageId}_${System.currentTimeMillis()}")
                    put("ephemeral", true)
                }.toString()

                val conn = openConnection("$base/api/send", "POST", cfg.passcode, 5_000, 8_000)
                try {
                    writeJsonBody(conn, payload)
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        return@runCatching CloudCallSignalResult(false, false, false)
                    }
                    val json = JSONObject(readStreamSafe(conn.inputStream))
                    CloudCallSignalResult(
                        ok = json.optBoolean("ok", false),
                        deliveredLive = json.optBoolean("deliveredLive", false),
                        recipientOnline = json.optBoolean("recipientOnline", false)
                    )
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(CloudCallSignalResult(false, false, false))
        }

    suspend fun sendMediaEnvelope(
        targetPeerId: String,
        envelope: MeshEnvelope,
        wireFile: File,
        onProgress: (Float) -> Unit = {}
    ): MeshEnvelope? = withContext(Dispatchers.IO) {
        val cfg = currentConfig
        if (!cfg.isConfigured || targetPeerId.isBlank() || !wireFile.exists() || wireFile.length() <= 0L) {
            return@withContext null
        }
        val mediaId = "m_${envelope.messageId.filter { it.isLetterOrDigit() }.take(20)}_${UUID.randomUUID().toString().take(8)}"
        val uploaded = uploadBinaryMedia(cfg, mediaId, wireFile, onProgress)
        if (!uploaded) return@withContext null

        postSendRequest(
            cfg = cfg,
            targetPeerId = targetPeerId,
            envelope = envelope,
            mediaId = mediaId
        )
    }

    private fun registerPresence(baseUrl: String): Boolean {
        val account = currentAccount ?: return false
        val cfg = currentConfig
        if (!account.isSignedIn || !cfg.isConfigured || baseUrl.isBlank()) return false
        return runCatching {
            val payload = JSONObject().apply {
                put("userId", account.userId)
                put("handle", account.handle)
                put("displayName", account.effectiveDisplayName)
                put("connectCode", account.connectCode)
                put("publicKeyBase64", currentPublicKey)
                put("shareLastSeen", currentShareLastSeen)
            }.toString()
            val conn = openConnection("$baseUrl/api/register", "POST", cfg.passcode, 6_000, 6_000)
            try {
                writeJsonBody(conn, payload)
                val code = conn.responseCode
                if (code == 401) {
                    lastError = "Invalid passcode"
                    false
                } else {
                    if (code in 200..299) {
                        lastError = ""
                        true
                    } else {
                        lastError = "HTTP $code"
                        false
                    }
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            lastError = err.message ?: "Unreachable"
            false
        }
    }

    private suspend fun runSseLoop(baseUrl: String, isBackup: Boolean) {
        val account = currentAccount ?: return
        val cfg = currentConfig
        if (!cfg.isConfigured || baseUrl.isBlank()) return

        val uidEnc = URLEncoder.encode(account.userId, "UTF-8")
        val url = "$baseUrl/api/events?userId=$uidEnc"
        val conn = runCatching {
            openConnection(url, "GET", cfg.passcode, connectTimeoutMs = 8_000, readTimeoutMs = 45_000).apply {
                setRequestProperty("Accept", "text/event-stream")
            }
        }.getOrNull() ?: return

        activeSseConn = conn
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                lastError = if (code == 401) "Invalid passcode" else "HTTP $code"
                return
            }
            setConnectedState(true, "", onBackup = isBackup)
            BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
                val dataBuf = StringBuilder()
                while (scope.isActive && currentConfig.isConfigured) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("data:") -> {
                            dataBuf.append(line.removePrefix("data:").trim())
                        }
                        line.isEmpty() -> {
                            if (dataBuf.isNotEmpty()) {
                                val raw = dataBuf.toString()
                                dataBuf.setLength(0)
                                scope.launch(Dispatchers.IO) {
                                    handleSsePayload(raw)
                                }
                            }
                        }
                        // Ignore SSE comments (": ping") and event headers
                    }
                }
            }
        } catch (_: Throwable) {
            // Reconnects smoothly in outer loop
        } finally {
            runCatching { conn.disconnect() }
            if (activeSseConn === conn) activeSseConn = null
        }
    }

    private suspend fun handleSsePayload(rawJson: String) {
        val account = currentAccount ?: return
        val cfg = currentConfig
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        val relayId = obj.optString("relayId")
        val envelopeRaw = obj.optString("envelopeRaw")
        val mediaId = obj.optString("mediaId")
        val envelope = MeshProtocol.decodeEnvelope(envelopeRaw) ?: run {
            if (relayId.isNotBlank()) sendAckToServer(cfg, account.userId, relayId)
            return
        }

        val reply: MeshEnvelope? = if (mediaId.isNotBlank() &&
            (envelope.envelopeType == MeshEnvelopeType.MEDIA_TRANSFER ||
                envelope.envelopeType == MeshEnvelopeType.GROUP_MEDIA_TRANSFER)
        ) {
            val tempFile = downloadBinaryMedia(cfg, mediaId, envelope.messageId)
            if (tempFile != null) {
                onMediaReceived(envelope, tempFile)
            } else {
                null
            }
        } else {
            onEnvelopeReceived(envelope)
        }

        // Remove from PC offline queue once processed (or if already deduplicated)
        if (relayId.isNotBlank()) {
            sendAckToServer(cfg, account.userId, relayId)
        }

        // Relay meaningful responses (ACK / FRIEND_ACCEPT / VIP_ACCEPT / VIP_WALLPAPER_SYNC_PREF / CALL_*) back to sender
        if (reply != null && envelope.senderId.isNotBlank() && envelope.senderId != account.userId) {
            val isCallReply = reply.envelopeType == MeshEnvelopeType.CALL_BUSY ||
                reply.envelopeType == MeshEnvelopeType.CALL_DECLINE ||
                reply.envelopeType == MeshEnvelopeType.CALL_END ||
                reply.envelopeType == MeshEnvelopeType.CALL_ACCEPT
            val shouldRelayReply = when (reply.envelopeType) {
                MeshEnvelopeType.ACK -> envelope.envelopeType == MeshEnvelopeType.CHAT_MESSAGE ||
                    envelope.envelopeType == MeshEnvelopeType.MEDIA_TRANSFER ||
                    envelope.envelopeType == MeshEnvelopeType.GROUP_MESSAGE ||
                    envelope.envelopeType == MeshEnvelopeType.GROUP_MEDIA_TRANSFER ||
                    envelope.envelopeType == MeshEnvelopeType.VIP_WALLPAPER_SYNC
                else -> true
            }
            if (shouldRelayReply) {
                if (isCallReply) {
                    sendCallSignal(envelope.senderId, reply)
                } else {
                    postSendRequest(cfg, envelope.senderId, reply, "")
                }
            }
        }
    }

    private fun postSendRequest(
        cfg: CloudRelayConfig,
        targetPeerId: String,
        envelope: MeshEnvelope,
        mediaId: String
    ): MeshEnvelope? = runCatching {
        val payload = JSONObject().apply {
            put("targetUserId", targetPeerId)
            put("envelopeRaw", MeshProtocol.encodeEnvelope(envelope))
            put("relayId", "${envelope.messageId}_${targetPeerId.take(8)}_${System.currentTimeMillis()}")
            if (mediaId.isNotBlank()) put("mediaId", mediaId)
        }.toString()

        val base = activeServerBaseUrl
        if (base.isBlank()) return@runCatching null
        val conn = openConnection("$base/api/send", "POST", cfg.passcode, 6_000, 10_000)
        try {
            writeJsonBody(conn, payload)
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching null
            val json = JSONObject(readStreamSafe(conn.inputStream))
            if (!json.optBoolean("ok", false)) return@runCatching null
            val deliveredLive = json.optBoolean("deliveredLive", false)
            // Return ACK when pushed live to an online phone, or HELLO sentinel (mapped to SENT) when queued on PC
            MeshEnvelope(
                envelopeType = if (deliveredLive) MeshEnvelopeType.ACK else MeshEnvelopeType.HELLO,
                messageId = envelope.messageId,
                senderId = targetPeerId,
                senderHandle = "",
                senderName = "",
                targetPeerId = envelope.senderId
            )
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun sendAckToServer(cfg: CloudRelayConfig, userId: String, relayId: String) {
        runCatching {
            val payload = JSONObject().apply {
                put("userId", userId)
                put("relayId", relayId)
            }.toString()
            val base = activeServerBaseUrl
            if (base.isBlank()) return@runCatching
            val conn = openConnection("$base/api/ack", "POST", cfg.passcode, 5_000, 5_000)
            try {
                writeJsonBody(conn, payload)
                conn.responseCode
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun uploadBinaryMedia(
        cfg: CloudRelayConfig,
        mediaId: String,
        wireFile: File,
        onProgress: (Float) -> Unit
    ): Boolean = runCatching {
        val base = activeServerBaseUrl
        if (base.isBlank()) return@runCatching false
        val total = wireFile.length().coerceAtLeast(1L)
        val idEnc = URLEncoder.encode(mediaId, "UTF-8")
        val conn = openConnection(
            "$base/api/media/upload?mediaId=$idEnc",
            "POST",
            cfg.passcode,
            connectTimeoutMs = 10_000,
            readTimeoutMs = 120_000
        ).apply {
            setRequestProperty("Content-Type", "application/octet-stream")
            setFixedLengthStreamingMode(total)
            doOutput = true
        }
        try {
            BufferedOutputStream(conn.outputStream, 128 * 1024).use { out ->
                FileInputStream(wireFile).use { input ->
                    val buf = ByteArray(128 * 1024)
                    var sent = 0L
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        sent += r
                        onProgress((sent.toFloat() / total.toFloat()).coerceIn(0.05f, 0.96f))
                    }
                    out.flush()
                }
            }
            conn.responseCode in 200..299
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    private fun downloadBinaryMedia(cfg: CloudRelayConfig, mediaId: String, messageId: String): File? {
        val tempFile = ChatMediaStorage.createTempTransferFile(context, "rx_cloud_${messageId.take(8)}")
        val ok = runCatching {
            val base = activeServerBaseUrl
            if (base.isBlank()) return@runCatching false
            val idEnc = URLEncoder.encode(mediaId, "UTF-8")
            val conn = openConnection(
                "$base/api/media/$idEnc",
                "GET",
                cfg.passcode,
                connectTimeoutMs = 10_000,
                readTimeoutMs = 120_000
            )
            try {
                if (conn.responseCode !in 200..299) return@runCatching false
                BufferedInputStream(conn.inputStream, 128 * 1024).use { input ->
                    BufferedOutputStream(FileOutputStream(tempFile), 128 * 1024).use { out ->
                        input.copyTo(out, bufferSize = 128 * 1024)
                    }
                }
                tempFile.length() > 0L
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
        if (!ok) {
            runCatching { tempFile.delete() }
            return null
        }
        return tempFile
    }

    private fun openConnection(
        urlStr: String,
        method: String,
        passcode: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection {
        return (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            useCaches = false
            if (passcode.isNotBlank()) {
                setRequestProperty("X-DayPulse-Passcode", passcode)
            }
        }
    }

    private fun writeJsonBody(conn: HttpURLConnection, json: String) {
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setFixedLengthStreamingMode(bytes.size)
        conn.outputStream.use { it.write(bytes) }
    }

    private fun readStreamSafe(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return runCatching {
            stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        }.getOrDefault("")
    }

    private fun setConnectedState(connected: Boolean, errorMsg: String, onBackup: Boolean = usingBackupServer) {
        val changed = isConnected != connected || lastError != errorMsg || usingBackupServer != onBackup
        isConnected = connected
        lastError = errorMsg
        usingBackupServer = onBackup
        if (changed) onStatusChanged()
    }
}
