/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

data class RemoteVideoMeta(
    val active: Boolean,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val mirrored: Boolean,
    val isScreenShare: Boolean = false
)

/**
 * Lightweight zero-dependency Wi-Fi End-to-End Encrypted Video & Screen Share Engine:
 * - Zero-copy Camera2 OR MediaProjection VirtualDisplay -> Hardware H.264 (MediaCodec) Surface Input -> AES-256-GCM TCP Stream
 * - Hardware H.264 (MediaCodec) Decoder -> Remote TextureView Surface
 * - Supports mid-call Camera <-> Screen Share toggling, front/rear camera flip, camera pause signaling, and upright PiP self-preview.
 */
class LocalVideoCallEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onRemoteVideoMetaChanged: (RemoteVideoMeta) -> Unit,
    private val onScreenShareStoppedBySystem: () -> Unit = {}
) {

    private val cameraManager: CameraManager? =
        context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    private var serverSocket: ServerSocket? = null
    private var videoSocket: Socket? = null
    private var cloudVideoTunnel: CloudCallTunnel? = null

    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var projectionCallback: MediaProjection.Callback? = null

    private var encoder: MediaCodec? = null
    private var encoderInputSurface: Surface? = null
    private var decoder: MediaCodec? = null

    private var localTextureView: TextureView? = null
    private var localPreviewSurface: Surface? = null
    private var remoteSurface: Surface? = null

    private var encoderDrainJob: Job? = null
    private var socketWriteJob: Job? = null
    private var socketReadJob: Job? = null
    private var sendChannel: Channel<ByteArray>? = null
    private val queuedOutboundFrames = AtomicInteger(0)
    @Volatile
    private var awaitingCleanKeyframe: Boolean = false
    @Volatile
    private var lastEmittedRemoteMeta: RemoteVideoMeta? = null

    private var currentCallId: String = ""
    private var currentAesKey: ByteArray? = null
    private var captureSize: Size = Size(640, 480)
    private var sensorOrientation: Int = 270
    @Volatile
    private var activeEncoderWidth: Int = 640
    @Volatile
    private var activeEncoderHeight: Int = 480
    @Volatile
    private var activeRotation: Int = 270
    private var lastConfigPacket: ByteArray? = null

    // Cached remote H.264 SPS/PPS so decoder starts cleanly even if TextureView attaches late
    @Volatile
    private var cachedRemoteConfigBytes: ByteArray? = null
    @Volatile
    private var cachedRemoteWidth: Int = 640
    @Volatile
    private var cachedRemoteHeight: Int = 480
    @Volatile
    private var cachedRemoteRotation: Int = 270
    private val decoderLock = Any()

    @Volatile
    var isCameraEnabled: Boolean = true
        private set

    @Volatile
    var isFrontCamera: Boolean = true
        private set

    @Volatile
    var isScreenSharing: Boolean = false
        private set

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var isCloudMode: Boolean = false

    fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun prepareVideoServerSocket(): Int {
        closeServerSocket()
        return runCatching {
            val ss = ServerSocket(0).apply {
                reuseAddress = true
                soTimeout = 20_000
            }
            serverSocket = ss
            ss.localPort
        }.getOrDefault(0)
    }

    /**
     * Attaches the local PiP TextureView for smooth 60fps self-preview (safe to call before or during call).
     */
    fun attachLocalPreview(textureView: TextureView?) {
        localTextureView = textureView
        runCatching { localPreviewSurface?.release() }
        localPreviewSurface = null

        if (textureView == null) {
            if (running && isCameraEnabled && !isScreenSharing) {
                restartCameraSessionOnly()
            }
            return
        }

        val st = textureView.surfaceTexture
        if (st != null) {
            st.setDefaultBufferSize(captureSize.width, captureSize.height)
            localPreviewSurface = Surface(st)
            applyLocalPreviewTransform(textureView)
            if (running && isCameraEnabled && !isScreenSharing) {
                restartCameraSessionOnly()
            }
        }
    }

    /**
     * Attaches the full-screen remote TextureView surface where decoded H.264 frames render directly.
     */
    fun attachRemoteSurface(surfaceTexture: SurfaceTexture?) {
        synchronized(decoderLock) {
            releaseDecoderLocked()
            runCatching { remoteSurface?.release() }
            remoteSurface = surfaceTexture?.let { Surface(it) }
            val cfg = cachedRemoteConfigBytes
            if (remoteSurface != null && cfg != null && running) {
                initDecoderLocked(cachedRemoteWidth, cachedRemoteHeight, cachedRemoteRotation, cfg)
            }
        }
        // Ask remote peer for an immediate H.264 sync keyframe when TextureView mounts so video pops in instantly
        if (surfaceTexture != null && running) {
            enqueueWirePacket(FRAME_TYPE_REQUEST_KEYFRAME, 0, 0, 0, 0, 0L, ByteArray(0))
        }
    }

    /**
     * Caller side: accepts the incoming encrypted video TCP socket and starts full-duplex H.264 streaming.
     */
    fun startAsServer(callId: String, aesKey: ByteArray?) {
        currentCallId = callId
        currentAesKey = aesKey
        isCloudMode = false
        running = true
        isCameraEnabled = hasCameraPermission()
        ensureCameraThread()

        socketReadJob?.cancel()
        socketReadJob = scope.launch(Dispatchers.IO) {
            val srv = serverSocket ?: return@launch
            val accepted = runCatching { srv.accept() }.getOrNull()
            closeServerSocket()
            if (accepted == null || !running) return@launch
            beginDuplexStreaming(accepted, callId, aesKey)
        }
    }

    /**
     * Callee side: connects to the caller's video TCP socket and starts full-duplex H.264 streaming.
     */
    fun startAsClient(callId: String, remoteHost: String, remoteVideoPort: Int, aesKey: ByteArray?) {
        currentCallId = callId
        currentAesKey = aesKey
        isCloudMode = false
        running = true
        isCameraEnabled = hasCameraPermission()
        ensureCameraThread()

        socketReadJob?.cancel()
        socketReadJob = scope.launch(Dispatchers.IO) {
            if (remoteHost.isBlank() || remoteVideoPort <= 0) return@launch
            val sock = runCatching {
                Socket().apply {
                    tcpNoDelay = true
                    sendBufferSize = 256 * 1024
                    receiveBufferSize = 256 * 1024
                    connect(InetSocketAddress(remoteHost, remoteVideoPort), 8_000)
                }
            }.getOrNull()
            if (sock == null || !running) return@launch
            beginDuplexStreaming(sock, callId, aesKey)
        }
    }

    /**
     * Personal Cloud Server relay mode: streams E2EE hardware H.264 camera & screen-share frames
     * over standard WebSocket on 4G/5G mobile data (Tailscale or HTTPS Cloudflare Tunnel).
     */
    fun startCloudRelayVideo(
        callId: String,
        serverBaseUrl: String,
        passcode: String,
        userId: String,
        aesKey: ByteArray?
    ) {
        currentCallId = callId
        currentAesKey = aesKey
        isCloudMode = true
        running = true
        isCameraEnabled = hasCameraPermission()
        ensureCameraThread()

        socketReadJob?.cancel()
        socketReadJob = scope.launch(Dispatchers.IO) {
            if (serverBaseUrl.isBlank()) return@launch
            val tunnel = CloudCallTunnel.connect(
                serverBaseUrl = serverBaseUrl,
                passcode = passcode,
                callId = callId,
                channel = "video",
                userId = userId,
                isVideo = true
            )
            if (tunnel == null || !running) {
                runCatching { tunnel?.close() }
                return@launch
            }
            beginCloudDuplexStreaming(tunnel, callId, aesKey)
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (isScreenSharing) {
            stopScreenShare(resumeCamera = enabled)
            return
        }
        val effective = enabled && hasCameraPermission()
        isCameraEnabled = effective
        if (!running) return
        if (effective) {
            startCameraAndEncoder()
        } else {
            stopActiveVideoSource()
            enqueueWirePacket(
                frameType = FRAME_TYPE_CAMERA_OFF,
                width = captureSize.width,
                height = captureSize.height,
                rotation = sensorOrientation,
                flags = 0,
                ptsUs = 0L,
                nalBytes = ByteArray(0)
            )
        }
    }

    fun flipCamera(): Boolean {
        if (isScreenSharing) return isFrontCamera
        isFrontCamera = !isFrontCamera
        if (running && isCameraEnabled) {
            stopActiveVideoSource()
            startCameraAndEncoder()
        }
        return isFrontCamera
    }

    /**
     * Switches the active H.264 stream from Camera2 to live MediaProjection screen capture.
     * MUST be called after `ScreenShareService` has entered foreground with `mediaProjection` type.
     */
    fun startScreenShare(resultCode: Int, resultData: Intent): Boolean {
        if (!running) return false
        val mpm = context.applicationContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return false

        stopActiveVideoSource()
        ensureCameraThread()
        val handler = cameraHandler ?: return false

        val projection = runCatching { mpm.getMediaProjection(resultCode, resultData) }.getOrNull()
            ?: return false

        val (screenW, screenH, densityDpi) = chooseScreenCaptureSize()
        activeEncoderWidth = screenW
        activeEncoderHeight = screenH
        activeRotation = 0
        lastConfigPacket = null

        val codec = runCatching {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                screenW,
                screenH
            ).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (isCloudMode) CLOUD_SCREEN_BITRATE_BPS else SCREEN_BITRATE_BPS)
                setInteger(MediaFormat.KEY_FRAME_RATE, if (isCloudMode) CLOUD_SCREEN_FPS else SCREEN_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, SCREEN_I_FRAME_INTERVAL_SEC)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
                setInteger(MediaFormat.KEY_OPERATING_RATE, SCREEN_FPS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setInteger(MediaFormat.KEY_LATENCY, 0)
                }
                // Refresh static screen gently every 1s without flooding Wi-Fi bandwidth
                setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 1_000_000L)
            }
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
        }.getOrNull() ?: run {
            runCatching { projection.stop() }
            return false
        }

        val inputSurface = runCatching { codec.createInputSurface() }.getOrNull() ?: run {
            runCatching { codec.release() }
            runCatching { projection.stop() }
            return false
        }

        val startedCodec = runCatching {
            codec.start()
            true
        }.getOrDefault(false)
        if (!startedCodec) {
            runCatching { inputSurface.release() }
            runCatching { codec.release() }
            runCatching { projection.stop() }
            return false
        }

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                if (!isScreenSharing) return
                isScreenSharing = false
                stopActiveVideoSource()
                if (running) {
                    if (isCameraEnabled && hasCameraPermission()) {
                        startCameraAndEncoder()
                    } else {
                        enqueueWirePacket(FRAME_TYPE_CAMERA_OFF, 0, 0, 0, 0, 0L, ByteArray(0))
                    }
                }
                onScreenShareStoppedBySystem()
            }
        }
        // Android 14+ (API 34+) strictly requires registering a callback BEFORE createVirtualDisplay()
        runCatching { projection.registerCallback(callback, handler) }

        val display = runCatching {
            projection.createVirtualDisplay(
                "DayPulseScreenShare",
                screenW,
                screenH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                inputSurface,
                null,
                handler
            )
        }.getOrNull()

        if (display == null) {
            runCatching { projection.unregisterCallback(callback) }
            runCatching { projection.stop() }
            runCatching { inputSurface.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            return false
        }

        mediaProjection = projection
        projectionCallback = callback
        virtualDisplay = display
        encoder = codec
        encoderInputSurface = inputSurface
        isScreenSharing = true
        startEncoderDrainLoop(codec)
        return true
    }

    /**
     * Stops active screen sharing and smoothly returns to the camera (or camera-paused state).
     */
    fun stopScreenShare(resumeCamera: Boolean = true) {
        val wasSharing = isScreenSharing
        isScreenSharing = false
        stopActiveVideoSource()
        if (!running || !wasSharing) return
        val shouldResumeCam = resumeCamera && hasCameraPermission()
        isCameraEnabled = shouldResumeCam
        if (shouldResumeCam) {
            startCameraAndEncoder()
        } else {
            enqueueWirePacket(FRAME_TYPE_CAMERA_OFF, 0, 0, 0, 0, 0L, ByteArray(0))
        }
    }

    fun stopAll() {
        running = false
        isScreenSharing = false
        encoderDrainJob?.cancel()
        encoderDrainJob = null
        socketWriteJob?.cancel()
        socketWriteJob = null
        socketReadJob?.cancel()
        socketReadJob = null
        sendChannel?.close()
        sendChannel = null

        stopActiveVideoSource()
        synchronized(decoderLock) {
            releaseDecoderLocked()
            runCatching { remoteSurface?.release() }
            remoteSurface = null
            cachedRemoteConfigBytes = null
        }

        runCatching { localPreviewSurface?.release() }
        localPreviewSurface = null
        localTextureView = null

        runCatching { videoSocket?.close() }
        videoSocket = null
        runCatching { cloudVideoTunnel?.close() }
        cloudVideoTunnel = null
        closeServerSocket()

        runCatching { cameraThread?.quitSafely() }
        cameraThread = null
        cameraHandler = null
        lastConfigPacket = null
        lastEmittedRemoteMeta = null
        queuedOutboundFrames.set(0)
        awaitingCleanKeyframe = false
    }

    private suspend fun beginDuplexStreaming(sock: Socket, callId: String, aesKey: ByteArray?) {
        sock.tcpNoDelay = true
        sock.sendBufferSize = 512 * 1024
        sock.receiveBufferSize = 512 * 1024
        videoSocket = sock

        queuedOutboundFrames.set(0)
        awaitingCleanKeyframe = false
        lastEmittedRemoteMeta = null

        val channel = Channel<ByteArray>(capacity = Channel.UNLIMITED)
        sendChannel = channel

        // Outbound encrypted H.264 writer loop
        socketWriteJob?.cancel()
        socketWriteJob = scope.launch(Dispatchers.IO) {
            try {
                val dos = DataOutputStream(BufferedOutputStream(sock.outputStream, 256 * 1024))
                for (wirePacket in channel) {
                    queuedOutboundFrames.decrementAndGet()
                    if (!running || sock.isClosed) break
                    dos.writeInt(wirePacket.size)
                    dos.write(wirePacket)
                    dos.flush()
                }
            } catch (_: Throwable) {
                // Socket closed on hangup
            }
        }

        // Start local Camera2 + hardware H.264 encoder
        if (isCameraEnabled && hasCameraPermission()) {
            startCameraAndEncoder()
        } else {
            enqueueWirePacket(FRAME_TYPE_CAMERA_OFF, 0, 0, 0, 0, 0L, ByteArray(0))
        }

        // Inbound encrypted H.264 reader + hardware decoder loop
        val aad = "vid:$callId".toByteArray(StandardCharsets.UTF_8)
        try {
            val dis = DataInputStream(BufferedInputStream(sock.inputStream, 256 * 1024))
            while (running && !sock.isClosed) {
                val len = dis.readInt()
                if (len <= 1 || len > MAX_VIDEO_FRAME_BYTES) break
                val wireBytes = ByteArray(len)
                dis.readFully(wireBytes)
                handleIncomingWireFrame(wireBytes, aesKey, aad)
            }
        } catch (_: Throwable) {
            // Cleanly ends on hangup
        } finally {
            emitRemoteVideoMeta(RemoteVideoMeta(false, 480, 640, 0, false, false))
        }
    }

    private suspend fun beginCloudDuplexStreaming(tunnel: CloudCallTunnel, callId: String, aesKey: ByteArray?) {
        cloudVideoTunnel = tunnel
        queuedOutboundFrames.set(0)
        awaitingCleanKeyframe = false
        lastEmittedRemoteMeta = null

        val channel = Channel<ByteArray>(capacity = Channel.UNLIMITED)
        sendChannel = channel

        socketWriteJob?.cancel()
        socketWriteJob = scope.launch(Dispatchers.IO) {
            try {
                for (wirePacket in channel) {
                    queuedOutboundFrames.decrementAndGet()
                    if (!running || !tunnel.isOpen) break
                    if (!tunnel.sendBinaryFrame(wirePacket)) break
                }
            } catch (_: Throwable) {
                // Clean exit on hangup
            }
        }

        if (isCameraEnabled && hasCameraPermission()) {
            startCameraAndEncoder()
        } else {
            enqueueWirePacket(FRAME_TYPE_CAMERA_OFF, 0, 0, 0, 0, 0L, ByteArray(0))
        }

        val aad = "vid:$callId".toByteArray(StandardCharsets.UTF_8)
        try {
            while (running && tunnel.isOpen) {
                when (val event = tunnel.readNextEvent()) {
                    is CloudTunnelEvent.Binary -> {
                        if (event.bytes.size <= 1 || event.bytes.size > MAX_VIDEO_FRAME_BYTES) continue
                        handleIncomingWireFrame(event.bytes, aesKey, aad)
                    }
                    CloudTunnelEvent.PeerReady -> {
                        // Resend SPS/PPS + request clean keyframe so the newly joined peer gets instant video
                        lastConfigPacket?.let { cfg ->
                            val flags = FLAG_KEYFRAME or
                                (if (!isScreenSharing && isFrontCamera) FLAG_MIRRORED else 0) or
                                (if (isScreenSharing) FLAG_SCREEN_SHARE else 0)
                            enqueueWirePacket(FRAME_TYPE_CONFIG, activeEncoderWidth, activeEncoderHeight, activeRotation, flags, 0L, cfg)
                        }
                        runCatching {
                            encoder?.setParameters(
                                Bundle().apply {
                                    putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                                }
                            )
                        }
                    }
                    CloudTunnelEvent.Closed -> break
                }
            }
        } catch (_: Throwable) {
            // Cleanly ends on hangup
        } finally {
            emitRemoteVideoMeta(RemoteVideoMeta(false, 480, 640, 0, false, false))
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCameraAndEncoder() {
        isScreenSharing = false
        stopActiveVideoSource()
        if (!running || !hasCameraPermission()) return
        val manager = cameraManager ?: return
        ensureCameraThread()
        val handler = cameraHandler ?: return

        val cameraId = selectCameraId(manager, isFrontCamera) ?: return
        val chars = runCatching { manager.getCameraCharacteristics(cameraId) }.getOrNull() ?: return
        sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
        captureSize = chooseCaptureSize(chars)

        // Ensure even dimensions required by all hardware H.264 encoders
        val encW = (captureSize.width / 16) * 16
        val encH = (captureSize.height / 16) * 16
        captureSize = Size(encW.coerceAtLeast(320), encH.coerceAtLeast(240))
        activeEncoderWidth = captureSize.width
        activeEncoderHeight = captureSize.height
        activeRotation = sensorOrientation
        lastConfigPacket = null

        localTextureView?.let { tv ->
            tv.post {
                tv.surfaceTexture?.setDefaultBufferSize(captureSize.width, captureSize.height)
                applyLocalPreviewTransform(tv)
            }
        }

        // Configure hardware H.264 MediaCodec encoder with zero-copy Surface input
        val codec = runCatching {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                captureSize.width,
                captureSize.height
            ).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (isCloudMode) CLOUD_VIDEO_BITRATE_BPS else VIDEO_BITRATE_BPS)
                setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setInteger(MediaFormat.KEY_LATENCY, 0)
                }
            }
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
        }.getOrNull() ?: return

        val inputSurface = runCatching { codec.createInputSurface() }.getOrNull() ?: run {
            runCatching { codec.release() }
            return
        }

        runCatching { codec.start() }.onFailure {
            runCatching { inputSurface.release() }
            runCatching { codec.release() }
            return
        }

        encoder = codec
        encoderInputSurface = inputSurface
        startEncoderDrainLoop(codec)

        runCatching {
            manager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        if (!running || !isCameraEnabled || isScreenSharing) {
                            runCatching { camera.close() }
                            return
                        }
                        cameraDevice = camera
                        createCaptureSessionForDevice(camera)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        runCatching { camera.close() }
                        if (cameraDevice === camera) cameraDevice = null
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        runCatching { camera.close() }
                        if (cameraDevice === camera) cameraDevice = null
                    }
                },
                handler
            )
        }
    }

    private fun restartCameraSessionOnly() {
        val dev = cameraDevice ?: return
        createCaptureSessionForDevice(dev)
    }

    @Suppress("DEPRECATION")
    private fun createCaptureSessionForDevice(camera: CameraDevice) {
        val handler = cameraHandler ?: return
        val encSurface = encoderInputSurface ?: return
        runCatching { captureSession?.close() }
        captureSession = null

        val targets = mutableListOf(encSurface)
        val previewSurface = localPreviewSurface
        if (previewSurface != null && previewSurface.isValid) {
            targets.add(previewSurface)
        }

        runCatching {
            camera.createCaptureSession(
                targets,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (!running || !isCameraEnabled || isScreenSharing) {
                            runCatching { session.close() }
                            return
                        }
                        captureSession = session
                        runCatching {
                            val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                targets.forEach { addTarget(it) }
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                            }
                            session.setRepeatingRequest(req.build(), null, handler)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) = Unit
                },
                handler
            )
        }
    }

    private fun startEncoderDrainLoop(codec: MediaCodec) {
        encoderDrainJob?.cancel()
        encoderDrainJob = scope.launch(Dispatchers.IO) {
            val info = MediaCodec.BufferInfo()
            while (isActive && running && (isCameraEnabled || isScreenSharing)) {
                val outIndex = runCatching { codec.dequeueOutputBuffer(info, 25_000L) }.getOrDefault(-1)
                if (outIndex >= 0) {
                    val outBuf = runCatching { codec.getOutputBuffer(outIndex) }.getOrNull()
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        outBuf.get(bytes)

                        val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        val isKeyframe = (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                        val sharing = isScreenSharing
                        val encW = activeEncoderWidth
                        val encH = activeEncoderHeight
                        val encRot = activeRotation
                        val flags = (if (isKeyframe) FLAG_KEYFRAME else 0) or
                            (if (!sharing && isFrontCamera) FLAG_MIRRORED else 0) or
                            (if (sharing) FLAG_SCREEN_SHARE else 0)

                        if (isConfig) {
                            lastConfigPacket = bytes
                            enqueueWirePacket(
                                frameType = FRAME_TYPE_CONFIG,
                                width = encW,
                                height = encH,
                                rotation = encRot,
                                flags = flags,
                                ptsUs = 0L,
                                nalBytes = bytes
                            )
                        } else {
                            // H.264-aware congestion control: NEVER drop random P-frames mid-GOP
                            // (which causes garbled/frozen video); if backed up, request a clean keyframe
                            val backlog = queuedOutboundFrames.get()
                            if (isKeyframe) {
                                awaitingCleanKeyframe = false
                                lastConfigPacket?.let { cfg ->
                                    enqueueWirePacket(
                                        frameType = FRAME_TYPE_CONFIG,
                                        width = encW,
                                        height = encH,
                                        rotation = encRot,
                                        flags = flags,
                                        ptsUs = 0L,
                                        nalBytes = cfg
                                    )
                                }
                                enqueueWirePacket(
                                    frameType = FRAME_TYPE_VIDEO,
                                    width = encW,
                                    height = encH,
                                    rotation = encRot,
                                    flags = flags,
                                    ptsUs = info.presentationTimeUs,
                                    nalBytes = bytes
                                )
                            } else if (!awaitingCleanKeyframe && backlog < MAX_OUTBOUND_BACKLOG_FRAMES) {
                                enqueueWirePacket(
                                    frameType = FRAME_TYPE_VIDEO,
                                    width = encW,
                                    height = encH,
                                    rotation = encRot,
                                    flags = flags,
                                    ptsUs = info.presentationTimeUs,
                                    nalBytes = bytes
                                )
                            } else if (!awaitingCleanKeyframe) {
                                awaitingCleanKeyframe = true
                                runCatching {
                                    codec.setParameters(
                                        Bundle().apply {
                                            putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    runCatching { codec.releaseOutputBuffer(outIndex, false) }
                }
            }
        }
    }

    private fun enqueueWirePacket(
        frameType: Int,
        width: Int,
        height: Int,
        rotation: Int,
        flags: Int,
        ptsUs: Long,
        nalBytes: ByteArray
    ) {
        val ch = sendChannel ?: return
        val inner = ByteBuffer.allocate(16 + nalBytes.size).apply {
            put(frameType.toByte())
            putShort(width.toShort())
            putShort(height.toShort())
            putShort(rotation.toShort())
            put(flags.toByte())
            putLong(ptsUs)
            put(nalBytes)
        }.array()

        val key = currentAesKey
        val wire = if (key != null) {
            val aad = "vid:$currentCallId".toByteArray(StandardCharsets.UTF_8)
            val enc = MeshCryptoEngine.encryptBytes(inner, key, aad)
            ByteArray(1 + enc.size).also {
                it[0] = 1
                System.arraycopy(enc, 0, it, 1, enc.size)
            }
        } else {
            ByteArray(1 + inner.size).also {
                it[0] = 0
                System.arraycopy(inner, 0, it, 1, inner.size)
            }
        }
        if (ch.trySend(wire).isSuccess) {
            queuedOutboundFrames.incrementAndGet()
        }
    }

    private fun emitRemoteVideoMeta(meta: RemoteVideoMeta) {
        if (lastEmittedRemoteMeta == meta) return
        lastEmittedRemoteMeta = meta
        onRemoteVideoMetaChanged(meta)
    }

    private fun handleIncomingWireFrame(wireBytes: ByteArray, aesKey: ByteArray?, aad: ByteArray) {
        val isEncrypted = wireBytes[0] == 1.toByte()
        val body = wireBytes.copyOfRange(1, wireBytes.size)
        val inner = if (isEncrypted) {
            if (aesKey == null) return
            MeshCryptoEngine.decryptBytes(body, aesKey, aad) ?: return
        } else {
            body
        }
        if (inner.size < 16) return

        val bb = ByteBuffer.wrap(inner)
        val frameType = bb.get().toInt() and 0xFF
        val width = bb.short.toInt() and 0xFFFF
        val height = bb.short.toInt() and 0xFFFF
        val rotation = bb.short.toInt() and 0xFFFF
        val flags = bb.get().toInt() and 0xFF
        val ptsUs = bb.long
        val nalBytes = ByteArray(bb.remaining())
        bb.get(nalBytes)

        val mirrored = (flags and FLAG_MIRRORED) != 0
        val isScreen = (flags and FLAG_SCREEN_SHARE) != 0

        when (frameType) {
            FRAME_TYPE_REQUEST_KEYFRAME -> {
                if (running && (isCameraEnabled || isScreenSharing)) {
                    lastConfigPacket?.let { cfg ->
                        val cfgFlags = FLAG_KEYFRAME or
                            (if (!isScreenSharing && isFrontCamera) FLAG_MIRRORED else 0) or
                            (if (isScreenSharing) FLAG_SCREEN_SHARE else 0)
                        enqueueWirePacket(FRAME_TYPE_CONFIG, activeEncoderWidth, activeEncoderHeight, activeRotation, cfgFlags, 0L, cfg)
                    }
                    runCatching {
                        encoder?.setParameters(
                            Bundle().apply {
                                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                            }
                        )
                    }
                }
            }

            FRAME_TYPE_CAMERA_OFF -> {
                emitRemoteVideoMeta(
                    RemoteVideoMeta(
                        active = false,
                        width = width.coerceAtLeast(320),
                        height = height.coerceAtLeast(240),
                        rotationDegrees = rotation,
                        mirrored = mirrored,
                        isScreenShare = false
                    )
                )
            }

            FRAME_TYPE_CONFIG -> {
                val newW = width.coerceAtLeast(320)
                val newH = height.coerceAtLeast(240)
                val changed = cachedRemoteConfigBytes?.contentEquals(nalBytes) != true ||
                    cachedRemoteWidth != newW ||
                    cachedRemoteHeight != newH ||
                    cachedRemoteRotation != rotation
                cachedRemoteWidth = newW
                cachedRemoteHeight = newH
                cachedRemoteRotation = rotation
                cachedRemoteConfigBytes = nalBytes
                if (changed) {
                    emitRemoteVideoMeta(
                        RemoteVideoMeta(
                            active = true,
                            width = newW,
                            height = newH,
                            rotationDegrees = rotation,
                            mirrored = mirrored,
                            isScreenShare = isScreen
                        )
                    )
                }
                synchronized(decoderLock) {
                    if (remoteSurface != null && (decoder == null || changed)) {
                        initDecoderLocked(cachedRemoteWidth, cachedRemoteHeight, cachedRemoteRotation, nalBytes)
                    }
                }
            }

            FRAME_TYPE_VIDEO -> {
                emitRemoteVideoMeta(
                    RemoteVideoMeta(
                        active = true,
                        width = width.coerceAtLeast(320),
                        height = height.coerceAtLeast(240),
                        rotationDegrees = rotation,
                        mirrored = mirrored,
                        isScreenShare = isScreen
                    )
                )
                synchronized(decoderLock) {
                    val dec = decoder ?: run {
                        val cfg = cachedRemoteConfigBytes
                        if (remoteSurface != null && cfg != null) {
                            initDecoderLocked(cachedRemoteWidth, cachedRemoteHeight, cachedRemoteRotation, cfg)
                            decoder
                        } else null
                    } ?: return

                    runCatching {
                        val inIdx = dec.dequeueInputBuffer(15_000L)
                        if (inIdx >= 0) {
                            val inBuf = dec.getInputBuffer(inIdx)
                            inBuf?.clear()
                            inBuf?.put(nalBytes)
                            val codecFlags = if ((flags and FLAG_KEYFRAME) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                            dec.queueInputBuffer(inIdx, 0, nalBytes.size, ptsUs, codecFlags)
                        }
                        // Wait up to 8ms on first output poll so final scroll/tap frame displays immediately,
                        // and handle INFO_OUTPUT_FORMAT_CHANGED (-2) without exiting early.
                        val outInfo = MediaCodec.BufferInfo()
                        var outIdx = dec.dequeueOutputBuffer(outInfo, 8_000L)
                        while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            if (outIdx >= 0) {
                                dec.releaseOutputBuffer(outIdx, true)
                            }
                            outIdx = dec.dequeueOutputBuffer(outInfo, 0L)
                        }
                    }
                }
            }
        }
    }

    private fun initDecoderLocked(width: Int, height: Int, rotationDegrees: Int, configBytes: ByteArray) {
        releaseDecoderLocked()
        val surf = remoteSurface ?: return
        if (!surf.isValid) return

        runCatching {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(configBytes))
                setInteger(MediaFormat.KEY_ROTATION, rotationDegrees)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
                // Eliminate Android hardware decoder 4-8 frame movie reorder lag (cuts decode latency to ~1 frame!)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
                }
            }
            val dec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, surf, null, 0)
                start()
            }
            decoder = dec
        }
    }

    private fun releaseDecoderLocked() {
        runCatching { decoder?.stop() }
        runCatching { decoder?.release() }
        decoder = null
    }

    private fun stopActiveVideoSource() {
        encoderDrainJob?.cancel()
        encoderDrainJob = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        val cb = projectionCallback
        projectionCallback = null
        if (cb != null) {
            runCatching { mediaProjection?.unregisterCallback(cb) }
        }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { encoder?.stop() }
        runCatching { encoder?.release() }
        encoder = null
        runCatching { encoderInputSurface?.release() }
        encoderInputSurface = null
        lastConfigPacket = null
    }

    private fun chooseScreenCaptureSize(): Triple<Int, Int, Int> {
        val dm = context.resources.displayMetrics
        val rawW = dm.widthPixels.coerceAtLeast(360)
        val rawH = dm.heightPixels.coerceAtLeast(640)
        // 960px max edge keeps text razor-sharp while cutting pixel throughput ~44% vs 1280px for ultra-smooth 24fps LAN streaming
        val scale = (SCREEN_MAX_EDGE_PX / maxOf(rawW, rawH).toFloat()).coerceAtMost(1f)
        val encW = ((rawW * scale).toInt() / 16) * 16
        val encH = ((rawH * scale).toInt() / 16) * 16
        val dpi = (dm.densityDpi * scale).toInt().coerceAtLeast(160)
        return Triple(encW.coerceAtLeast(320), encH.coerceAtLeast(240), dpi)
    }

    private fun closeServerSocket() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun ensureCameraThread() {
        if (cameraThread?.isAlive == true) return
        val thread = HandlerThread("DayPulseCamera2").apply { start() }
        cameraThread = thread
        cameraHandler = Handler(thread.looper)
    }

    private fun selectCameraId(manager: CameraManager, preferFront: Boolean): String? = runCatching {
        val desiredFacing = if (preferFront) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val ids = manager.cameraIdList
        ids.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == desiredFacing
        } ?: ids.firstOrNull()
    }.getOrNull()

    private fun chooseCaptureSize(chars: CameraCharacteristics): Size {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return Size(640, 480)
        val sizes = map.getOutputSizes(SurfaceTexture::class.java).orEmpty()
        if (sizes.isEmpty()) return Size(640, 480)
        // Prefer ~640x480 for snappy low-latency hardware H.264 encoding on Wi-Fi LAN
        return sizes
            .filter { it.width in 320..960 && it.height in 240..720 }
            .minByOrNull { kotlin.math.abs(it.width * it.height - 640 * 480) }
            ?: sizes.minByOrNull { kotlin.math.abs(it.width * it.height - 640 * 480) }
            ?: Size(640, 480)
    }

    /**
     * Camera2 automatically writes sensor orientation + front-camera mirror metadata into the
     * SurfaceTexture transform; this helper ensures clean center-crop aspect ratio inside the PiP view.
     */
    private fun applyLocalPreviewTransform(tv: TextureView) {
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return

        val rotated = sensorOrientation == 90 || sensorOrientation == 270
        val contentW = if (rotated) captureSize.height.toFloat() else captureSize.width.toFloat()
        val contentH = if (rotated) captureSize.width.toFloat() else captureSize.height.toFloat()
        val contentAspect = contentW / contentH
        val viewAspect = viewW / viewH

        val scaleX: Float
        val scaleY: Float
        if (contentAspect > viewAspect) {
            scaleX = contentAspect / viewAspect
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewAspect / contentAspect
        }
        val matrix = Matrix().apply {
            setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        }
        tv.setTransform(matrix)
    }

    companion object {
        private const val VIDEO_BITRATE_BPS = 750_000
        private const val CLOUD_VIDEO_BITRATE_BPS = 600_000
        private const val VIDEO_FPS = 20
        private const val SCREEN_MAX_EDGE_PX = 960f
        private const val SCREEN_BITRATE_BPS = 1_100_000
        private const val CLOUD_SCREEN_BITRATE_BPS = 900_000
        private const val SCREEN_FPS = 24
        private const val CLOUD_SCREEN_FPS = 20
        private const val SCREEN_I_FRAME_INTERVAL_SEC = 2
        private const val MAX_OUTBOUND_BACKLOG_FRAMES = 8
        private const val MAX_VIDEO_FRAME_BYTES = 1024 * 1024

        private const val FRAME_TYPE_VIDEO = 1
        private const val FRAME_TYPE_CONFIG = 2
        private const val FRAME_TYPE_CAMERA_OFF = 3
        private const val FRAME_TYPE_REQUEST_KEYFRAME = 4

        private const val FLAG_KEYFRAME = 1
        private const val FLAG_MIRRORED = 2
        private const val FLAG_SCREEN_SHARE = 4
    }
}
