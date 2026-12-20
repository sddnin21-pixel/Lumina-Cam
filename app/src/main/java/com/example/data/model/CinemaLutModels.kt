package com.example.data.model

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/**
 * Packed 3D LUT ready to upload as a 2D atlas texture in OpenGL ES 2.0/3.0
 * (width = size * size, height = size, RGB stored in RGBA8).
 */
data class LutData3D(
    val id: String,
    val name: String,
    val size: Int, // e.g., 17
    val rgbData: FloatArray, // length = size * size * size * 3 (r varies fastest, then g, then b)
    val isCustom: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LutData3D) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

data class CinemaLutPreset(
    val id: String,
    val name: String,
    val description: String,
    val swatchColors: List<Color>,
    val isCustom: Boolean = false
)

object BuiltInLuts {
    const val ID_NONE = "none"
    const val ID_REC709 = "rec709"
    const val ID_ARRI_LOGC = "arri_logc_709"
    const val ID_KODAK_2383 = "kodak_2383"
    const val ID_BLEACH_BYPASS = "bleach_bypass"
    const val ID_TEAL_ORANGE = "teal_orange"

    val PRESETS: List<CinemaLutPreset> = listOf(
        CinemaLutPreset(
            id = ID_NONE,
            name = "Off",
            description = "Tín hiệu cảm biến gốc",
            swatchColors = listOf(Color(0xFF3A3A40), Color(0xFF7A7A84))
        ),
        CinemaLutPreset(
            id = ID_REC709,
            name = "Rec.709",
            description = "Chuẩn phát sóng cân bằng",
            swatchColors = listOf(Color(0xFF2B2D34), Color(0xFFC8CCD6))
        ),
        CinemaLutPreset(
            id = ID_ARRI_LOGC,
            name = "ARRI LogC",
            description = "LogC sang 709 mượt highlight",
            swatchColors = listOf(Color(0xFF3B3F46), Color(0xFFE0CFB8))
        ),
        CinemaLutPreset(
            id = ID_KODAK_2383,
            name = "Kodak 2383",
            description = "Phim chiếu rạp 35mm kinh điển",
            swatchColors = listOf(Color(0xFF1F3B3D), Color(0xFFE8A45C))
        ),
        CinemaLutPreset(
            id = ID_BLEACH_BYPASS,
            name = "Bleach",
            description = "Tương phản cao, bạc màu lạnh",
            swatchColors = listOf(Color(0xFF181B1F), Color(0xFF9AA3AB))
        ),
        CinemaLutPreset(
            id = ID_TEAL_ORANGE,
            name = "Teal & Orange",
            description = "Bóng xanh mòng két, da ấm",
            swatchColors = listOf(Color(0xFF0E5E6F), Color(0xFFFF8C42))
        )
    )

    fun generateLut3D(id: String, size: Int = 17): LutData3D? {
        if (id == ID_NONE) return null
        val transform: (Float, Float, Float) -> Triple<Float, Float, Float> = when (id) {
            ID_REC709 -> { r, g, b ->
                val tr = sCurve(r, 1.08f)
                val tg = sCurve(g, 1.08f)
                val tb = sCurve(b, 1.08f)
                Triple(tr, tg, tb)
            }
            ID_ARRI_LOGC -> { r, g, b ->
                val tr = highlightSoftClip(sCurve(r, 1.16f) * 0.99f + 0.01f)
                val tg = highlightSoftClip(sCurve(g, 1.14f) * 0.985f + 0.012f)
                val tb = highlightSoftClip(sCurve(b, 1.12f) * 0.96f + 0.018f)
                Triple(tr, tg, tb)
            }
            ID_KODAK_2383 -> { r, g, b ->
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val shadowW = (1f - lum).pow(1.6f)
                val hiW = lum.pow(1.2f)
                var tr = sCurve(r, 1.24f) + hiW * 0.08f - shadowW * 0.04f
                var tg = sCurve(g, 1.18f) + hiW * 0.03f
                var tb = sCurve(b, 1.12f) + shadowW * 0.06f - hiW * 0.08f
                Triple(tr.coerceIn(0f, 1f), tg.coerceIn(0f, 1f), tb.coerceIn(0f, 1f))
            }
            ID_BLEACH_BYPASS -> { r, g, b ->
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val mix = 0.55f
                val sr = sCurve(r * (1f - mix) + lum * mix, 1.48f)
                val sg = sCurve(g * (1f - mix) + lum * mix, 1.48f)
                val sb = sCurve(b * (1f - mix) + lum * mix, 1.45f) + 0.01f
                Triple(sr.coerceIn(0f, 1f), sg.coerceIn(0f, 1f), sb.coerceIn(0f, 1f))
            }
            ID_TEAL_ORANGE -> { r, g, b ->
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val shadow = (1f - lum).coerceIn(0f, 1f)
                val highlight = lum.coerceIn(0f, 1f)
                val tr = sCurve(r, 1.18f) + highlight * 0.11f - shadow * 0.10f
                val tg = sCurve(g, 1.15f) + highlight * 0.02f + shadow * 0.02f
                val tb = sCurve(b, 1.14f) - highlight * 0.09f + shadow * 0.13f
                Triple(tr.coerceIn(0f, 1f), tg.coerceIn(0f, 1f), tb.coerceIn(0f, 1f))
            }
            else -> return null
        }

        val data = FloatArray(size * size * size * 3)
        val denom = (size - 1).toFloat()
        var idx = 0
        for (b in 0 until size) {
            val bf = b / denom
            for (g in 0 until size) {
                val gf = g / denom
                for (r in 0 until size) {
                    val rf = r / denom
                    val (or, og, ob) = transform(rf, gf, bf)
                    data[idx++] = or.coerceIn(0f, 1f)
                    data[idx++] = og.coerceIn(0f, 1f)
                    data[idx++] = ob.coerceIn(0f, 1f)
                }
            }
        }
        val presetName = PRESETS.firstOrNull { it.id == id }?.name ?: id
        return LutData3D(id = id, name = presetName, size = size, rgbData = data)
    }

    private fun sCurve(x: Float, contrast: Float): Float {
        val c = (x - 0.5f) * contrast + 0.5f
        return c.coerceIn(0f, 1f)
    }

    private fun highlightSoftClip(x: Float): Float {
        val v = x.coerceIn(0f, 1.2f)
        return if (v <= 0.78f) v else 0.78f + (v - 0.78f) * 0.45f
    }
}
