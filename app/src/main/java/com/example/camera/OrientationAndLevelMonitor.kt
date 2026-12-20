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

/**
 * Monitors device orientation for smooth icon rotation (0/90/180/270)
 * and accelerometer tilt for the virtual horizon level overlay.
 */
class OrientationAndLevelMonitor(
    context: Context,
    private val onRotationChanged: (displayRotation: Int, iconDegrees: Int) -> Unit,
    private val onLevelChanged: (rollDegrees: Float, isAligned: Boolean) -> Unit
) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var lastIconDegrees = 0
    private var smoothedRoll = 0f
    private var isStarted = false

    private val orientationListener = object : OrientationEventListener(context) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation == ORIENTATION_UNKNOWN) return
            val (surfaceRotation, iconDeg) = when (orientation) {
                in 45..134 -> Surface.ROTATION_270 to 270
                in 135..224 -> Surface.ROTATION_180 to 180
                in 225..314 -> Surface.ROTATION_90 to 90
                else -> Surface.ROTATION_0 to 0
            }
            if (iconDeg != lastIconDegrees) {
                lastIconDegrees = iconDeg
                onRotationChanged(surfaceRotation, iconDeg)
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
            gravitySensor?.let { sensor ->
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
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        // Ignore readings when the phone is nearly flat face-up/face-down.
        val planarMagnitude = kotlin.math.sqrt(x * x + y * y)
        if (planarMagnitude < 2.2f && abs(z) > 8.5f) {
            onLevelChanged(0f, false)
            return
        }

        // Compute tilt angle relative to the nearest cardinal axis (0, 90, 180, -90).
        val rawDeg = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
        val nearestCardinal = when {
            rawDeg > 45f && rawDeg <= 135f -> 90f
            rawDeg < -45f && rawDeg >= -135f -> -90f
            abs(rawDeg) > 135f -> if (rawDeg > 0) 180f else -180f
            else -> 0f
        }
        val relativeRoll = (rawDeg - nearestCardinal).coerceIn(-45f, 45f)

        // Simple low-pass filter to keep horizon line silky smooth.
        smoothedRoll = smoothedRoll * 0.8f + relativeRoll * 0.2f
        val isAligned = abs(smoothedRoll) <= 1.0f
        onLevelChanged(smoothedRoll, isAligned)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not required for horizon overlay.
    }
}
