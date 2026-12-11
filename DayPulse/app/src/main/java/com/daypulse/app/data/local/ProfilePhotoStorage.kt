package com.daypulse.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object ProfilePhotoStorage {

    private const val MAX_AVATAR_PX = 512

    fun createCameraCaptureFile(context: Context): Pair<File, Uri> {
        val cacheDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    fun saveAvatarFromUri(context: Context, sourceUri: Uri, previousPhotoPath: String?): String? {
        return runCatching {
            val tempCopy = File(context.cacheDir, "import_${System.currentTimeMillis()}.img")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempCopy).use { output -> input.copyTo(output) }
            } ?: return null

            val savedPath = saveAvatarFromFile(context, tempCopy, previousPhotoPath)
            tempCopy.delete()
            savedPath
        }.getOrNull()
    }

    fun saveAvatarFromFile(context: Context, sourceFile: File, previousPhotoPath: String?): String? {
        return runCatching {
            if (!sourceFile.exists() || sourceFile.length() == 0L) return null

            // Decode with downsampling to keep memory low
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxDim / (sampleSize * 2) >= MAX_AVATAR_PX) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return null

            // Apply EXIF rotation so portrait camera photos stay upright
            val rotationDegrees = readExifRotation(sourceFile.absolutePath)
            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                    .also { if (it !== rawBitmap) rawBitmap.recycle() }
            } else {
                rawBitmap
            }

            // Center-crop square and scale down cleanly to MAX_AVATAR_PX
            val side = minOf(oriented.width, oriented.height)
            val left = (oriented.width - side) / 2
            val top = (oriented.height - side) / 2
            val squared = Bitmap.createBitmap(oriented, left, top, side, side)
            if (squared !== oriented) oriented.recycle()

            val finalBitmap = if (side > MAX_AVATAR_PX) {
                Bitmap.createScaledBitmap(squared, MAX_AVATAR_PX, MAX_AVATAR_PX, true)
                    .also { if (it !== squared) squared.recycle() }
            } else {
                squared
            }

            val profileDir = File(context.filesDir, "profile").apply { mkdirs() }
            val destFile = File(profileDir, "avatar_${System.currentTimeMillis()}.jpg")
            FileOutputStream(destFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            finalBitmap.recycle()

            // Remove old avatar file if different
            if (!previousPhotoPath.isNullOrBlank() && previousPhotoPath != destFile.absolutePath) {
                runCatching { File(previousPhotoPath).delete() }
            }

            destFile.absolutePath
        }.getOrNull()
    }

    fun deleteAvatarFile(photoPath: String?) {
        if (!photoPath.isNullOrBlank()) {
            runCatching { File(photoPath).delete() }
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
