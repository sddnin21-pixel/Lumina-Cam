package com.example.camera

import android.hardware.camera2.params.RggbChannelVector
import kotlin.math.ln
import kotlin.math.pow

/**
 * Pure color-temperature helper converting Kelvin (2000K..10000K) + Tint (-1..+1 green..magenta)
 * into approximate Camera2 RGGB white-balance channel gains for manual WB control.
 */
object ManualWbHelper {
    data class WbGains(val red: Float, val greenEven: Float, val greenOdd: Float, val blue: Float) {
        fun toRggbVector(): RggbChannelVector = RggbChannelVector(red, greenEven, greenOdd, blue)
    }

    fun kelvinAndTintToGains(kelvin: Int, tint: Float = 0f): WbGains {
        val temp = (kelvin.coerceIn(2000, 10000)) / 100.0
        val r: Double
        val g: Double
        val b: Double

        if (temp <= 66.0) {
            r = 255.0
            g = 99.4708025861 * ln(temp) - 161.1195681661
            b = if (temp <= 19.0) 0.0 else 138.5177312231 * ln(temp - 10.0) - 305.0447927307
        } else {
            r = 329.698727446 * (temp - 60.0).pow(-0.1332047592)
            g = 288.1221695283 * (temp - 60.0).pow(-0.0755148492)
            b = 255.0
        }

        val nr = (r.coerceIn(20.0, 255.0) / 255.0).toFloat()
        val ng = (g.coerceIn(20.0, 255.0) / 255.0).toFloat()
        val nb = (b.coerceIn(20.0, 255.0) / 255.0).toFloat()

        // Invert target RGB luminance ratios to derive compensating WB gains relative to green.
        val tintClamped = tint.coerceIn(-1f, 1f)
        val gGain = (1.0f + (-tintClamped * 0.18f)).coerceIn(0.75f, 1.35f)
        val rGain = (ng / nr * (1.0f + tintClamped * 0.08f)).coerceIn(0.6f, 3.2f)
        val bGain = (ng / nb * (1.0f + tintClamped * 0.08f)).coerceIn(0.6f, 3.2f)
        return WbGains(rGain, gGain, gGain, bGain)
    }

    /**
     * Derives shutter exposure duration (ns) from shutter angle (degrees) and fps.
     * Example: 180° at 24fps = 1 / 48s ≈ 20,833,333 ns.
     */
    fun shutterAngleToExposureNs(angleDeg: Int, fps: Int): Long {
        val safeFps = fps.coerceAtLeast(1).toDouble()
        val safeAngle = angleDeg.coerceIn(15, 360).toDouble()
        val seconds = (safeAngle / 360.0) / safeFps
        return (seconds * 1_000_000_000.0).toLong().coerceAtLeast(100_000L)
    }
}
