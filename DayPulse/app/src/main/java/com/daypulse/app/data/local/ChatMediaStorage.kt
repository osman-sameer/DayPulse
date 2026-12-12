package com.daypulse.app.data.local

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.SharedMediaPayload
import com.daypulse.app.messaging.ChatAtRestCrypto
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PreparedChatMedia(
    val messageType: ChatMessageType,
    val payload: SharedMediaPayload,
    val file: File
)

/**
 * Handles local app-private storage (encrypted at rest via Android Keystore AES-256-GCM),
 * video thumbnail generation, EXIF-aware BLE photo compression, transparent temp-cache
 * decryption for viewing / external FileProvider open, and MediaStore export to Gallery / Downloads.
 */
object ChatMediaStorage {

    private const val MEDIA_DIR = "chat_media"
    private const val VIEW_CACHE_DIR = "media_view"
    const val MAX_WIFI_FILE_BYTES: Long = 150L * 1024L * 1024L // 150 MB streamed directly to/from disk
    const val MAX_BLE_FILE_BYTES: Long = 2L * 1024L * 1024L + 512L * 1024L // 2.5 MB over unpaired BLE GATT

    fun getMediaDir(context: Context): File {
        return File(context.applicationContext.filesDir, MEDIA_DIR).apply { mkdirs() }
    }

    private fun getViewCacheDir(context: Context): File {
        return File(context.applicationContext.cacheDir, VIEW_CACHE_DIR).apply { mkdirs() }
    }

    /**
     * Scrubs any temporary decrypted viewer copies on app startup so decrypted media
     * never lingers permanently on disk.
     */
    fun clearDecryptedViewCache(context: Context) {
        runCatching {
            getViewCacheDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    fun sanitizeFileName(rawName: String, fallbackExt: String = "bin"): String {
        val cleaned = rawName.trim()
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .replace(Regex("\\s+"), "_")
            .take(64)
        return cleaned.ifBlank { "attachment.$fallbackExt" }
    }

    fun createIncomingFile(context: Context, messageId: String, originalFileName: String): File {
        val safeName = sanitizeFileName(originalFileName)
        val prefix = messageId.replace(Regex("[^a-zA-Z0-9]"), "").take(12).ifBlank {
            System.currentTimeMillis().toString()
        }
        return File(getMediaDir(context), "${prefix}_${safeName}")
    }

    fun createTempTransferFile(context: Context, prefix: String): File {
        return File(getViewCacheDir(context), "${prefix}_${System.currentTimeMillis()}.tmp")
    }

    fun classifyMessageType(mimeType: String, fileName: String): ChatMessageType {
        val lowerMime = mimeType.lowercase()
        val lowerName = fileName.lowercase()
        return when {
            lowerMime.startsWith("image/") ||
                lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".webp") ||
                lowerName.endsWith(".gif") || lowerName.endsWith(".heic") -> ChatMessageType.SHARED_IMAGE

            lowerMime.startsWith("video/") ||
                lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") ||
                lowerName.endsWith(".webm") || lowerName.endsWith(".mov") ||
                lowerName.endsWith(".3gp") -> ChatMessageType.SHARED_VIDEO

            else -> ChatMessageType.SHARED_FILE
        }
    }

    /**
     * Copies a user-picked attachment into app-private chat_media/ encrypted at rest with Android Keystore.
     */
    fun copyUriToChatMedia(
        context: Context,
        uri: Uri,
        messageId: String
    ): PreparedChatMedia? {
        val resolver = context.applicationContext.contentResolver
        var displayName: String? = null
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx)
                }
            }
        }

        val mimeType = resolver.getType(uri)
            ?: displayName?.substringAfterLast('.', "")?.lowercase()?.let { ext ->
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            }
            ?: "application/octet-stream"

        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
        val resolvedName = sanitizeFileName(
            displayName ?: "daypulse_${System.currentTimeMillis()}.$extFromMime",
            fallbackExt = extFromMime
        )
        val destFile = createIncomingFile(context, messageId, resolvedName)

        val plainBytes = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                ChatAtRestCrypto.encryptStreamToFile(input, destFile, MAX_WIFI_FILE_BYTES)
            } ?: -1L
        }.getOrDefault(-1L)

        if (plainBytes <= 0L || !destFile.exists()) {
            runCatching { destFile.delete() }
            return null
        }

        val messageType = classifyMessageType(mimeType, resolvedName)
        var thumbPath = ""
        var durationMs = 0L
        if (messageType == ChatMessageType.SHARED_VIDEO) {
            val meta = generateVideoThumbnailAndDuration(context, destFile, messageId)
            thumbPath = meta.first
            durationMs = meta.second
        }

        val payload = SharedMediaPayload(
            fileName = resolvedName,
            mimeType = mimeType,
            fileSizeBytes = plainBytes,
            localPath = destFile.absolutePath,
            thumbnailPath = thumbPath,
            durationMs = durationMs
        )
        return PreparedChatMedia(
            messageType = messageType,
            payload = payload,
            file = destFile
        )
    }

    private fun viewCacheFileFor(context: Context, storedFile: File, displayFileName: String? = null): File {
        val safeName = sanitizeFileName(displayFileName ?: storedFile.name)
        val cacheName = "${storedFile.nameWithoutExtension.take(18)}_${storedFile.length()}_$safeName"
        return File(getViewCacheDir(context), cacheName)
    }

    /**
     * Encrypts a freshly received plaintext file into app-private chat_media/ via fast Keystore DEK
     * and moves the plaintext staging file into the transient media_view cache (0ms rename) so
     * thumbnail extraction and immediate playback/viewing require zero extra decryption passes.
     */
    fun sealIncomingPlainFileAtRest(
        context: Context,
        plainTempFile: File,
        messageId: String,
        originalFileName: String
    ): Pair<File, Long>? {
        val destFile = createIncomingFile(context, messageId, originalFileName)
        val plainBytes = runCatching {
            java.io.BufferedInputStream(FileInputStream(plainTempFile), 256 * 1024).use { input ->
                ChatAtRestCrypto.encryptStreamToFile(input, destFile, MAX_WIFI_FILE_BYTES)
            }
        }.getOrDefault(-1L)
        if (plainBytes <= 0L || !destFile.exists()) {
            runCatching { plainTempFile.delete() }
            runCatching { destFile.delete() }
            return null
        }
        // Warm view cache via instant 0ms rename (scrubbed on next app launch)
        val warmCache = viewCacheFileFor(context, destFile, destFile.name)
        if (!plainTempFile.renameTo(warmCache)) {
            runCatching { plainTempFile.delete() }
        }
        return destFile to plainBytes
    }

    /**
     * Seals a staged local plaintext file (e.g., keyboard GIF/sticker, downloaded GIF URL, or built-in sticker)
     * into encrypted-at-rest chat_media/ while warming the view cache for immediate playback.
     */
    fun sealLocalPlainFileToChatMedia(
        context: Context,
        plainTempFile: File,
        messageId: String,
        originalFileName: String,
        mimeType: String,
        isSticker: Boolean = false
    ): PreparedChatMedia? {
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "gif"
        val resolvedName = sanitizeFileName(originalFileName, fallbackExt = extFromMime)
        val sealed = sealIncomingPlainFileAtRest(
            context = context,
            plainTempFile = plainTempFile,
            messageId = messageId,
            originalFileName = resolvedName
        ) ?: return null
        val (destFile, plainBytes) = sealed
        val messageType = classifyMessageType(mimeType, resolvedName)
        var thumbPath = ""
        var durationMs = 0L
        if (messageType == ChatMessageType.SHARED_VIDEO) {
            val meta = generateVideoThumbnailAndDuration(context, destFile, messageId)
            thumbPath = meta.first
            durationMs = meta.second
        }
        val payload = SharedMediaPayload(
            fileName = resolvedName,
            mimeType = mimeType,
            fileSizeBytes = plainBytes,
            localPath = destFile.absolutePath,
            thumbnailPath = thumbPath,
            durationMs = durationMs,
            caption = if (isSticker) "STICKER" else ""
        )
        return PreparedChatMedia(
            messageType = messageType,
            payload = payload,
            file = destFile
        )
    }

    /**
     * Seals a newly recorded voice note (.m4a) into encrypted-at-rest storage while warming
     * the transient media_view cache for instant playback.
     */
    fun sealRecordedVoiceNote(
        context: Context,
        rawAudioFile: File,
        messageId: String,
        durationMs: Long
    ): PreparedChatMedia? {
        val fileName = "voice_${System.currentTimeMillis()}.m4a"
        val sealedPair = sealIncomingPlainFileAtRest(
            context = context,
            plainTempFile = rawAudioFile,
            messageId = messageId,
            originalFileName = fileName
        ) ?: return null
        val (encFile, plainBytes) = sealedPair
        val resolvedDuration = if (durationMs > 0L) durationMs else extractMediaDurationMs(context, encFile)
        val payload = SharedMediaPayload(
            fileName = fileName,
            mimeType = "audio/mp4",
            fileSizeBytes = plainBytes,
            localPath = encFile.absolutePath,
            thumbnailPath = "",
            durationMs = resolvedDuration
        )
        return PreparedChatMedia(
            messageType = ChatMessageType.SHARED_VOICE_NOTE,
            payload = payload,
            file = encFile
        )
    }

    fun extractMediaDurationMs(context: Context, storedFile: File): Long {
        val readable = obtainReadableFile(context, storedFile.absolutePath, storedFile.name) ?: return 0L
        val retriever = MediaMetadataRetriever()
        val duration = runCatching {
            retriever.setDataSource(readable.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        }.getOrDefault(0L)
        runCatching { retriever.release() }
        return duration
    }

    /**
     * Returns a readable file for viewing/playing/sending. If [storedPath] is encrypted at rest,
     * decrypts transparently to cacheDir/media_view/ (cached by filename + length for fast scrolling).
     */
    fun obtainReadableFile(context: Context, storedPath: String, displayFileName: String? = null): File? {
        val storedFile = File(storedPath)
        if (!storedFile.exists()) return null
        if (!ChatAtRestCrypto.isEncryptedFile(storedFile)) return storedFile

        val cached = viewCacheFileFor(context, storedFile, displayFileName)
        if (cached.exists() && cached.length() > 0L) return cached

        val defaultCached = viewCacheFileFor(context, storedFile, storedFile.name)
        if (defaultCached != cached && defaultCached.exists() && defaultCached.length() > 0L) {
            return defaultCached
        }

        val ok = runCatching {
            java.io.BufferedOutputStream(FileOutputStream(cached), 256 * 1024).use { out ->
                ChatAtRestCrypto.decryptFileToStream(storedFile, out)
            }
        }.getOrDefault(false)
        if (!ok || cached.length() <= 0L) {
            runCatching { cached.delete() }
            return null
        }
        return cached
    }

    fun generateVideoThumbnailAndDuration(
        context: Context,
        videoFile: File,
        messageId: String
    ): Pair<String, Long> {
        val readable = obtainReadableFile(context, videoFile.absolutePath, videoFile.name) ?: return "" to 0L
        var thumbPath = ""
        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(readable.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (frame != null) {
                val scaled = scaleBitmapDown(frame, maxDim = 640)
                val prefix = messageId.replace(Regex("[^a-zA-Z0-9]"), "").take(12)
                val rawThumb = createTempTransferFile(context, "vthumb_$prefix")
                FileOutputStream(rawThumb).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                if (scaled !== frame) scaled.recycle()
                frame.recycle()

                // Store video thumbnail encrypted at rest too!
                val encThumb = File(getMediaDir(context), "${prefix}_vthumb.jpg")
                val sealed = FileInputStream(rawThumb).use { input ->
                    ChatAtRestCrypto.encryptStreamToFile(input, encThumb, 5L * 1024L * 1024L)
                }
                runCatching { rawThumb.delete() }
                if (sealed > 0L && encThumb.exists()) {
                    thumbPath = encThumb.absolutePath
                }
            }
        }
        runCatching { retriever.release() }
        return thumbPath to durationMs
    }

    /**
     * Produces a compact plaintext JPEG (<= 1080px, quality 74%) for fast unpaired BLE GATT photo transfers
     * from a readable/decrypted source image.
     */
    fun createBleOptimizedImageCopy(context: Context, readableSource: File, mimeType: String): File? {
        if (mimeType.equals("image/gif", ignoreCase = true) || readableSource.name.endsWith(".gif", ignoreCase = true)) {
            return null // Keep animated GIFs intact
        }
        if (readableSource.length() <= 280L * 1024L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(readableSource.absolutePath, bounds)
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            if (maxSide <= 0) return null

            var sampleSize = 1
            while (maxSide / sampleSize > 1440) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(readableSource.absolutePath, decodeOpts) ?: return null
            val rotated = applyExifRotation(readableSource.absolutePath, decoded)
            val scaled = scaleBitmapDown(rotated, maxDim = 1080)

            val outFile = File(getViewCacheDir(context), "ble_img_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 74, out)
            }
            if (scaled !== rotated) scaled.recycle()
            if (rotated !== decoded) rotated.recycle()
            decoded.recycle()
            outFile.takeIf { it.exists() && it.length() in 1L..MAX_BLE_FILE_BYTES }
        }.getOrNull()
    }

    fun decodeSampledBitmap(context: Context, storedPath: String, maxDim: Int = 720): Bitmap? = runCatching {
        val readable = obtainReadableFile(context, storedPath) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(readable.absolutePath, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxSide <= 0) return null
        var sample = 1
        while (maxSide / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(readable.absolutePath, opts) ?: return null
        applyExifRotation(readable.absolutePath, bmp)
    }.getOrNull()

    fun openFileExternally(context: Context, localPath: String, mimeType: String): Boolean {
        val readable = obtainReadableFile(context, localPath) ?: return false
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                readable
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
            true
        }.getOrDefault(false)
    }

    fun saveToDeviceMediaOrDownloads(
        context: Context,
        localPath: String,
        fileName: String,
        mimeType: String
    ): Boolean {
        val source = File(localPath)
        if (!source.exists()) return false
        val resolver = context.applicationContext.contentResolver
        val lowerMime = mimeType.lowercase()
        return runCatching {
            val (collectionUri, relativeDir) = when {
                lowerMime.startsWith("image/") -> {
                    val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    uri to "${Environment.DIRECTORY_PICTURES}/DayPulse"
                }

                lowerMime.startsWith("video/") -> {
                    val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    } else {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    }
                    uri to "${Environment.DIRECTORY_MOVIES}/DayPulse"
                }

                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                            "${Environment.DIRECTORY_DOWNLOADS}/DayPulse"
                    } else {
                        val dlDir = File(
                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                            "DayPulse"
                        ).apply { mkdirs() }
                        val outFile = File(dlDir, sanitizeFileName(fileName))
                        FileOutputStream(outFile).use { out ->
                            ChatAtRestCrypto.decryptFileToStream(source, out)
                        }
                        return true
                    }
                }
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sanitizeFileName(fileName))
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val destUri = resolver.insert(collectionUri, values) ?: return false
            val cachedPlain = obtainReadableFile(context, localPath, fileName)
            val ok = resolver.openOutputStream(destUri)?.use { out ->
                java.io.BufferedOutputStream(out, 256 * 1024).use { bos ->
                    if (cachedPlain != null && cachedPlain.exists()) {
                        FileInputStream(cachedPlain).use { input ->
                            input.copyTo(bos, bufferSize = 256 * 1024)
                        }
                        bos.flush()
                        true
                    } else {
                        ChatAtRestCrypto.decryptFileToStream(source, bos)
                    }
                }
            } ?: false
            if (!ok) return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(destUri, done, null, null)
            }
            true
        }.getOrDefault(false)
    }

    private fun scaleBitmapDown(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        val largest = maxOf(w, h)
        if (largest <= maxDim) return source
        val ratio = maxDim.toFloat() / largest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }

    private fun applyExifRotation(path: String, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
