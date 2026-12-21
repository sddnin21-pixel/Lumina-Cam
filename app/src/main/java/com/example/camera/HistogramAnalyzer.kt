package com.example.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import kotlin.math.max

/**
 * Lightweight luma histogram & Waveform monitor analyzer operating on the Y plane
 * of YUV_420_888 frames. Always closes ImageProxy in finally.
 */
class HistogramAnalyzer(
    private val binCount: Int = 32,
    private val waveformCols: Int = 32,
    private val waveformRows: Int = 16,
    private val minIntervalMs: Long = 120L,
    private val onHistogramReady: (List<Float>) -> Unit,
    private val onWaveformReady: ((List<Float>) -> Unit)? = null
) : ImageAnalysis.Analyzer {

    private var lastAnalyzedTimestampMs: Long = 0L

    override fun analyze(imageProxy: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastAnalyzedTimestampMs < minIntervalMs) {
                return
            }
            lastAnalyzedTimestampMs = now

            val yPlane = imageProxy.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            buffer.rewind()
            val totalBytes = buffer.remaining()
            if (totalBytes <= 0) return

            val bins = FloatArray(binCount)
            val step = max(1, totalBytes / 1024)
            var index = 0
            while (index < totalBytes) {
                val luma = buffer.get(index).toInt() and 0xFF
                val bin = (luma * (binCount - 1)) / 255
                bins[bin] += 1f
                index += step
            }
            val maxVal = bins.maxOrNull() ?: 0f
            if (maxVal > 0f) {
                onHistogramReady(List(binCount) { i -> (bins[i] / maxVal).coerceIn(0f, 1f) })
            }

            if (onWaveformReady != null) {
                val w = imageProxy.width
                val h = imageProxy.height
                val rowStride = yPlane.rowStride
                val pixelStride = yPlane.pixelStride
                if (w > 0 && h > 0 && rowStride > 0) {
                    val wave = FloatArray(waveformCols * waveformRows)
                    val sampleCols = minOf(w, 64)
                    val sampleRows = minOf(h, 48)
                    val dx = max(1, w / sampleCols)
                    val dy = max(1, h / sampleRows)
                    var y = 0
                    while (y < h) {
                        val rowBase = y * rowStride
                        var x = 0
                        while (x < w) {
                            val offset = rowBase + x * pixelStride
                            if (offset < totalBytes) {
                                val luma = buffer.get(offset).toInt() and 0xFF
                                val col = ((x * waveformCols) / w).coerceIn(0, waveformCols - 1)
                                val row = ((luma * (waveformRows - 1)) / 255).coerceIn(0, waveformRows - 1)
                                wave[col * waveformRows + row] += 1f
                            }
                            x += dx
                        }
                        y += dy
                    }
                    val maxWave = wave.maxOrNull() ?: 0f
                    if (maxWave > 0f) {
                        onWaveformReady.invoke(List(wave.size) { i -> (wave[i] / maxWave).coerceIn(0f, 1f) })
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore transient frame format errors without crashing preview.
        } finally {
            imageProxy.close()
        }
    }
}
