package com.example

import com.example.camera.CameraManager
import com.example.data.model.FilterPresets
import com.example.data.model.FrontPhotoResolutionOption
import com.example.data.model.RearPhotoResolutionOption
import com.example.data.model.SoocParams
import com.example.data.model.VideoQualityOption
import com.example.data.model.WatermarkFrameMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Turn8UpdatesTest {

    @Test
    fun filterPresets_originalProducesIdentityMat3AndZeroOffset() {
        val original = FilterPresets.findById("original")
        val (mat3, offset) = FilterPresets.toGlMat3AndOffset(original, 1f)
        assertArrayEquals(FilterPresets.IDENTITY_MAT3, mat3, 1e-5f)
        assertArrayEquals(FilterPresets.ZERO_OFFSET, offset, 1e-5f)
    }

    @Test
    fun filterPresets_zeroIntensityProducesIdentity() {
        val vivid = FilterPresets.findById("vivid_pop")
        val (mat3, offset) = FilterPresets.toGlMat3AndOffset(vivid, 0f)
        assertArrayEquals(FilterPresets.IDENTITY_MAT3, mat3, 1e-5f)
        assertArrayEquals(FilterPresets.ZERO_OFFSET, offset, 1e-5f)
    }

    @Test
    fun filterPresets_noirConvertsRowMajorToColumnMajorAndNormalizesOffset() {
        val noir = FilterPresets.findById("noir_bw")
        val (mat3, offset) = FilterPresets.toGlMat3AndOffset(noir, 1f)
        // Row 0 of noir: [0.38, 0.72, 0.14, 0, -26]
        // Column-major mat3: [m0, m5, m10, m1, m6, m11, m2, m7, m12]
        assertEquals(0.38f, mat3[0], 1e-4f)
        assertEquals(0.38f, mat3[1], 1e-4f)
        assertEquals(0.38f, mat3[2], 1e-4f)
        assertEquals(0.72f, mat3[3], 1e-4f)
        assertEquals(0.14f, mat3[6], 1e-4f)
        assertEquals(-26f / 255f, offset[0], 1e-4f)
        assertEquals(-26f / 255f, offset[1], 1e-4f)
        assertEquals(-26f / 255f, offset[2], 1e-4f)
    }

    @Test
    fun watermarkFrameMode_containsQusin() {
        val qusin = WatermarkFrameMode.QUSIN
        assertEquals("Qusin 💫", qusin.label)
        assertTrue(WatermarkFrameMode.entries.contains(qusin))
    }

    @Test
    fun soocParams_neutralFlagTracksColorEdits() {
        assertTrue(SoocParams.NEUTRAL.isColorNeutral)
        assertFalse(SoocParams.NEUTRAL.copy(contrast = 0.2f).isColorNeutral)
        assertFalse(SoocParams.NEUTRAL.copy(temperature = -0.1f).isColorNeutral)
        assertFalse(SoocParams.NEUTRAL.copy(grain = 0.15f).isColorNeutral)
        assertFalse(SoocParams.NEUTRAL.copy(sharpness = 0.1f).isColorNeutral)
    }

    @Test
    fun matchSizeForTargetMp_matchesSupportedTiersAndRejectsMissing() {
        val rearSizes = listOf(
            4000 to 3000,   // 12MP
            8160 to 6120,   // ~50MP
            12000 to 9000   // 108MP
        )
        assertEquals(4000 to 3000, CameraManager.matchSizeForTargetMp(rearSizes, 12))
        assertEquals(8160 to 6120, CameraManager.matchSizeForTargetMp(rearSizes, 50))
        assertEquals(12000 to 9000, CameraManager.matchSizeForTargetMp(rearSizes, 108))
        assertNull(CameraManager.matchSizeForTargetMp(rearSizes, 8))

        val frontSizes = listOf(3264 to 2448) // ~8MP
        assertNotNull(CameraManager.matchSizeForTargetMp(frontSizes, 8))
        assertNull(CameraManager.matchSizeForTargetMp(frontSizes, 50))
        assertNull(CameraManager.matchSizeForTargetMp(emptyList(), 12))
    }

    @Test
    fun resolutionAndVideoQualityEnums_coverRequestedOptionsInOrder() {
        assertEquals(
            listOf("Tự động", "12MP", "50MP", "108MP"),
            RearPhotoResolutionOption.entries.map { it.label }
        )
        assertEquals(
            listOf("Tự động", "8MP", "12MP", "50MP"),
            FrontPhotoResolutionOption.entries.map { it.label }
        )
        assertEquals(
            listOf("480p", "720p", "1080p", "2K", "4K"),
            VideoQualityOption.entries.map { it.label }
        )
        val bitrates = VideoQualityOption.entries.map { it.approxBitrateMbps }
        assertEquals(bitrates.sorted(), bitrates)
    }
}
