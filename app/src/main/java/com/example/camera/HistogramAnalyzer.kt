package com.example.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import kotlin.math.max

/**
 * Lightweight luma histogram analyzer operating on the Y plane of YUV_420_888 frames.
 * Always closes the ImageProxy in finally to avoid stalling the camera pipeline.
 */
class HistogramAnalyzer(
    private val binCount: Int = 32,
    private val minIntervalMs: Long = 120L,
    private val onHistogramReady: (List<Float>) -> Unit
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
            // Sample ~1024 pixels evenly across the frame for minimal CPU impact.
            val step = max(1, totalBytes / 1024)
            var index = 0
            while (index < totalBytes) {
                val luma = buffer.get(index).toInt() and 0xFF
                val bin = (luma * (binCount - 1)) / 255
                bins[bin] += 1f
                index += step
            }

            var maxVal = 0f
            for (v in bins) {
                if (v > maxVal) maxVal = v
            }
            if (maxVal <= 0f) return

            val normalized = List(binCount) { i -> (bins[i] / maxVal).coerceIn(0f, 1f) }
            onHistogramReady(normalized)
        } catch (_: Exception) {
            // Ignore transient frame format errors without crashing preview.
        } finally {
            imageProxy.close()
        }
    }
}
