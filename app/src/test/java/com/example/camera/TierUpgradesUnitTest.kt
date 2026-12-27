package com.example.camera

import com.example.data.model.CameraMode
import com.example.data.model.GCamConfigProfile
import com.example.data.model.GCamPresets
import com.example.data.model.LibPatcherParams
import com.example.data.model.MainTab
import com.example.data.model.SlateMetadata
import com.example.data.model.VideoBitrateOption
import com.example.data.model.VideoCodecOption
import com.example.data.model.VideoDynamicRangeOption
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoRigPreset
import com.example.gl.CameraGLRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TierUpgradesUnitTest {

    @Test
    fun gcamConfigProfile_roundTripsLinkedLutAndSkinTone() {
        val original = GCamConfigProfile(
            id = "test_look",
            name = "Test Look",
            subtitle = "Sub",
            description = "Desc",
            accentColor = androidx.compose.ui.graphics.Color(0xFFFF9F0A),
            linkedLutId = "teal_orange",
            lutIntensity = 0.72f,
            libPatcher = LibPatcherParams(skinToneWarmth = 0.35f, skinToneProtection = 0.8f)
        )
        val parsed = GCamConfigProfile.fromJsonString(original.toJsonString(), isCustom = true).getOrThrow()
        assertEquals("teal_orange", parsed.linkedLutId)
        assertEquals(0.72f, parsed.lutIntensity, 0.001f)
        assertEquals(0.35f, parsed.libPatcher.skinToneWarmth, 0.001f)
        assertEquals(0.8f, parsed.libPatcher.skinToneProtection, 0.001f)
    }

    @Test
    fun videoRigPreset_roundTripsJson() {
        val rig = VideoRigPreset(
            id = "rig_test",
            name = "Cinema 24",
            videoFps = VideoFpsOption.FPS_24,
            videoCodec = VideoCodecOption.HEVC,
            videoDynamicRange = VideoDynamicRangeOption.HLG_10BIT,
            videoBitrate = VideoBitrateOption.ULTRA_60M,
            shutterAngleDeg = 180,
            recordLutToVideo = true,
            falseColorEnabled = true,
            waveformEnabled = true,
            windReductionEnabled = true,
            micGainDb = -3f,
            slateNamingTemplate = "{CAM}_S{SCENE}_T{TAKE}"
        )
        val parsed = VideoRigPreset.fromJsonString(rig.toJsonString(), isCustom = true).getOrThrow()
        assertEquals(rig.name, parsed.name)
        assertEquals(VideoFpsOption.FPS_24, parsed.videoFps)
        assertEquals(VideoCodecOption.HEVC, parsed.videoCodec)
        assertEquals(VideoDynamicRangeOption.HLG_10BIT, parsed.videoDynamicRange)
        assertEquals(VideoBitrateOption.ULTRA_60M, parsed.videoBitrate)
        assertTrue(parsed.recordLutToVideo)
        assertTrue(parsed.falseColorEnabled)
        assertTrue(parsed.waveformEnabled)
        assertEquals(-3f, parsed.micGainDb, 0.01f)
        assertEquals("{CAM}_S{SCENE}_T{TAKE}", parsed.slateNamingTemplate)
    }

    @Test
    fun slateMetadata_expandsCustomNamingTemplate() {
        val slate = SlateMetadata(reel = "b02", scene = "07", take = 3, cameraId = "B")
        val name = slate.buildVideoFileName(now = Date(1700000000000L), template = "{CAM}_{REEL}_S{SCENE}_T{TAKE}")
        assertEquals("B_B02_S07_T03.mp4", name)
    }

    @Test
    fun multiFrameProcessor_alignsShiftedFrameAndRejectsGhosts() {
        val w = 48
        val h = 48
        val ref = IntArray(w * h)
        val cur = IntArray(w * h)
        // Bright 8x8 square centered at (22, 22) in ref and shifted by (+2, -1) in cur
        for (y in 18..26) for (x in 18..26) ref[y * w + x] = 220
        for (y in 17..25) for (x in 20..28) cur[y * w + x] = 220

        val offset = MultiFrameProcessor.findBestTranslation(ref, cur, w, h, maxShift = 4)
        assertEquals(-2, offset.dx)
        assertEquals(1, offset.dy)

        assertEquals(1f, MultiFrameProcessor.computeGhostWeight(4), 0.001f)
        assertEquals(0f, MultiFrameProcessor.computeGhostWeight(120), 0.001f)
        val mid = MultiFrameProcessor.computeGhostWeight(32)
        assertTrue(mid in 0.01f..0.99f)
    }

    @Test
    fun manualWbHelper_computesGainsAndShutterAngle() {
        val warm = ManualWbHelper.kelvinAndTintToGains(3200, 0f)
        val cool = ManualWbHelper.kelvinAndTintToGains(8000, 0f)
        assertTrue(cool.red > warm.red)
        assertTrue(warm.blue > cool.blue)

        // 180 deg at 24fps = 1/48s ≈ 20,833,333 ns
        val expNs = ManualWbHelper.shutterAngleToExposureNs(180, 24)
        assertEquals(20_833_333L, expNs)
    }

    @Test
    fun thermalBatteryMonitor_evaluatesSeverityProperly() {
        assertNull(ThermalBatteryMonitor.evaluateWarning(thermalStatus = 0, batteryPercent = 80, batteryTempC = 32f))
        val warm = ThermalBatteryMonitor.evaluateWarning(thermalStatus = 2, batteryPercent = 65, batteryTempC = 42f)
        assertNotNull(warm)
        assertEquals(1, warm!!.severity)
        val crit = ThermalBatteryMonitor.evaluateWarning(thermalStatus = 3, batteryPercent = 65, batteryTempC = 46f)
        assertNotNull(crit)
        assertEquals(2, crit!!.severity)
        val lowBat = ThermalBatteryMonitor.evaluateWarning(thermalStatus = 0, batteryPercent = 12, batteryTempC = 33f)
        assertNotNull(lowBat)
        assertEquals(1, lowBat!!.severity)
    }

    @Test
    fun cameraMode_unifiedGroupsAndCarousel_areConsistent() {
        assertEquals(
            listOf(CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.VIDEO, CameraMode.NIGHT),
            CameraMode.CAROUSEL_MODES
        )
        assertTrue(CameraMode.PHOTO.isPhotoGroup)
        assertTrue(CameraMode.PRO.isPhotoGroup)
        assertFalse(CameraMode.PORTRAIT.isPhotoGroup)
        assertTrue(CameraMode.VIDEO.isVideoGroup)
        assertTrue(CameraMode.VIDEO_PRO.isVideoGroup)
        assertFalse(CameraMode.NIGHT.isVideoGroup)
        assertTrue(CameraMode.PRO.isProControlsEnabled)
        assertTrue(CameraMode.VIDEO_PRO.isProControlsEnabled)
        assertFalse(CameraMode.PHOTO.isProControlsEnabled)
        assertFalse(CameraMode.VIDEO.isProControlsEnabled)
        assertEquals("Cài đặt", MainTab.SETTINGS.label)
    }

    @Test
    fun stockPresetAndNeutralLibPatcher_haveCleanDefaults() {
        val stock = GCamPresets.findById(GCamPresets.STOCK_ID, emptyList(), GCamPresets.ALL)
        assertEquals(GCamPresets.STOCK_ID, stock.id)
        assertEquals(LibPatcherParams.NEUTRAL, stock.libPatcher)
        assertEquals(1, LibPatcherParams.NEUTRAL.hdrFrameCount)
        assertEquals(0f, LibPatcherParams.NEUTRAL.saturation, 0.001f)
        assertEquals(0f, LibPatcherParams.NEUTRAL.sharpness, 0.001f)
        assertEquals(10, GCamPresets.ALL.size)
    }

    @Test
    fun cameraGlRenderer_computeVertexScale_preventsAspectRatioDistortion() {
        // 4:3 portrait buffer (1440x1080 rotated 90°) inside 3:4 portrait viewfinder -> exact 1:1 scale
        val (sx43, sy43) = CameraGLRenderer.computeVertexScale(1080, 1440, 1440, 1080, 90)
        assertEquals(1f, sx43, 0.001f)
        assertEquals(1f, sy43, 0.001f)

        // 4:3 portrait buffer inside 1:1 square viewfinder -> expands Y by 4/3 (center-crop top/bottom)
        val (sx11, sy11) = CameraGLRenderer.computeVertexScale(1080, 1080, 1440, 1080, 90)
        assertEquals(1f, sx11, 0.001f)
        assertEquals(4f / 3f, sy11, 0.001f)

        // 4:3 fallback buffer inside 9:16 portrait viewfinder -> expands X by 4/3 (center-crop left/right)
        val (sx169, sy169) = CameraGLRenderer.computeVertexScale(1080, 1920, 1440, 1080, 90)
        assertEquals(4f / 3f, sx169, 0.001f)
        assertEquals(1f, sy169, 0.001f)

        // 16:9 portrait buffer inside tall 9:18 FULL viewfinder -> expands X cleanly
        val (sxFull, syFull) = CameraGLRenderer.computeVertexScale(1080, 2160, 1920, 1080, 90)
        assertEquals(1.125f, sxFull, 0.001f)
        assertEquals(1f, syFull, 0.001f)

        // Anamorphic 1.33x de-squeeze on 16:9 portrait -> fits width, clean letterbox Y = 1/1.33
        val (sxAna, syAna) = CameraGLRenderer.computeVertexScale(1080, 1920, 1920, 1080, 90, anamorphicFactor = 1.33f)
        assertEquals(1f, sxAna, 0.001f)
        assertEquals(1f / 1.33f, syAna, 0.005f)

        // Uninitialized buffer dimensions -> safe neutral fallback
        val (sx0, sy0) = CameraGLRenderer.computeVertexScale(1080, 1440, 0, 0, 90)
        assertEquals(1f, sx0, 0.001f)
        assertEquals(1f, sy0, 0.001f)
    }
}
