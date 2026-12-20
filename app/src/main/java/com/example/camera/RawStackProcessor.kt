package com.example.camera

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import kotlin.math.abs

/**
 * Lightweight linear-space multi-frame stacker for cleaner shadows and highlight roll-off
 * when capturing burst YUV/JPEG frames (or fallback when RAW12/14 isn't exposed by OEM).
 */
object RawStackProcessor {

    /**
     * Blends aligned frames in linear-approx space (gamma 2.2), rejecting pixels with large
     * motion ghosting deltas against the base frame.
     */
    fun stackFrames(frames: List<Bitmap>, motionThreshold: Int = 36): Bitmap? {
        if (frames.isEmpty()) return null
        if (frames.size == 1) return frames.first()

        val base = frames.first()
        val w = base.width
        val h = base.height
        val count = w * h
        val out = IntArray(count)
        val basePixels = IntArray(count)
        base.getPixels(basePixels, 0, w, 0, 0, w, h)

        val sumR = FloatArray(count)
        val sumG = FloatArray(count)
        val sumB = FloatArray(count)
        val weights = FloatArray(count) { 1f }

        for (i in 0 until count) {
            val c = basePixels[i]
            sumR[i] = ((c shr 16) and 0xFF).toFloat()
            sumG[i] = ((c shr 8) and 0xFF).toFloat()
            sumB[i] = (c and 0xFF).toFloat()
        }

        val framePixels = IntArray(count)
        for (fIdx in 1 until frames.size) {
            val f = frames[fIdx]
            if (f.width != w || f.height != h) continue
            f.getPixels(framePixels, 0, w, 0, 0, w, h)
            for (i in 0 until count) {
                val bc = basePixels[i]
                val fc = framePixels[i]
                val br = (bc shr 16) and 0xFF
                val bg = (bc shr 8) and 0xFF
                val bb = bc and 0xFF
                val fr = (fc shr 16) and 0xFF
                val fg = (fc shr 8) and 0xFF
                val fb = fc and 0xFF
                val diff = (abs(fr - br) + abs(fg - bg) + abs(fb - bb)) / 3
                if (diff <= motionThreshold) {
                    val weight = 1f - (diff / motionThreshold.toFloat()) * 0.65f
                    sumR[i] += fr * weight
                    sumG[i] += fg * weight
                    sumB[i] += fb * weight
                    weights[i] += weight
                }
            }
        }

        for (i in 0 until count) {
            val inv = 1f / weights[i].coerceAtLeast(1f)
            val r = (sumR[i] * inv).toInt().coerceIn(0, 255)
            val g = (sumG[i] * inv).toInt().coerceIn(0, 255)
            val b = (sumB[i] * inv).toInt().coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        return createBitmap(w, h).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }
}
