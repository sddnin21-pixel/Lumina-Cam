package com.example.camera

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.example.data.model.AudioDeviceInfoUi

/**
 * Enumerates available audio input devices (built-in, wired headset, Bluetooth, USB mic)
 * without requiring extra permissions.
 */
object AudioDeviceHelper {
    fun listInputDevices(context: Context): List<AudioDeviceInfoUi> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        val raw = runCatching { am.getDevices(AudioManager.GET_DEVICES_INPUTS) }.getOrDefault(emptyArray())
        val mapped = raw.mapNotNull { info ->
            val label = when (info.type) {
                AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Mic tích hợp"
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Tai nghe có dây"
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Mic Bluetooth"
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "Mic USB ngoài"
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
                    "Tai nghe BLE"
                } else null
            } ?: return@mapNotNull null
            val product = info.productName?.toString()?.trim()?.takeIf { it.isNotBlank() }
            val isExt = info.type != AudioDeviceInfo.TYPE_BUILTIN_MIC
            AudioDeviceInfoUi(
                id = info.id,
                label = if (isExt && product != null) "$label ($product)" else label,
                isExternal = isExt
            )
        }.distinctBy { it.id }
        return listOf(AudioDeviceInfoUi(-1, "Tự động", false)) + mapped
    }
}
