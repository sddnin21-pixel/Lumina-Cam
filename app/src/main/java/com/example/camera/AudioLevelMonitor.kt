package com.example.camera

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Monitors microphone RMS level in dBFS (-40..0dB) with peak hold for the Cinema VU Meter.
 * Always stops and releases AudioRecord cleanly when leaving video mode or on dispose.
 */
class AudioLevelMonitor(
    private val scope: CoroutineScope,
    private val onLevelChanged: (leftDb: Float, rightDb: Float, peakDb: Float) -> Unit
) {
    private var monitorJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var peakHoldDb: Float = -40f
    private var lastPeakDropMs: Long = 0L

    @SuppressLint("MissingPermission")
    fun start() {
        if (monitorJob?.isActive == true) return
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return

        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (_: Exception) {
            return
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { record.release() }
            return
        }

        audioRecord = record
        monitorJob = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(minBuf / 2)
            try {
                record.startRecording()
                while (isActive) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val norm = buffer[i] / 32768.0
                            sumSq += norm * norm
                        }
                        val rms = sqrt(sumSq / read).coerceAtLeast(1e-4)
                        val db = (20.0 * log10(rms)).toFloat().coerceIn(-40f, 0f)

                        val now = System.currentTimeMillis()
                        if (db >= peakHoldDb) {
                            peakHoldDb = db
                            lastPeakDropMs = now
                        } else if (now - lastPeakDropMs > 900L) {
                            peakHoldDb = max(db, peakHoldDb - 1.2f)
                        }

                        // Subtle dual-bar visual offset when displaying L/R mono-fed studio meter.
                        val left = db
                        val right = (db - 0.6f).coerceIn(-40f, 0f)
                        onLevelChanged(left, right, peakHoldDb)
                    }
                }
            } catch (_: Exception) {
                // Gracefully stop on audio focus loss or mic contention with MediaRecorder/CameraX.
            } finally {
                runCatching { record.stop() }
                runCatching { record.release() }
                if (audioRecord === record) audioRecord = null
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        audioRecord?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        audioRecord = null
        peakHoldDb = -40f
        onLevelChanged(-40f, -40f, -40f)
    }
}
