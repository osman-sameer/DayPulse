package com.daypulse.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import com.daypulse.app.data.model.TripPlanPayload
import com.daypulse.app.data.model.TripStopMedia
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages visual media attachments (photos & video preview snapshots) attached to collaborative
 * Group Trip Planner map stops. Stores crisp local copies in app-private storage and embeds
 * compact JPEG previews so every group member receives instant spot previews over E2EE sync.
 */
object TripMediaStorage {

    private const val MAX_LOCAL_EDGE_PX = 1080
    private const val MAX_SYNC_EDGE_PX = 520
    private const val MAX_SYNC_BYTES = 48 * 1024

    fun importMediaFromUri(
        context: Context,
        sourceUri: Uri,
        addedByName: String,
        caption: String = ""
    ): TripStopMedia? = runCatching {
        val mime = context.contentResolver.getType(sourceUri).orEmpty().ifBlank { "image/jpeg" }
        val mediaId = UUID.randomUUID().toString().replace("-", "").take(12)
        val bitmap: Bitmap = if (mime.startsWith("video/", ignoreCase = true)) {
            extractVideoFrame(context, sourceUri) ?: return null
        } else {
            decodeOrientedImage(context, sourceUri) ?: return null
        }

        val dir = File(context.filesDir, "trip_media").apply { mkdirs() }
        val localFile = File(dir, "stop_${mediaId}.jpg")
        FileOutputStream(localFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
        }

        val syncBytes = compressForSync(bitmap)
        bitmap.recycle()
        val b64 = Base64.encodeToString(syncBytes, Base64.NO_WRAP)

        TripStopMedia(
            id = mediaId,
            caption = caption.trim(),
            mimeType = "image/jpeg",
            localPath = localFile.absolutePath,
            previewBase64 = b64,
            addedByName = addedByName,
            createdAtEpochMs = System.currentTimeMillis()
        )
    }.getOrNull()

    /**
     * Ensures every [TripStopMedia] item in an incoming [TripPlanPayload] has a materialized
     * local file on disk (decoding [TripStopMedia.previewBase64] when received from another member).
     */
    fun materializePlanMedia(context: Context, plan: TripPlanPayload): TripPlanPayload {
        val dir = File(context.filesDir, "trip_media").apply { mkdirs() }
        val updatedStops = plan.stops.map { stop ->
            if (stop.media.isEmpty()) return@map stop
            val resolvedMedia = stop.media.map { item ->
                val existingFile = item.localPath.takeIf { it.isNotBlank() }?.let { File(it) }
                if (existingFile != null && existingFile.exists() && existingFile.length() > 0L) {
                    item
                } else if (item.previewBase64.isNotBlank()) {
                    val safeId = item.id.filter { it.isLetterOrDigit() || it == '_' }.ifBlank {
                        UUID.randomUUID().toString().take(10)
                    }
                    val dest = File(dir, "stop_${safeId}.jpg")
                    val wrote = if (dest.exists() && dest.length() > 0L) {
                        true
                    } else {
                        runCatching {
                            val bytes = Base64.decode(item.previewBase64, Base64.DEFAULT)
                            FileOutputStream(dest).use { it.write(bytes) }
                            true
                        }.getOrDefault(false)
                    }
                    if (wrote) item.copy(localPath = dest.absolutePath) else item
                } else {
                    item
                }
            }
            stop.copy(media = resolvedMedia)
        }
        return plan.copy(stops = updatedStops)
    }

    /**
     * Strips device-specific local file paths before sending a [TripPlanPayload] over the wire,
     * keeping [TripStopMedia.previewBase64] intact so recipients can materialize local copies.
     */
    fun preparePlanForWire(plan: TripPlanPayload): TripPlanPayload {
        val strippedStops = plan.stops.map { stop ->
            if (stop.media.isEmpty()) stop
            else stop.copy(media = stop.media.map { it.copy(localPath = "") })
        }
        return plan.copy(stops = strippedStops)
    }

    private fun decodeOrientedImage(context: Context, uri: Uri): Bitmap? {
        val temp = File(context.cacheDir, "trip_tmp_${System.currentTimeMillis()}.img")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxDim / (sample * 2) >= MAX_LOCAL_EDGE_PX) {
                sample *= 2
            }
            val raw = BitmapFactory.decodeFile(
                temp.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return null

            val rotation = readExifRotation(temp.absolutePath)
            val oriented = if (rotation != 0f) {
                val m = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                    .also { if (it !== raw) raw.recycle() }
            } else raw

            if (maxOf(oriented.width, oriented.height) > MAX_LOCAL_EDGE_PX) {
                val scale = MAX_LOCAL_EDGE_PX.toFloat() / maxOf(oriented.width, oriented.height).toFloat()
                Bitmap.createScaledBitmap(
                    oriented,
                    (oriented.width * scale).toInt().coerceAtLeast(1),
                    (oriented.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== oriented) oriented.recycle() }
            } else oriented
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun extractVideoFrame(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            if (maxOf(frame.width, frame.height) > MAX_LOCAL_EDGE_PX) {
                val scale = MAX_LOCAL_EDGE_PX.toFloat() / maxOf(frame.width, frame.height).toFloat()
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== frame) frame.recycle() }
            } else frame
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun compressForSync(source: Bitmap): ByteArray {
        val scaled = if (maxOf(source.width, source.height) > MAX_SYNC_EDGE_PX) {
            val scale = MAX_SYNC_EDGE_PX.toFloat() / maxOf(source.width, source.height).toFloat()
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else source

        val out = ByteArrayOutputStream()
        var quality = 78
        while (quality >= 38) {
            out.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= MAX_SYNC_BYTES) break
            quality -= 10
        }
        if (scaled !== source) scaled.recycle()
        return out.toByteArray()
    }

    private fun readExifRotation(filePath: String): Float = runCatching {
        when (ExifInterface(filePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)
}
