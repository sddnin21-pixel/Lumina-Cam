package com.example.camera

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animates Blackmagic-style smooth Rack Focus pulls between marked focus points A and B
 * using cubic ease-in-out interpolation over 1s, 2s, or 3s.
 */
class RackFocusController(
    private val applyFocusDistance: (Float) -> Unit,
    private val onProgress: (isPulling: Boolean, activeTarget: String?) -> Unit
) {
    private var pullJob: Job? = null

    fun pull(
        scope: CoroutineScope,
        from: Float,
        to: Float,
        durationSec: Int,
        targetLabel: String
    ) {
        cancel()
        val durationMs = (durationSec.coerceIn(1, 3)) * 1000L
        val stepMs = 16L
        val steps = (durationMs / stepMs).toInt().coerceAtLeast(1)
        pullJob = scope.launch {
            onProgress(true, targetLabel)
            try {
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val eased = cubicEaseInOut(t)
                    applyFocusDistance(from + (to - from) * eased)
                    if (i < steps) delay(stepMs)
                }
            } finally {
                onProgress(false, targetLabel)
            }
        }
    }

    fun cancel() {
        pullJob?.cancel()
        pullJob = null
    }

    private fun cubicEaseInOut(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) {
            4f * c * c * c
        } else {
            val f = -2f * c + 2f
            1f - (f * f * f) / 2f
        }
    }
}
