/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

data class MapPinMarker(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val badgeText: String = "",
    val colorArgb: Int = 0xFF3B5BDB.toInt(),
    val isLive: Boolean = false
)

/**
 * Zero-API-key, zero-Play-Services OpenStreetMap tile cache + native Compose slippy map.
 * Caches tiles both in RAM (LRU) and on disk (`cacheDir/osm_tiles`) and renders a clean
 * offline coordinate grid whenever the device has no internet.
 */
object OsmTileCache {
    private val memoryCache = LruCache<String, Bitmap>(72)
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    fun getCached(z: Int, x: Int, y: Int): Bitmap? = memoryCache.get("$z/$x/$y")

    suspend fun loadTile(context: Context, z: Int, x: Int, y: Int): Bitmap? {
        val key = "$z/$x/$y"
        memoryCache.get(key)?.let { return it }
        if (!inFlight.add(key)) return null
        return try {
            withContext(Dispatchers.IO) {
                val diskDir = File(context.applicationContext.cacheDir, "osm_tiles/$z/$x")
                val diskFile = File(diskDir, "$y.png")
                if (diskFile.exists() && diskFile.length() > 128L) {
                    val bmp = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
                    if (bmp != null) {
                        memoryCache.put(key, bmp)
                        return@withContext bmp
                    }
                }
                val url = URL("https://tile.openstreetmap.org/$z/$x/$y.png")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4_500
                    readTimeout = 6_000
                    setRequestProperty("User-Agent", "DayPulseAndroid/2.5 (PersonalProductivityApp)")
                    setRequestProperty("Accept", "image/png")
                }
                try {
                    if (conn.responseCode !in 200..299) return@withContext null
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                    memoryCache.put(key, bmp)
                    runCatching {
                        diskDir.mkdirs()
                        diskFile.writeBytes(bytes)
                    }
                    bmp
                } finally {
                    conn.disconnect()
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            inFlight.remove(key)
        }
    }
}

fun openCoordinatesInExternalMaps(context: Context, lat: Double, lng: Double, label: String) {
    val encLabel = runCatching { URLEncoder.encode(label.ifBlank { "Shared Location" }, "UTF-8") }.getOrDefault("Location")
    val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($encLabel)")
    val mapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(mapIntent) }.onFailure {
        val webUri = Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=16/$lat/$lng")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

@Composable
fun InteractiveOsmMapView(
    centerLat: Double,
    centerLng: Double,
    initialZoom: Double = 14.0,
    focusZoom: Double? = null,
    markers: List<MapPinMarker> = emptyList(),
    routePolyline: List<Pair<Double, Double>> = emptyList(),
    interactive: Boolean = true,
    showControls: Boolean = true,
    onRequestMyLocation: (() -> Unit)? = null,
    onTapMarker: ((MapPinMarker) -> Unit)? = null,
    onTapCoordinate: ((lat: Double, lng: Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestMarkers by rememberUpdatedState(markers)
    val latestOnTapMarker by rememberUpdatedState(onTapMarker)
    val latestOnTapCoordinate by rememberUpdatedState(onTapCoordinate)

    var camLat by remember { mutableDoubleStateOf(centerLat.coerceIn(-85.0, 85.0)) }
    var camLng by remember { mutableDoubleStateOf(centerLng.coerceIn(-180.0, 180.0)) }
    var zoom by remember { mutableDoubleStateOf(initialZoom.coerceIn(3.0, 18.0)) }
    var tileVersion by remember { mutableIntStateOf(0) }

    // Re-center smoothly whenever caller updates centerLat/centerLng explicitly
    LaunchedEffect(centerLat, centerLng, focusZoom) {
        camLat = centerLat.coerceIn(-85.0, 85.0)
        camLng = centerLng.coerceIn(-180.0, 180.0)
        if (focusZoom != null) {
            zoom = focusZoom.coerceIn(3.0, 18.0)
        }
    }

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val tagPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val tagBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xEEFFFFFF.toInt()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFE6EFF8))
            .clipToBounds()
    ) {
        val gestureMod = if (interactive) {
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        if (gestureZoom != 1f) {
                            val deltaZ = ln(gestureZoom.toDouble()) / ln(2.0)
                            zoom = (zoom + deltaZ).coerceIn(3.0, 18.0)
                        }
                        val worldSize = 256.0 * 2.0.pow(zoom)
                        val cx = lngToWorldX(camLng, worldSize) - pan.x
                        val cy = latToWorldY(camLat, worldSize) - pan.y
                        camLng = worldXToLng(cx, worldSize)
                        camLat = worldYToLat(cy, worldSize)
                    }
                }
                .pointerInput(Unit) {
                    if (latestOnTapCoordinate != null || latestOnTapMarker != null) {
                        detectTapGestures { tapOffset ->
                            val worldSize = 256.0 * 2.0.pow(zoom)
                            val cx = lngToWorldX(camLng, worldSize)
                            val cy = latToWorldY(camLat, worldSize)

                            val markerCb = latestOnTapMarker
                            if (markerCb != null && latestMarkers.isNotEmpty()) {
                                val hitRadiusPx = 36.dp.toPx()
                                val hitRadiusSq = hitRadiusPx * hitRadiusPx
                                var bestHit: MapPinMarker? = null
                                var bestDistSq = Float.MAX_VALUE
                                for (m in latestMarkers) {
                                    val mx = (lngToWorldX(m.longitude, worldSize) - cx + size.width / 2.0).toFloat()
                                    val my = (latToWorldY(m.latitude, worldSize) - cy + size.height / 2.0).toFloat()
                                    val dx = tapOffset.x - mx
                                    val dy = tapOffset.y - my
                                    val dSq = dx * dx + dy * dy
                                    if (dSq <= hitRadiusSq && dSq < bestDistSq) {
                                        bestDistSq = dSq
                                        bestHit = m
                                    }
                                }
                                if (bestHit != null) {
                                    markerCb(bestHit)
                                    return@detectTapGestures
                                }
                            }

                            val coordCb = latestOnTapCoordinate ?: return@detectTapGestures
                            val tapWorldX = cx + (tapOffset.x - size.width / 2.0)
                            val tapWorldY = cy + (tapOffset.y - size.height / 2.0)
                            coordCb(
                                worldYToLat(tapWorldY, worldSize),
                                worldXToLng(tapWorldX, worldSize)
                            )
                        }
                    }
                }
        } else {
            Modifier.fillMaxSize()
        }

        Canvas(modifier = gestureMod) {
            // Read tileVersion to recompose whenever a tile finishes loading
            val ignored = tileVersion
            val intZoom = zoom.toInt().coerceIn(3, 18)
            val scale = 2.0.pow(zoom - intZoom)
            val tileDrawPx = (256.0 * scale)
            val worldSize = 256.0 * 2.0.pow(zoom)
            val centerWorldX = lngToWorldX(camLng, worldSize)
            val centerWorldY = latToWorldY(camLat, worldSize)
            val maxTile = 1 shl intZoom

            // 1. Subtle offline-safe coordinate grid backdrop
            val gridStep = 64f
            var gx = -(centerWorldX % gridStep).toFloat()
            while (gx < size.width) {
                drawLine(Color(0xFFD2E1F0), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = -(centerWorldY % gridStep).toFloat()
            while (gy < size.height) {
                drawLine(Color(0xFFD2E1F0), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                gy += gridStep
            }

            // 2. Visible OpenStreetMap tiles
            val minTileX = floor((centerWorldX - size.width / 2.0) / tileDrawPx).toInt()
            val maxTileX = floor((centerWorldX + size.width / 2.0) / tileDrawPx).toInt()
            val minTileY = floor((centerWorldY - size.height / 2.0) / tileDrawPx).toInt()
            val maxTileY = floor((centerWorldY + size.height / 2.0) / tileDrawPx).toInt()

            for (tx in minTileX..maxTileX) {
                for (ty in minTileY..maxTileY) {
                    if (ty < 0 || ty >= maxTile) continue
                    val wrappedX = ((tx % maxTile) + maxTile) % maxTile
                    val bmp = OsmTileCache.getCached(intZoom, wrappedX, ty)
                    if (bmp != null) {
                        val left = (tx * tileDrawPx - centerWorldX + size.width / 2.0).toInt()
                        val top = (ty * tileDrawPx - centerWorldY + size.height / 2.0).toInt()
                        val dim = tileDrawPx.toInt() + 1
                        drawImage(
                            image = bmp.asImageBitmap(),
                            dstOffset = IntOffset(left, top),
                            dstSize = IntSize(dim, dim)
                        )
                    } else {
                        scope.launch {
                            val loaded = OsmTileCache.loadTile(context, intZoom, wrappedX, ty)
                            if (loaded != null) tileVersion++
                        }
                    }
                }
            }

            fun toScreen(lat: Double, lng: Double): Offset {
                val wx = lngToWorldX(lng, worldSize)
                val wy = latToWorldY(lat, worldSize)
                return Offset(
                    x = (wx - centerWorldX + size.width / 2.0).toFloat(),
                    y = (wy - centerWorldY + size.height / 2.0).toFloat()
                )
            }

            // 3. Trip route polyline connecting stops
            if (routePolyline.size >= 2) {
                for (i in 0 until routePolyline.lastIndex) {
                    val p1 = toScreen(routePolyline[i].first, routePolyline[i].second)
                    val p2 = toScreen(routePolyline[i + 1].first, routePolyline[i + 1].second)
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = p1,
                        end = p2,
                        strokeWidth = 10f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFF3B5BDB),
                        start = p1,
                        end = p2,
                        strokeWidth = 5.5f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), 0f)
                    )
                }
            }

            // 4. Pins & Live Location markers
            markers.forEach { marker ->
                val pt = toScreen(marker.latitude, marker.longitude)
                if (pt.x < -80f || pt.x > size.width + 80f || pt.y < -80f || pt.y > size.height + 80f) {
                    return@forEach
                }
                val pinColor = Color(marker.colorArgb)
                if (marker.isLive) {
                    drawCircle(color = pinColor.copy(alpha = 0.22f), radius = 34f, center = pt)
                    drawCircle(color = pinColor.copy(alpha = 0.36f), radius = 22f, center = pt)
                }
                // Drop shadow + crisp white border + colored marker circle
                drawCircle(color = Color.Black.copy(alpha = 0.22f), radius = 19f, center = Offset(pt.x, pt.y + 3f))
                drawCircle(color = Color.White, radius = 19f, center = pt)
                drawCircle(color = pinColor, radius = 15f, center = pt)

                drawIntoCanvas { canvas ->
                    if (marker.badgeText.isNotBlank()) {
                        canvas.nativeCanvas.drawText(marker.badgeText, pt.x, pt.y + 10f, labelPaint)
                    }
                    if (marker.label.isNotBlank()) {
                        val cleanLabel = marker.label.take(20)
                        val tw = tagPaint.measureText(cleanLabel)
                        val padX = 12f
                        val rectTop = pt.y - 54f
                        val rectBottom = pt.y - 22f
                        canvas.nativeCanvas.drawRoundRect(
                            pt.x - tw / 2f - padX,
                            rectTop,
                            pt.x + tw / 2f + padX,
                            rectBottom,
                            12f,
                            12f,
                            tagBgPaint
                        )
                        canvas.nativeCanvas.drawText(cleanLabel, pt.x, rectBottom - 8f, tagPaint)
                    }
                }
            }
            @Suppress("UNUSED_EXPRESSION")
            ignored
        }

        // OSM attribution chip
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp),
            color = Color.Black.copy(alpha = 0.55f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = "© OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Zoom & GPS controls
        if (showControls && interactive) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onRequestMyLocation != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shadowElevation = 3.dp
                    ) {
                        IconButton(
                            onClick = onRequestMyLocation,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = "Center on my GPS location",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shadowElevation = 3.dp
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { zoom = (zoom + 1.0).coerceAtMost(18.0) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { zoom = (zoom - 1.0).coerceAtLeast(3.0) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun lngToWorldX(lng: Double, worldSize: Double): Double =
    ((lng + 180.0) / 360.0) * worldSize

private fun latToWorldY(lat: Double, worldSize: Double): Double {
    val clamped = lat.coerceIn(-85.0511, 85.0511)
    val rad = Math.toRadians(clamped)
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * worldSize
}

private fun worldXToLng(worldX: Double, worldSize: Double): Double {
    val norm = ((worldX / worldSize) % 1.0 + 1.0) % 1.0
    return norm * 360.0 - 180.0
}

private fun worldYToLat(worldY: Double, worldSize: Double): Double {
    val clamped = worldY.coerceIn(0.0, worldSize)
    val n = PI - (2.0 * PI * clamped) / worldSize
    return Math.toDegrees(atan(sinh(n)))
}
