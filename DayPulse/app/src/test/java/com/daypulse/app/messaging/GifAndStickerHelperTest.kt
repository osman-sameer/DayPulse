/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import com.daypulse.app.data.model.SharedMediaPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GifAndStickerHelperTest {

    @Test
    fun standaloneGifAndTenorGiphyUrlsAreDetected() {
        assertTrue(GifAndStickerHelper.isStandaloneGifOrStickerUrl("https://media.tenor.com/abc123/happy.gif"))
        assertTrue(GifAndStickerHelper.isStandaloneGifOrStickerUrl("https://tenor.com/view/cat-dance-123456"))
        assertTrue(GifAndStickerHelper.isStandaloneGifOrStickerUrl("https://media.giphy.com/media/xyz/giphy.gif?cid=1"))
        assertTrue(GifAndStickerHelper.isStandaloneGifOrStickerUrl("https://example.com/stickers/wave.webp"))
        assertFalse(GifAndStickerHelper.isStandaloneGifOrStickerUrl("check out https://media.tenor.com/abc.gif lol"))
        assertFalse(GifAndStickerHelper.isStandaloneGifOrStickerUrl("https://example.com/page.html"))
        assertFalse(GifAndStickerHelper.isStandaloneGifOrStickerUrl("hello world"))
    }

    @Test
    fun magicByteSniffingIdentifiesGifWebpPngJpeg() {
        val gif = "GIF89a123456".toByteArray()
        val webp = "RIFF0000WEBP".toByteArray()
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
        val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val txt = "hello".toByteArray()

        assertEquals("image/gif", GifAndStickerHelper.sniffImageMime(gif, gif.size))
        assertEquals("image/webp", GifAndStickerHelper.sniffImageMime(webp, webp.size))
        assertEquals("image/png", GifAndStickerHelper.sniffImageMime(png, png.size))
        assertEquals("image/jpeg", GifAndStickerHelper.sniffImageMime(jpg, jpg.size))
        assertNull(GifAndStickerHelper.sniffImageMime(txt, txt.size))
    }

    @Test
    fun htmlMetaExtractorResolvesTenorOgImage() {
        val html = """<html><head><meta property="og:image" content="https://media1.tenor.com/m/abc/wave.gif"></head></html>"""
        assertEquals(
            "https://media1.tenor.com/m/abc/wave.gif",
            GifAndStickerHelper.extractGifUrlFromHtml(html, "https://tenor.com/view/wave-123")
        )
    }

    @Test
    fun sharedMediaPayloadFlagsGifsWebpAndStickers() {
        val gif = SharedMediaPayload("gif_1.gif", "image/gif", 1024)
        assertTrue(gif.isGif)
        assertTrue(gif.isAnimatedCapable)
        assertFalse(gif.isSticker)

        val webpSticker = SharedMediaPayload("sticker_wave.webp", "image/webp", 2048)
        assertTrue(webpSticker.isWebp)
        assertTrue(webpSticker.isAnimatedCapable)
        assertTrue(webpSticker.isSticker)

        val pngSticker = SharedMediaPayload("sticker_fire.png", "image/png", 4096, caption = "STICKER")
        assertTrue(pngSticker.isSticker)
        assertFalse(pngSticker.isGif)
    }
}
