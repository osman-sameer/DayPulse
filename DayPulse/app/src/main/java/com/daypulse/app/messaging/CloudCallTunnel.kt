/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.util.Base64
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

sealed interface CloudTunnelEvent {
    data class Binary(val bytes: ByteArray) : CloudTunnelEvent
    data object PeerReady : CloudTunnelEvent
    data object Closed : CloudTunnelEvent
}

/**
 * Zero-dependency RFC 6455 binary WebSocket tunnel client for real-time E2EE voice, video,
 * and screen-sharing over the DayPulse Personal Cloud Server (works on 4G/5G via Tailscale
 * `http://100.x.x.x:8787`, Wi-Fi LAN, and future HTTPS Cloudflare Tunnels).
 */
class CloudCallTunnel private constructor(
    private val socket: Socket,
    private val dis: DataInputStream,
    private val out: BufferedOutputStream
) {
    private val writeLock = Any()
    private val random = SecureRandom()

    @Volatile
    private var closed: Boolean = false

    val isOpen: Boolean
        get() = !closed && !socket.isClosed && socket.isConnected

    fun sendBinaryFrame(payload: ByteArray): Boolean = sendClientFrame(0x02, payload)

    private fun sendClientFrame(opcode: Int, payload: ByteArray): Boolean {
        if (!isOpen) return false
        val len = payload.size
        val mask = ByteArray(4)
        random.nextBytes(mask)

        return runCatching {
            synchronized(writeLock) {
                if (!isOpen) return false
                out.write(0x80 or (opcode and 0x0F))
                when {
                    len < 126 -> {
                        out.write(0x80 or len)
                    }
                    len < 65536 -> {
                        out.write(0x80 or 126)
                        out.write((len ushr 8) and 0xFF)
                        out.write(len and 0xFF)
                    }
                    else -> {
                        out.write(0x80 or 127)
                        val len64 = len.toLong()
                        for (shift in 56 downTo 0 step 8) {
                            out.write(((len64 ushr shift) and 0xFFL).toInt())
                        }
                    }
                }
                out.write(mask)
                val masked = ByteArray(len)
                for (i in 0 until len) {
                    masked[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
                }
                out.write(masked)
                out.flush()
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Blocks until the next meaningful frame arrives (automatically answers Ping frames with Pong).
     */
    fun readNextEvent(): CloudTunnelEvent {
        while (isOpen) {
            val b0 = try {
                dis.readUnsignedByte()
            } catch (_: Throwable) {
                return CloudTunnelEvent.Closed
            }
            val b1 = try {
                dis.readUnsignedByte()
            } catch (_: Throwable) {
                return CloudTunnelEvent.Closed
            }

            val opcode = b0 and 0x0F
            val masked = (b1 and 0x80) != 0
            var lenLong = (b1 and 0x7F).toLong()
            if (lenLong == 126L) {
                lenLong = try {
                    dis.readUnsignedShort().toLong()
                } catch (_: Throwable) {
                    return CloudTunnelEvent.Closed
                }
            } else if (lenLong == 127L) {
                lenLong = try {
                    dis.readLong()
                } catch (_: Throwable) {
                    return CloudTunnelEvent.Closed
                }
            }

            if (lenLong < 0L || lenLong > MAX_FRAME_BYTES) {
                close()
                return CloudTunnelEvent.Closed
            }
            val len = lenLong.toInt()

            val maskKey = if (masked) {
                ByteArray(4).also {
                    try {
                        dis.readFully(it)
                    } catch (_: Throwable) {
                        return CloudTunnelEvent.Closed
                    }
                }
            } else {
                null
            }

            val payload = ByteArray(len)
            if (len > 0) {
                try {
                    dis.readFully(payload)
                } catch (_: Throwable) {
                    return CloudTunnelEvent.Closed
                }
                if (maskKey != null) {
                    for (i in 0 until len) {
                        payload[i] = (payload[i].toInt() xor maskKey[i and 3].toInt()).toByte()
                    }
                }
            }

            when (opcode) {
                0x02 -> return CloudTunnelEvent.Binary(payload)
                0x01 -> {
                    val text = String(payload, StandardCharsets.UTF_8)
                    if (text == "PEER_READY") return CloudTunnelEvent.PeerReady
                }
                0x09 -> {
                    // Ping -> Pong
                    sendClientFrame(0x0A, payload)
                }
                0x08 -> {
                    close()
                    return CloudTunnelEvent.Closed
                }
                // Ignore Pong (0x0A) and continuation/control frames
            }
        }
        return CloudTunnelEvent.Closed
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching {
            synchronized(writeLock) {
                out.write(0x88)
                out.write(0x80)
                out.write(ByteArray(4))
                out.flush()
            }
        }
        runCatching { socket.close() }
    }

    companion object {
        private const val MAX_FRAME_BYTES = 2 * 1024 * 1024L

        fun connect(
            serverBaseUrl: String,
            passcode: String,
            callId: String,
            channel: String,
            userId: String,
            connectTimeoutMs: Int = 8_000,
            isVideo: Boolean = false
        ): CloudCallTunnel? {
            val uri = runCatching { URI(serverBaseUrl.trim().trimEnd('/')) }.getOrNull() ?: return null
            val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
            val isTls = uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("wss", ignoreCase = true)
            val port = when {
                uri.port > 0 -> uri.port
                isTls -> 443
                else -> 80
            }
            val basePath = (uri.rawPath ?: "").trimEnd('/')
            val encCall = URLEncoder.encode(callId, "UTF-8")
            val encChan = URLEncoder.encode(channel, "UTF-8")
            val encUser = URLEncoder.encode(userId, "UTF-8")
            val reqPath = "$basePath/api/call-stream?callId=$encCall&channel=$encChan&userId=$encUser"
            val hostHeader = if ((isTls && port == 443) || (!isTls && port == 80)) host else "$host:$port"

            var sock: Socket? = null
            return runCatching {
                val rawSock = Socket().apply {
                    tcpNoDelay = true
                    keepAlive = true
                    val bufSize = if (isVideo) 256 * 1024 else 64 * 1024
                    sendBufferSize = bufSize
                    receiveBufferSize = bufSize
                    connect(InetSocketAddress(host, port), connectTimeoutMs)
                    soTimeout = 10_000
                }
                sock = if (isTls) {
                    val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                    (factory.createSocket(rawSock, host, port, true) as SSLSocket).apply {
                        tcpNoDelay = true
                        soTimeout = 10_000
                        startHandshake()
                    }
                } else {
                    rawSock
                }

                val keyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
                val wsKey = Base64.encodeToString(keyBytes, Base64.NO_WRAP)

                val outBuf = BufferedOutputStream(sock!!.getOutputStream(), if (isVideo) 128 * 1024 else 32 * 1024)
                val req = buildString {
                    append("GET ").append(reqPath).append(" HTTP/1.1\r\n")
                    append("Host: ").append(hostHeader).append("\r\n")
                    append("Upgrade: websocket\r\n")
                    append("Connection: Upgrade\r\n")
                    append("Sec-WebSocket-Key: ").append(wsKey).append("\r\n")
                    append("Sec-WebSocket-Version: 13\r\n")
                    if (passcode.isNotBlank()) {
                        append("X-DayPulse-Passcode: ").append(passcode.trim()).append("\r\n")
                    }
                    append("\r\n")
                }
                outBuf.write(req.toByteArray(StandardCharsets.US_ASCII))
                outBuf.flush()

                val bis = BufferedInputStream(sock!!.getInputStream(), if (isVideo) 128 * 1024 else 32 * 1024)
                val statusLine = readHttpLine(bis)
                if (!statusLine.contains(" 101 ")) {
                    error("WebSocket upgrade failed: $statusLine")
                }
                // Consume remaining response headers until empty line
                while (true) {
                    val line = readHttpLine(bis)
                    if (line.isEmpty()) break
                }

                // Clear handshake timeout so long calls don't time out during silent periods (server pings every 15s)
                sock!!.soTimeout = 45_000
                CloudCallTunnel(sock!!, DataInputStream(bis), outBuf)
            }.getOrElse {
                runCatching { sock?.close() }
                null
            }
        }

        private fun readHttpLine(input: BufferedInputStream): String {
            val sb = StringBuilder()
            while (true) {
                val b = input.read()
                if (b == -1) throw EOFException("Unexpected EOF during WebSocket handshake")
                if (b == '\n'.code) break
                if (b != '\r'.code) sb.append(b.toChar())
            }
            return sb.toString()
        }
    }
}
