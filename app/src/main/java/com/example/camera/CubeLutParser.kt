package com.example.camera

import com.example.data.model.LutData3D
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Safe parser for Adobe/Resolve `.cube` 1D and 3D LUT files.
 * Enforces size bounds to protect mobile GPU texture limits and memory.
 */
object CubeLutParser {

    fun parse(inputStream: InputStream, id: String, fallbackName: String): Result<LutData3D> =
        runCatching {
            var title = fallbackName
            var lut3dSize = 0
            var lut1dSize = 0
            val triples = ArrayList<Float>(17 * 17 * 17 * 3)

            BufferedReader(InputStreamReader(inputStream)).useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.substringBefore('#').trim()
                    if (line.isEmpty()) continue

                    when {
                        line.startsWith("TITLE", ignoreCase = true) -> {
                            title = line.substringAfter(' ')
                                .trim()
                                .trim('"')
                                .ifBlank { fallbackName }
                        }
                        line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                            lut3dSize = line.substringAfter(' ').trim().toIntOrNull()
                                ?: error("Giá trị LUT_3D_SIZE không hợp lệ")
                            if (lut3dSize < 2 || lut3dSize > 65) {
                                error("Kích thước 3D LUT ($lut3dSize) ngoài phạm vi hỗ trợ (2..65)")
                            }
                        }
                        line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                            lut1dSize = line.substringAfter(' ').trim().toIntOrNull()
                                ?: error("Giá trị LUT_1D_SIZE không hợp lệ")
                            if (lut1dSize < 2 || lut1dSize > 4096) {
                                error("Kích thước 1D LUT ($lut1dSize) ngoài phạm vi hỗ trợ")
                            }
                        }
                        line.startsWith("DOMAIN_MIN", ignoreCase = true) ||
                            line.startsWith("DOMAIN_MAX", ignoreCase = true) -> Unit
                        else -> {
                            val parts = line.split(Regex("\\s+"))
                            if (parts.size >= 3) {
                                val r = parts[0].toFloatOrNull()
                                val g = parts[1].toFloatOrNull()
                                val b = parts[2].toFloatOrNull()
                                if (r != null && g != null && b != null) {
                                    triples.add(r.coerceIn(0f, 1f))
                                    triples.add(g.coerceIn(0f, 1f))
                                    triples.add(b.coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            }

            if (lut3dSize > 0) {
                val expected = lut3dSize * lut3dSize * lut3dSize * 3
                if (triples.size < expected) {
                    error("Tệp .cube 3D thiếu dữ liệu (${triples.size / 3}/${expected / 3})")
                }
                // Downsample huge 3D LUTs (>33) to 17^3 for smooth GL ES 2.0/3.0 compatibility.
                if (lut3dSize > 33) {
                    val target = 17
                    val packed = FloatArray(target * target * target * 3)
                    var out = 0
                    for (bz in 0 until target) {
                        val sb = (bz * (lut3dSize - 1)) / (target - 1)
                        for (gz in 0 until target) {
                            val sg = (gz * (lut3dSize - 1)) / (target - 1)
                            for (rz in 0 until target) {
                                val sr = (rz * (lut3dSize - 1)) / (target - 1)
                                val srcIdx = ((sb * lut3dSize + sg) * lut3dSize + sr) * 3
                                packed[out++] = triples[srcIdx]
                                packed[out++] = triples[srcIdx + 1]
                                packed[out++] = triples[srcIdx + 2]
                            }
                        }
                    }
                    LutData3D(id = id, name = title, size = target, rgbData = packed, isCustom = true)
                } else {
                    val packed = FloatArray(expected) { triples[it] }
                    LutData3D(id = id, name = title, size = lut3dSize, rgbData = packed, isCustom = true)
                }
            } else if (lut1dSize > 0) {
                val curveCount = triples.size / 3
                if (curveCount < 2) error("Tệp .cube 1D thiếu dữ liệu")
                // Convert 1D LUT curve into a 17^3 3D LUT so the same GLSL shader handles both.
                val target = 17
                val packed = FloatArray(target * target * target * 3)
                var out = 0
                for (b in 0 until target) {
                    val bi = (b * (curveCount - 1)) / (target - 1)
                    val bv = triples[bi * 3 + 2]
                    for (g in 0 until target) {
                        val gi = (g * (curveCount - 1)) / (target - 1)
                        val gv = triples[gi * 3 + 1]
                        for (r in 0 until target) {
                            val ri = (r * (curveCount - 1)) / (target - 1)
                            val rv = triples[ri * 3]
                            packed[out++] = rv
                            packed[out++] = gv
                            packed[out++] = bv
                        }
                    }
                }
                LutData3D(id = id, name = title, size = target, rgbData = packed, isCustom = true)
            } else {
                error("Tệp .cube không chứa LUT_3D_SIZE hoặc LUT_1D_SIZE")
            }
        }
}
