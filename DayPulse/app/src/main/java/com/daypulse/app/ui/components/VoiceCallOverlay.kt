/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScreenShare
import androidx.compose.material.icons.automirrored.filled.StopScreenShare
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import com.daypulse.app.data.model.ActiveCallState
import com.daypulse.app.data.model.CallPhase
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.IndigoPrimary
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TealActive
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoiceCallOverlay(
    callState: ActiveCallState,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit = {},
    onFlipCamera: () -> Unit = {},
    onToggleScreenShare: () -> Unit = {},
    onAttachLocalPreview: (TextureView?) -> Unit = {},
    onAttachRemoteSurface: (SurfaceTexture?) -> Unit = {}
) {
    var elapsedMs by remember(callState.callId, callState.connectedAtEpochMs) {
        mutableLongStateOf(0L)
    }
    var remoteZoomScale by remember(callState.callId, callState.remoteScreenSharing) {
        mutableFloatStateOf(1f)
    }
    var remotePanOffset by remember(callState.callId, callState.remoteScreenSharing) {
        mutableStateOf(Offset.Zero)
    }
    var controlsVisible by remember(callState.callId, callState.remoteScreenSharing) {
        mutableStateOf(true)
    }

    LaunchedEffect(callState.phase, callState.connectedAtEpochMs) {
        while (callState.phase == CallPhase.ACTIVE && callState.connectedAtEpochMs > 0L) {
            elapsedMs = (System.currentTimeMillis() - callState.connectedAtEpochMs).coerceAtLeast(0L)
            delay(500L)
        }
    }

    DisposableEffect(callState.callId) {
        onDispose {
            onAttachLocalPreview(null)
            onAttachRemoteSurface(null)
        }
    }

    val isRinging = callState.phase == CallPhase.INCOMING_RINGING || callState.phase == CallPhase.OUTGOING_RINGING
    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRinging) 1.18f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val initials = remember(callState.peerName, callState.peerHandle) {
        val parts = callState.peerName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.isEmpty() -> callState.peerHandle.removePrefix("@").take(2).uppercase().ifEmpty { "DP" }
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }

    val showActiveVideoStage = callState.isVideoCall && callState.phase == CallPhase.ACTIVE
    val isViewingSharedScreen = showActiveVideoStage && callState.remoteScreenSharing
    val showHudChrome = !isViewingSharedScreen || controlsVisible

    // Reserve clean non-overlapping vertical margins around the shared screen when HUD bars are visible
    val stageTopReserve by animateDpAsState(
        targetValue = if (isViewingSharedScreen && controlsVisible) 62.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "screen_stage_top"
    )
    val stageBottomReserve by animateDpAsState(
        targetValue = if (isViewingSharedScreen && controlsVisible) 148.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "screen_stage_bottom"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (showActiveVideoStage) {
                    Brush.verticalGradient(listOf(Color.Black, Color.Black))
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0B1120),
                            Color(0xFF172554),
                            Color(0xFF0F172A)
                        )
                    )
                }
            )
    ) {
        // Persistent Remote Hardware-Decoded H.264 Video / Shared Screen Surface
        // Kept at one stable Compose node so TextureView never tears down when switching Camera <-> Screen Share.
        if (showActiveVideoStage) {
            val stagePaddingModifier = if (isViewingSharedScreen) {
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = stageTopReserve, bottom = stageBottomReserve)
            } else {
                Modifier.fillMaxSize()
            }

            BoxWithConstraints(
                modifier = stagePaddingModifier
                    .background(Color.Black)
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val maxWidthPx = with(density) { maxWidth.toPx() }
                val maxHeightPx = with(density) { maxHeight.toPx() }

                val rotated = callState.remoteVideoRotation == 90 || callState.remoteVideoRotation == 270
                val displayW = if (rotated) callState.remoteVideoHeight else callState.remoteVideoWidth
                val displayH = if (rotated) callState.remoteVideoWidth else callState.remoteVideoHeight
                val videoAspect = (displayW.toFloat() / displayH.toFloat().coerceAtLeast(1f))
                    .coerceIn(0.35f, 2.8f)
                val containerAspect = (maxWidth / maxHeight).coerceAtLeast(0.1f)
                val fittedW = if (videoAspect > containerAspect) maxWidth else maxHeight * videoAspect
                val fittedH = if (videoAspect > containerAspect) maxWidth / videoAspect else maxHeight

                val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
                    if (!callState.remoteScreenSharing) return@rememberTransformableState
                    val nextScale = (remoteZoomScale * zoomChange).coerceIn(1f, 4f)
                    val maxX = (maxWidthPx * (nextScale - 1f) / 2f).coerceAtLeast(0f)
                    val maxY = (maxHeightPx * (nextScale - 1f) / 2f).coerceAtLeast(0f)
                    val nextOffset = if (nextScale <= 1.02f) {
                        Offset.Zero
                    } else {
                        Offset(
                            x = (remotePanOffset.x + panChange.x).coerceIn(-maxX, maxX),
                            y = (remotePanOffset.y + panChange.y).coerceIn(-maxY, maxY)
                        )
                    }
                    remoteZoomScale = nextScale
                    remotePanOffset = nextOffset
                }

                val tapAndZoomModifier = if (callState.remoteScreenSharing) {
                    Modifier
                        .transformable(
                            state = transformableState,
                            lockRotationOnZoomPan = true,
                            canPan = { remoteZoomScale > 1.02f }
                        )
                        .pointerInput(callState.remoteScreenSharing) {
                            detectTapGestures(
                                onTap = {
                                    controlsVisible = !controlsVisible
                                },
                                onDoubleTap = {
                                    if (remoteZoomScale > 1.05f) {
                                        remoteZoomScale = 1f
                                        remotePanOffset = Offset.Zero
                                    } else {
                                        remoteZoomScale = 2.2f
                                        remotePanOffset = Offset.Zero
                                    }
                                }
                            )
                        }
                } else {
                    Modifier
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(tapAndZoomModifier),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        modifier = Modifier
                            .width(fittedW)
                            .height(fittedH)
                            .graphicsLayer {
                                scaleX = remoteZoomScale
                                scaleY = remoteZoomScale
                                translationX = remotePanOffset.x
                                translationY = remotePanOffset.y
                            },
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                        onAttachRemoteSurface(st)
                                    }

                                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                        onAttachRemoteSurface(null)
                                        return true
                                    }

                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                                }
                            }
                        }
                    )
                }
            }
        }

        // Top & Bottom Scrims only for full-bleed camera calls (shared screen already has dedicated non-overlapping bars)
        if (showActiveVideoStage && !isViewingSharedScreen) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(132.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(185.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))
                    )
            )
        }

        // Top Bar (Compact non-overlapping header when viewing shared screen; fades cleanly on single-tap)
        AnimatedVisibility(
            visible = showHudChrome,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            if (isViewingSharedScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0B1120).copy(alpha = 0.94f))
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ScreenShare,
                            contentDescription = null,
                            tint = TealActive,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "${callState.peerName}'s Screen • ${MeshProtocol.formatDuration(elapsedMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (callState.isEncrypted) {
                                    "E2EE • Tap to hide bars • Pinch to zoom"
                                } else {
                                    "Tap to hide bars • Pinch to zoom"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (remoteZoomScale > 1.05f) {
                        Surface(
                            onClick = {
                                remoteZoomScale = 1f
                                remotePanOffset = Offset.Zero
                            },
                            color = TealActive.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TealActive.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = "${String.format(Locale.US, "%.1fx", remoteZoomScale)} Reset",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    } else if (callState.isEncrypted) {
                        Surface(
                            color = EmeraldCompleted.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "Encrypted",
                                    tint = EmeraldCompleted,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "E2EE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldCompleted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isWifi = callState.transportLabel.contains("Wi-Fi", ignoreCase = true)
                            val isCloud = callState.transportLabel.contains("Cloud", ignoreCase = true)
                            Icon(
                                imageVector = when {
                                    callState.isScreenSharing -> Icons.AutoMirrored.Filled.ScreenShare
                                    callState.isVideoCall -> Icons.Filled.Videocam
                                    isCloud -> Icons.Filled.Cloud
                                    isWifi -> Icons.Filled.Wifi
                                    else -> Icons.Filled.Bluetooth
                                },
                                contentDescription = null,
                                tint = TealActive,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    callState.isScreenSharing && isCloud -> "PC Cloud Screen Share"
                                    callState.isScreenSharing -> "Wi-Fi Screen Share"
                                    else -> callState.transportLabel
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (callState.isEncrypted) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "End-to-End Encrypted",
                                    tint = EmeraldCompleted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "E2EE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldCompleted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (showActiveVideoStage) {
                        Text(
                            text = "${callState.peerName} • ${MeshProtocol.formatDuration(elapsedMs)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (callState.isScreenSharing) {
                            Surface(
                                color = EmeraldCompleted.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, EmeraldCompleted.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ScreenShare,
                                        contentDescription = null,
                                        tint = EmeraldCompleted,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Sharing your screen • Switch to any app",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Corner Rounded PiP Self-Preview (hidden while viewing a remote shared screen so nothing obscures their screen!)
        if (showActiveVideoStage && callState.isCameraEnabled && !callState.isScreenSharing && !isViewingSharedScreen) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 84.dp, end = 16.dp)
                    .width(108.dp)
                    .height(144.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.65f)),
                shadowElevation = 8.dp
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                    onAttachLocalPreview(this@apply)
                                }

                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                                    onAttachLocalPreview(this@apply)
                                }

                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    onAttachLocalPreview(null)
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                            }
                        }
                    }
                )
            }
        }

        // Center Caller Avatar (shown for voice calls, ringing, or when remote camera is off)
        if (!showActiveVideoStage || !callState.remoteCameraActive) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(136.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(IndigoPrimary.copy(alpha = 0.28f))
                    )
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(IndigoPrimary, TealActive))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.headlineLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = callState.peerName.ifBlank { "DayPulse Friend" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (callState.peerHandle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = callState.peerHandle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                val statusText = when (callState.phase) {
                    CallPhase.OUTGOING_RINGING -> callState.statusNote.ifBlank { "Ringing..." }
                    CallPhase.INCOMING_RINGING -> if (callState.isVideoCall) "Incoming DayPulse Video Call" else "Incoming DayPulse Voice Call"
                    CallPhase.CONNECTING -> callState.statusNote.ifBlank { "Connecting..." }
                    CallPhase.ACTIVE -> when {
                        callState.isScreenSharing -> "Sharing your screen • ${MeshProtocol.formatDuration(elapsedMs)}"
                        callState.isVideoCall -> "Camera paused • ${MeshProtocol.formatDuration(elapsedMs)}"
                        else -> MeshProtocol.formatDuration(elapsedMs)
                    }
                    CallPhase.ENDED -> callState.statusNote.ifBlank { "Call ended" }
                    CallPhase.IDLE -> ""
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (callState.phase == CallPhase.ACTIVE) EmeraldCompleted else Color.White.copy(alpha = 0.88f),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Bottom Controls (sits cleanly below the shared screen stage; fades cleanly on single-tap)
        AnimatedVisibility(
            visible = showHudChrome,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isViewingSharedScreen) {
                            Modifier.background(Color(0xFF0B1120).copy(alpha = 0.94f))
                        } else {
                            Modifier
                        }
                    )
                    .navigationBarsPadding()
                    .padding(
                        horizontal = 14.dp,
                        vertical = if (isViewingSharedScreen) 10.dp else 20.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            if (callState.phase == CallPhase.INCOMING_RINGING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallActionCircleButton(
                        icon = Icons.Filled.CallEnd,
                        label = "Decline",
                        containerColor = RoseEnd,
                        contentColor = Color.White,
                        sizeDp = 68,
                        onClick = onDecline
                    )
                    CallActionCircleButton(
                        icon = if (callState.isVideoCall) Icons.Filled.Videocam else Icons.Filled.Call,
                        label = if (callState.isVideoCall) "Accept Video" else "Accept",
                        containerColor = EmeraldCompleted,
                        contentColor = Color.White,
                        sizeDp = 68,
                        onClick = onAccept
                    )
                }
            } else if (callState.phase != CallPhase.ENDED) {
                if (callState.isVideoCall) {
                    if (callState.phase == CallPhase.ACTIVE) {
                        Surface(
                            onClick = onToggleScreenShare,
                            color = if (callState.isScreenSharing) RoseEnd else Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(
                                1.dp,
                                if (callState.isScreenSharing) Color.White.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.28f)
                            ),
                            shadowElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (callState.isScreenSharing) Icons.AutoMirrored.Filled.StopScreenShare else Icons.AutoMirrored.Filled.ScreenShare,
                                    contentDescription = if (callState.isScreenSharing) "Stop Screen Share" else "Share Screen",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (callState.isScreenSharing) "Stop Sharing Screen" else "Share Screen",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(if (isViewingSharedScreen) 8.dp else 14.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val btnSize = if (isViewingSharedScreen) 46 else 52
                        val endSize = if (isViewingSharedScreen) 54 else 62
                        CallActionCircleButton(
                            icon = if (callState.isCameraEnabled && !callState.isScreenSharing) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                            label = when {
                                callState.isScreenSharing -> "Camera"
                                callState.isCameraEnabled -> "Cam On"
                                else -> "Cam Off"
                            },
                            containerColor = if (!callState.isCameraEnabled && !callState.isScreenSharing) Color.White else Color.White.copy(alpha = 0.18f),
                            contentColor = if (!callState.isCameraEnabled && !callState.isScreenSharing) Color(0xFF0F172A) else Color.White,
                            sizeDp = btnSize,
                            onClick = onToggleCamera
                        )
                        CallActionCircleButton(
                            icon = Icons.Filled.Cameraswitch,
                            label = "Flip",
                            containerColor = Color.White.copy(alpha = if (callState.isScreenSharing) 0.08f else 0.18f),
                            contentColor = Color.White.copy(alpha = if (callState.isScreenSharing) 0.42f else 1f),
                            sizeDp = btnSize,
                            onClick = onFlipCamera
                        )
                        CallActionCircleButton(
                            icon = Icons.Filled.CallEnd,
                            label = "End",
                            containerColor = RoseEnd,
                            contentColor = Color.White,
                            sizeDp = endSize,
                            onClick = onEndCall
                        )
                        CallActionCircleButton(
                            icon = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            label = if (callState.isMuted) "Unmute" else "Mute",
                            containerColor = if (callState.isMuted) Color.White else Color.White.copy(alpha = 0.18f),
                            contentColor = if (callState.isMuted) Color(0xFF0F172A) else Color.White,
                            sizeDp = btnSize,
                            onClick = onToggleMute
                        )
                        val routeIsBt = callState.audioRouteLabel == "Bluetooth"
                        val routeIsHeadset = callState.audioRouteLabel == "Headset"
                        val audioIcon = when {
                            callState.isSpeakerOn -> Icons.AutoMirrored.Filled.VolumeUp
                            routeIsBt -> Icons.Filled.Bluetooth
                            routeIsHeadset -> Icons.Filled.Headset
                            else -> Icons.AutoMirrored.Filled.VolumeUp
                        }
                        val audioLabel = when {
                            callState.isSpeakerOn -> "Spkr On"
                            routeIsBt -> "BT Audio"
                            routeIsHeadset -> "Headset"
                            else -> "Speaker"
                        }
                        val audioHighlighted = callState.isSpeakerOn || routeIsBt || routeIsHeadset
                        CallActionCircleButton(
                            icon = audioIcon,
                            label = audioLabel,
                            containerColor = if (audioHighlighted) Color.White else Color.White.copy(alpha = 0.18f),
                            contentColor = if (audioHighlighted) Color(0xFF0F172A) else Color.White,
                            sizeDp = btnSize,
                            onClick = onToggleSpeaker
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallActionCircleButton(
                            icon = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            label = if (callState.isMuted) "Unmute" else "Mute",
                            containerColor = if (callState.isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                            contentColor = if (callState.isMuted) Color(0xFF0F172A) else Color.White,
                            sizeDp = 58,
                            onClick = onToggleMute
                        )
                        CallActionCircleButton(
                            icon = Icons.Filled.CallEnd,
                            label = "End",
                            containerColor = RoseEnd,
                            contentColor = Color.White,
                            sizeDp = 68,
                            onClick = onEndCall
                        )
                        val voiceRouteBt = callState.audioRouteLabel == "Bluetooth"
                        val voiceRouteHeadset = callState.audioRouteLabel == "Headset"
                        val voiceAudioIcon = when {
                            callState.isSpeakerOn -> Icons.AutoMirrored.Filled.VolumeUp
                            voiceRouteBt -> Icons.Filled.Bluetooth
                            voiceRouteHeadset -> Icons.Filled.Headset
                            else -> Icons.AutoMirrored.Filled.VolumeUp
                        }
                        val voiceAudioLabel = when {
                            callState.isSpeakerOn -> "Speaker On"
                            voiceRouteBt -> "BT Audio"
                            voiceRouteHeadset -> "Headset"
                            else -> "Speaker"
                        }
                        val voiceAudioActive = callState.isSpeakerOn || voiceRouteBt || voiceRouteHeadset
                        CallActionCircleButton(
                            icon = voiceAudioIcon,
                            label = voiceAudioLabel,
                            containerColor = if (voiceAudioActive) Color.White else Color.White.copy(alpha = 0.16f),
                            contentColor = if (voiceAudioActive) Color(0xFF0F172A) else Color.White,
                            sizeDp = 58,
                            onClick = onToggleSpeaker
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun CallActionCircleButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    sizeDp: Int,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            onClick = onClick,
            color = containerColor,
            shape = CircleShape,
            modifier = Modifier.size(sizeDp.dp),
            shadowElevation = 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size((sizeDp * 0.46f).dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.88f)
        )
    }
}
