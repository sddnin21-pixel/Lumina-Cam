package com.example.data.model

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

enum class SoocCategory(val label: String) {
    ALL("ALL"),
    FILM("FILM"),
    PORTRAIT("PORTRAIT"),
    LANDSCAPE("LANDSCAPE"),
    STREET("STREET")
}

enum class HslChannel(val code: String, val label: String, val centerHueDeg: Float, val dotColor: Color) {
    RED("RED", "Đỏ", 0f, Color(0xFFFF453A)),
    ORG("ORG", "Cam", 30f, Color(0xFFFF9F0A)),
    YLW("YLW", "Vàng", 60f, Color(0xFFFFD60A)),
    GRN("GRN", "Lục", 120f, Color(0xFF30D158)),
    AQU("AQU", "Ngọc", 180f, Color(0xFF64D2FF)),
    BLU("BLU", "Xanh dương", 225f, Color(0xFF0A84FF)),
    PUR("PUR", "Tím", 275f, Color(0xFFBF5AF2)),
    MAG("MAG", "Hồng tím", 325f, Color(0xFFFF375F))
}

data class HslAdjustment(
    /** -1..1 mapped to roughly -30°..+30° */
    val hue: Float = 0f,
    /** -1..1 */
    val saturation: Float = 0f,
    /** -1..1 */
    val luminance: Float = 0f
) {
    fun clamped(): HslAdjustment = HslAdjustment(
        hue = hue.coerceIn(-1f, 1f),
        saturation = saturation.coerceIn(-1f, 1f),
        luminance = luminance.coerceIn(-1f, 1f)
    )

    val isNeutral: Boolean
        get() = hue == 0f && saturation == 0f && luminance == 0f
}

enum class WatermarkFrameMode(val label: String) {
    OFF("Tắt"),
    WHITE("Viền trắng"),
    MATTE_BLACK("Đen nhám"),
    SHOT_BY_LUMINA("Shot by Lumina"),
    QUSIN("Qusin 💫")
}

enum class CropOption(val label: String, val ratio: Float?) {
    ORIGINAL("Gốc", null),
    R_1_1("1:1", 1f),
    R_4_3("4:3", 4f / 3f),
    R_3_2("3:2", 3f / 2f),
    R_16_9("16:9", 16f / 9f),
    R_9_16("9:16", 9f / 16f)
}

data class SoocParams(
    // Tone tab (-1..1)
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    // HSL 8 channels
    val hsl: List<HslAdjustment> = List(HslChannel.entries.size) { HslAdjustment() },
    // FX tab (0..1)
    val grain: Float = 0f,
    val mist: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    // Detail tab (0..1)
    val sharpness: Float = 0.14f,
    val microContrast: Float = 0f,
    val noiseReduction: Float = 0f,
    // Color temp/tint & vibrance (-1..1)
    val vibrance: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    // Crop & Frame
    val crop: CropOption = CropOption.ORIGINAL,
    val frameMode: WatermarkFrameMode = WatermarkFrameMode.OFF
) {
    fun clamped(): SoocParams = copy(
        exposure = exposure.coerceIn(-1f, 1f),
        contrast = contrast.coerceIn(-1f, 1f),
        highlights = highlights.coerceIn(-1f, 1f),
        shadows = shadows.coerceIn(-1f, 1f),
        whites = whites.coerceIn(-1f, 1f),
        blacks = blacks.coerceIn(-1f, 1f),
        hsl = if (hsl.size == HslChannel.entries.size) {
            hsl.map { it.clamped() }
        } else {
            List(HslChannel.entries.size) { idx -> hsl.getOrNull(idx)?.clamped() ?: HslAdjustment() }
        },
        grain = grain.coerceIn(0f, 1f),
        mist = mist.coerceIn(0f, 1f),
        fade = fade.coerceIn(0f, 1f),
        vignette = vignette.coerceIn(0f, 1f),
        sharpness = sharpness.coerceIn(0f, 1f),
        microContrast = microContrast.coerceIn(0f, 1f),
        noiseReduction = noiseReduction.coerceIn(0f, 1f),
        vibrance = vibrance.coerceIn(-1f, 1f),
        temperature = temperature.coerceIn(-1f, 1f),
        tint = tint.coerceIn(-1f, 1f)
    )

    fun withChannel(channel: HslChannel, adj: HslAdjustment): SoocParams {
        val next = hsl.toMutableList()
        if (next.size < HslChannel.entries.size) {
            while (next.size < HslChannel.entries.size) next.add(HslAdjustment())
        }
        next[channel.ordinal] = adj.clamped()
        return copy(hsl = next)
    }

    fun resetChannel(channel: HslChannel): SoocParams = withChannel(channel, HslAdjustment())

    fun resetAllHsl(): SoocParams = copy(hsl = List(HslChannel.entries.size) { HslAdjustment() })

    fun scaledBy(intensity: Float): SoocParams {
        val k = intensity.coerceIn(0f, 1f)
        return copy(
            exposure = exposure * k,
            contrast = contrast * k,
            highlights = highlights * k,
            shadows = shadows * k,
            whites = whites * k,
            blacks = blacks * k,
            hsl = hsl.map { HslAdjustment(it.hue * k, it.saturation * k, it.luminance * k) },
            grain = grain * k,
            mist = mist * k,
            fade = fade * k,
            vignette = vignette * k,
            sharpness = sharpness * k,
            microContrast = microContrast * k,
            noiseReduction = noiseReduction * k,
            vibrance = vibrance * k,
            temperature = temperature * k,
            tint = tint * k
        )
    }

    fun toFlatHslHueArray(): FloatArray = FloatArray(8) { hsl.getOrNull(it)?.hue ?: 0f }
    fun toFlatHslSatArray(): FloatArray = FloatArray(8) { hsl.getOrNull(it)?.saturation ?: 0f }
    fun toFlatHslLumArray(): FloatArray = FloatArray(8) { hsl.getOrNull(it)?.luminance ?: 0f }

    fun toJson(): JSONObject = JSONObject().apply {
        put("exposure", exposure.toDouble())
        put("contrast", contrast.toDouble())
        put("highlights", highlights.toDouble())
        put("shadows", shadows.toDouble())
        put("whites", whites.toDouble())
        put("blacks", blacks.toDouble())
        put("grain", grain.toDouble())
        put("mist", mist.toDouble())
        put("fade", fade.toDouble())
        put("vignette", vignette.toDouble())
        put("sharpness", sharpness.toDouble())
        put("microContrast", microContrast.toDouble())
        put("noiseReduction", noiseReduction.toDouble())
        put("vibrance", vibrance.toDouble())
        put("temperature", temperature.toDouble())
        put("tint", tint.toDouble())
        put("crop", crop.name)
        put("frameMode", frameMode.name)
        val arr = JSONArray()
        hsl.forEach { adj ->
            arr.put(
                JSONObject().apply {
                    put("h", adj.hue.toDouble())
                    put("s", adj.saturation.toDouble())
                    put("l", adj.luminance.toDouble())
                }
            )
        }
        put("hsl", arr)
    }

    val isColorNeutral: Boolean
        get() = exposure == 0f && contrast == 0f && highlights == 0f && shadows == 0f &&
            whites == 0f && blacks == 0f && grain == 0f && mist == 0f && fade == 0f &&
            vignette == 0f && sharpness == 0f && microContrast == 0f && noiseReduction == 0f &&
            vibrance == 0f && temperature == 0f && tint == 0f && hsl.all { it.isNeutral }

    companion object {
        val NEUTRAL = SoocParams(sharpness = 0f)

        fun fromJson(obj: JSONObject?): SoocParams {
            if (obj == null) return SoocParams()
            val hslArr = obj.optJSONArray("hsl")
            val hslList = List(HslChannel.entries.size) { idx ->
                val item = hslArr?.optJSONObject(idx)
                if (item != null) {
                    HslAdjustment(
                        hue = item.optDouble("h", 0.0).toFloat(),
                        saturation = item.optDouble("s", 0.0).toFloat(),
                        luminance = item.optDouble("l", 0.0).toFloat()
                    )
                } else HslAdjustment()
            }
            return SoocParams(
                exposure = obj.optDouble("exposure", 0.0).toFloat(),
                contrast = obj.optDouble("contrast", 0.0).toFloat(),
                highlights = obj.optDouble("highlights", 0.0).toFloat(),
                shadows = obj.optDouble("shadows", 0.0).toFloat(),
                whites = obj.optDouble("whites", 0.0).toFloat(),
                blacks = obj.optDouble("blacks", 0.0).toFloat(),
                hsl = hslList,
                grain = obj.optDouble("grain", 0.0).toFloat(),
                mist = obj.optDouble("mist", 0.0).toFloat(),
                fade = obj.optDouble("fade", 0.0).toFloat(),
                vignette = obj.optDouble("vignette", 0.0).toFloat(),
                sharpness = obj.optDouble("sharpness", 0.14).toFloat(),
                microContrast = obj.optDouble("microContrast", 0.0).toFloat(),
                noiseReduction = obj.optDouble("noiseReduction", 0.0).toFloat(),
                vibrance = obj.optDouble("vibrance", 0.0).toFloat(),
                temperature = obj.optDouble("temperature", 0.0).toFloat(),
                tint = obj.optDouble("tint", 0.0).toFloat(),
                crop = runCatching { CropOption.valueOf(obj.optString("crop")) }.getOrDefault(CropOption.ORIGINAL),
                frameMode = runCatching { WatermarkFrameMode.valueOf(obj.optString("frameMode")) }.getOrDefault(WatermarkFrameMode.OFF)
            ).clamped()
        }
    }
}

data class SoocPreset(
    val id: String,
    val name: String,
    val shortCode: String,
    val category: SoocCategory,
    val canisterColor: Color,
    val canisterLabelColor: Color = Color(0xFF111113),
    val description: String,
    val params: SoocParams,
    val linkedGcamId: String = "hasselblad_natural",
    val isCustom: Boolean = false
) {
    fun toJsonString(): String = JSONObject().apply {
        put("schemaVersion", 1)
        put("type", "sooc_recipe")
        put("id", id)
        put("name", name)
        put("shortCode", shortCode)
        put("category", category.name)
        put("description", description)
        put("linkedGcamId", linkedGcamId)
        put("params", params.toJson())
    }.toString(2)

    companion object {
        fun fromJsonString(raw: String): Result<SoocPreset> = runCatching {
            val obj = JSONObject(raw)
            val name = obj.optString("name").trim().ifBlank { "Custom Recipe" }
            val id = obj.optString("id").trim().ifBlank {
                "recipe_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
            }
            val shortCode = obj.optString("shortCode").trim().ifBlank { name.take(4).uppercase() }
            val cat = runCatching { SoocCategory.valueOf(obj.optString("category")) }.getOrDefault(SoocCategory.FILM)
            SoocPreset(
                id = id,
                name = name,
                shortCode = shortCode,
                category = cat,
                canisterColor = Color(0xFFFF9F0A),
                description = obj.optString("description").ifBlank { "Công thức SOOC tùy chỉnh" },
                params = SoocParams.fromJson(obj.optJSONObject("params")),
                linkedGcamId = obj.optString("linkedGcamId", "hasselblad_natural"),
                isCustom = true
            )
        }
    }
}

object SoocPresets {
    private fun hslMap(vararg entries: Pair<HslChannel, HslAdjustment>): List<HslAdjustment> {
        val list = MutableList(HslChannel.entries.size) { HslAdjustment() }
        entries.forEach { (ch, adj) -> list[ch.ordinal] = adj }
        return list
    }

    val ALL: List<SoocPreset> = listOf(
        SoocPreset(
            id = "natural",
            name = "NATURAL",
            shortCode = "NAT",
            category = SoocCategory.PORTRAIT,
            canisterColor = Color(0xFFF2F2F7),
            description = "Màu gốc cân bằng, trung thực nhất cho mọi bối cảnh.",
            linkedGcamId = "hasselblad_natural",
            params = SoocParams(sharpness = 0.14f, highlights = -0.10f, shadows = 0.10f, vibrance = 0.05f)
        ),
        SoocPreset(
            id = "muted",
            name = "MUTED",
            shortCode = "MTD",
            category = SoocCategory.STREET,
            canisterColor = Color(0xFF8E8E93),
            canisterLabelColor = Color.White,
            description = "Bão hòa thấp, trầm lắng kiểu máy ảnh rangefinder.",
            linkedGcamId = "leica_authentic",
            params = SoocParams(
                contrast = 0.18f, highlights = -0.18f, shadows = -0.05f, fade = 0.10f,
                vignette = 0.24f, grain = 0.10f, vibrance = -0.18f,
                hsl = hslMap(HslChannel.GRN to HslAdjustment(-0.08f, -0.30f, -0.06f))
            )
        ),
        SoocPreset(
            id = "portrait",
            name = "PORTRAIT",
            shortCode = "PRT",
            category = SoocCategory.PORTRAIT,
            canisterColor = Color(0xFFE8B87D),
            description = "Tôn da mịn ấm, highlight dịu nhẹ cho chân dung.",
            linkedGcamId = "kodak_portra_400",
            params = SoocParams(
                contrast = -0.08f, highlights = -0.26f, shadows = 0.20f,
                temperature = 0.10f, tint = 0.04f, mist = 0.10f, grain = 0.08f, sharpness = 0.12f,
                hsl = hslMap(
                    HslChannel.ORG to HslAdjustment(0.02f, -0.08f, 0.14f),
                    HslChannel.RED to HslAdjustment(0.04f, -0.10f, 0.06f)
                )
            )
        ),
        SoocPreset(
            id = "vivid",
            name = "VIVID",
            shortCode = "VVD",
            category = SoocCategory.LANDSCAPE,
            canisterColor = Color(0xFFE02020),
            canisterLabelColor = Color.White,
            description = "Màu sâu, xanh dương & đỏ sống động, bảo vệ màu da.",
            linkedGcamId = "leica_vibrant",
            params = SoocParams(
                contrast = 0.22f, highlights = -0.14f, shadows = 0.08f, vibrance = 0.28f,
                microContrast = 0.22f, sharpness = 0.26f,
                hsl = hslMap(
                    HslChannel.BLU to HslAdjustment(0f, 0.26f, -0.08f),
                    HslChannel.RED to HslAdjustment(0f, 0.20f, -0.04f)
                )
            )
        ),
        SoocPreset(
            id = "hdr_scape",
            name = "HDR SCAPE",
            shortCode = "HDR",
            category = SoocCategory.LANDSCAPE,
            canisterColor = Color(0xFF4BA3FF),
            canisterLabelColor = Color.White,
            description = "Dải động rộng, kéo chi tiết trời và bóng cho phong cảnh.",
            linkedGcamId = "vivo_zeiss_crisp",
            params = SoocParams(
                highlights = -0.40f, shadows = 0.34f, microContrast = 0.32f,
                sharpness = 0.34f, vibrance = 0.18f,
                hsl = hslMap(
                    HslChannel.BLU to HslAdjustment(0f, 0.18f, -0.12f),
                    HslChannel.GRN to HslAdjustment(0.04f, 0.14f, 0.04f)
                )
            )
        ),
        SoocPreset(
            id = "cool_muted",
            name = "COOL MUTED",
            shortCode = "CLM",
            category = SoocCategory.STREET,
            canisterColor = Color(0xFF66A5AD),
            canisterLabelColor = Color.White,
            description = "Xanh lạnh dịu kiểu phóng sự Classic Chrome.",
            linkedGcamId = "fuji_classic_chrome",
            params = SoocParams(
                contrast = 0.14f, highlights = -0.20f, temperature = -0.12f,
                tint = -0.04f, vibrance = -0.14f, fade = 0.08f, grain = 0.14f,
                hsl = hslMap(
                    HslChannel.AQU to HslAdjustment(-0.08f, -0.16f, -0.04f),
                    HslChannel.GRN to HslAdjustment(0.10f, -0.28f, -0.10f)
                )
            )
        ),
        SoocPreset(
            id = "slide",
            name = "SLIDE",
            shortCode = "SLD",
            category = SoocCategory.FILM,
            canisterColor = Color(0xFFF5B041),
            description = "Phim dương bản dứt khoát, màu ấm trong kiểu Ricoh GR.",
            linkedGcamId = "ricoh_gr_positive",
            params = SoocParams(
                contrast = 0.28f, blacks = -0.14f, highlights = -0.16f,
                temperature = 0.10f, vibrance = 0.20f, grain = 0.16f, vignette = 0.20f,
                hsl = hslMap(
                    HslChannel.YLW to HslAdjustment(-0.06f, 0.14f, 0.04f),
                    HslChannel.GRN to HslAdjustment(-0.10f, -0.10f, -0.10f)
                )
            )
        ),
        SoocPreset(
            id = "slide_faded",
            name = "SLIDE FADED",
            shortCode = "SFD",
            category = SoocCategory.FILM,
            canisterColor = Color(0xFFD9C5A0),
            description = "Phim dương bản phai nhẹ, shadow mở, hoài niệm nắng chiều.",
            linkedGcamId = "kodak_portra_400",
            params = SoocParams(
                contrast = 0.06f, fade = 0.26f, highlights = -0.24f, shadows = 0.18f,
                temperature = 0.14f, grain = 0.20f, vignette = 0.16f
            )
        ),
        SoocPreset(
            id = "slide_mist",
            name = "SLIDE MIST",
            shortCode = "SMT",
            category = SoocCategory.FILM,
            canisterColor = Color(0xFFE5D4C0),
            description = "Hiệu ứng sương mờ halation quanh đèn & ánh nắng.",
            linkedGcamId = "kodak_portra_400",
            params = SoocParams(
                contrast = 0.10f, highlights = -0.18f, mist = 0.48f, fade = 0.12f,
                temperature = 0.08f, grain = 0.18f, sharpness = 0.10f
            )
        ),
        SoocPreset(
            id = "neg_soft",
            name = "NEG SOFT",
            shortCode = "NSF",
            category = SoocCategory.PORTRAIT,
            canisterColor = Color(0xFFD7A98C),
            description = "Negative mềm mại, vùng chuyển sắc rất êm cho da.",
            linkedGcamId = "kodak_portra_400",
            params = SoocParams(
                contrast = -0.10f, highlights = -0.30f, shadows = 0.24f,
                fade = 0.14f, temperature = 0.06f, vibrance = -0.06f, grain = 0.14f
            )
        ),
        SoocPreset(
            id = "neg_pastel",
            name = "NEG PASTEL",
            shortCode = "NPT",
            category = SoocCategory.FILM,
            canisterColor = Color(0xFFF4B6C2),
            description = "Tông pastel Nhật Bản, sáng trong trẻo và dịu nhẹ.",
            linkedGcamId = "hasselblad_natural",
            params = SoocParams(
                exposure = 0.16f, contrast = -0.14f, highlights = -0.22f, shadows = 0.28f,
                fade = 0.12f, temperature = 0.05f, tint = 0.06f, vibrance = -0.10f,
                hsl = hslMap(
                    HslChannel.BLU to HslAdjustment(-0.08f, -0.12f, 0.14f),
                    HslChannel.GRN to HslAdjustment(-0.06f, -0.18f, 0.12f)
                )
            )
        ),
        SoocPreset(
            id = "neg_dense",
            name = "NEG DENSE",
            shortCode = "NDN",
            category = SoocCategory.STREET,
            canisterColor = Color(0xFFC85A48),
            canisterLabelColor = Color.White,
            description = "Phim negative đậm đà, đỏ nổi, bóng sâu điện ảnh.",
            linkedGcamId = "fuji_classic_neg",
            params = SoocParams(
                contrast = 0.26f, blacks = -0.12f, highlights = -0.24f, shadows = 0.08f,
                temperature = 0.06f, tint = 0.03f, grain = 0.24f, vignette = 0.22f,
                hsl = hslMap(
                    HslChannel.RED to HslAdjustment(0.04f, 0.22f, -0.08f),
                    HslChannel.AQU to HslAdjustment(0.08f, 0.12f, -0.06f)
                )
            )
        )
    )

    fun findById(id: String, customs: List<SoocPreset> = emptyList()): SoocPreset =
        (ALL + customs).firstOrNull { it.id == id } ?: ALL.first()

    fun filterByCategory(category: SoocCategory, customs: List<SoocPreset> = emptyList()): List<SoocPreset> {
        val merged = ALL + customs
        return if (category == SoocCategory.ALL) merged else merged.filter { it.category == category }
    }
}
