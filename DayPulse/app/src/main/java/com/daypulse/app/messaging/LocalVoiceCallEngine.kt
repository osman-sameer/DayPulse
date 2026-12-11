/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID

data class BluetoothAudioServerHandle(
    val started: Boolean,
    val l2capPsm: Int = 0
)

/**
 * Real-time End-to-End Encrypted voice calling engine supporting:
 * 1. Wi-Fi LAN UDP audio streaming (20 ms IMA-ADPCM frames, AES-256-GCM per frame, ~9.8 KB/s)
 * 2. Unpaired BLE L2CAP CoC (Android 10+) & Classic Bluetooth RFCOMM full-duplex audio streaming (~9.8 KB/s)
 *
 * Includes hardware AcousticEchoCanceler, NoiseSuppressor, AutomaticGainControl,
 * Speakerphone/Earpiece routing, Mute, and incoming Ringtone + Vibration.
 */
class LocalVoiceCallEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {

    private val audioManager: AudioManager? =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val bluetoothManager: BluetoothManager? =
        context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private var udpSocket: DatagramSocket? = null
    private var btL2capServerSocket: BluetoothServerSocket? = null
    private var btServerSocket: BluetoothServerSocket? = null
    private var btAudioSocket: BluetoothSocket? = null
    private var cloudAudioTunnel: CloudCallTunnel? = null

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null

    private var sendJob: Job? = null
    private var receiveJob: Job? = null
    private var ringtone: Ringtone? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null

    @Volatile
    var isMuted: Boolean = false
        private set

    @Volatile
    var isSpeakerOn: Boolean = false
        private set

    @Volatile
    var activeAudioRouteLabel: String = "Earpiece"
        private set

    var onAudioRouteChanged: ((routeLabel: String, speakerOn: Boolean) -> Unit)? = null

    @Volatile
    private var running: Boolean = false

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Opens and binds an ephemeral local UDP socket for Wi-Fi voice calling, returning its port.
     */
    fun prepareUdpPort(): Int {
        closeUdpSocket()
        return runCatching {
            val sock = DatagramSocket(0).apply {
                reuseAddress = true
                soTimeout = 1_000
                receiveBufferSize = 64 * 1024
                sendBufferSize = 64 * 1024
            }
            udpSocket = sock
            sock.localPort
        }.getOrDefault(0)
    }

    fun startIncomingRingtone(customRingtoneUri: Uri? = null, silent: Boolean = false) {
        stopRingtone()
        if (!silent) {
            runCatching {
                val uri = customRingtoneUri
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val rt = RingtoneManager.getRingtone(context.applicationContext, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    rt?.isLooping = true
                }
                rt?.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                rt?.play()
                ringtone = rt
            }
        }
        runCatching {
            val pattern = longArrayOf(0, 600, 900)
            val effect = VibrationEffect.createWaveform(pattern, 0)
            getVibrator()?.vibrate(effect)
        }
    }

    fun stopRingtone() {
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { getVibrator()?.cancel() }
    }

    /**
     * Starts full-duplex encrypted UDP voice streaming over Wi-Fi LAN.
     */
    @SuppressLint("MissingPermission")
    fun startWifiUdpAudio(
        callId: String,
        remoteHost: String,
        remotePort: Int,
        aesKey: ByteArray?,
        onFatalError: (String) -> Unit
    ): Boolean {
        stopRingtone()
        if (!hasRecordAudioPermission()) {
            onFatalError("Microphone permission is required")
            return false
        }
        val sock = udpSocket ?: run {
            prepareUdpPort()
            udpSocket
        }
        if (sock == null || sock.isClosed || remoteHost.isBlank() || remotePort <= 0) {
            onFatalError("Could not open Wi-Fi audio port")
            return false
        }

        val remoteAddr = runCatching { InetAddress.getByName(remoteHost) }.getOrNull() ?: run {
            onFatalError("Invalid remote audio host")
            return false
        }

        if (!initAudioHardware()) {
            stopAll()
            onFatalError("Could not initialize microphone/speaker")
            return false
        }

        running = true
        val aad = callId.toByteArray(StandardCharsets.UTF_8)
        val rec = audioRecord ?: return false
        val trk = audioTrack ?: return false

        sendJob = scope.launch(Dispatchers.IO) {
            val pcm = ShortArray(ImaAdpcmCodec.FRAME_SAMPLES)
            var seq = 0
            try {
                rec.startRecording()
                while (isActive && running && !sock.isClosed) {
                    val read = readFullPcmFrame(rec, pcm)
                    if (read <= 0) continue
                    if (isMuted) {
                        pcm.fill(0)
                    }
                    val adpcm = ImaAdpcmCodec.encodeFrame(pcm, read)
                    val packetBytes = packAudioFrame(seq++, adpcm, aesKey, aad)
                    runCatching {
                        sock.send(DatagramPacket(packetBytes, packetBytes.size, remoteAddr, remotePort))
                    }
                }
            } finally {
                runCatching { rec.stop() }
            }
        }

        receiveJob = scope.launch(Dispatchers.IO) {
            val recvBuf = ByteArray(1024)
            var lastPlayedSeq = -1
            try {
                trk.play()
                while (isActive && running && !sock.isClosed) {
                    val packet = DatagramPacket(recvBuf, recvBuf.size)
                    val ok = runCatching {
                        sock.receive(packet)
                        true
                    }.getOrDefault(false)
                    if (!ok || packet.length <= 5) continue

                    val frameBytes = recvBuf.copyOf(packet.length)
                    val unpacked = unpackAudioFrame(frameBytes, aesKey, aad) ?: continue
                    val (seq, adpcm) = unpacked
                    // Drop severely delayed/out-of-order packets so latency stays snappy
                    if (lastPlayedSeq >= 0 && seq < lastPlayedSeq - 12) continue
                    lastPlayedSeq = maxOf(lastPlayedSeq, seq)

                    val pcm = ImaAdpcmCodec.decodeFrame(adpcm, ImaAdpcmCodec.FRAME_SAMPLES)
                    runCatching { trk.write(pcm, 0, pcm.size) }
                }
            } finally {
                runCatching { trk.stop() }
            }
        }
        return true
    }

    /**
     * Opens BOTH an unpaired BLE L2CAP CoC server (Android 10+) and a Classic Bluetooth RFCOMM
     * server concurrently (Callee side), returning the live L2CAP PSM to signal back in CALL_ACCEPT.
     */
    @SuppressLint("MissingPermission")
    fun startBluetoothAudioServer(
        callId: String,
        aesKey: ByteArray?,
        onConnected: (transportLabel: String) -> Unit,
        onDisconnected: (String) -> Unit
    ): BluetoothAudioServerHandle {
        stopRingtone()
        if (!hasRecordAudioPermission()) {
            onDisconnected("Microphone permission is required")
            return BluetoothAudioServerHandle(false)
        }
        val adapter: BluetoothAdapter = bluetoothManager?.adapter ?: run {
            onDisconnected("Bluetooth unavailable")
            return BluetoothAudioServerHandle(false)
        }
        if (!adapter.isEnabled) {
            onDisconnected("Bluetooth is turned off")
            return BluetoothAudioServerHandle(false)
        }

        closeBluetoothSockets()

        val l2capServer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { adapter.listenUsingInsecureL2capChannel() }.getOrNull()
        } else {
            null
        }
        val l2capPsm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && l2capServer != null) {
            runCatching { l2capServer.psm }.getOrDefault(0)
        } else {
            0
        }
        val rfcommServer = runCatching {
            adapter.listenUsingInsecureRfcommWithServiceRecord(BT_CALL_SERVICE_NAME, DAYPULSE_BT_CALL_UUID)
        }.getOrNull()

        if (l2capServer == null && rfcommServer == null) {
            onDisconnected("Could not open Bluetooth voice channel")
            return BluetoothAudioServerHandle(false)
        }

        btL2capServerSocket = l2capServer
        btServerSocket = rfcommServer
        running = true

        receiveJob = scope.launch(Dispatchers.IO) {
            val winner = CompletableDeferred<Pair<BluetoothSocket, String>>()
            val l2capJob = if (l2capServer != null) {
                launch(Dispatchers.IO) {
                    val sock = runCatching { l2capServer.accept(25_000) }.getOrNull()
                    if (sock != null) {
                        if (!winner.complete(sock to "Bluetooth LE Audio")) {
                            runCatching { sock.close() }
                        }
                    }
                }
            } else null

            val rfcommJob = if (rfcommServer != null) {
                launch(Dispatchers.IO) {
                    val sock = runCatching { rfcommServer.accept(25_000) }.getOrNull()
                    if (sock != null) {
                        if (!winner.complete(sock to "Bluetooth RFCOMM")) {
                            runCatching { sock.close() }
                        }
                    }
                }
            } else null

            val accepted = withTimeoutOrNull(25_000L) { winner.await() }
            runCatching { l2capServer?.close() }
            runCatching { rfcommServer?.close() }
            btL2capServerSocket = null
            btServerSocket = null
            l2capJob?.cancel()
            rfcommJob?.cancel()

            if (accepted == null || !running) {
                onDisconnected("Bluetooth audio connection timed out")
                return@launch
            }
            val (client, label) = accepted
            btAudioSocket = client
            onConnected(label)
            runBluetoothDuplexLoops(callId, client, aesKey, onDisconnected)
        }
        return BluetoothAudioServerHandle(started = true, l2capPsm = l2capPsm)
    }

    /**
     * Connects to the callee's Bluetooth voice channel (Caller side):
     * 1. Primary (Android 10+, zero pairing needed): Unpaired BLE L2CAP CoC using [bleDevice] + [l2capPsm],
     *    with automatic retry and fresh BLE scan lookup via [refreshBleDevice] if RPA rotated.
     * 2. Fallback (paired Classic Bluetooth / Android 8-9): Classic RFCOMM using [classicAddress].
     */
    @SuppressLint("MissingPermission")
    fun startBluetoothAudioClient(
        callId: String,
        bleDevice: BluetoothDevice?,
        l2capPsm: Int,
        classicAddress: String?,
        aesKey: ByteArray?,
        refreshBleDevice: suspend () -> BluetoothDevice?,
        onConnected: (transportLabel: String) -> Unit,
        onDisconnected: (String) -> Unit
    ): Boolean {
        stopRingtone()
        if (!hasRecordAudioPermission()) {
            onDisconnected("Microphone permission is required")
            return false
        }
        val adapter: BluetoothAdapter = bluetoothManager?.adapter ?: run {
            onDisconnected("Bluetooth unavailable")
            return false
        }
        if (!adapter.isEnabled) {
            onDisconnected("Bluetooth is turned off")
            return false
        }

        closeBluetoothSockets()
        running = true

        receiveJob = scope.launch(Dispatchers.IO) {
            // Brief settle so the CALL_ACCEPT BLE GATT ACK finishes cleanly before opening L2CAP
            delay(350L)
            if (!running) return@launch

            var connectedSocket: BluetoothSocket? = null
            var connectedLabel = "Bluetooth LE Audio"

            // 1. Primary: Unpaired BLE L2CAP CoC (Android 10+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && l2capPsm > 0) {
                var candidate = bleDevice
                repeat(2) { attempt ->
                    if (connectedSocket != null || !running) return@repeat
                    if (candidate != null) {
                        connectedSocket = tryConnectL2cap(candidate!!, l2capPsm)
                        if (connectedSocket == null && attempt == 0 && running) {
                            delay(450L)
                        }
                    }
                }
                if (connectedSocket == null && running) {
                    val refreshed = runCatching { refreshBleDevice() }.getOrNull()
                    if (refreshed != null && running) {
                        repeat(2) { attempt ->
                            if (connectedSocket != null || !running) return@repeat
                            connectedSocket = tryConnectL2cap(refreshed, l2capPsm)
                            if (connectedSocket == null && attempt == 0 && running) {
                                delay(450L)
                            }
                        }
                    }
                }
            }

            // 2. Fallback: Classic Bluetooth RFCOMM (paired devices or Android 8-9)
            if (connectedSocket == null && running && !classicAddress.isNullOrBlank()) {
                connectedSocket = tryConnectRfcomm(adapter, classicAddress)
                if (connectedSocket != null) {
                    connectedLabel = "Bluetooth RFCOMM"
                }
            }

            val sock = connectedSocket
            if (sock == null || !running) {
                runCatching { sock?.close() }
                onDisconnected("Could not establish Bluetooth audio link — keep devices nearby")
                return@launch
            }
            btAudioSocket = sock
            onConnected(connectedLabel)
            runBluetoothDuplexLoops(callId, sock, aesKey, onDisconnected)
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryConnectL2cap(device: BluetoothDevice, psm: Int): BluetoothSocket? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || psm <= 0) return null
        val sock = runCatching { device.createInsecureL2capChannel(psm) }.getOrNull() ?: return null
        val ok = withTimeoutOrNull(8_000L) {
            runCatching {
                sock.connect()
                true
            }.getOrDefault(false)
        } == true
        if (!ok) {
            runCatching { sock.close() }
            return null
        }
        return sock
    }

    @SuppressLint("MissingPermission")
    private suspend fun tryConnectRfcomm(adapter: BluetoothAdapter, address: String): BluetoothSocket? {
        val sock = runCatching {
            adapter.getRemoteDevice(address).createInsecureRfcommSocketToServiceRecord(DAYPULSE_BT_CALL_UUID)
        }.getOrNull() ?: return null
        val ok = withTimeoutOrNull(8_000L) {
            runCatching {
                sock.connect()
                true
            }.getOrDefault(false)
        } == true
        if (!ok) {
            runCatching { sock.close() }
            return null
        }
        return sock
    }

    @SuppressLint("MissingPermission")
    private suspend fun runBluetoothDuplexLoops(
        callId: String,
        socket: BluetoothSocket,
        aesKey: ByteArray?,
        onDisconnected: (String) -> Unit
    ) {
        if (!initAudioHardware()) {
            stopAll()
            onDisconnected("Could not initialize audio hardware")
            return
        }
        val aad = callId.toByteArray(StandardCharsets.UTF_8)
        val rec = audioRecord ?: return
        val trk = audioTrack ?: return

        // Bounded drop-oldest channel guarantees real-time voice never drifts on transient BT bursts
        val txChannel = Channel<ByteArray>(capacity = 3, onBufferOverflow = BufferOverflow.DROP_OLDEST)

        val writerJob = scope.launch(Dispatchers.IO) {
            try {
                val out = socket.outputStream
                for (wirePacket in txChannel) {
                    if (!running || !socket.isConnected) break
                    // Single atomic write (2B big-endian length + encrypted frame) avoids split L2CAP SDUs
                    out.write(wirePacket)
                }
            } catch (_: Throwable) {
                // Socket closed cleanly on hangup
            }
        }

        sendJob = scope.launch(Dispatchers.IO) {
            val pcm = ShortArray(ImaAdpcmCodec.FRAME_SAMPLES)
            var seq = 0
            try {
                rec.startRecording()
                while (isActive && running && socket.isConnected) {
                    val read = readFullPcmFrame(rec, pcm)
                    if (read <= 0) continue
                    if (isMuted) pcm.fill(0)
                    val adpcm = ImaAdpcmCodec.encodeFrame(pcm, read)
                    val frame = packAudioFrame(seq++, adpcm, aesKey, aad)
                    val wire = ByteArray(2 + frame.size).also {
                        it[0] = ((frame.size ushr 8) and 0xFF).toByte()
                        it[1] = (frame.size and 0xFF).toByte()
                        System.arraycopy(frame, 0, it, 2, frame.size)
                    }
                    txChannel.trySend(wire)
                }
            } catch (_: Throwable) {
                // Capture stopped on hangup
            } finally {
                txChannel.close()
                runCatching { rec.stop() }
            }
        }

        try {
            val dis = DataInputStream(socket.inputStream)
            trk.play()
            while (running && socket.isConnected) {
                val len = dis.readUnsignedShort()
                if (len <= 5 || len > 2048) break
                val frame = ByteArray(len)
                dis.readFully(frame)
                val unpacked = unpackAudioFrame(frame, aesKey, aad) ?: continue
                val pcm = ImaAdpcmCodec.decodeFrame(unpacked.second, ImaAdpcmCodec.FRAME_SAMPLES)
                trk.write(pcm, 0, pcm.size)
            }
        } catch (_: Throwable) {
            if (running) {
                onDisconnected("Call ended")
            }
        } finally {
            txChannel.close()
            writerJob.cancel()
            runCatching { trk.stop() }
        }
    }

    /**
     * Starts full-duplex E2EE IMA-ADPCM voice streaming over the Personal Cloud Server WebSocket relay
     * (works across 4G/5G mobile data via Tailscale or HTTPS Cloudflare Tunnel with zero Wi-Fi/BT needed).
     */
    @SuppressLint("MissingPermission")
    fun startCloudRelayAudio(
        callId: String,
        serverBaseUrl: String,
        passcode: String,
        userId: String,
        aesKey: ByteArray?,
        onConnected: (transportLabel: String) -> Unit,
        onDisconnected: (String) -> Unit
    ): Boolean {
        stopRingtone()
        if (!hasRecordAudioPermission()) {
            onDisconnected("Microphone permission is required")
            return false
        }
        if (serverBaseUrl.isBlank()) {
            onDisconnected("Personal Cloud Server is not configured")
            return false
        }

        closeCloudAudioTunnel()
        running = true

        receiveJob = scope.launch(Dispatchers.IO) {
            val tunnel = CloudCallTunnel.connect(
                serverBaseUrl = serverBaseUrl,
                passcode = passcode,
                callId = callId,
                channel = "audio",
                userId = userId,
                isVideo = false
            )
            if (tunnel == null || !running) {
                runCatching { tunnel?.close() }
                if (running) {
                    onDisconnected("Could not connect to Personal Cloud call relay")
                }
                return@launch
            }
            cloudAudioTunnel = tunnel

            if (!initAudioHardware()) {
                stopAll()
                onDisconnected("Could not initialize microphone/speaker")
                return@launch
            }

            onConnected("PC Cloud Audio")
            val aad = callId.toByteArray(StandardCharsets.UTF_8)
            val rec = audioRecord ?: return@launch
            val trk = audioTrack ?: return@launch

            val txChannel = Channel<ByteArray>(capacity = 3, onBufferOverflow = BufferOverflow.DROP_OLDEST)
            val writerJob = scope.launch(Dispatchers.IO) {
                try {
                    for (frame in txChannel) {
                        if (!running || !tunnel.isOpen) break
                        if (!tunnel.sendBinaryFrame(frame)) break
                    }
                } catch (_: Throwable) {
                    // Clean exit on hangup
                }
            }

            sendJob = scope.launch(Dispatchers.IO) {
                val pcm = ShortArray(ImaAdpcmCodec.FRAME_SAMPLES)
                var seq = 0
                try {
                    rec.startRecording()
                    while (isActive && running && tunnel.isOpen) {
                        val read = readFullPcmFrame(rec, pcm)
                        if (read <= 0) continue
                        if (isMuted) pcm.fill(0)
                        val adpcm = ImaAdpcmCodec.encodeFrame(pcm, read)
                        val frame = packAudioFrame(seq++, adpcm, aesKey, aad)
                        txChannel.trySend(frame)
                    }
                } catch (_: Throwable) {
                    // Capture stopped on hangup
                } finally {
                    txChannel.close()
                    runCatching { rec.stop() }
                }
            }

            var lastPlayedSeq = -1
            try {
                trk.play()
                while (running && tunnel.isOpen) {
                    when (val event = tunnel.readNextEvent()) {
                        is CloudTunnelEvent.Binary -> {
                            if (event.bytes.size <= 5) continue
                            val unpacked = unpackAudioFrame(event.bytes, aesKey, aad) ?: continue
                            val (seq, adpcm) = unpacked
                            if (lastPlayedSeq >= 0 && seq < lastPlayedSeq - 12) continue
                            lastPlayedSeq = maxOf(lastPlayedSeq, seq)
                            val pcm = ImaAdpcmCodec.decodeFrame(adpcm, ImaAdpcmCodec.FRAME_SAMPLES)
                            runCatching { trk.write(pcm, 0, pcm.size) }
                        }
                        CloudTunnelEvent.PeerReady -> Unit
                        CloudTunnelEvent.Closed -> break
                    }
                }
            } catch (_: Throwable) {
                // Clean exit
            } finally {
                txChannel.close()
                writerJob.cancel()
                runCatching { trk.stop() }
                if (running) {
                    onDisconnected("Call ended")
                }
            }
        }
        return true
    }

    private fun closeCloudAudioTunnel() {
        runCatching { cloudAudioTunnel?.close() }
        cloudAudioTunnel = null
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    /**
     * Returns true if Bluetooth (LE Audio / HFP SCO / A2DP) or wired/USB headphones are connected.
     */
    fun hasExternalHeadsetConnected(): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.availableCommunicationDevices.any { isHeadsetDevice(it) }
            } else {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                    isHeadsetDevice(it) || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                }
            }
        }.getOrDefault(false)
    }

    private fun isHeadsetDevice(device: AudioDeviceInfo): Boolean {
        val t = device.type
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && t == AudioDeviceInfo.TYPE_BLE_HEADSET) {
            return true
        }
        return t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            t == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            t == AudioDeviceInfo.TYPE_USB_HEADSET
    }

    fun setSpeakerphone(enabled: Boolean) {
        isSpeakerOn = enabled
        applyAudioRoute(preferSpeaker = enabled)
    }

    @SuppressLint("MissingPermission")
    private fun applyAudioRoute(preferSpeaker: Boolean) {
        val am = audioManager ?: return
        var resolvedLabel = if (preferSpeaker) "Speaker" else "Earpiece"
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = am.availableCommunicationDevices
                if (preferSpeaker) {
                    val speaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) {
                        am.setCommunicationDevice(speaker)
                        resolvedLabel = "Speaker"
                    }
                } else {
                    // Priority: LE Audio Buds -> Bluetooth HFP SCO Headphones -> USB/Wired Headset -> Earpiece
                    val preferredHeadset =
                        devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
                            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
                            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }

                    if (preferredHeadset != null) {
                        am.setCommunicationDevice(preferredHeadset)
                        resolvedLabel = when (preferredHeadset.type) {
                            AudioDeviceInfo.TYPE_BLE_HEADSET,
                            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
                            else -> "Headset"
                        }
                    } else {
                        val earpiece = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        if (earpiece != null) {
                            am.setCommunicationDevice(earpiece)
                            resolvedLabel = "Earpiece"
                        } else {
                            am.clearCommunicationDevice()
                        }
                    }
                }
            } else {
                val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                val hasBt = outputs.any {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                }
                val hasWired = outputs.any {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }
                @Suppress("DEPRECATION")
                if (preferSpeaker) {
                    if (am.isBluetoothScoOn) {
                        am.isBluetoothScoOn = false
                        am.stopBluetoothSco()
                    }
                    am.isSpeakerphoneOn = true
                    resolvedLabel = "Speaker"
                } else if (hasBt) {
                    am.isSpeakerphoneOn = false
                    am.startBluetoothSco()
                    am.isBluetoothScoOn = true
                    resolvedLabel = "Bluetooth"
                } else {
                    if (am.isBluetoothScoOn) {
                        am.isBluetoothScoOn = false
                        am.stopBluetoothSco()
                    }
                    am.isSpeakerphoneOn = false
                    resolvedLabel = if (hasWired) "Headset" else "Earpiece"
                }
            }
        }
        activeAudioRouteLabel = resolvedLabel
        onAudioRouteChanged?.invoke(resolvedLabel, preferSpeaker)
    }

    private fun requestCallAudioFocus(am: AudioManager) {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .build()
            am.requestAudioFocus(req)
            audioFocusRequest = req
        }
    }

    private fun registerHeadsetHotplugCallback(am: AudioManager) {
        unregisterHeadsetHotplugCallback(am)
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (!running) return
                if (addedDevices.any { isHeadsetDevice(it) }) {
                    // User just put on / connected Bluetooth or wired headphones -> route voice to headset automatically
                    isSpeakerOn = false
                    applyAudioRoute(preferSpeaker = false)
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                if (!running) return
                if (removedDevices.any { isHeadsetDevice(it) }) {
                    applyAudioRoute(preferSpeaker = isSpeakerOn)
                }
            }
        }
        audioDeviceCallback = cb
        runCatching { am.registerAudioDeviceCallback(cb, null) }
    }

    private fun unregisterHeadsetHotplugCallback(am: AudioManager) {
        audioDeviceCallback?.let { cb ->
            runCatching { am.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
    }

    fun stopAll() {
        running = false
        stopRingtone()
        sendJob?.cancel()
        sendJob = null
        receiveJob?.cancel()
        receiveJob = null

        closeUdpSocket()
        closeBluetoothSockets()
        closeCloudAudioTunnel()
        releaseAudioHardware()

        isMuted = false
        isSpeakerOn = false
    }

    @SuppressLint("MissingPermission")
    private fun initAudioHardware(): Boolean {
        releaseAudioHardware()
        val am = audioManager
        if (am != null) {
            previousAudioMode = am.mode
            requestCallAudioFocus(am)
            runCatching { am.mode = AudioManager.MODE_IN_COMMUNICATION }
            // If headphones/BT headset are attached, prefer headset over blasting the speaker on call start
            if (isSpeakerOn && hasExternalHeadsetConnected()) {
                isSpeakerOn = false
            }
            applyAudioRoute(preferSpeaker = isSpeakerOn)
            registerHeadsetHotplugCallback(am)
        }

        val sampleRate = ImaAdpcmCodec.SAMPLE_RATE_HZ
        val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(ImaAdpcmCodec.FRAME_SAMPLES * 4)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(ImaAdpcmCodec.FRAME_SAMPLES * 4)

        val rec = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf * 2
            )
        }.getOrNull()?.takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            ?: runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minRecBuf * 2
                )
            }.getOrNull() ?: return false

        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { rec.release() }
            return false
        }

        val sessionId = rec.audioSessionId
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
        }
        runCatching {
            if (AutomaticGainControl.isAvailable()) {
                agc = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }
        }

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minPlayBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_NONE)
                .build()
        }.getOrNull() ?: run {
            runCatching { rec.release() }
            return false
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { rec.release() }
            runCatching { track.release() }
            return false
        }
        runCatching { track.setVolume(AudioTrack.getMaxVolume()) }

        audioRecord = rec
        audioTrack = track
        return true
    }

    private fun releaseAudioHardware() {
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { agc?.release() }
        agc = null

        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null

        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null

        audioManager?.let { am ->
            unregisterHeadsetHotplugCallback(am)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    if (am.isBluetoothScoOn) {
                        am.isBluetoothScoOn = false
                        am.stopBluetoothSco()
                    }
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = false
                }
                am.mode = previousAudioMode
            }
            audioFocusRequest?.let { req ->
                runCatching { am.abandonAudioFocusRequest(req) }
            }
            audioFocusRequest = null
        }
        activeAudioRouteLabel = "Earpiece"
    }

    private fun closeUdpSocket() {
        runCatching { udpSocket?.close() }
        udpSocket = null
    }

    private fun closeBluetoothSockets() {
        runCatching { btL2capServerSocket?.close() }
        btL2capServerSocket = null
        runCatching { btServerSocket?.close() }
        btServerSocket = null
        runCatching { btAudioSocket?.close() }
        btAudioSocket = null
    }

    private fun readFullPcmFrame(rec: AudioRecord, buffer: ShortArray): Int {
        var offset = 0
        while (offset < buffer.size && running) {
            val read = rec.read(buffer, offset, buffer.size - offset)
            if (read <= 0) break
            offset += read
        }
        return offset
    }

    private fun packAudioFrame(seq: Int, adpcm: ByteArray, aesKey: ByteArray?, aad: ByteArray): ByteArray {
        val plain = ByteArray(4 + adpcm.size)
        ByteBuffer.wrap(plain, 0, 4).putInt(seq)
        System.arraycopy(adpcm, 0, plain, 4, adpcm.size)
        return if (aesKey != null) {
            val enc = MeshCryptoEngine.encryptBytes(plain, aesKey, aad)
            ByteArray(1 + enc.size).also {
                it[0] = 1
                System.arraycopy(enc, 0, it, 1, enc.size)
            }
        } else {
            ByteArray(1 + plain.size).also {
                it[0] = 0
                System.arraycopy(plain, 0, it, 1, plain.size)
            }
        }
    }

    private fun unpackAudioFrame(packet: ByteArray, aesKey: ByteArray?, aad: ByteArray): Pair<Int, ByteArray>? {
        if (packet.size <= 5) return null
        val encrypted = packet[0] == 1.toByte()
        val body = packet.copyOfRange(1, packet.size)
        val plain = if (encrypted) {
            if (aesKey == null) return null
            MeshCryptoEngine.decryptBytes(body, aesKey, aad) ?: return null
        } else {
            body
        }
        if (plain.size <= 4) return null
        val seq = ByteBuffer.wrap(plain, 0, 4).int
        val adpcm = plain.copyOfRange(4, plain.size)
        return seq to adpcm
    }

    private fun getVibrator(): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.applicationContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    companion object {
        private const val BT_CALL_SERVICE_NAME = "DayPulseVoiceCall"
        val DAYPULSE_BT_CALL_UUID: UUID = UUID.fromString("8b4f0c92-5d3e-4a7b-9e61-2f1c8d7a4e39")
    }
}
