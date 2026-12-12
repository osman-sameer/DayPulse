/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class StagedRichMedia(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val isSticker: Boolean
)

data class DayPulseSticker(
    val id: String,
    val emoji: String,
    val label: String,
    val accentStart: Int,
    val accentEnd: Int
)

/**
 * Handles:
 * 1. Synchronous staging of keyboard IME rich-content URIs (Gboard, Samsung Keyboard, SwiftKey GIFs & stickers)
 *    before the keyboard revokes its temporary URI read grant.
 * 2. Automatic detection & downloading of pasted GIF / Tenor / Giphy URLs into real playable animated GIF files.
 * 3. Built-in offline DayPulse Sticker Pack rendered as crisp 384x384 transparent PNG stickers.
 */
object GifAndStickerHelper {

    private const val MAX_GIF_DOWNLOAD_BYTES = 15L * 1024L * 1024L

    val BUILT_IN_STICKERS: List<DayPulseSticker> = listOf(
        DayPulseSticker("haha", "😂", "HAHA!", 0xFFFFD43B.toInt(), 0xFFFF922B.toInt()),
        DayPulseSticker("love", "❤️", "LOVE", 0xFFFF6B6B.toInt(), 0xFFE64980.toInt()),
        DayPulseSticker("fire", "🔥", "FIRE", 0xFFFF922B.toInt(), 0xFFFA5252.toInt()),
        DayPulseSticker("party", "🎉", "PARTY", 0xFF7950F2.toInt(), 0xFFEC4899.toInt()),
        DayPulseSticker("nice", "👍", "NICE!", 0xFF3B5BDB.toInt(), 0xFF228BE6.toInt()),
        DayPulseSticker("yay", "🙌", "YAY!", 0xFF12B886.toInt(), 0xFF0CA678.toInt()),
        DayPulseSticker("adore", "😍", "ADORE", 0xFFF06595.toInt(), 0xFFFF6B6B.toInt()),
        DayPulseSticker("celebrate", "🥳", "WOO!", 0xFF9C36B5.toInt(), 0xFFF783AC.toInt()),
        DayPulseSticker("mindblown", "🤯", "WHOA!", 0xFFFA5252.toInt(), 0xFFF59F00.toInt()),
        DayPulseSticker("cool", "😎", "COOL", 0xFF1C7ED6.toInt(), 0xFF15AABF.toInt()),
        DayPulseSticker("please", "🥺", "PLS?", 0xFF748FFC.toInt(), 0xFF9775FA.toInt()),
        DayPulseSticker("thanks", "🙏", "THANKS", 0xFF20C997.toInt(), 0xFF38D9A9.toInt()),
        DayPulseSticker("hundred", "💯", "100%", 0xFFE03131.toInt(), 0xFFFF6B6B.toInt()),
        DayPulseSticker("rocket", "🚀", "LET'S GO", 0xFF4C6EF5.toInt(), 0xFF7950F2.toInt()),
        DayPulseSticker("coffee", "☕", "COFFEE", 0xFFB08968.toInt(), 0xFF7F5539.toInt()),
        DayPulseSticker("hearthands", "🫶", "THANK U", 0xFFF783AC.toInt(), 0xFFFF8787.toInt()),
        DayPulseSticker("sparkle", "✨", "MAGIC", 0xFFFAB005.toInt(), 0xFF9775FA.toInt()),
        DayPulseSticker("sleepy", "😴", "ZZZ", 0xFF5C7CFA.toInt(), 0xFF364FC7.toInt()),
        DayPulseSticker("hmm", "🤔", "HMM...", 0xFFF59F00.toInt(), 0xFFE67700.toInt()),
        DayPulseSticker("strong", "💪", "GOT THIS", 0xFF0CA678.toInt(), 0xFF2B8A3E.toInt()),
        DayPulseSticker("bravo", "👏", "BRAVO", 0xFF228BE6.toInt(), 0xFF12B886.toInt()),
        DayPulseSticker("star", "🌟", "STAR", 0xFFFFD43B.toInt(), 0xFFF59F00.toInt()),
        DayPulseSticker("pizza", "🍕", "PIZZA?", 0xFFFF922B.toInt(), 0xFFE8590C.toInt()),
        DayPulseSticker("winner", "🏆", "WINNER", 0xFFFAB005.toInt(), 0xFFD9480F.toInt())
    )

    private val GIF_URL_HOSTS = setOf(
        "tenor.com",
        "www.tenor.com",
        "media.tenor.com",
        "media1.tenor.com",
        "c.tenor.com",
        "giphy.com",
        "www.giphy.com",
        "media.giphy.com",
        "media0.giphy.com",
        "media1.giphy.com",
        "media2.giphy.com",
        "media3.giphy.com",
        "media4.giphy.com",
        "i.giphy.com",
        "gph.is"
    )

    fun isStandaloneGifOrStickerUrl(rawText: String): Boolean {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ') || trimmed.contains('\n')) return false
        if (!trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("http://", ignoreCase = true)) {
            return false
        }
        val parsed = runCatching { URL(trimmed) }.getOrNull() ?: return false
        val host = parsed.host.lowercase(Locale.US)
        val path = parsed.path.lowercase(Locale.US)
        if (path.endsWith(".gif") || path.endsWith(".webp")) return true
        if (host in GIF_URL_HOSTS || host.endsWith(".tenor.com") || host.endsWith(".giphy.com")) return true
        return false
    }

    /**
     * Synchronously copies a keyboard-committed rich content URI (GIF / Sticker / Image)
     * into a cache file while the IME's temporary permission grant is still active.
     */
    fun stageImeContentUri(
        context: Context,
        uri: Uri,
        mimeHint: String? = null,
        labelHint: String? = null
    ): StagedRichMedia? {
        val resolver = context.applicationContext.contentResolver
        var displayName: String? = null
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = c.getString(idx)
                }
            }
        }

        val tempDir = File(context.cacheDir, "ime_staged").apply { mkdirs() }
        val tempFile = File(tempDir, "ime_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}.tmp")

        val headBytes = ByteArray(16)
        var headLen = 0
        val totalCopied = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { out ->
                    val buf = ByteArray(32 * 1024)
                    var copied = 0L
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        if (headLen < headBytes.size) {
                            val take = minOf(r, headBytes.size - headLen)
                            System.arraycopy(buf, 0, headBytes, headLen, take)
                            headLen += take
                        }
                        copied += r
                        if (copied > MAX_GIF_DOWNLOAD_BYTES) {
                            return@runCatching -1L
                        }
                        out.write(buf, 0, r)
                    }
                    copied
                }
            } ?: -1L
        }.getOrDefault(-1L)

        if (totalCopied <= 0L || !tempFile.exists()) {
            runCatching { tempFile.delete() }
            return null
        }

        val sniffedMime = sniffImageMime(headBytes, headLen)
        val resolvedMime = sniffedMime
            ?: mimeHint?.takeIf { it.startsWith("image/", ignoreCase = true) && !it.contains("*") }
            ?: resolver.getType(uri)?.takeIf { it.startsWith("image/", ignoreCase = true) && !it.contains("*") }
            ?: "image/gif"

        val ext = when (resolvedMime.lowercase(Locale.US)) {
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime) ?: "gif"
        }

        val uriStr = uri.toString().lowercase(Locale.US)
        val lbl = (labelHint ?: displayName ?: "").lowercase(Locale.US)
        val isSticker = resolvedMime.equals("image/webp", ignoreCase = true) ||
            lbl.contains("sticker") ||
            uriStr.contains("sticker") ||
            uriStr.contains("emojikitchen") ||
            uriStr.contains("bitmoji") ||
            (resolvedMime.equals("image/png", ignoreCase = true) && !uriStr.contains("screenshot"))

        val prefix = when {
            isSticker -> "sticker_"
            resolvedMime.equals("image/gif", ignoreCase = true) -> "gif_"
            else -> "media_"
        }
        val cleanBase = displayName
            ?.substringBeforeLast('.')
            ?.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            ?.take(24)
            ?.takeIf { it.isNotBlank() }
            ?: System.currentTimeMillis().toString()
        val finalName = if (cleanBase.startsWith(prefix, ignoreCase = true)) {
            "$cleanBase.$ext"
        } else {
            "$prefix$cleanBase.$ext"
        }

        return StagedRichMedia(
            file = tempFile,
            fileName = finalName,
            mimeType = resolvedMime,
            isSticker = isSticker
        )
    }

    /**
     * Resolves a direct GIF/WebP URL or Tenor/Giphy share link and downloads the real animated image.
     */
    suspend fun downloadGifFromUrl(context: Context, rawUrl: String): StagedRichMedia? =
        withContext(Dispatchers.IO) {
            val trimmed = rawUrl.trim()
            if (!isStandaloneGifOrStickerUrl(trimmed)) return@withContext null

            val firstResult = fetchUrlBytesOrHtml(context, trimmed, depth = 0) ?: return@withContext null
            firstResult
        }

    private fun fetchUrlBytesOrHtml(context: Context, urlStr: String, depth: Int): StagedRichMedia? {
        if (depth > 2) return null
        val url = runCatching { URL(urlStr) }.getOrNull() ?: return null
        if (url.protocol != "https" && url.protocol != "http") return null

        var currentUrl = urlStr
        var conn: HttpURLConnection? = null
        try {
            var redirects = 0
            while (redirects < 5) {
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 15_000
                    requestMethod = "GET"
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
                    )
                    setRequestProperty("Accept", "image/gif,image/webp,image/*,text/html;q=0.8")
                }
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) return null
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                conn = c
                break
            }
            val activeConn = conn ?: return null
            if (activeConn.responseCode !in 200..299) return null

            val contentType = activeConn.contentType.orEmpty().lowercase(Locale.US)
            if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                val html = BufferedInputStream(activeConn.inputStream).use { input ->
                    val limited = ByteArray(256 * 1024)
                    var total = 0
                    while (total < limited.size) {
                        val r = input.read(limited, total, limited.size - total)
                        if (r <= 0) break
                        total += r
                    }
                    String(limited, 0, total, Charsets.UTF_8)
                }
                val resolvedMediaUrl = extractGifUrlFromHtml(html, currentUrl) ?: return null
                return fetchUrlBytesOrHtml(context, resolvedMediaUrl, depth + 1)
            }

            val tempDir = File(context.cacheDir, "gif_downloads").apply { mkdirs() }
            val tempFile = File(tempDir, "dl_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}.tmp")
            val headBytes = ByteArray(16)
            var headLen = 0
            val copied = BufferedInputStream(activeConn.inputStream, 32 * 1024).use { input ->
                FileOutputStream(tempFile).use { out ->
                    val buf = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        if (headLen < headBytes.size) {
                            val take = minOf(r, headBytes.size - headLen)
                            System.arraycopy(buf, 0, headBytes, headLen, take)
                            headLen += take
                        }
                        total += r
                        if (total > MAX_GIF_DOWNLOAD_BYTES) {
                            return@use -1L
                        }
                        out.write(buf, 0, r)
                    }
                    total
                }
            }

            if (copied <= 0L || !tempFile.exists()) {
                runCatching { tempFile.delete() }
                return null
            }

            val sniffedMime = sniffImageMime(headBytes, headLen)
            if (sniffedMime == null) {
                runCatching { tempFile.delete() }
                return null
            }

            val ext = when (sniffedMime) {
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "image/png" -> "png"
                else -> "jpg"
            }
            val isSticker = sniffedMime == "image/webp" && currentUrl.lowercase(Locale.US).contains("sticker")
            val fileName = "${if (isSticker) "sticker" else "gif"}_${System.currentTimeMillis()}.$ext"
            return StagedRichMedia(
                file = tempFile,
                fileName = fileName,
                mimeType = sniffedMime,
                isSticker = isSticker
            )
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    internal fun extractGifUrlFromHtml(html: String, baseUrl: String): String? {
        // Priority 1: explicit .gif / .webp meta image or contentUrl (Tenor & Giphy)
        val patterns = listOf(
            Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+name=["']twitter:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""https?://media\d*\.tenor\.com/[^"'\s<>]+\.gif""", RegexOption.IGNORE_CASE),
            Regex("""https?://media\d*\.giphy\.com/media/[^"'\s<>]+\.gif""", RegexOption.IGNORE_CASE),
            Regex("""https?://i\.giphy\.com/[^"'\s<>]+\.gif""", RegexOption.IGNORE_CASE)
        )
        for (regex in patterns) {
            val match = regex.find(html)
            val candidate = (if (match != null && match.groupValues.size > 1) match.groupValues[1] else match?.value)
                ?.replace("&amp;", "&")
                ?.trim()
            if (!candidate.isNullOrBlank()) {
                val resolved = runCatching { URL(URL(baseUrl), candidate).toString() }.getOrNull()
                if (!resolved.isNullOrBlank()) return resolved
            }
        }
        return null
    }

    internal fun sniffImageMime(bytes: ByteArray, length: Int): String? {
        if (length < 4) return null
        // GIF87a / GIF89a
        if (length >= 6 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte()
        ) return "image/gif"
        // RIFF....WEBP
        if (length >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) return "image/webp"
        // PNG
        if (bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) return "image/png"
        // JPEG
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        return null
    }

    /**
     * Renders a crisp 384x384 transparent PNG sticker for our built-in DayPulse Sticker Pack.
     */
    fun renderBuiltInStickerFile(context: Context, sticker: DayPulseSticker): StagedRichMedia? {
        return runCatching {
            val size = 384
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            // Soft circular sticker backing with subtle white die-cut border
            val cx = size / 2f
            val cy = size * 0.44f
            val radius = size * 0.36f

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                setShadowLayer(14f, 0f, 6f, Color.argb(75, 15, 23, 42))
            }
            canvas.drawCircle(cx, cy, radius + 12f, borderPaint)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    cx - radius, cy - radius, cx + radius, cy + radius,
                    sticker.accentStart, sticker.accentEnd, Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius, bgPaint)

            // Large crisp emoji centered inside the sticker
            val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 158f
                textAlign = Paint.Align.CENTER
            }
            val fm = emojiPaint.fontMetrics
            val emojiY = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(sticker.emoji, cx, emojiY, emojiPaint)

            // Stylized pill ribbon at bottom with bold label
            val pillW = size * 0.66f
            val pillH = 66f
            val pillRect = RectF(cx - pillW / 2f, size - pillH - 18f, cx + pillW / 2f, size - 18f)
            val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                setShadowLayer(10f, 0f, 4f, Color.argb(65, 15, 23, 42))
            }
            canvas.drawRoundRect(
                RectF(pillRect.left - 6f, pillRect.top - 6f, pillRect.right + 6f, pillRect.bottom + 6f),
                38f, 38f, pillBorderPaint
            )
            val pillFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
            }
            canvas.drawRoundRect(pillRect, 33f, 33f, pillFillPaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.06f
            }
            val lfm = labelPaint.fontMetrics
            val labelY = pillRect.centerY() - (lfm.ascent + lfm.descent) / 2f
            canvas.drawText(sticker.label, cx, labelY, labelPaint)

            val dir = File(context.cacheDir, "stickers_out").apply { mkdirs() }
            val outFile = File(dir, "sticker_${sticker.id}_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()

            StagedRichMedia(
                file = outFile,
                fileName = "sticker_${sticker.id}.png",
                mimeType = "image/png",
                isSticker = true
            )
        }.getOrNull()
    }
}
