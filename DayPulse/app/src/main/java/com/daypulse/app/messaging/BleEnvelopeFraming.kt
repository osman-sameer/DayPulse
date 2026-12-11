/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin newline-delimited chunk framing helper for BLE GATT characteristics
 * plus exact zero-buffering binary stream framing for TCP / Classic RFCOMM file transfers.
 */
object BleEnvelopeFraming {

    const val DELIMITER: Byte = 0x0A // '\n'

    fun frameToChunks(jsonLine: String, maxChunkSize: Int): List<ByteArray> {
        val safeChunk = maxChunkSize.coerceAtLeast(20)
        val raw = (jsonLine.replace("\r", "").replace("\n", "") + "\n")
            .toByteArray(StandardCharsets.UTF_8)
        val chunks = ArrayList<ByteArray>((raw.size + safeChunk - 1) / safeChunk)
        var offset = 0
        while (offset < raw.size) {
            val end = minOf(offset + safeChunk, raw.size)
            chunks.add(raw.copyOfRange(offset, end))
            offset = end
        }
        return chunks
    }

    /**
     * Reads a single UTF-8 line terminated by '\n' directly from [input] without lookahead buffering,
     * leaving [input] positioned at exact byte 0 of any binary attachment that follows.
     */
    fun readLineUtf8(input: InputStream, maxLineBytes: Int = 512 * 1024): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(StandardCharsets.UTF_8.name()).trimEnd('\r')
            }
            if (b == 0x0A) {
                return out.toString(StandardCharsets.UTF_8.name()).trimEnd('\r')
            }
            if (out.size() < maxLineBytes) {
                out.write(b)
            }
        }
    }

    fun writeLineUtf8(output: OutputStream, line: String) {
        output.write((line.replace("\r", "").replace("\n", "") + "\n").toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    fun copyExactBytes(
        input: InputStream,
        output: OutputStream,
        expectedBytes: Long,
        onProgress: (Float) -> Unit = {}
    ): Boolean {
        if (expectedBytes <= 0L) return false
        val buffer = ByteArray(256 * 1024)
        var remaining = expectedBytes
        var transferred = 0L
        var lastReportedPct = -1
        while (remaining > 0L) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read <= 0) return false
            output.write(buffer, 0, read)
            remaining -= read
            transferred += read
            val pct = ((transferred * 100L) / expectedBytes).toInt()
            if (pct != lastReportedPct) {
                lastReportedPct = pct
                onProgress((transferred.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 1f))
            }
        }
        output.flush()
        return true
    }

    fun streamFile(
        file: File,
        output: OutputStream,
        onProgress: (Float) -> Unit = {}
    ): Boolean {
        val total = file.length()
        if (!file.exists() || total <= 0L) return false
        BufferedInputStream(FileInputStream(file), 256 * 1024).use { input ->
            val bufferedOut = if (output is BufferedOutputStream) output else BufferedOutputStream(output, 256 * 1024)
            return copyExactBytes(input, bufferedOut, total, onProgress)
        }
    }

    class LineAssembler(private val maxBufferBytes: Int = 4 * 1024 * 1024) {
        private val buffer = ByteArrayOutputStream()

        /**
         * Appends an incoming BLE chunk and returns any completed lines (without trailing '\n').
         */
        @Synchronized
        fun append(chunk: ByteArray): List<String> {
            if (chunk.isEmpty()) return emptyList()
            if (buffer.size() + chunk.size > maxBufferBytes) {
                buffer.reset()
            }
            val completed = mutableListOf<String>()
            var start = 0
            for (i in chunk.indices) {
                if (chunk[i] == DELIMITER) {
                    if (i > start) {
                        buffer.write(chunk, start, i - start)
                    }
                    val line = buffer.toString(StandardCharsets.UTF_8.name()).trim()
                    buffer.reset()
                    if (line.isNotEmpty()) {
                        completed.add(line)
                    }
                    start = i + 1
                }
            }
            if (start < chunk.size) {
                buffer.write(chunk, start, chunk.size - start)
            }
            return completed
        }

        @Synchronized
        fun clear() {
            buffer.reset()
        }
    }
}
