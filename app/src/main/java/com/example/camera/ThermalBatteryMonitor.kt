package com.example.camera

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.data.model.ThermalWarningState

/**
 * Monitors device thermal status (API 29+) and battery temperature/charge level
 * to warn users during demanding 4K/60 or 120fps video recording sessions.
 */
class ThermalBatteryMonitor(
    private val context: Context,
    private val onStateChanged: (ThermalWarningState?) -> Unit
) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var thermalStatus = 0
    private var batteryPct = 100
    private var batteryTempC = 25f
    private var started = false

    private val thermalListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        PowerManager.OnThermalStatusChangedListener { status ->
            thermalStatus = status
            dispatch()
        }
    } else null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
            }
            val rawTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250)
            batteryTempC = rawTemp / 10f
            dispatch()
        }
    }

    fun start() {
        if (started) return
        started = true
        runCatching {
            val sticky = context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (sticky != null) batteryReceiver.onReceive(context, sticky)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                thermalStatus = powerManager?.currentThermalStatus ?: 0
                (thermalListener as? PowerManager.OnThermalStatusChangedListener)?.let {
                    powerManager?.addThermalStatusListener(it)
                }
            }
        }
        dispatch()
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(batteryReceiver) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                (thermalListener as? PowerManager.OnThermalStatusChangedListener)?.let {
                    powerManager?.removeThermalStatusListener(it)
                }
            }
        }
    }

    private fun dispatch() {
        onStateChanged(evaluateWarning(thermalStatus, batteryPct, batteryTempC))
    }

    companion object {
        fun evaluateWarning(
            thermalStatus: Int,
            batteryPercent: Int,
            batteryTempC: Float
        ): ThermalWarningState? {
            val hotCritical = thermalStatus >= 3 || batteryTempC >= 45f // SEVERE+
            val hotWarm = thermalStatus == 2 || batteryTempC >= 41.5f // MODERATE
            val lowBat = batteryPercent in 1..15
            return when {
                hotCritical -> ThermalWarningState(
                    severity = 2,
                    batteryPercent = batteryPercent,
                    batteryTempC = batteryTempC,
                    message = "Quá nhiệt (${"%.1f".format(batteryTempC)}°C) — nên hạ về 1080p30"
                )
                hotWarm -> ThermalWarningState(
                    severity = 1,
                    batteryPercent = batteryPercent,
                    batteryTempC = batteryTempC,
                    message = "Máy ấm (${"%.1f".format(batteryTempC)}°C) · Pin $batteryPercent%"
                )
                lowBat -> ThermalWarningState(
                    severity = 1,
                    batteryPercent = batteryPercent,
                    batteryTempC = batteryTempC,
                    message = "Pin yếu ($batteryPercent%) khi quay độ phân giải cao"
                )
                else -> null
            }
        }
    }
}
