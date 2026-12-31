package com.example.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Memory-safe multi-frame HDR+ / Night / Astro processor with:
 * - Coarse-to-fine 2D translation alignment (downsampled luma SAD search)
 * - Per-pixel adaptive ghost rejection vs. the reference frame
 * - Local shadow lift & soft highlight rolloff
 * - Optional progress callback for multi-frame Astro stacking
 */
object MultiFrameProcessor {

    private const val MAX_STACK_DIMENSION = 2560
    private const val ALIGN_GRID_SIZE = 128
    private const val GHOST_THRESHOLD_DEFAULT = 28 // luma delta (0..255) where weight tapers smoothly

    data class FrameOffset(val dx: Int, val dy: Int, val sad: Long)

    suspend fun stackJpegFrames(
        frames: List<ByteArray>,
        shadowLift: Float = 0f,
        highlightRolloff: Float = 0f,
        ghostThreshold: Int = GHOST_THRESHOLD_DEFAULT,
        onProgress: ((Float) -> Unit)? = null
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) return@withContext null
        if (frames.size == 1) {
            onProgress?.invoke(1f)
            val safeMaxDim = computeSafeSingleFrameMaxDim(frames.first())
            return@withContext decodeOrientedCapped(frames.first(), maxDim = safeMaxDim)
        }

        var targetW = 0
        var targetH = 0
        var accumR: FloatArray? = null
        var accumG: FloatArray? = null
        var accumB: FloatArray? = null
        var accumW: FloatArray? = null
        var refLuma: ByteArray? = null
        var refThumb: IntArray? = null
        var thumbW = 0
        var thumbH = 0
        var rowBuf: IntArray? = null

        try {
            frames.forEachIndexed { frameIdx, bytes ->
                val rawBmp = decodeOrientedCapped(bytes) ?: return@forEachIndexed
                val bmp = if (targetW > 0 && (rawBmp.width != targetW || rawBmp.height != targetH)) {
                    val scaled = rawBmp.scale(targetW, targetH)
                    if (scaled !== rawBmp) rawBmp.recycle()
                    scaled
                } else rawBmp

                try {
                    if (accumR == null) {
                        targetW = bmp.width
                        targetH = bmp.height
                        val total = targetW * targetH
                        accumR = FloatArray(total)
                        accumG = FloatArray(total)
                        accumB = FloatArray(total)
                        accumW = FloatArray(total)
                        refLuma = ByteArray(total)
                        rowBuf = IntArray(targetW)

                        val scaleThumb = max(targetW, targetH).toFloat() / ALIGN_GRID_SIZE
                        thumbW = (targetW / scaleThumb).roundToInt().coerceIn(24, ALIGN_GRID_SIZE)
                        thumbH = (targetH / scaleThumb).roundToInt().coerceIn(24, ALIGN_GRID_SIZE)
                        refThumb = extractLumaThumb(bmp, thumbW, thumbH)

                        accumulateReference(bmp, targetW, targetH, accumR!!, accumG!!, accumB!!, accumW!!, refLuma!!, rowBuf!!)
                    } else {
                        val curThumb = extractLumaThumb(bmp, thumbW, thumbH)
                        val offsetThumb = findBestTranslation(
                            refLuma = refThumb!!,
                            curLuma = curThumb,
                            width = thumbW,
                            height = thumbH,
                            maxShift = 10
                        )
                        val scaleX = targetW.toFloat() / thumbW
                        val scaleY = targetH.toFloat() / thumbH
                        val shiftX = (offsetThumb.dx * scaleX).roundToInt().coerceIn(-36, 36)
                        val shiftY = (offsetThumb.dy * scaleY).roundToInt().coerceIn(-36, 36)

                        accumulateAlignedWithGhostRejection(
                            bmp = bmp,
                            width = targetW,
                            height = targetH,
                            shiftX = shiftX,
                            shiftY = shiftY,
                            refLuma = refLuma!!,
                            ghostThreshold = ghostThreshold,
                            accumR = accumR!!,
                            accumG = accumG!!,
                            accumB = accumB!!,
                            accumW = accumW!!,
                            rowBuf = rowBuf!!
                        )
                    }
                    onProgress?.invoke((frameIdx + 1f) / frames.size)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }

            if (accumR == null || accumG == null || accumB == null || accumW == null) {
                return@withContext null
            }

            val output = createBitmap(targetW, targetH)
            val line = IntArray(targetW)
            val liftBoost = shadowLift.coerceIn(0f, 1f) * 0.25f
            val rolloff = highlightRolloff.coerceIn(0f, 1f) * 0.22f

            for (y in 0 until targetH) {
                val rowStart = y * targetW
                for (x in 0 until targetW) {
                    val idx = rowStart + x
                    val wSum = accumW!![idx].coerceAtLeast(1f)
                    var r = (accumR!![idx] / wSum) / 255f
                    var g = (accumG!![idx] / wSum) / 255f
                    var b = (accumB!![idx] / wSum) / 255f

                    if (liftBoost > 0.001f || rolloff > 0.001f) {
                        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                        val shadowWeight = (1f - lum).let { it * it }
                        val hiWeight = lum * lum
                        val gain = 1f + shadowWeight * liftBoost - hiWeight * rolloff
                        r = (r * gain).coerceIn(0f, 1f)
                        g = (g * gain).coerceIn(0f, 1f)
                        b = (b * gain).coerceIn(0f, 1f)
                    }

                    val ir = (r * 255f).roundToInt().coerceIn(0, 255)
                    val ig = (g * 255f).roundToInt().coerceIn(0, 255)
                    val ib = (b * 255f).roundToInt().coerceIn(0, 255)
                    line[x] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
                }
                output.setPixels(line, 0, targetW, 0, y, targetW, 1)
            }
            output
        } catch (_: OutOfMemoryError) {
            decodeOrientedCapped(frames.first(), maxDim = 2560)
        } catch (_: Exception) {
            decodeOrientedCapped(frames.first(), maxDim = computeSafeSingleFrameMaxDim(frames.first()))
        }
    }

    /**
     * Picks the highest power-of-two safe decode target for a single JPEG frame
     * based on remaining JVM heap so 12MP/50MP shots stay crisp without OOM.
     */
    fun computeSafeSingleFrameMaxDim(bytes: ByteArray, hardCapDim: Int = 8192): Int {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth.coerceAtLeast(1)
        val h = bounds.outHeight.coerceAtLeast(1)
        val largest = max(w, h)
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val availBytes = (rt.maxMemory() - used).coerceAtLeast(0L)
        // Reserve ~3.5x ARGB_8888 frame size for decode + GL grading + copy/rotate
        var sample = 1
        while (largest / sample > hardCapDim) sample *= 2
        while (sample < 8) {
            val estW = (w / sample).coerceAtLeast(1).toLong()
            val estH = (h / sample).coerceAtLeast(1).toLong()
            val needed = estW * estH * 4L * 7L / 2L
            if (needed <= availBytes || largest / sample <= 2560) break
            sample *= 2
        }
        return (largest / sample).coerceAtLeast(2560)
    }

    /**
     * Pure SAD (Sum of Absolute Differences) translation search usable in unit tests.
     * Returns `(dx, dy)` such that `curLuma[x - dx, y - dy]` best matches `refLuma[x, y]`.
     */
    fun findBestTranslation(
        refLuma: IntArray,
        curLuma: IntArray,
        width: Int,
        height: Int,
        maxShift: Int = 8
    ): FrameOffset {
        val margin = maxShift.coerceAtLeast(1)
        if (width <= margin * 2 + 2 || height <= margin * 2 + 2) {
            return FrameOffset(0, 0, 0L)
        }
        var bestDx = 0
        var bestDy = 0
        var bestSad = Long.MAX_VALUE

        for (dy in -margin..margin) {
            for (dx in -margin..margin) {
                var sad = 0L
                var y = margin
                while (y < height - margin) {
                    val refRow = y * width
                    val curRow = (y - dy) * width
                    var x = margin
                    while (x < width - margin) {
                        sad += abs(refLuma[refRow + x] - curLuma[curRow + (x - dx)])
                        x += 2
                    }
                    y += 2
                }
                if (sad < bestSad) {
                    bestSad = sad
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return FrameOffset(bestDx, bestDy, bestSad)
    }

    /**
     * Pure adaptive ghost-rejection weight in `[0f..1f]`.
     * Small luma differences keep weight = 1.0 (full denoising); large differences
     * (moving objects / hands) taper smoothly to 0.0 to prevent ghosting artifacts.
     */
    fun computeGhostWeight(lumaDiff: Int, threshold: Int = GHOST_THRESHOLD_DEFAULT): Float {
        val d = abs(lumaDiff)
        if (d <= threshold / 2) return 1f
        val fullReject = (threshold * 2).coerceAtLeast(threshold + 8)
        if (d >= fullReject) return 0f
        val t = (d - threshold / 2f) / (fullReject - threshold / 2f)
        return (1f - t * t).coerceIn(0f, 1f)
    }

    private fun extractLumaThumb(bmp: Bitmap, tw: Int, th: Int): IntArray {
        val scaled = bmp.scale(tw, th, filter = false)
        val px = IntArray(tw * th)
        scaled.getPixels(px, 0, tw, 0, 0, tw, th)
        if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
        val luma = IntArray(tw * th)
        for (i in px.indices) {
            val p = px[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = (r * 54 + g * 183 + b * 19) shr 8
        }
        return luma
    }

    private fun accumulateReference(
        bmp: Bitmap,
        width: Int,
        height: Int,
        accumR: FloatArray,
        accumG: FloatArray,
        accumB: FloatArray,
        accumW: FloatArray,
        refLuma: ByteArray,
        rowBuf: IntArray
    ) {
        for (y in 0 until height) {
            bmp.getPixels(rowBuf, 0, width, 0, y, width, 1)
            val rowStart = y * width
            for (x in 0 until width) {
                val p = rowBuf[x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val idx = rowStart + x
                accumR[idx] = r.toFloat()
                accumG[idx] = g.toFloat()
                accumB[idx] = b.toFloat()
                accumW[idx] = 1f
                refLuma[idx] = ((r * 54 + g * 183 + b * 19) shr 8).toByte()
            }
        }
    }

    private fun accumulateAlignedWithGhostRejection(
        bmp: Bitmap,
        width: Int,
        height: Int,
        shiftX: Int,
        shiftY: Int,
        refLuma: ByteArray,
        ghostThreshold: Int,
        accumR: FloatArray,
        accumG: FloatArray,
        accumB: FloatArray,
        accumW: FloatArray,
        rowBuf: IntArray
    ) {
        for (y in 0 until height) {
            val srcY = y - shiftY
            if (srcY !in 0 until height) continue
            bmp.getPixels(rowBuf, 0, width, 0, srcY, width, 1)
            val dstRow = y * width
            for (x in 0 until width) {
                val srcX = x - shiftX
                if (srcX !in 0 until width) continue
                val p = rowBuf[srcX]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = (r * 54 + g * 183 + b * 19) shr 8
                val idx = dstRow + x
                val refL = refLuma[idx].toInt() and 0xFF
                val w = computeGhostWeight(lum - refL, ghostThreshold)
                if (w > 0.01f) {
                    accumR[idx] += r * w
                    accumG[idx] += g * w
                    accumB[idx] += b * w
                    accumW[idx] += w
                }
            }
        }
    }

    fun decodeOrientedCapped(bytes: ByteArray, maxDim: Int = MAX_STACK_DIMENSION): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        val largest = max(bounds.outWidth, bounds.outHeight)
        while (largest / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        val exif = runCatching { ExifInterface(ByteArrayInputStream(bytes)) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    postScale(-1f, 1f)
                }
            }
        }
        return if (!matrix.isIdentity) {
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated !== raw) raw.recycle()
            rotated
        } else {
            raw
        }
    }
}
