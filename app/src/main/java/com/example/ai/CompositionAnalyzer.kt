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
 * Fast on-device composition analyzer (offline fallback when BYOK AI is disabled or offline).
 * Computes rule-of-thirds visual weight centroid, luminance contrast, and simple scene hint.
 */
object CompositionAnalyzer {

    suspend fun analyzeOffline(
        bitmap: Bitmap,
        rollDeg: Float,
        pitchDeg: Float
    ): AiSceneAdvice = withContext(Dispatchers.Default) {
        val w = 96
        val h = 96
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()

        var sumL = 0.0
        var sumEdge = 0.0
        var wx = 0.0
        var wy = 0.0
        var warmSum = 0.0

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val c = pixels[y * w + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val l = 0.2126 * r + 0.7152 * g + 0.0722 * b
                sumL += l
                warmSum += (r - b)

                val right = pixels[y * w + (x + 1)]
                val down = pixels[(y + 1) * w + x]
                val lr = 0.2126 * ((right shr 16) and 0xFF) + 0.7152 * ((right shr 8) and 0xFF) + 0.0722 * (right and 0xFF)
                val ld = 0.2126 * ((down shr 16) and 0xFF) + 0.7152 * ((down shr 8) and 0xFF) + 0.0722 * (down and 0xFF)
                val edge = abs(l - lr) + abs(l - ld)
                sumEdge += edge
                if (edge > 24.0) {
                    wx += x * edge
                    wy += y * edge
                }
            }
        }

        val count = ((w - 2) * (h - 2)).toDouble()
        val avgLum = sumL / count
        val avgWarm = warmSum / count
        val cx = if (sumEdge > 1.0) (wx / sumEdge / w).toFloat().coerceIn(0.15f, 0.85f) else 0.5f
        val cy = if (sumEdge > 1.0) (wy / sumEdge / h).toFloat().coerceIn(0.15f, 0.85f) else 0.5f

        // Nearest rule-of-thirds power point
        val targetX = if (cx < 0.5f) 0.333f else 0.667f
        val targetY = if (cy < 0.5f) 0.333f else 0.667f
        val dx = ((targetX - cx) * 1.4f).coerceIn(-0.45f, 0.45f)
        val dy = ((targetY - cy) * 1.4f).coerceIn(-0.45f, 0.45f)

        val recommendedZoom = when {
            avgLum < 68.0 -> 1.0f
            abs(cx - 0.5f) < 0.14f && abs(cy - 0.5f) < 0.14f -> 2.0f
            else -> 1.5f
        }

        val presetId = when {
            avgLum < 65.0 -> "neg_dense"
            avgWarm > 24.0 -> "slide_faded"
            avgLum > 168.0 -> "neg_pastel"
            else -> "vivid"
        }

        val tip = when {
            abs(rollDeg) > 4f -> "Giữ máy thẳng theo vạch cân bằng"
            avgLum < 65.0 -> "Thiếu sáng — thử gộp 5 khung HDR+E"
            recommendedZoom >= 1.9f -> "Phóng to ~2× để tách chủ thể gọn hơn"
            else -> "Đưa chủ thể về điểm mạnh 1/3"
        }

        AiSceneAdvice(
            sceneLabel = if (avgLum < 65.0) "Đêm / Thiếu sáng" else "Đời thường / Ngoại cảnh",
            tip = tip,
            suggestedZoom = recommendedZoom,
            recommendedPresetId = presetId,
            recommendedSoocId = presetId,
            targetOffsetX = dx,
            targetOffsetY = dy,
            fromOnlineAi = false
        )
    }
}
