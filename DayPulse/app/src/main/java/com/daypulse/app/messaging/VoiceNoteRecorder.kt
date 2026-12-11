/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.daypulse.app.data.local.ChatMediaStorage
import java.io.File

data class RecordedVoiceNote(
    val file: File,
    val durationMs: Long
)

/**
 * Lightweight AAC (.m4a) mono voice recorder tuned for crisp speech at ~4.5 KB/s (36 kbps, 24 kHz),
 * making even 1-minute voice notes tiny (~270 KB) so they transfer fast over both Wi-Fi and BLE-only mode.
 */
class VoiceNoteRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtEpochMs: Long = 0L

    @Volatile
    var isRecording: Boolean = false
        private set

    fun start(): Boolean {
        cancel()
        val targetFile = ChatMediaStorage.createTempTransferFile(context, "voice_rec")
        val rec = runCatching {
            val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context.applicationContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            instance.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(24_000)
                setAudioEncodingBitRate(36_000)
                setMaxDuration(MAX_DURATION_MS)
                setOutputFile(targetFile.absolutePath)
                prepare()
                start()
            }
        }.getOrNull()

        if (rec == null) {
            runCatching { targetFile.delete() }
            return false
        }

        recorder = rec
        outputFile = targetFile
        startedAtEpochMs = System.currentTimeMillis()
        isRecording = true
        return true
    }

    /**
     * Returns normalized microphone amplitude in 0f..1f for live waveform animation.
     */
    fun pollNormalizedAmplitude(): Float {
        if (!isRecording) return 0f
        val raw = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (raw.toFloat() / 18_000f).coerceIn(0.08f, 1f)
    }

    fun elapsedMs(): Long {
        if (!isRecording || startedAtEpochMs <= 0L) return 0L
        return (System.currentTimeMillis() - startedAtEpochMs).coerceAtLeast(0L)
    }

    fun stop(): RecordedVoiceNote? {
        if (!isRecording) return null
        isRecording = false
        val file = outputFile
        val elapsed = (System.currentTimeMillis() - startedAtEpochMs).coerceAtLeast(0L)
        val rec = recorder
        recorder = null
        outputFile = null
        startedAtEpochMs = 0L

        val stoppedCleanly = runCatching {
            rec?.stop()
            true
        }.getOrDefault(false)
        runCatching { rec?.reset() }
        runCatching { rec?.release() }

        if (!stoppedCleanly || file == null || !file.exists() || file.length() <= 512L || elapsed < 450L) {
            runCatching { file?.delete() }
            return null
        }
        return RecordedVoiceNote(file = file, durationMs = elapsed)
    }

    fun cancel() {
        isRecording = false
        val rec = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        startedAtEpochMs = 0L
        runCatching { rec?.stop() }
        runCatching { rec?.reset() }
        runCatching { rec?.release() }
        runCatching { file?.delete() }
    }

    companion object {
        const val MAX_DURATION_MS = 3 * 60 * 1000 // 3 minutes max per voice note
    }
}
