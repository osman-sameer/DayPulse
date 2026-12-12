/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.SharedMediaPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Built-in full-screen Image & Animated GIF viewer with pinch-to-zoom (1x..4x),
 * double-tap zoom (1x <-> 2.5x), clamped pan, and distraction-free chrome toggle.
 */
@Composable
fun BuiltInImageViewerDialog(
    media: SharedMediaPayload,
    onDismiss: () -> Unit,
    onOpenExternally: () -> Unit,
    onSaveToGallery: () -> Unit
) {
    val context = LocalContext.current
    val readableGifFile by produceState<File?>(initialValue = null, media.localPath, media.isAnimatedCapable) {
        value = if (media.isAnimatedCapable && media.localPath.isNotBlank() && File(media.localPath).exists()) {
            withContext(Dispatchers.IO) {
                ChatMediaStorage.obtainReadableFile(context, media.localPath, media.fileName)
            }
        } else null
    }
    val fullBitmap by produceState<Bitmap?>(initialValue = null, media.localPath, media.isAnimatedCapable) {
        value = if ((!media.isAnimatedCapable || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) && media.localPath.isNotBlank() && File(media.localPath).exists()) {
            withContext(Dispatchers.IO) {
                ChatMediaStorage.decodeSampledBitmap(context, media.localPath, maxDim = 2048)
            }
        } else null
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var showChrome by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val maxWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val maxHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { showChrome = !showChrome },
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                        offset = Offset.Zero
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                if (newScale <= 1.01f) {
                                    offset = Offset.Zero
                                } else {
                                    val maxX = ((newScale - 1f) * maxWidthPx) / 2f
                                    val maxY = ((newScale - 1f) * maxHeightPx) / 2f
                                    offset = Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val zoomModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }

                    when {
                        media.isAnimatedCapable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && readableGifFile != null -> {
                            val gifTarget = readableGifFile!!
                            AndroidView(
                                modifier = zoomModifier,
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        scaleType = ImageView.ScaleType.FIT_CENTER
                                    }
                                },
                                update = { view ->
                                    if (view.tag != gifTarget.absolutePath) {
                                        view.tag = gifTarget.absolutePath
                                        runCatching {
                                            val src = ImageDecoder.createSource(gifTarget)
                                            val drawable = ImageDecoder.decodeDrawable(src)
                                            view.setImageDrawable(drawable)
                                            (drawable as? AnimatedImageDrawable)?.start()
                                        }
                                    }
                                }
                            )
                        }

                        fullBitmap != null -> {
                            Image(
                                bitmap = fullBitmap!!.asImageBitmap(),
                                contentDescription = media.fileName,
                                contentScale = ContentScale.Fit,
                                modifier = zoomModifier
                            )
                        }

                        else -> {
                            CircularProgressIndicator(color = Color.White)
                        }
                    }
                }

                // Top Overlay Bar
                AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${MeshProtocol.formatFileSize(media.fileSizeBytes)} • Pinch or double-tap to zoom",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onSaveToGallery) {
                            Icon(Icons.Filled.Download, contentDescription = "Save to Gallery", tint = Color.White)
                        }
                        IconButton(onClick = onOpenExternally) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open externally", tint = Color.White)
                        }
                    }
                }

                // Zoom Reset Pill when zoomed in
                AnimatedVisibility(
                    visible = showChrome && scale > 1.08f,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp)
                ) {
                    Surface(
                        onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        },
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.1f", scale)}× • Tap to reset",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Built-in hardware-accelerated Video Player using Android's native MediaPlayer + TextureView.
 * Zero third-party library overhead; hardware decoder is allocated lazily while open and
 * released immediately in DisposableEffect on close.
 */
@Composable
fun BuiltInVideoPlayerDialog(
    media: SharedMediaPayload,
    onDismiss: () -> Unit,
    onOpenExternally: () -> Unit,
    onSaveToGallery: () -> Unit
) {
    val context = LocalContext.current
    val readableVideoFile by produceState<File?>(initialValue = null, media.localPath) {
        value = if (media.localPath.isNotBlank() && File(media.localPath).exists()) {
            withContext(Dispatchers.IO) {
                ChatMediaStorage.obtainReadableFile(context, media.localPath, media.fileName)
            }
        } else null
    }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var activeSurface by remember { mutableStateOf<Surface?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isCompleted by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }

    var durationMs by remember { mutableIntStateOf(media.durationMs.toInt().coerceAtLeast(0)) }
    var positionMs by remember { mutableIntStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    var videoWidth by remember { mutableIntStateOf(16) }
    var videoHeight by remember { mutableIntStateOf(9) }

    // Smoothly poll playback position while playing
    LaunchedEffect(isPrepared, isPlaying, isSeeking) {
        while (isPrepared && isPlaying && !isSeeking) {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching { positionMs = mp.currentPosition.coerceIn(0, durationMs.coerceAtLeast(1)) }
            }
            delay(200L)
        }
    }

    // Auto-hide controls 3.5s after playback resumes
    LaunchedEffect(showControls, isPlaying, isSeeking) {
        if (showControls && isPlaying && !isSeeking) {
            delay(3_500L)
            showControls = false
        }
    }

    // Guarantee hardware MediaPlayer & Surface release the instant dialog closes
    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            runCatching { activeSurface?.release() }
            activeSurface = null
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        runCatching {
            if (isCompleted) {
                mp.seekTo(0)
                positionMs = 0
                isCompleted = false
                mp.start()
                isPlaying = true
            } else if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                mp.start()
                isPlaying = true
            }
        }
    }

    fun seekBy(deltaMs: Int) {
        val mp = mediaPlayer ?: return
        if (!isPrepared || durationMs <= 0) return
        val target = (positionMs + deltaMs).coerceIn(0, durationMs)
        runCatching {
            mp.seekTo(target)
            positionMs = target
            if (isCompleted && target < durationMs) {
                isCompleted = false
            }
        }
    }

    fun toggleMute() {
        val mp = mediaPlayer ?: return
        val next = !isMuted
        isMuted = next
        val vol = if (next) 0f else 1f
        runCatching { mp.setVolume(vol, vol) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { showControls = !showControls },
                            onDoubleTap = { togglePlayPause() }
                        )
                    }
            ) {
                val containerW = maxWidth
                val containerH = maxHeight
                val videoAspect = (videoWidth.toFloat() / videoHeight.toFloat().coerceAtLeast(1f))
                    .coerceIn(0.35f, 3.0f)
                val containerAspect = (containerW / containerH).coerceAtLeast(0.1f)
                val fittedW = if (videoAspect > containerAspect) containerW else containerH * videoAspect
                val fittedH = if (videoAspect > containerAspect) containerW / videoAspect else containerH

                if (hasError) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Could not play this video format in-app",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Button(onClick = onOpenExternally) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open in External Player")
                        }
                    }
                } else if (readableVideoFile == null) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    val targetFile = readableVideoFile!!
                    AndroidView(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(fittedW)
                            .height(fittedH),
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                        val surface = Surface(st)
                                        activeSurface = surface
                                        runCatching {
                                            val mp = MediaPlayer().apply {
                                                setDataSource(targetFile.absolutePath)
                                                setSurface(surface)
                                                setOnVideoSizeChangedListener { _, vw, vh ->
                                                    if (vw > 0 && vh > 0) {
                                                        videoWidth = vw
                                                        videoHeight = vh
                                                    }
                                                }
                                                setOnPreparedListener { preparedPlayer ->
                                                    durationMs = preparedPlayer.duration.coerceAtLeast(0)
                                                    isPrepared = true
                                                    preparedPlayer.start()
                                                    isPlaying = true
                                                }
                                                setOnCompletionListener {
                                                    isPlaying = false
                                                    isCompleted = true
                                                    positionMs = durationMs
                                                    showControls = true
                                                }
                                                setOnErrorListener { _, _, _ ->
                                                    hasError = true
                                                    isPlaying = false
                                                    true
                                                }
                                                prepareAsync()
                                            }
                                            mediaPlayer = mp
                                        }.onFailure {
                                            hasError = true
                                        }
                                    }

                                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit

                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                        runCatching { mediaPlayer?.setSurface(null) }
                                        runCatching { activeSurface?.release() }
                                        activeSurface = null
                                        return true
                                    }

                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                                }
                            }
                        }
                    )

                    if (!isPrepared) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                // Top Controls Overlay
                AnimatedVisibility(
                    visible = showControls || hasError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)
                                )
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = MeshProtocol.formatFileSize(media.fileSizeBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                        IconButton(onClick = onSaveToGallery) {
                            Icon(Icons.Filled.Download, contentDescription = "Save to Gallery", tint = Color.White)
                        }
                        IconButton(onClick = onOpenExternally) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open externally", tint = Color.White)
                        }
                    }
                }

                // Center Play / Pause / ±10s Skip Controls
                AnimatedVisibility(
                    visible = showControls && isPrepared && !hasError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { seekBy(-10_000) },
                            color = Color.Black.copy(alpha = 0.56f),
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }
                        Surface(
                            onClick = { togglePlayPause() },
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = CircleShape,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        isCompleted -> Icons.Filled.Replay
                                        isPlaying -> Icons.Filled.Pause
                                        else -> Icons.Filled.PlayArrow
                                    },
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Surface(
                            onClick = { seekBy(10_000) },
                            color = Color.Black.copy(alpha = 0.56f),
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }

                // Bottom Seek Scrubber & Mute Bar
                AnimatedVisibility(
                    visible = showControls && isPrepared && !hasError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                                )
                            )
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = MeshProtocol.formatDuration(positionMs.toLong()),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Slider(
                                value = if (durationMs > 0) positionMs.toFloat().coerceIn(0f, durationMs.toFloat()) else 0f,
                                onValueChange = { newPos ->
                                    isSeeking = true
                                    positionMs = newPos.toInt()
                                },
                                onValueChangeFinished = {
                                    runCatching { mediaPlayer?.seekTo(positionMs) }
                                    isSeeking = false
                                    if (isCompleted && positionMs < durationMs) {
                                        isCompleted = false
                                    }
                                },
                                valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            Text(
                                text = MeshProtocol.formatDuration(durationMs.toLong()),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = { toggleMute() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
