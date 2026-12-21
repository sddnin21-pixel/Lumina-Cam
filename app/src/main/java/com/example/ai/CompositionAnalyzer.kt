package com.example.ai

import android.graphics.Bitmap
import com.example.data.model.AiConfig
import com.example.data.model.AiPhotoCritique
import com.example.data.model.AiSceneAdvice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Contract for cloud/BYOK scene framing & photo critique advisors.
 */
interface SceneAdvisorProvider {
    suspend fun analyzeFrame(
        bitmap: Bitmap,
        config: AiConfig,
        apiKey: String
    ): Result<AiSceneAdvice>

    suspend fun critiquePhoto(
        bitmap: Bitmap,
        config: AiConfig,
        apiKey: String
    ): Result<AiPhotoCritique>
}

/**
 * Fast on-device composition analyzer (offline fallback & live GUIDING tracker).
 * Uses strong-edge weighted centroid strictly divided by the sum of those strong edge weights.
 */
object CompositionAnalyzer {

    private const val ANALYSIS_DIM = 96
    private const val STRONG_EDGE_THRESHOLD = 24.0

    data class PixelMetrics(
        val subjectX: Float,
        val subjectY: Float,
        val avgLum: Double,
        val avgWarm: Double
    )

    internal fun computePixelMetrics(pixels: IntArray, w: Int, h: Int): PixelMetrics {
        if (w < 3 || h < 3 || pixels.size < w * h) {
            return PixelMetrics(0.5f, 0.5f, 128.0, 0.0)
        }

        var sumL = 0.0
        var strongEdgeSum = 0.0
        var wx = 0.0
        var wy = 0.0
        var warmSum = 0.0

        for (y in 1 until h - 1) {
            val rowOffset = y * w
            val downRowOffset = (y + 1) * w
            for (x in 1 until w - 1) {
                val c = pixels[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val l = 0.2126 * r + 0.7152 * g + 0.0722 * b
                sumL += l
                warmSum += (r - b)

                val right = pixels[rowOffset + x + 1]
                val down = pixels[downRowOffset + x]
                val lr = 0.2126 * ((right shr 16) and 0xFF) +
                    0.7152 * ((right shr 8) and 0xFF) +
                    0.0722 * (right and 0xFF)
                val ld = 0.2126 * ((down shr 16) and 0xFF) +
                    0.7152 * ((down shr 8) and 0xFF) +
                    0.0722 * (down and 0xFF)
                val edge = abs(l - lr) + abs(l - ld)
                if (edge > STRONG_EDGE_THRESHOLD) {
                    strongEdgeSum += edge
                    wx += x * edge
                    wy += y * edge
                }
            }
        }

        val count = ((w - 2) * (h - 2)).toDouble()
        val avgLum = sumL / count
        val avgWarm = warmSum / count
        val cx = if (strongEdgeSum > 1.0) {
            (wx / strongEdgeSum / w).toFloat().coerceIn(0.08f, 0.92f)
        } else 0.5f
        val cy = if (strongEdgeSum > 1.0) {
            (wy / strongEdgeSum / h).toFloat().coerceIn(0.08f, 0.92f)
        } else 0.5f

        return PixelMetrics(
            subjectX = cx,
            subjectY = cy,
            avgLum = avgLum,
            avgWarm = avgWarm
        )
    }

    suspend fun analyzeOffline(
        bitmap: Bitmap,
        rollDeg: Float,
        pitchDeg: Float
    ): AiSceneAdvice = withContext(Dispatchers.Default) {
        val pixels = sampleScaledPixels(bitmap, ANALYSIS_DIM, ANALYSIS_DIM)
        val m = computePixelMetrics(pixels, ANALYSIS_DIM, ANALYSIS_DIM)

        // Nearest rule-of-thirds power point
        val targetX = if (m.subjectX < 0.5f) 0.333f else 0.667f
        val targetY = if (m.subjectY < 0.5f) 0.333f else 0.667f
        val dx = (targetX - m.subjectX).coerceIn(-0.6f, 0.6f)
        val dy = (targetY - m.subjectY).coerceIn(-0.6f, 0.6f)

        val recommendedZoom = when {
            m.avgLum < 68.0 -> 1.0f
            abs(m.subjectX - 0.5f) < 0.14f && abs(m.subjectY - 0.5f) < 0.14f -> 2.0f
            else -> 1.5f
        }

        val presetId = when {
            m.avgLum < 65.0 -> "neg_dense"
            m.avgWarm > 24.0 -> "slide_faded"
            m.avgLum > 168.0 -> "neg_pastel"
            else -> "vivid"
        }

        val tip = when {
            abs(rollDeg) > 4f -> "Giữ máy thẳng theo vạch cân bằng"
            m.avgLum < 65.0 -> "Thiếu sáng — thử gộp 5 khung HDR+E"
            recommendedZoom >= 1.9f -> "Phóng to ~2× để tách chủ thể gọn hơn"
            else -> "Đưa chủ thể về điểm mạnh 1/3"
        }

        AiSceneAdvice(
            sceneLabel = if (m.avgLum < 65.0) "Đêm / Thiếu sáng" else "Đời thường / Ngoại cảnh",
            tip = tip,
            suggestedZoom = recommendedZoom,
            recommendedPresetId = presetId,
            recommendedSoocId = presetId,
            subjectX = m.subjectX,
            subjectY = m.subjectY,
            targetX = targetX,
            targetY = targetY,
            targetOffsetX = dx,
            targetOffsetY = dy,
            fromOnlineAi = false
        )
    }

    /**
     * Lightweight ~96x96 centroid tracking for live GUIDING updates (~3 fps).
     */
    suspend fun trackSubjectOffline(bitmap: Bitmap): Pair<Float, Float> = withContext(Dispatchers.Default) {
        val pixels = sampleScaledPixels(bitmap, ANALYSIS_DIM, ANALYSIS_DIM)
        val m = computePixelMetrics(pixels, ANALYSIS_DIM, ANALYSIS_DIM)
        m.subjectX to m.subjectY
    }

    private fun sampleScaledPixels(bitmap: Bitmap, w: Int, h: Int): IntArray {
        val scaled = if (bitmap.width == w && bitmap.height == h) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        }
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        return pixels
    }
}
