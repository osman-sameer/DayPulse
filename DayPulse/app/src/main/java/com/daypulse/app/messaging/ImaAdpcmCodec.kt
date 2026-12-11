/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

/**
 * Zero-dependency 4:1 IMA-ADPCM voice codec for real-time 16 kHz mono voice calling.
 * Each 20 ms frame (320 16-bit PCM samples = 640 bytes) encodes into a self-contained 164-byte frame
 * (4-byte state header + 160 bytes of 4-bit nibbles = ~8.2 KB/s).
 * Because every frame embeds its initial predictor & step index, dropped UDP packets never
 * desynchronize subsequent frames.
 */
object ImaAdpcmCodec {

    const val SAMPLE_RATE_HZ: Int = 16_000
    const val FRAME_SAMPLES: Int = 320 // 20 ms at 16 kHz
    const val ENCODED_FRAME_BYTES: Int = 4 + (FRAME_SAMPLES / 2) // 164 bytes

    private val INDEX_TABLE = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8,
        -1, -1, -1, -1, 2, 4, 6, 8
    )

    private val STEP_TABLE = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17,
        19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
        50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
        130, 143, 157, 173, 190, 209, 230, 253, 279, 307,
        337, 371, 408, 449, 494, 544, 598, 658, 724, 796,
        876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
        2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358,
        5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
    )

    fun encodeFrame(pcm: ShortArray, sampleCount: Int = pcm.size): ByteArray {
        val count = sampleCount.coerceAtLeast(2)
        val out = ByteArray(4 + ((count + 1) / 2))
        var predictor = pcm[0].toInt()
        var index = 0

        // 4-byte self-contained header: predictor (LE 16-bit), index (8-bit), reserved (8-bit)
        out[0] = (predictor and 0xFF).toByte()
        out[1] = ((predictor shr 8) and 0xFF).toByte()
        out[2] = index.toByte()
        out[3] = 0

        var outIdx = 4
        var highNibble = false
        var currentByte = 0

        for (i in 0 until count) {
            val sample = pcm[i].toInt()
            var step = STEP_TABLE[index]
            var diff = sample - predictor
            var code = 0
            if (diff < 0) {
                code = 8
                diff = -diff
            }
            var vpDiff = step shr 3
            if (diff >= step) {
                code = code or 4
                diff -= step
                vpDiff += step
            }
            step = step shr 1
            if (diff >= step) {
                code = code or 2
                diff -= step
                vpDiff += step
            }
            step = step shr 1
            if (diff >= step) {
                code = code or 1
                vpDiff += step
            }

            predictor = if ((code and 8) != 0) predictor - vpDiff else predictor + vpDiff
            predictor = predictor.coerceIn(-32768, 32767)
            index = (index + INDEX_TABLE[code]).coerceIn(0, 88)

            if (!highNibble) {
                currentByte = code and 0x0F
                highNibble = true
            } else {
                currentByte = currentByte or ((code and 0x0F) shl 4)
                out[outIdx++] = currentByte.toByte()
                highNibble = false
            }
        }
        if (highNibble && outIdx < out.size) {
            out[outIdx] = currentByte.toByte()
        }
        return out
    }

    fun decodeFrame(encoded: ByteArray, sampleCount: Int = FRAME_SAMPLES): ShortArray {
        if (encoded.size < 4) return ShortArray(sampleCount)
        var predictor = (encoded[0].toInt() and 0xFF) or (encoded[1].toInt() shl 8)
        var index = (encoded[2].toInt() and 0xFF).coerceIn(0, 88)
        val out = ShortArray(sampleCount)

        var inIdx = 4
        var highNibble = false
        var currentByte = 0

        for (i in 0 until sampleCount) {
            val code = if (!highNibble) {
                if (inIdx >= encoded.size) break
                currentByte = encoded[inIdx++].toInt() and 0xFF
                highNibble = true
                currentByte and 0x0F
            } else {
                highNibble = false
                (currentByte shr 4) and 0x0F
            }

            val step = STEP_TABLE[index]
            var vpDiff = step shr 3
            if ((code and 4) != 0) vpDiff += step
            if ((code and 2) != 0) vpDiff += step shr 1
            if ((code and 1) != 0) vpDiff += step shr 2

            predictor = if ((code and 8) != 0) predictor - vpDiff else predictor + vpDiff
            predictor = predictor.coerceIn(-32768, 32767)
            index = (index + INDEX_TABLE[code]).coerceIn(0, 88)
            out[i] = predictor.toShort()
        }
        return out
    }
}
