package com.example.data.model

import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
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
    /** -1.0f .. 1.0f (0 = neutral) */
    val vibrance: Float = 0f,
    /** -1.0f .. 1.0f cool..warm */
    val temperatureBias: Float = 0f,
    /** -1.0f .. 1.0f green..magenta */
    val tintBias: Float = 0f,
    /** 0.0f .. 1.0f */
    val sharpness: Float = 0.16f,
    /** 0.0f .. 1.0f */
    val vignette: Float = 0f,
    /** 0.0f .. 1.0f */
    val filmGrain: Float = 0f,
    /** -1.0f .. 1.0f skin tone warmth bias */
    val skinToneWarmth: Float = 0f,
    /** 0.0f .. 1.0f protection against oversaturating skin tones */
    val skinToneProtection: Float = 0.35f,
    /** 1 (ZSL), 3 (HDR+), or 5 (HDR+ Enhanced / Night) */
    val hdrFrameCount: Int = 3
) {
    val isNeutral: Boolean
        get() = contrast == 0f && shadowLift == 0f && highlightRolloff == 0f &&
            saturation == 0f && vibrance == 0f && temperatureBias == 0f && tintBias == 0f &&
            sharpness == 0f && vignette == 0f && filmGrain == 0f && skinToneWarmth == 0f

    fun clamped(): LibPatcherParams = copy(
        contrast = contrast.coerceIn(-1f, 1f),
        shadowLift = shadowLift.coerceIn(0f, 1f),
        highlightRolloff = highlightRolloff.coerceIn(0f, 1f),
        saturation = saturation.coerceIn(-1f, 1f),
        vibrance = vibrance.coerceIn(-1f, 1f),
        temperatureBias = temperatureBias.coerceIn(-1f, 1f),
        tintBias = tintBias.coerceIn(-1f, 1f),
        sharpness = sharpness.coerceIn(0f, 1f),
        vignette = vignette.coerceIn(0f, 1f),
        filmGrain = filmGrain.coerceIn(0f, 1f),
        skinToneWarmth = skinToneWarmth.coerceIn(-1f, 1f),
        skinToneProtection = skinToneProtection.coerceIn(0f, 1f),
        hdrFrameCount = when {
            hdrFrameCount <= 1 -> 1
            hdrFrameCount <= 3 -> 3
            else -> 5
        }
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("sharpness", sharpness.toDouble())
        put("contrast", contrast.toDouble())
        put("shadowLift", shadowLift.toDouble())
        put("highlightRolloff", highlightRolloff.toDouble())
        put("saturation", saturation.toDouble())
        put("vibrance", vibrance.toDouble())
        put("temperatureBias", temperatureBias.toDouble())
        put("tintBias", tintBias.toDouble())
        put("vignette", vignette.toDouble())
        put("grain", filmGrain.toDouble())
        put("skinToneWarmth", skinToneWarmth.toDouble())
        put("skinToneProtection", skinToneProtection.toDouble())
        put("hdrFrames", hdrFrameCount)
    }

    companion object {
        val NEUTRAL = LibPatcherParams(
            contrast = 0f,
            shadowLift = 0f,
            highlightRolloff = 0f,
            saturation = 0f,
            vibrance = 0f,
            temperatureBias = 0f,
            tintBias = 0f,
            sharpness = 0f,
            vignette = 0f,
            filmGrain = 0f,
            skinToneWarmth = 0f,
            skinToneProtection = 0f,
            hdrFrameCount = 1
        )

        fun fromJson(obj: JSONObject?): LibPatcherParams {
            if (obj == null) return LibPatcherParams()
            val grainVal = if (obj.has("grain")) obj.optDouble("grain", 0.0) else obj.optDouble("filmGrain", 0.0)
            val hdrVal = if (obj.has("hdrFrames")) obj.optInt("hdrFrames", 3) else obj.optInt("hdrFrameCount", 3)
            return LibPatcherParams(
                contrast = obj.optDouble("contrast", 0.0).toFloat(),
                shadowLift = obj.optDouble("shadowLift", 0.0).toFloat(),
                highlightRolloff = obj.optDouble("highlightRolloff", 0.0).toFloat(),
                saturation = obj.optDouble("saturation", 0.0).toFloat(),
                vibrance = obj.optDouble("vibrance", 0.0).toFloat(),
                temperatureBias = obj.optDouble("temperatureBias", 0.0).toFloat(),
                tintBias = obj.optDouble("tintBias", 0.0).toFloat(),
                sharpness = obj.optDouble("sharpness", 0.16).toFloat(),
                vignette = obj.optDouble("vignette", 0.0).toFloat(),
                filmGrain = grainVal.toFloat(),
                skinToneWarmth = obj.optDouble("skinToneWarmth", 0.0).toFloat(),
                skinToneProtection = obj.optDouble("skinToneProtection", 0.35).toFloat(),
                hdrFrameCount = hdrVal
            ).clamped()
        }
    }
}

data class GCamConfigProfile(
    val id: String,
    val name: String,
    val subtitle: String,
    val description: String = "",
    val accentColor: Color,
    val libPatcher: LibPatcherParams,
    val warmTint: Float = 0f,
    val linkedFilterId: String = "original",
    val linkedSoocId: String = "natural",
    val linkedLutId: String = BuiltInLuts.ID_NONE,
    val lutIntensity: Float = 1f,
    val isCustom: Boolean = false
) {
    fun toJsonString(): String = JSONObject().apply {
        put("schemaVersion", 3)
        put("app", "LuminaCam")
        put("id", id)
        put("name", name)
        put("subtitle", subtitle)
        put("description", description)
        put("warmTint", warmTint.toDouble())
        put("linkedFilterId", linkedFilterId)
        put("linkedSoocId", linkedSoocId)
        put("linkedLutId", linkedLutId)
        put("lutIntensity", lutIntensity.coerceIn(0f, 1f).toDouble())
        put("libPatcher", libPatcher.toJson())
    }.toString(2)

    companion object {
        fun fromJsonString(rawJson: String, isCustom: Boolean = true): Result<GCamConfigProfile> = runCatching {
            val obj = JSONObject(rawJson)
            val name = obj.optString("name").trim().ifBlank { "Custom Config" }
            val id = obj.optString("id").trim().ifBlank {
                "custom_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
            }
            val subtitle = obj.optString("subtitle").trim().ifBlank { "JSON Imported" }
            val description = obj.optString("description").trim().ifBlank { subtitle }
            val warmTint = obj.optDouble("warmTint", 0.0).toFloat().coerceIn(-1f, 1f)
            val linkedFilterId = obj.optString("linkedFilterId", "original")
            val linkedSoocId = obj.optString("linkedSoocId", "natural")
            val linkedLutId = obj.optString("linkedLutId", BuiltInLuts.ID_NONE)
                .ifBlank { BuiltInLuts.ID_NONE }
            val lutIntensity = obj.optDouble("lutIntensity", 1.0).toFloat().coerceIn(0f, 1f)
            val accentHex = obj.optString("accentHex").trim()
            val accent = runCatching {
                if (accentHex.startsWith("#")) Color(accentHex.toColorInt()) else Color(0xFFFF9F0A)
            }.getOrDefault(Color(0xFFFF9F0A))
            val params = LibPatcherParams.fromJson(obj.optJSONObject("libPatcher"))
            GCamConfigProfile(
                id = id,
                name = name,
                subtitle = subtitle,
                description = description,
                accentColor = accent,
                libPatcher = params,
                warmTint = warmTint,
                linkedFilterId = linkedFilterId,
                linkedSoocId = linkedSoocId,
                linkedLutId = linkedLutId,
                lutIntensity = lutIntensity,
                isCustom = isCustom
            )
        }
    }
}

object GCamPresets {
    val ALL: List<GCamConfigProfile> = listOf(
        GCamConfigProfile(
            id = "leica_vibrant",
            name = "Leica Vibrant",
            subtitle = "Đỏ sâu, xanh cobalt trong, tương phản trung gian có lực",
            description = "Phù hợp ánh sáng ban ngày ngoài trời, kiến trúc và du lịch cần màu sắc rực rỡ nhưng vẫn giữ da tự nhiên.",
            accentColor = Color(0xFFE02020),
            warmTint = 0.06f,
            linkedFilterId = "vivid_pop",
            linkedSoocId = "vivid",
            libPatcher = LibPatcherParams(0.22f, 0.08f, 0.28f, 0.20f, 0.18f, 0.06f, 0f, 0.28f, 0.14f, 0.04f, skinToneWarmth = 0.05f, skinToneProtection = 0.45f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "leica_authentic",
            name = "Leica Authentic",
            subtitle = "Bóng sâu cổ điển, highlight trung tính ấm, vignette ống kính M",
            description = "Phù hợp ánh sáng gắt, nắng chiều hoặc ảnh đời thường cần chiều sâu bóng đổ và nét quang học cổ điển.",
            accentColor = Color(0xFFD4AF37),
            warmTint = 0.04f,
            linkedFilterId = "classic_chrome",
            linkedSoocId = "muted",
            linkedLutId = "cinema_teal_orange",
            lutIntensity = 0.35f,
            libPatcher = LibPatcherParams(0.30f, 0.03f, 0.40f, -0.10f, 0.04f, 0.04f, 0f, 0.20f, 0.36f, 0.10f, skinToneWarmth = 0.02f, skinToneProtection = 0.4f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "ricoh_gr_positive",
            name = "Ricoh GR Positive",
            subtitle = "Đường phố Nhật Bản, xanh rêu/vàng ấm, vùng tối dứt khoát",
            description = "Phù hợp chụp street, quán cà phê, bảng hiệu đô thị trong ánh sáng nắng xiên hoặc râm mát.",
            accentColor = Color(0xFFE5A45C),
            warmTint = 0.10f,
            linkedFilterId = "warm_film",
            linkedSoocId = "slide",
            linkedLutId = "film_2383",
            lutIntensity = 0.45f,
            libPatcher = LibPatcherParams(0.26f, 0.10f, 0.32f, 0.08f, 0.12f, 0.10f, -0.02f, 0.32f, 0.22f, 0.18f, skinToneWarmth = 0.04f, skinToneProtection = 0.35f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "hasselblad_natural",
            name = "Hasselblad Natural",
            subtitle = "Trung thực tuyệt đối, chuyển sắc mượt, màu da chuẩn",
            description = "Phù hợp chụp sản phẩm, chân dung ánh sáng tự nhiên và phong cảnh cần dải động rộng chuẩn xác.",
            accentColor = Color(0xFFF5B041),
            warmTint = 0.0f,
            linkedFilterId = "original",
            linkedSoocId = "natural",
            libPatcher = LibPatcherParams(0.06f, 0.16f, 0.44f, -0.02f, 0.06f, 0f, 0f, 0.16f, 0.06f, 0f, skinToneWarmth = 0.0f, skinToneProtection = 0.6f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "fuji_classic_chrome",
            name = "Fuji Classic Chrome",
            subtitle = "Phóng sự, xanh lá/cyan dịu lạnh, highlight vàng ấm nhẹ",
            description = "Phù hợp ảnh ký sự, du lịch và ngày nhiều mây với độ bão hòa thấp tinh tế và da trung tính.",
            accentColor = Color(0xFF66A5AD),
            warmTint = -0.02f,
            linkedFilterId = "classic_chrome",
            linkedSoocId = "cool_muted",
            libPatcher = LibPatcherParams(0.18f, 0.12f, 0.38f, -0.14f, 0.08f, -0.02f, -0.04f, 0.22f, 0.16f, 0.14f, skinToneWarmth = 0.0f, skinToneProtection = 0.45f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "fuji_classic_neg",
            name = "Fuji Classic Neg",
            subtitle = "Phim hoài niệm, shadow ngả teal lạnh, highlight kem ấm, đỏ nổi",
            description = "Phù hợp ánh sáng chiều vàng hoặc bóng râm đô thị cần chất phim negative tương phản sâu.",
            accentColor = Color(0xFFC85A48),
            warmTint = 0.05f,
            linkedFilterId = "warm_film",
            linkedSoocId = "neg_dense",
            linkedLutId = "film_2383",
            lutIntensity = 0.55f,
            libPatcher = LibPatcherParams(0.24f, 0.14f, 0.42f, -0.06f, 0.14f, 0.05f, 0.03f, 0.20f, 0.20f, 0.22f, skinToneWarmth = 0.05f, skinToneProtection = 0.4f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "vivo_zeiss_crisp",
            name = "Vivo Zeiss Crisp",
            subtitle = "Trong trẻo ban ngày, bầu trời xanh sạch, nét quang học mịn",
            description = "Phù hợp phong cảnh ban ngày, bầu trời xanh và kiến trúc cần độ trong trẻo, không viền nét halo.",
            accentColor = Color(0xFF4BA3FF),
            warmTint = -0.04f,
            linkedFilterId = "classic_chrome",
            linkedSoocId = "hdr_scape",
            libPatcher = LibPatcherParams(0.16f, 0.10f, 0.34f, 0.08f, 0.16f, -0.04f, 0f, 0.42f, 0.08f, 0f, skinToneWarmth = 0.0f, skinToneProtection = 0.45f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "kodak_portra_400",
            name = "Kodak Portra 400",
            subtitle = "Chân dung ngược sáng/nắng chiều, da mịn ấm, tương phản thấp êm",
            description = "Phù hợp chụp chân dung người, ngược sáng hoàng hôn hoặc trong nhà ánh sáng cửa sổ.",
            accentColor = Color(0xFFE8B87D),
            warmTint = 0.09f,
            linkedFilterId = "warm_film",
            linkedSoocId = "portrait",
            linkedLutId = "warm_vintage",
            lutIntensity = 0.40f,
            libPatcher = LibPatcherParams(-0.04f, 0.22f, 0.50f, -0.04f, 0.10f, 0.09f, 0.02f, 0.14f, 0.08f, 0.12f, skinToneWarmth = 0.16f, skinToneProtection = 0.72f, hdrFrameCount = 3)
        ),
        GCamConfigProfile(
            id = "night_sight_clean",
            name = "Night Sight Clean",
            subtitle = "Gộp 5 khung, sharpness vừa phải, kìm đèn đường và neon",
            description = "Phù hợp chụp đêm cầm tay, phố neon và nguồn sáng mạnh cần sạch nhiễu và giữ chi tiết vùng tối.",
            accentColor = Color(0xFF7B8CFF),
            warmTint = -0.04f,
            linkedFilterId = "original",
            linkedSoocId = "natural",
            libPatcher = LibPatcherParams(0.10f, 0.34f, 0.56f, 0.06f, 0.10f, -0.04f, 0f, 0.22f, 0.05f, 0.06f, skinToneWarmth = 0.0f, skinToneProtection = 0.5f, hdrFrameCount = 5)
        ),
        GCamConfigProfile(
            id = "leica_monochrom",
            name = "Leica Monochrom",
            subtitle = "Đen trắng silver-gelatin, ưu tiên sáng đỏ/vàng cho da, grain mịn",
            description = "Phù hợp ảnh tối giản, kiến trúc hình khối, chân dung tâm trạng và ánh sáng tương phản mạnh.",
            accentColor = Color(0xFFC8CCD6),
            warmTint = 0.02f,
            linkedFilterId = "noir",
            linkedSoocId = "neg_dense",
            libPatcher = LibPatcherParams(0.34f, 0.08f, 0.38f, -1.0f, 0f, 0f, 0f, 0.26f, 0.28f, 0.24f, skinToneWarmth = 0.0f, skinToneProtection = 0.0f, hdrFrameCount = 3)
        )
    )

    const val STOCK_ID = "stock_original"

    val STOCK_ORIGINAL = GCamConfigProfile(
        id = STOCK_ID,
        name = "Gốc (Chưa chỉnh)",
        subtitle = "Trung tính 0% — không áp màu, không sharpen/grain/vignette",
        description = "Chế độ nguyên bản như chưa can thiệp preset hay Lib Patcher.",
        accentColor = Color(0xFFB0B5BD),
        warmTint = 0f,
        linkedFilterId = "original",
        linkedSoocId = "natural",
        linkedLutId = BuiltInLuts.ID_NONE,
        lutIntensity = 1f,
        libPatcher = LibPatcherParams.NEUTRAL
    )

    fun findById(
        id: String,
        customProfiles: List<GCamConfigProfile> = emptyList(),
        builtInOverrides: List<GCamConfigProfile> = ALL
    ): GCamConfigProfile {
        if (id == STOCK_ID) return STOCK_ORIGINAL
        return (builtInOverrides + customProfiles).firstOrNull { it.id == id }
            ?: builtInOverrides.firstOrNull()
            ?: ALL.first()
    }
}
