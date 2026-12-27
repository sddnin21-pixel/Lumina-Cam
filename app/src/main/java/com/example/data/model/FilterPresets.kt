package com.example.data.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.R

data class FilterPreset(
    val id: String,
    @StringRes val nameRes: Int,
    val shortName: String,
    val swatchColors: List<Color>,
    /** 4x5 Android ColorMatrix values (20 floats) */
    val matrix: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FilterPreset) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

object FilterPresets {
    private val IDENTITY = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )

    val ALL: List<FilterPreset> = listOf(
        FilterPreset(
            id = "original",
            nameRes = R.string.filter_original,
            shortName = "Gốc",
            swatchColors = listOf(Color(0xFF4A4A52), Color(0xFF9A9AA3)),
            matrix = IDENTITY
        ),
        FilterPreset(
            id = "classic_chrome",
            nameRes = R.string.filter_classic_chrome,
            shortName = "Chrome",
            swatchColors = listOf(Color(0xFF283A42), Color(0xFFB5A996)),
            matrix = floatArrayOf(
                1.08f, 0.04f, -0.05f, 0f, -8f,
                0.02f, 1.01f, 0.02f, 0f, -4f,
                -0.06f, 0.05f, 0.90f, 0f, 2f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        FilterPreset(
            id = "warm_film",
            nameRes = R.string.filter_warm_film,
            shortName = "Warm",
            swatchColors = listOf(Color(0xFF3E4739), Color(0xFFE5A45C)),
            matrix = floatArrayOf(
                1.14f, 0.05f, -0.03f, 0f, 6f,
                0.02f, 1.04f, -0.02f, 0f, 2f,
                -0.08f, 0.02f, 0.84f, 0f, -4f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        FilterPreset(
            id = "noir_bw",
            nameRes = R.string.filter_noir,
            shortName = "Noir",
            swatchColors = listOf(Color(0xFF0E0E10), Color(0xFFDCDCE0)),
            matrix = floatArrayOf(
                0.38f, 0.72f, 0.14f, 0f, -26f,
                0.38f, 0.72f, 0.14f, 0f, -26f,
                0.38f, 0.72f, 0.14f, 0f, -26f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        FilterPreset(
            id = "cyber_night",
            nameRes = R.string.filter_cyber_night,
            shortName = "Cyber",
            swatchColors = listOf(Color(0xFF0B4F5C), Color(0xFFBE6EA8)),
            matrix = floatArrayOf(
                0.95f, -0.05f, 0.15f, 0f, -6f,
                -0.03f, 1.05f, 0.12f, 0f, 0f,
                0.08f, 0.14f, 1.18f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
        ),
        FilterPreset(
            id = "vivid_pop",
            nameRes = R.string.filter_vivid_pop,
            shortName = "Vivid",
            swatchColors = listOf(Color(0xFF1B78C4), Color(0xFF39B56A)),
            matrix = floatArrayOf(
                1.22f, -0.08f, -0.08f, 0f, -4f,
                -0.06f, 1.24f, -0.06f, 0f, -2f,
                -0.06f, -0.08f, 1.28f, 0f, -2f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    fun findById(id: String): FilterPreset =
        ALL.firstOrNull { it.id == id } ?: ALL.first()

    /**
     * Linearly blends between identity matrix and target preset matrix based on intensity (0..1).
     */
    fun buildInterpolatedMatrix(preset: FilterPreset, intensity: Float): FloatArray {
        val t = intensity.coerceIn(0f, 1f)
        if (preset.id == "original" || t <= 0.001f) return IDENTITY.copyOf()
        val result = FloatArray(20)
        for (i in 0 until 20) {
            result[i] = IDENTITY[i] + (preset.matrix[i] - IDENTITY[i]) * t
        }
        return result
    }

    /**
     * Converts Android 4x5 ColorMatrix (0..255 bias) into a column-major GLSL mat3 (9 floats)
     * and normalized RGB vec3 offset (3 floats).
     */
    fun toGlMat3AndOffset(preset: FilterPreset, intensity: Float): Pair<FloatArray, FloatArray> {
        val m = buildInterpolatedMatrix(preset, intensity)
        val mat3ColMajor = floatArrayOf(
            m[0], m[5], m[10],
            m[1], m[6], m[11],
            m[2], m[7], m[12]
        )
        val offsetRgb = floatArrayOf(
            m[4] / 255f,
            m[9] / 255f,
            m[14] / 255f
        )
        return mat3ColMajor to offsetRgb
    }

    val IDENTITY_MAT3: FloatArray = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f
    )
    val ZERO_OFFSET: FloatArray = floatArrayOf(0f, 0f, 0f)
}
