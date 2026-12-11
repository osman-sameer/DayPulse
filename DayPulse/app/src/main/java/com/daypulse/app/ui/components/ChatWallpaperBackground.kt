/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import com.daypulse.app.data.model.ChatWallpaperPattern
import com.daypulse.app.data.model.ChatWallpaperPreset
import com.daypulse.app.data.model.ChatWallpaperSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Renders the active chat background:
 * - Default clean theme background
 * - Any of the 4 Light or 4 Dark built-in artistic wallpapers (smooth multi-stop gradient + subtle pattern)
 * - User-selected custom image from device media with a gentle readability scrim
 */
@Composable
fun ChatWallpaperBackground(
    wallpaper: ChatWallpaperSettings,
    modifier: Modifier = Modifier
) {
    val preset = wallpaper.activePreset
    when {
        wallpaper.isCustomImage -> {
            CustomImageWallpaperLayer(
                imagePath = wallpaper.customImagePath.orEmpty(),
                modifier = modifier
            )
        }

        preset != null -> {
            PresetWallpaperLayer(
                preset = preset,
                modifier = modifier
            )
        }

        else -> {
            Box(
                modifier = modifier.background(MaterialTheme.colorScheme.background)
            )
        }
    }
}

@Composable
fun PresetWallpaperLayer(
    preset: ChatWallpaperPreset,
    modifier: Modifier = Modifier
) {
    val top = Color(preset.topColorArgb)
    val mid = Color(preset.midColorArgb)
    val bottom = Color(preset.bottomColorArgb)
    val accent = Color(preset.accentColorArgb)
    val patternAlpha = if (preset.isDark) 0.14f else 0.12f

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(colors = listOf(top, mid, bottom))
        )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            when (preset.pattern) {
                ChatWallpaperPattern.NONE -> Unit

                ChatWallpaperPattern.SOFT_ORBS -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = patternAlpha * 1.6f), Color.Transparent),
                            center = Offset(w * 0.18f, h * 0.2f),
                            radius = w * 0.55f
                        ),
                        radius = w * 0.55f,
                        center = Offset(w * 0.18f, h * 0.2f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = patternAlpha * 1.4f), Color.Transparent),
                            center = Offset(w * 0.86f, h * 0.72f),
                            radius = w * 0.62f
                        ),
                        radius = w * 0.62f,
                        center = Offset(w * 0.86f, h * 0.72f)
                    )
                    drawCircle(
                        color = accent.copy(alpha = patternAlpha * 0.7f),
                        radius = w * 0.24f,
                        center = Offset(w * 0.78f, h * 0.22f),
                        style = Stroke(width = 2.5f)
                    )
                }

                ChatWallpaperPattern.BOTANICAL_ARCS -> {
                    val stroke = Stroke(width = 3f)
                    for (i in 1..4) {
                        val r = w * (0.24f * i)
                        drawCircle(
                            color = accent.copy(alpha = patternAlpha * (1.15f - i * 0.18f)),
                            radius = r,
                            center = Offset(w * 0.95f, h * 0.08f),
                            style = stroke
                        )
                        drawCircle(
                            color = accent.copy(alpha = patternAlpha * (1.1f - i * 0.18f)),
                            radius = r * 0.9f,
                            center = Offset(w * 0.05f, h * 0.92f),
                            style = stroke
                        )
                    }
                }

                ChatWallpaperPattern.GEOMETRIC_DOTS -> {
                    val step = (w / 7.5f).coerceAtLeast(36f)
                    var y = step * 0.5f
                    var row = 0
                    while (y < h) {
                        val xOffset = if (row % 2 == 0) 0f else step * 0.5f
                        var x = step * 0.4f + xOffset
                        while (x < w) {
                            drawCircle(
                                color = accent.copy(alpha = patternAlpha * 1.15f),
                                radius = (step * 0.08f).coerceIn(2.5f, 6f),
                                center = Offset(x, y)
                            )
                            x += step
                        }
                        y += step * 0.9f
                        row++
                    }
                }

                ChatWallpaperPattern.AURORA_WAVES -> {
                    for (wave in 0..2) {
                        val baseY = h * (0.26f + wave * 0.25f)
                        val amp = h * 0.06f
                        val path = Path().apply {
                            moveTo(0f, baseY)
                            cubicTo(
                                w * 0.3f, baseY - amp,
                                w * 0.65f, baseY + amp * 1.2f,
                                w, baseY - amp * 0.4f
                            )
                            lineTo(w, baseY + h * 0.16f)
                            cubicTo(
                                w * 0.65f, baseY + h * 0.16f + amp,
                                w * 0.3f, baseY + h * 0.16f - amp * 0.8f,
                                0f, baseY + h * 0.16f
                            )
                            close()
                        }
                        drawPath(
                            path = path,
                            color = accent.copy(alpha = patternAlpha * (0.9f - wave * 0.15f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomImageWallpaperLayer(
    imagePath: String,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(imagePath) { mutableStateOf<ImageBitmap?>(null) }
    val fallbackBg = MaterialTheme.colorScheme.background

    LaunchedEffect(imagePath) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(imagePath)
                if (!file.exists()) return@runCatching null
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Box(modifier = modifier.background(fallbackBg)) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Gentle scrim so chat bubbles and timestamps always remain legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.14f))
            )
        }
    }
}
