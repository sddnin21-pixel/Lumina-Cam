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

    fun buildVideoFileName(now: Date = Date()): String {
        val cleanReel = sanitizeToken(reel, "A001")
        val cleanScene = sanitizeToken(scene, "01")
        val takeStr = String.format(Locale.US, "%02d", take.coerceIn(1, 999))
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now)
        return "${cleanReel}_S${cleanScene}_T${takeStr}_$stamp.mp4"
    }

    fun incrementedTake(): SlateMetadata = copy(take = (take + 1).coerceAtMost(999))

    private fun sanitizeToken(raw: String, fallback: String): String {
        val cleaned = raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
        return cleaned.ifBlank { fallback }
    }
}
