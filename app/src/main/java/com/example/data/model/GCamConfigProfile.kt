package com.example.data.model

import androidx.compose.ui.graphics.Color
import org.json.JSONObject

data class LibPatcherParams(
    /** -1.0f .. 1.0f (0 = neutral) */
    val contrast: Float = 0f,
    /** 0.0f .. 1.0f (0 = neutral) */
    val shadowLift: Float = 0f,
    /** 0.0f .. 1.0f (0 = neutral) */
    val highlightRolloff: Float = 0f,
    /** -1.0f .. 1.0f (0 = neutral) */
    val saturation: Float = 0f,
    /** 0.0f .. 1.0f */
    val sharpness: Float = 0.15f,
    /** 0.0f .. 1.0f */
    val vignette: Float = 0f,
    /** 0.0f .. 1.0f */
    val filmGrain: Float = 0f,
    /** 1 (ZSL), 3 (HDR+), or 5 (HDR+ Enhanced / Night) */
    val hdrFrameCount: Int = 3
) {
    fun clamped(): LibPatcherParams = copy(
        contrast = contrast.coerceIn(-1f, 1f),
        shadowLift = shadowLift.coerceIn(0f, 1f),
        highlightRolloff = highlightRolloff.coerceIn(0f, 1f),
        saturation = saturation.coerceIn(-1f, 1f),
        sharpness = sharpness.coerceIn(0f, 1f),
        vignette = vignette.coerceIn(0f, 1f),
        filmGrain = filmGrain.coerceIn(0f, 1f),
        hdrFrameCount = when {
            hdrFrameCount <= 1 -> 1
            hdrFrameCount <= 3 -> 3
            else -> 5
        }
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("contrast", contrast.toDouble())
        put("shadowLift", shadowLift.toDouble())
        put("highlightRolloff", highlightRolloff.toDouble())
        put("saturation", saturation.toDouble())
        put("sharpness", sharpness.toDouble())
        put("vignette", vignette.toDouble())
        put("filmGrain", filmGrain.toDouble())
        put("hdrFrameCount", hdrFrameCount)
    }

    companion object {
        fun fromJson(obj: JSONObject?): LibPatcherParams {
            if (obj == null) return LibPatcherParams()
            return LibPatcherParams(
                contrast = obj.optDouble("contrast", 0.0).toFloat(),
                shadowLift = obj.optDouble("shadowLift", 0.0).toFloat(),
                highlightRolloff = obj.optDouble("highlightRolloff", 0.0).toFloat(),
                saturation = obj.optDouble("saturation", 0.0).toFloat(),
                sharpness = obj.optDouble("sharpness", 0.15).toFloat(),
                vignette = obj.optDouble("vignette", 0.0).toFloat(),
                filmGrain = obj.optDouble("filmGrain", 0.0).toFloat(),
                hdrFrameCount = obj.optInt("hdrFrameCount", 3)
            ).clamped()
        }
    }
}

data class GCamConfigProfile(
    val id: String,
    val name: String,
    val subtitle: String,
    val accentColor: Color,
    val libPatcher: LibPatcherParams,
    val warmTint: Float = 0f, // -1 cool .. +1 warm
    val linkedFilterId: String = "original",
    val isCustom: Boolean = false
) {
    fun toJsonString(): String = JSONObject().apply {
        put("schemaVersion", 1)
        put("app", "LuminaCam")
        put("id", id)
        put("name", name)
        put("subtitle", subtitle)
        put("warmTint", warmTint.toDouble())
        put("linkedFilterId", linkedFilterId)
        put("libPatcher", libPatcher.toJson())
    }.toString(2)

    companion object {
        fun fromJsonString(rawJson: String): Result<GCamConfigProfile> = runCatching {
            val obj = JSONObject(rawJson)
            val name = obj.optString("name").trim().ifBlank { "Custom Config" }
            val id = obj.optString("id").trim().ifBlank {
                "custom_${System.currentTimeMillis()}"
            }
            val subtitle = obj.optString("subtitle").trim().ifBlank { "JSON Imported" }
            val warmTint = obj.optDouble("warmTint", 0.0).toFloat().coerceIn(-1f, 1f)
            val linkedFilterId = obj.optString("linkedFilterId", "original")
            val params = LibPatcherParams.fromJson(obj.optJSONObject("libPatcher"))
            GCamConfigProfile(
                id = id,
                name = name,
                subtitle = subtitle,
                accentColor = Color(0xFFFF9F0A),
                libPatcher = params,
                warmTint = warmTint,
                linkedFilterId = linkedFilterId,
                isCustom = true
            )
        }
    }
}

object GCamPresets {
    val ALL: List<GCamConfigProfile> = listOf(
        GCamConfigProfile(
            id = "leica_vibrant",
            name = "Leica Vibrant",
            subtitle = "Sắc màu sống động, tương phản trong",
            accentColor = Color(0xFFE02020),
            warmTint = 0.08f,
            linkedFilterId = "vivid_pop",
            libPatcher = LibPatcherParams(
                contrast = 0.22f,
                shadowLift = 0.06f,
                highlightRolloff = 0.22f,
                saturation = 0.24f,
                sharpness = 0.30f,
                vignette = 0.14f,
                filmGrain = 0.05f,
                hdrFrameCount = 3
            )
        ),
        GCamConfigProfile(
            id = "leica_authentic",
            name = "Leica Authentic",
            subtitle = "Bóng sâu cổ điển, viền tối nhẹ",
            accentColor = Color(0xFFD4AF37),
            warmTint = 0.04f,
            linkedFilterId = "classic_chrome",
            libPatcher = LibPatcherParams(
                contrast = 0.34f,
                shadowLift = 0.0f,
                highlightRolloff = 0.35f,
                saturation = -0.10f,
                sharpness = 0.22f,
                vignette = 0.38f,
                filmGrain = 0.12f,
                hdrFrameCount = 3
            )
        ),
        GCamConfigProfile(
            id = "ricoh_gr_positive",
            name = "Ricoh GR Positive",
            subtitle = "Tông phim đường phố, hạt mịn ấm",
            accentColor = Color(0xFFE5A45C),
            warmTint = 0.12f,
            linkedFilterId = "warm_film",
            libPatcher = LibPatcherParams(
                contrast = 0.28f,
                shadowLift = 0.12f,
                highlightRolloff = 0.28f,
                saturation = 0.10f,
                sharpness = 0.36f,
                vignette = 0.24f,
                filmGrain = 0.22f,
                hdrFrameCount = 3
            )
        ),
        GCamConfigProfile(
            id = "hasselblad_natural",
            name = "Hasselblad Natural",
            subtitle = "Dải tương phản rộng, màu trung thực",
            accentColor = Color(0xFFF5B041),
            warmTint = 0.0f,
            linkedFilterId = "original",
            libPatcher = LibPatcherParams(
                contrast = 0.06f,
                shadowLift = 0.18f,
                highlightRolloff = 0.42f,
                saturation = -0.02f,
                sharpness = 0.18f,
                vignette = 0.06f,
                filmGrain = 0.0f,
                hdrFrameCount = 3
            )
        ),
        GCamConfigProfile(
            id = "vivo_zeiss_crisp",
            name = "Vivo Zeiss Crisp",
            subtitle = "Sắc nét tinh tế, tách khối nổi bật",
            accentColor = Color(0xFF4BA3FF),
            warmTint = -0.06f,
            linkedFilterId = "classic_chrome",
            libPatcher = LibPatcherParams(
                contrast = 0.16f,
                shadowLift = 0.08f,
                highlightRolloff = 0.30f,
                saturation = 0.08f,
                sharpness = 0.55f,
                vignette = 0.08f,
                filmGrain = 0.0f,
                hdrFrameCount = 3
            )
        ),
        GCamConfigProfile(
            id = "night_sight_max",
            name = "Night Sight Max",
            subtitle = "Gộp 5 khung, kéo sáng bóng tối",
            accentColor = Color(0xFF7B8CFF),
            warmTint = -0.04f,
            linkedFilterId = "original",
            libPatcher = LibPatcherParams(
                contrast = 0.10f,
                shadowLift = 0.36f,
                highlightRolloff = 0.48f,
                saturation = 0.12f,
                sharpness = 0.28f,
                vignette = 0.05f,
                filmGrain = 0.08f,
                hdrFrameCount = 5
            )
        )
    )

    fun findById(id: String, customProfiles: List<GCamConfigProfile> = emptyList()): GCamConfigProfile =
        (ALL + customProfiles).firstOrNull { it.id == id } ?: ALL.first()
}
