package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import kotlin.coroutines.resume

/**
 * Generates a grayscale subject depth mask (white = sharp foreground subject, black = background)
 * using ML Kit Subject Segmentation when available, falling back smoothly to a soft radial
 * focus mask centered at (focusX, focusY) so DSLR Bokeh works on all devices.
 */
object DepthMaskGenerator {

    suspend fun generateMask(
        context: Context,
        source: Bitmap,
        focusX: Float = 0.5f,
        focusY: Float = 0.45f
    ): Bitmap = withContext(Dispatchers.Default) {
        val maxSide = 512
        val scale = (maxSide.toFloat() / maxOf(source.width, source.height)).coerceAtMost(1f)
        val tw = (source.width * scale).toInt().coerceAtLeast(64)
        val th = (source.height * scale).toInt().coerceAtLeast(64)
        val small = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(source, tw, th, true)
        } else source

        val mlKitMask = try {
            runMlKitSegmentation(small)
        } catch (_: Throwable) {
            null
        } finally {
            if (small !== source && !small.isRecycled) small.recycle()
        }

        mlKitMask ?: buildRadialFallbackMask(tw, th, focusX, focusY)
    }

    private suspend fun runMlKitSegmentation(bitmap: Bitmap): Bitmap? =
        suspendCancellableCoroutine { cont ->
            val options = SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build()
            val segmenter = try {
                SubjectSegmentation.getClient(options)
            } catch (_: Throwable) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }

            val input = InputImage.fromBitmap(bitmap, 0)
            segmenter.process(input)
                .addOnSuccessListener { result ->
                    val conf: FloatBuffer? = result.foregroundConfidenceMask
                    if (conf == null) {
                        cont.resume(null)
                        return@addOnSuccessListener
                    }
                    val w = bitmap.width
                    val h = bitmap.height
                    val pixels = IntArray(w * h)
                    conf.rewind()
                    var nonZero = 0
                    for (i in 0 until minOf(pixels.size, conf.remaining())) {
                        val v = conf.get().coerceIn(0f, 1f)
                        if (v > 0.25f) nonZero++
                        val g = (v * 255f).toInt().coerceIn(0, 255)
                        pixels[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
                    }
                    // If ML Kit found almost no foreground subject, fall back to radial focus mask.
                    if (nonZero < pixels.size * 0.03f) {
                        cont.resume(null)
                    } else {
                        val refined = refineHairEdges(bitmap, pixels, w, h)
                        val out = createBitmap(w, h).apply {
                            setPixels(refined, 0, w, 0, 0, w, h)
                        }
                        cont.resume(out)
                    }
                    runCatching { segmenter.close() }
                }
                .addOnFailureListener {
                    runCatching { segmenter.close() }
                    cont.resume(null)
                }

            cont.invokeOnCancellation {
                runCatching { segmenter.close() }
            }
        }

    fun buildRadialFallbackMask(width: Int, height: Int, focusX: Float, focusY: Float): Bitmap {
        val out = createBitmap(width, height)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        val cx = width * focusX.coerceIn(0.1f, 0.9f)
        val cy = height * focusY.coerceIn(0.1f, 0.9f)
        val radius = minOf(width, height) * 0.56f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(Color.WHITE, Color.WHITE, Color.argb(140, 255, 255, 255), Color.BLACK),
                floatArrayOf(0f, 0.36f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        return out
    }

    /**
     * Fast 3x3 joint-bilateral edge refinement on semi-transparent hair/contour mask pixels
     * (confidence in 0.08..0.92). Smooths jagged ML Kit segmentation edges while preserving
     * sharp hair-to-background luminance boundaries.
     */
    fun refineHairEdges(guide: Bitmap, maskPixels: IntArray, w: Int, h: Int): IntArray {
        val srcPx = IntArray(w * h)
        guide.getPixels(srcPx, 0, w, 0, 0, w, h)
        val luma = IntArray(w * h) { i ->
            val p = srcPx[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            (r * 54 + g * 183 + b * 19) shr 8
        }
        val out = maskPixels.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val m = maskPixels[idx] and 0xFF
                if (m < 18 || m > 236) continue // Leave solid foreground/background untouched
                val centerLum = luma[idx]
                var sum = 0f
                var wSum = 0f
                for (dy in -1..1) {
                    val ny = (y + dy) * w
                    for (dx in -1..1) {
                        val nIdx = ny + (x + dx)
                        val dLum = kotlin.math.abs(luma[nIdx] - centerLum)
                        val rangeW = 1f / (1f + (dLum * dLum) / 520f)
                        val spatialW = if (dx == 0 && dy == 0) 2.0f else if (dx == 0 || dy == 0) 1.0f else 0.7f
                        val weight = spatialW * rangeW
                        sum += (maskPixels[nIdx] and 0xFF) * weight
                        wSum += weight
                    }
                }
                val gVal = (sum / wSum.coerceAtLeast(0.001f)).toInt().coerceIn(0, 255)
                // Gentle smoothstep feathering on soft hair halo
                val n = gVal / 255f
                val feathered = (n * n * (3f - 2f * n) * 255f).toInt().coerceIn(0, 255)
                out[idx] = (0xFF shl 24) or (feathered shl 16) or (feathered shl 8) or feathered
            }
        }
        return out
    }
}
