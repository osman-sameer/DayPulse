package com.daypulse.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Saves and manages custom user-chosen chat wallpaper images from device media,
 * including per-VIP-chat synced wallpapers compressed for fast Wi-Fi & Bluetooth E2EE transfer.
 */
object ChatWallpaperStorage {

    private const val MAX_WALLPAPER_EDGE_PX = 1920
    private const val MAX_SYNC_EDGE_PX = 1080
    private const val MAX_SYNC_JPEG_BYTES = 200 * 1024

    fun saveWallpaperFromUri(
        context: Context,
        sourceUri: Uri,
        previousPath: String?,
        filePrefix: String = "wallpaper"
    ): String? {
        return runCatching {
            val tempCopy = File(context.cacheDir, "wp_import_${System.currentTimeMillis()}.img")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempCopy).use { output -> input.copyTo(output) }
            } ?: return null

            val savedPath = saveWallpaperFromFile(context, tempCopy, previousPath, filePrefix)
            runCatching { tempCopy.delete() }
            savedPath
        }.getOrNull()
    }

    fun saveWallpaperFromFile(
        context: Context,
        sourceFile: File,
        previousPath: String?,
        filePrefix: String = "wallpaper"
    ): String? {
        return runCatching {
            if (!sourceFile.exists() || sourceFile.length() == 0L) return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxDim / (sampleSize * 2) >= MAX_WALLPAPER_EDGE_PX) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return null

            val rotationDegrees = readExifRotation(sourceFile.absolutePath)
            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                    .also { if (it !== rawBitmap) rawBitmap.recycle() }
            } else {
                rawBitmap
            }

            val finalBitmap = if (maxOf(oriented.width, oriented.height) > MAX_WALLPAPER_EDGE_PX) {
                val scale = MAX_WALLPAPER_EDGE_PX.toFloat() / maxOf(oriented.width, oriented.height).toFloat()
                val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
                val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                    .also { if (it !== oriented) oriented.recycle() }
            } else {
                oriented
            }

            val dir = File(context.filesDir, "chat_wallpapers").apply { mkdirs() }
            val safePrefix = filePrefix.filter { it.isLetterOrDigit() || it == '_' }.ifBlank { "wallpaper" }
            val destFile = File(dir, "${safePrefix}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(destFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            finalBitmap.recycle()

            if (!previousPath.isNullOrBlank() && previousPath != destFile.absolutePath) {
                runCatching { File(previousPath).delete() }
            }

            destFile.absolutePath
        }.getOrNull()
    }

    /**
     * Compresses an existing local wallpaper image into <= ~200 KB JPEG bytes suitable for fast
     * E2EE VIP wallpaper sync over both Wi-Fi LAN and Bluetooth-only links.
     */
    fun encodeSyncableWallpaperBytes(imagePath: String): ByteArray? = runCatching {
        val file = File(imagePath)
        if (!file.exists() || file.length() == 0L) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / (sample * 2) >= MAX_SYNC_EDGE_PX) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null

        val scaled = if (maxOf(decoded.width, decoded.height) > MAX_SYNC_EDGE_PX) {
            val factor = MAX_SYNC_EDGE_PX.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * factor).toInt().coerceAtLeast(1),
                (decoded.height * factor).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }

        val baos = ByteArrayOutputStream()
        var quality = 82
        var bytes: ByteArray
        do {
            baos.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            bytes = baos.toByteArray()
            quality -= 12
        } while (bytes.size > MAX_SYNC_JPEG_BYTES && quality >= 34)
        scaled.recycle()
        bytes.takeIf { it.isNotEmpty() }
    }.getOrNull()

    fun saveSyncedWallpaperBytes(
        context: Context,
        peerId: String,
        jpegBytes: ByteArray,
        previousPath: String?
    ): String? = runCatching {
        if (jpegBytes.isEmpty()) return null
        // Verify valid image before storing
        val check = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return null
        check.recycle()

        val dir = File(context.filesDir, "chat_wallpapers").apply { mkdirs() }
        val safePeer = peerId.filter { it.isLetterOrDigit() }.take(12).ifBlank { "vip" }
        val destFile = File(dir, "vip_${safePeer}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(destFile).use { it.write(jpegBytes) }

        if (!previousPath.isNullOrBlank() && previousPath != destFile.absolutePath) {
            runCatching { File(previousPath).delete() }
        }
        destFile.absolutePath
    }.getOrNull()

    fun deleteWallpaperFile(path: String?) {
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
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
