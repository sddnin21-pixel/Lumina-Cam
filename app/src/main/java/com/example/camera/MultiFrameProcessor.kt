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
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Memory-safe multi-frame HDR+ / Night pixel averaging processor.
 * Limits working resolution to prevent OOM and recycles intermediate bitmaps immediately.
 */
object MultiFrameProcessor {

    private const val MAX_STACK_DIMENSION = 2560

    suspend fun stackJpegFrames(
        frames: List<ByteArray>,
        shadowLift: Float = 0f,
        highlightRolloff: Float = 0f
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) return@withContext null
        if (frames.size == 1) {
            return@withContext decodeOrientedCapped(frames.first())
        }

        var targetW = 0
        var targetH = 0
        var accumR: IntArray? = null
        var accumG: IntArray? = null
        var accumB: IntArray? = null
        var stackedCount = 0
        var rowBuf: IntArray? = null

        try {
            for (bytes in frames) {
                val bmp = decodeOrientedCapped(bytes) ?: continue
                try {
                    if (accumR == null) {
                        targetW = bmp.width
                        targetH = bmp.height
                        val total = targetW * targetH
                        accumR = IntArray(total)
                        accumG = IntArray(total)
                        accumB = IntArray(total)
                        rowBuf = IntArray(targetW)
                    } else if (bmp.width != targetW || bmp.height != targetH) {
                        val scaled = bmp.scale(targetW, targetH)
                        accumulateBitmap(scaled, targetW, targetH, accumR, accumG!!, accumB!!, rowBuf!!)
                        if (scaled !== bmp) scaled.recycle()
                        stackedCount++
                        continue
                    }
                    accumulateBitmap(bmp, targetW, targetH, accumR, accumG!!, accumB!!, rowBuf!!)
                    stackedCount++
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }

            if (stackedCount == 0 || accumR == null || accumG == null || accumB == null) {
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
                    var r = (accumR[idx] / stackedCount) / 255f
                    var g = (accumG[idx] / stackedCount) / 255f
                    var b = (accumB[idx] / stackedCount) / 255f

                    // Gentle HDR+ local tone lift for deep shadows and soft rolloff for highlights.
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
            decodeOrientedCapped(frames.first(), maxDim = 1920)
        } catch (_: Exception) {
            decodeOrientedCapped(frames.first(), maxDim = 1920)
        }
    }

    private fun accumulateBitmap(
        bmp: Bitmap,
        width: Int,
        height: Int,
        accumR: IntArray,
        accumG: IntArray,
        accumB: IntArray,
        rowBuf: IntArray
    ) {
        for (y in 0 until height) {
            bmp.getPixels(rowBuf, 0, width, 0, y, width, 1)
            val rowStart = y * width
            for (x in 0 until width) {
                val p = rowBuf[x]
                val idx = rowStart + x
                accumR[idx] += (p shr 16) and 0xFF
                accumG[idx] += (p shr 8) and 0xFF
                accumB[idx] += p and 0xFF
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
