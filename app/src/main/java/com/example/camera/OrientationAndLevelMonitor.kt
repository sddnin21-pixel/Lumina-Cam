package com.example.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.OrientationEventListener
import android.view.Surface
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Monitors full 4-way device orientation (0/90/180/270 incl. upside-down reverse portrait)
 * for icon rotation & CameraX targetRotation, plus smoothed roll & pitch for the Horizon Level
 * and Doka AI Framing Target Ring. Prefers TYPE_ROTATION_VECTOR with gravity/accel fallback.
 */
class OrientationAndLevelMonitor(
    context: Context,
    private val onRotationChanged: (displayRotation: Int, iconDegrees: Int) -> Unit,
    private val onLevelChanged: (rollDegrees: Float, pitchDegrees: Float, isAligned: Boolean) -> Unit
) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationVectorSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gravitySensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var lastIconDegrees = 0
    private var smoothedRoll = 0f
    private var smoothedPitch = 0f
    private var isStarted = false
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private val orientationListener = object : OrientationEventListener(context) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation == ORIENTATION_UNKNOWN) return
            val candidateDeg = when (lastIconDegrees) {
                0 -> when (orientation) {
                    in 55..134 -> 270
                    in 135..224 -> 180
                    in 225..305 -> 90
                    else -> 0
                }
                90 -> when (orientation) {
                    in 325..359, in 0..44 -> 0
                    in 125..214 -> 180
                    in 45..124 -> 270
                    else -> 90
                }
                180 -> when (orientation) {
                    in 45..124 -> 270
                    in 235..314 -> 90
                    in 315..359, in 0..44 -> 0
                    else -> 180
                }
                270 -> when (orientation) {
                    in 315..359, in 0..34 -> 0
                    in 145..224 -> 180
                    in 225..314 -> 90
                    else -> 270
                }
                else -> when (orientation) {
                    in 45..134 -> 270
                    in 135..224 -> 180
                    in 225..314 -> 90
                    else -> 0
                }
            }
            if (candidateDeg != lastIconDegrees) {
                lastIconDegrees = candidateDeg
                val surfaceRotation = when (candidateDeg) {
                    270 -> Surface.ROTATION_270
                    180 -> Surface.ROTATION_180
                    90 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                onRotationChanged(surfaceRotation, candidateDeg)
            }
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        runCatching {
            if (orientationListener.canDetectOrientation()) {
                orientationListener.enable()
            }
        }
        runCatching {
            val chosen = rotationVectorSensor ?: gravitySensor
            chosen?.let { sensor ->
                sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        runCatching { orientationListener.disable() }
        runCatching { sensorManager?.unregisterListener(this) }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
            val rollRaw = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
            // Map to nearest cardinal axis for camera upright horizon level
            val relativeRoll = nearestCardinalOffset(rollRaw)
            smoothedRoll = smoothedRoll * 0.80f + relativeRoll * 0.20f
            smoothedPitch = smoothedPitch * 0.80f + pitchDeg * 0.20f
            onLevelChanged(smoothedRoll, smoothedPitch, abs(smoothedRoll) <= 1.1f)
            return
        }

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val planarMagnitude = sqrt(x * x + y * y)
        if (planarMagnitude < 2.2f && abs(z) > 8.5f) {
            onLevelChanged(0f, if (z > 0) -90f else 90f, false)
            return
        }

        val rawDeg = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
        val relativeRoll = nearestCardinalOffset(rawDeg)
        val pitchDeg = Math.toDegrees(atan2(z.toDouble(), planarMagnitude.toDouble())).toFloat()

        smoothedRoll = smoothedRoll * 0.80f + relativeRoll * 0.20f
        smoothedPitch = smoothedPitch * 0.80f + pitchDeg * 0.20f
        onLevelChanged(smoothedRoll, smoothedPitch, abs(smoothedRoll) <= 1.1f)
    }

    private fun nearestCardinalOffset(rawDeg: Float): Float {
        val nearestCardinal = when {
            rawDeg > 45f && rawDeg <= 135f -> 90f
            rawDeg < -45f && rawDeg >= -135f -> -90f
            abs(rawDeg) > 135f -> if (rawDeg > 0) 180f else -180f
            else -> 0f
        }
        return (rawDeg - nearestCardinal).coerceIn(-45f, 45f)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not required
    }
}
