package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SlateMetadata(
    val reel: String = "A001",
    val scene: String = "01",
    val take: Int = 1,
    val cameraId: String = "A"
) {
    fun displayTag(): String {
        val cleanReel = sanitizeToken(reel, "A001")
        val cleanScene = sanitizeToken(scene, "01")
        val cleanCam = sanitizeToken(cameraId, "A").take(1)
        val takeStr = String.format(Locale.US, "%02d", take.coerceIn(1, 999))
        return "${cleanReel}_S${cleanScene}_T${takeStr}_$cleanCam"
    }

    fun buildVideoFileName(
        now: Date = Date(),
        template: String = DEFAULT_TEMPLATE
    ): String {
        val cleanReel = sanitizeToken(reel, "A001")
        val cleanScene = sanitizeToken(scene, "01")
        val cleanCam = sanitizeToken(cameraId, "A").take(2)
        val takeStr = String.format(Locale.US, "%02d", take.coerceIn(1, 999))
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now)
        val rawTemplate = template.trim().ifBlank { DEFAULT_TEMPLATE }
        val expanded = rawTemplate
            .replace("{REEL}", cleanReel, ignoreCase = true)
            .replace("{SCENE}", cleanScene, ignoreCase = true)
            .replace("{TAKE}", takeStr, ignoreCase = true)
            .replace("{CAM}", cleanCam, ignoreCase = true)
            .replace("{DATE}", stamp, ignoreCase = true)
        val safeName = expanded
            .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(72)
            .ifBlank { "${cleanReel}_S${cleanScene}_T${takeStr}_$stamp" }
        return if (safeName.endsWith(".mp4", ignoreCase = true)) safeName else "$safeName.mp4"
    }

    fun incrementedTake(): SlateMetadata = copy(take = (take + 1).coerceAtMost(999))

    private fun sanitizeToken(raw: String, fallback: String): String {
        val cleaned = raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
        return cleaned.ifBlank { fallback }
    }

    companion object {
        const val DEFAULT_TEMPLATE = "{REEL}_S{SCENE}_T{TAKE}_{DATE}"
        val PRESET_TEMPLATES = listOf(
            "{REEL}_S{SCENE}_T{TAKE}_{DATE}",
            "{CAM}_{REEL}_S{SCENE}_T{TAKE}_{DATE}",
            "SCENE{SCENE}_TAKE{TAKE}_{DATE}"
        )
    }
}
