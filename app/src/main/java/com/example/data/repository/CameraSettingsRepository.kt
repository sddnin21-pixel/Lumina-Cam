package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AnamorphicFactor
import com.example.data.model.AspectRatioOption
import com.example.data.model.BokehShape
import com.example.data.model.BuiltInLuts
import com.example.data.model.CameraSettings
import com.example.data.model.FrameGuideOption
import com.example.data.model.GridMode
import com.example.data.model.FrontPhotoResolutionOption
import com.example.data.model.HdrMode
import com.example.data.model.PeakingColor
import com.example.data.model.RearPhotoResolutionOption
import com.example.data.model.ShutterDisplayMode
import com.example.data.model.VideoBitrateOption
import com.example.data.model.VideoCodecOption
import com.example.data.model.VideoDynamicRangeOption
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoQualityOption
import com.example.data.model.WatermarkFrameMode
import com.example.data.model.WatermarkStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.luminaSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lumina_cam_settings"
)

class CameraSettingsRepository(private val context: Context) {

    private object Keys {
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val VIDEO_ASPECT_RATIO = stringPreferencesKey("video_aspect_ratio")
        val GRID_MODE = stringPreferencesKey("grid_mode")
        val HORIZON_LEVEL = booleanPreferencesKey("horizon_level")
        val WATERMARK = booleanPreferencesKey("watermark")
        val WATERMARK_STYLE = stringPreferencesKey("watermark_style")
        val WATERMARK_FRAME_MODE = stringPreferencesKey("watermark_frame_mode")
        val CUSTOM_DEVICE_LABEL = stringPreferencesKey("custom_device_label")
        val HISTOGRAM = booleanPreferencesKey("histogram")
        val VU_METER = booleanPreferencesKey("vu_meter")
        val SHUTTER_SOUND = booleanPreferencesKey("shutter_sound")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val MIRROR_SELFIE = booleanPreferencesKey("mirror_selfie")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val VIDEO_FPS = stringPreferencesKey("video_fps")
        val VIDEO_CODEC = stringPreferencesKey("video_codec")
        val REAR_PHOTO_RESOLUTION = stringPreferencesKey("rear_photo_resolution")
        val FRONT_PHOTO_RESOLUTION = stringPreferencesKey("front_photo_resolution")
        val ENABLE_RAW = booleanPreferencesKey("enable_raw")
        val ENABLE_MIRRORLESS = booleanPreferencesKey("enable_mirrorless")
        val ENABLE_HI_RES = booleanPreferencesKey("enable_hi_res")
        val DEFAULT_FILTER_ID = stringPreferencesKey("default_filter_id")
        val DEFAULT_FILTER_INTENSITY = floatPreferencesKey("default_filter_intensity")
        val HDR_MODE = stringPreferencesKey("hdr_mode")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val ACTIVE_LUT_ID = stringPreferencesKey("active_lut_id")
        val LUT_INTENSITY = floatPreferencesKey("lut_intensity")
        val PEAKING_ENABLED = booleanPreferencesKey("peaking_enabled")
        val PEAKING_COLOR = stringPreferencesKey("peaking_color")
        val PEAKING_SENSITIVITY = floatPreferencesKey("peaking_sensitivity")
        val ZEBRA_ENABLED = booleanPreferencesKey("zebra_enabled")
        val ZEBRA_THRESHOLD = floatPreferencesKey("zebra_threshold")
        val FRAME_GUIDE = stringPreferencesKey("frame_guide")
        val FRAME_GUIDE_OPACITY = floatPreferencesKey("frame_guide_opacity")
        val ANAMORPHIC_FACTOR = stringPreferencesKey("anamorphic_factor")
        val SHUTTER_DISPLAY_MODE = stringPreferencesKey("shutter_display_mode")
        val ENABLE_LIVE_PHOTO = booleanPreferencesKey("enable_live_photo")
        val ENABLE_QR_SCAN = booleanPreferencesKey("enable_qr_scan")
        val ENABLE_QR_AUTO_ZOOM = booleanPreferencesKey("enable_qr_auto_zoom")
        val RECORD_LUT_TO_VIDEO = booleanPreferencesKey("record_lut_to_video")
        val VIDEO_DYNAMIC_RANGE = stringPreferencesKey("video_dynamic_range")
        val VIDEO_BITRATE = stringPreferencesKey("video_bitrate")
        val FALSE_COLOR_ENABLED = booleanPreferencesKey("false_color_enabled")
        val WAVEFORM_ENABLED = booleanPreferencesKey("waveform_enabled")
        val SHUTTER_ANGLE_DEG = stringPreferencesKey("shutter_angle_deg")
        val MIC_GAIN_DB = floatPreferencesKey("mic_gain_db")
        val WIND_REDUCTION = booleanPreferencesKey("wind_reduction")
        val PREFERRED_AUDIO_DEVICE_ID = stringPreferencesKey("preferred_audio_device_id")
        val SLATE_NAMING_TEMPLATE = stringPreferencesKey("slate_naming_template")
        val SELECTED_PHYSICAL_LENS_ID = stringPreferencesKey("selected_physical_lens_id")
        val ENABLE_ASTRO_MODE = booleanPreferencesKey("enable_astro_mode")
        val ACTIVE_SOOC_ID = stringPreferencesKey("active_sooc_id")
        val SOOC_INTENSITY = floatPreferencesKey("sooc_intensity")
        val SIMULATED_APERTURE = floatPreferencesKey("simulated_aperture")
        val BOKEH_SHAPE = stringPreferencesKey("bokeh_shape")
    }

    val settingsFlow: Flow<CameraSettings> = context.luminaSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            CameraSettings(
                aspectRatio = runCatching {
                    AspectRatioOption.valueOf(prefs[Keys.ASPECT_RATIO] ?: AspectRatioOption.RATIO_4_3.name)
                }.getOrDefault(AspectRatioOption.RATIO_4_3),
                videoAspectRatio = runCatching {
                    AspectRatioOption.valueOf(prefs[Keys.VIDEO_ASPECT_RATIO] ?: AspectRatioOption.RATIO_16_9.name)
                }.getOrDefault(AspectRatioOption.RATIO_16_9),
                gridMode = runCatching {
                    GridMode.valueOf(prefs[Keys.GRID_MODE] ?: GridMode.THIRDS.name)
                }.getOrDefault(GridMode.THIRDS),
                showHorizonLevel = prefs[Keys.HORIZON_LEVEL] ?: true,
                enableWatermark = prefs[Keys.WATERMARK] ?: false,
                watermarkStyle = runCatching {
                    WatermarkStyle.valueOf(prefs[Keys.WATERMARK_STYLE] ?: WatermarkStyle.WHITE.name)
                }.getOrDefault(WatermarkStyle.WHITE),
                watermarkFrameMode = runCatching {
                    WatermarkFrameMode.valueOf(prefs[Keys.WATERMARK_FRAME_MODE] ?: WatermarkFrameMode.OFF.name)
                }.getOrDefault(WatermarkFrameMode.OFF),
                customDeviceLabel = prefs[Keys.CUSTOM_DEVICE_LABEL] ?: "",
                showHistogram = prefs[Keys.HISTOGRAM] ?: true,
                showVuMeter = prefs[Keys.VU_METER] ?: true,
                shutterSound = prefs[Keys.SHUTTER_SOUND] ?: true,
                hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                mirrorSelfie = prefs[Keys.MIRROR_SELFIE] ?: true,
                videoQuality = runCatching {
                    VideoQualityOption.valueOf(prefs[Keys.VIDEO_QUALITY] ?: VideoQualityOption.FHD_1080P.name)
                }.getOrDefault(VideoQualityOption.FHD_1080P),
                videoFps = runCatching {
                    VideoFpsOption.valueOf(prefs[Keys.VIDEO_FPS] ?: VideoFpsOption.FPS_30.name)
                }.getOrDefault(VideoFpsOption.FPS_30),
                videoCodec = runCatching {
                    VideoCodecOption.valueOf(prefs[Keys.VIDEO_CODEC] ?: VideoCodecOption.H264.name)
                }.getOrDefault(VideoCodecOption.H264),
                rearPhotoResolution = runCatching {
                    RearPhotoResolutionOption.valueOf(
                        prefs[Keys.REAR_PHOTO_RESOLUTION] ?: RearPhotoResolutionOption.AUTO.name
                    )
                }.getOrDefault(RearPhotoResolutionOption.AUTO),
                frontPhotoResolution = runCatching {
                    FrontPhotoResolutionOption.valueOf(
                        prefs[Keys.FRONT_PHOTO_RESOLUTION] ?: FrontPhotoResolutionOption.AUTO.name
                    )
                }.getOrDefault(FrontPhotoResolutionOption.AUTO),
                enableRaw = prefs[Keys.ENABLE_RAW] ?: false,
                enableMirrorless = prefs[Keys.ENABLE_MIRRORLESS] ?: false,
                enableHiRes = prefs[Keys.ENABLE_HI_RES] ?: false,
                defaultFilterId = prefs[Keys.DEFAULT_FILTER_ID] ?: "original",
                defaultFilterIntensity = (prefs[Keys.DEFAULT_FILTER_INTENSITY] ?: 1f).coerceIn(0f, 1f),
                hdrMode = runCatching {
                    HdrMode.valueOf(prefs[Keys.HDR_MODE] ?: HdrMode.HDR_PLUS.name)
                }.getOrDefault(HdrMode.HDR_PLUS),
                activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: "leica_vibrant",
                activeLutId = prefs[Keys.ACTIVE_LUT_ID] ?: BuiltInLuts.ID_NONE,
                lutIntensity = (prefs[Keys.LUT_INTENSITY] ?: 1f).coerceIn(0f, 1f),
                peakingEnabled = prefs[Keys.PEAKING_ENABLED] ?: false,
                peakingColor = runCatching {
                    PeakingColor.valueOf(prefs[Keys.PEAKING_COLOR] ?: PeakingColor.GREEN.name)
                }.getOrDefault(PeakingColor.GREEN),
                peakingSensitivity = (prefs[Keys.PEAKING_SENSITIVITY] ?: 0.55f).coerceIn(0f, 1f),
                zebraEnabled = prefs[Keys.ZEBRA_ENABLED] ?: false,
                zebraThreshold = (prefs[Keys.ZEBRA_THRESHOLD] ?: 0.90f).coerceIn(0.70f, 1.0f),
                frameGuide = runCatching {
                    FrameGuideOption.valueOf(prefs[Keys.FRAME_GUIDE] ?: FrameGuideOption.OFF.name)
                }.getOrDefault(FrameGuideOption.OFF),
                frameGuideOpacity = (prefs[Keys.FRAME_GUIDE_OPACITY] ?: 0.55f).coerceIn(0f, 0.95f),
                anamorphicFactor = runCatching {
                    AnamorphicFactor.valueOf(prefs[Keys.ANAMORPHIC_FACTOR] ?: AnamorphicFactor.X1_0.name)
                }.getOrDefault(AnamorphicFactor.X1_0),
                shutterDisplayMode = runCatching {
                    ShutterDisplayMode.valueOf(prefs[Keys.SHUTTER_DISPLAY_MODE] ?: ShutterDisplayMode.ANGLE.name)
                }.getOrDefault(ShutterDisplayMode.ANGLE),
                enableLivePhoto = prefs[Keys.ENABLE_LIVE_PHOTO] ?: false,
                enableQrScan = prefs[Keys.ENABLE_QR_SCAN] ?: true,
                enableQrAutoZoom = prefs[Keys.ENABLE_QR_AUTO_ZOOM] ?: true,
                recordLutToVideo = prefs[Keys.RECORD_LUT_TO_VIDEO] ?: false,
                videoDynamicRange = runCatching {
                    VideoDynamicRangeOption.valueOf(prefs[Keys.VIDEO_DYNAMIC_RANGE] ?: VideoDynamicRangeOption.SDR_8BIT.name)
                }.getOrDefault(VideoDynamicRangeOption.SDR_8BIT),
                videoBitrate = runCatching {
                    VideoBitrateOption.valueOf(prefs[Keys.VIDEO_BITRATE] ?: VideoBitrateOption.AUTO.name)
                }.getOrDefault(VideoBitrateOption.AUTO),
                falseColorEnabled = prefs[Keys.FALSE_COLOR_ENABLED] ?: false,
                waveformEnabled = prefs[Keys.WAVEFORM_ENABLED] ?: false,
                shutterAngleDeg = prefs[Keys.SHUTTER_ANGLE_DEG]?.toIntOrNull()?.coerceIn(45, 360) ?: 180,
                micGainDb = (prefs[Keys.MIC_GAIN_DB] ?: 0f).coerceIn(-12f, 12f),
                windReductionEnabled = prefs[Keys.WIND_REDUCTION] ?: false,
                preferredAudioDeviceId = prefs[Keys.PREFERRED_AUDIO_DEVICE_ID]?.toIntOrNull() ?: -1,
                slateNamingTemplate = prefs[Keys.SLATE_NAMING_TEMPLATE] ?: com.example.data.model.SlateMetadata.DEFAULT_TEMPLATE,
                selectedPhysicalLensId = prefs[Keys.SELECTED_PHYSICAL_LENS_ID]?.takeIf { it.isNotBlank() },
                enableAstroMode = prefs[Keys.ENABLE_ASTRO_MODE] ?: false,
                activeSoocId = prefs[Keys.ACTIVE_SOOC_ID] ?: "natural",
                soocIntensity = (prefs[Keys.SOOC_INTENSITY] ?: 1f).coerceIn(0f, 1f),
                simulatedAperture = (prefs[Keys.SIMULATED_APERTURE] ?: 2.8f).coerceIn(1.4f, 16f),
                bokehShape = runCatching {
                    BokehShape.valueOf(prefs[Keys.BOKEH_SHAPE] ?: BokehShape.CIRCULAR.name)
                }.getOrDefault(BokehShape.CIRCULAR)
            )
        }

    suspend fun updateAspectRatio(option: AspectRatioOption) =
        edit { it[Keys.ASPECT_RATIO] = option.name }

    suspend fun updateVideoAspectRatio(option: AspectRatioOption) =
        edit { it[Keys.VIDEO_ASPECT_RATIO] = option.name }

    suspend fun updateGridMode(mode: GridMode) =
        edit { it[Keys.GRID_MODE] = mode.name }

    suspend fun updateHorizonLevel(enabled: Boolean) =
        edit { it[Keys.HORIZON_LEVEL] = enabled }

    suspend fun updateWatermark(enabled: Boolean) =
        edit { it[Keys.WATERMARK] = enabled }

    suspend fun updateWatermarkStyle(style: WatermarkStyle) =
        edit { it[Keys.WATERMARK_STYLE] = style.name }

    suspend fun updateWatermarkFrameMode(mode: WatermarkFrameMode) =
        edit { it[Keys.WATERMARK_FRAME_MODE] = mode.name }

    suspend fun updateCustomDeviceLabel(label: String) =
        edit { it[Keys.CUSTOM_DEVICE_LABEL] = label.take(36) }

    suspend fun updateHistogram(enabled: Boolean) =
        edit { it[Keys.HISTOGRAM] = enabled }

    suspend fun updateVuMeter(enabled: Boolean) =
        edit { it[Keys.VU_METER] = enabled }

    suspend fun updateShutterSound(enabled: Boolean) =
        edit { it[Keys.SHUTTER_SOUND] = enabled }

    suspend fun updateHapticEnabled(enabled: Boolean) =
        edit { it[Keys.HAPTIC_ENABLED] = enabled }

    suspend fun updateMirrorSelfie(enabled: Boolean) =
        edit { it[Keys.MIRROR_SELFIE] = enabled }

    suspend fun updateVideoQuality(quality: VideoQualityOption) =
        edit { it[Keys.VIDEO_QUALITY] = quality.name }

    suspend fun updateVideoFps(fps: VideoFpsOption) =
        edit { it[Keys.VIDEO_FPS] = fps.name }

    suspend fun updateVideoCodec(codec: VideoCodecOption) =
        edit { it[Keys.VIDEO_CODEC] = codec.name }

    suspend fun updateRearPhotoResolution(resolution: RearPhotoResolutionOption) =
        edit { it[Keys.REAR_PHOTO_RESOLUTION] = resolution.name }

    suspend fun updateFrontPhotoResolution(resolution: FrontPhotoResolutionOption) =
        edit { it[Keys.FRONT_PHOTO_RESOLUTION] = resolution.name }

    suspend fun updateRaw(enabled: Boolean) =
        edit { it[Keys.ENABLE_RAW] = enabled }

    suspend fun updateMirrorless(enabled: Boolean) =
        edit { it[Keys.ENABLE_MIRRORLESS] = enabled }

    suspend fun updateHiRes(enabled: Boolean) =
        edit { it[Keys.ENABLE_HI_RES] = enabled }

    suspend fun updateDefaultFilter(filterId: String, intensity: Float) = edit {
        it[Keys.DEFAULT_FILTER_ID] = filterId
        it[Keys.DEFAULT_FILTER_INTENSITY] = intensity.coerceIn(0f, 1f)
    }

    suspend fun updateHdrMode(mode: HdrMode) =
        edit { it[Keys.HDR_MODE] = mode.name }

    suspend fun updateActiveProfileId(id: String) =
        edit { it[Keys.ACTIVE_PROFILE_ID] = id }

    suspend fun updateActiveLutId(id: String) =
        edit { it[Keys.ACTIVE_LUT_ID] = id }

    suspend fun updateLutIntensity(intensity: Float) =
        edit { it[Keys.LUT_INTENSITY] = intensity.coerceIn(0f, 1f) }

    suspend fun updatePeakingEnabled(enabled: Boolean) =
        edit { it[Keys.PEAKING_ENABLED] = enabled }

    suspend fun updatePeakingColor(color: PeakingColor) =
        edit { it[Keys.PEAKING_COLOR] = color.name }

    suspend fun updatePeakingSensitivity(sensitivity: Float) =
        edit { it[Keys.PEAKING_SENSITIVITY] = sensitivity.coerceIn(0f, 1f) }

    suspend fun updateZebraEnabled(enabled: Boolean) =
        edit { it[Keys.ZEBRA_ENABLED] = enabled }

    suspend fun updateZebraThreshold(threshold: Float) =
        edit { it[Keys.ZEBRA_THRESHOLD] = threshold.coerceIn(0.70f, 1.0f) }

    suspend fun updateFrameGuide(guide: FrameGuideOption) =
        edit { it[Keys.FRAME_GUIDE] = guide.name }

    suspend fun updateFrameGuideOpacity(opacity: Float) =
        edit { it[Keys.FRAME_GUIDE_OPACITY] = opacity.coerceIn(0f, 0.95f) }

    suspend fun updateAnamorphicFactor(factor: AnamorphicFactor) =
        edit { it[Keys.ANAMORPHIC_FACTOR] = factor.name }

    suspend fun updateShutterDisplayMode(mode: ShutterDisplayMode) =
        edit { it[Keys.SHUTTER_DISPLAY_MODE] = mode.name }

    suspend fun updateLivePhoto(enabled: Boolean) =
        edit { it[Keys.ENABLE_LIVE_PHOTO] = enabled }

    suspend fun updateQrScanEnabled(enabled: Boolean) =
        edit { it[Keys.ENABLE_QR_SCAN] = enabled }

    suspend fun updateQrAutoZoomEnabled(enabled: Boolean) =
        edit { it[Keys.ENABLE_QR_AUTO_ZOOM] = enabled }

    suspend fun updateRecordLutToVideo(enabled: Boolean) =
        edit { it[Keys.RECORD_LUT_TO_VIDEO] = enabled }

    suspend fun updateVideoDynamicRange(range: VideoDynamicRangeOption) =
        edit { it[Keys.VIDEO_DYNAMIC_RANGE] = range.name }

    suspend fun updateVideoBitrate(bitrate: VideoBitrateOption) =
        edit { it[Keys.VIDEO_BITRATE] = bitrate.name }

    suspend fun updateFalseColorEnabled(enabled: Boolean) =
        edit { it[Keys.FALSE_COLOR_ENABLED] = enabled }

    suspend fun updateWaveformEnabled(enabled: Boolean) =
        edit { it[Keys.WAVEFORM_ENABLED] = enabled }

    suspend fun updateShutterAngleDeg(angle: Int) =
        edit { it[Keys.SHUTTER_ANGLE_DEG] = angle.coerceIn(45, 360).toString() }

    suspend fun updateMicGainDb(gainDb: Float) =
        edit { it[Keys.MIC_GAIN_DB] = gainDb.coerceIn(-12f, 12f) }

    suspend fun updateWindReduction(enabled: Boolean) =
        edit { it[Keys.WIND_REDUCTION] = enabled }

    suspend fun updatePreferredAudioDeviceId(id: Int) =
        edit { it[Keys.PREFERRED_AUDIO_DEVICE_ID] = id.toString() }

    suspend fun updateSlateNamingTemplate(template: String) =
        edit { it[Keys.SLATE_NAMING_TEMPLATE] = template.take(64) }

    suspend fun updateSelectedPhysicalLensId(id: String?) =
        edit { it[Keys.SELECTED_PHYSICAL_LENS_ID] = id.orEmpty() }

    suspend fun updateAstroMode(enabled: Boolean) =
        edit { it[Keys.ENABLE_ASTRO_MODE] = enabled }

    suspend fun updateActiveSoocId(id: String) =
        edit { it[Keys.ACTIVE_SOOC_ID] = id }

    suspend fun updateSoocIntensity(intensity: Float) =
        edit { it[Keys.SOOC_INTENSITY] = intensity.coerceIn(0f, 1f) }

    suspend fun updateSimulatedAperture(aperture: Float) =
        edit { it[Keys.SIMULATED_APERTURE] = aperture.coerceIn(1.4f, 16f) }

    suspend fun updateBokehShape(shape: BokehShape) =
        edit { it[Keys.BOKEH_SHAPE] = shape.name }

    suspend fun restoreFromBackup(s: CameraSettings) = edit { prefs ->
        prefs[Keys.ASPECT_RATIO] = s.aspectRatio.name
        prefs[Keys.VIDEO_ASPECT_RATIO] = s.videoAspectRatio.name
        prefs[Keys.GRID_MODE] = s.gridMode.name
        prefs[Keys.HORIZON_LEVEL] = s.showHorizonLevel
        prefs[Keys.WATERMARK] = s.enableWatermark
        prefs[Keys.WATERMARK_STYLE] = s.watermarkStyle.name
        prefs[Keys.WATERMARK_FRAME_MODE] = s.watermarkFrameMode.name
        prefs[Keys.CUSTOM_DEVICE_LABEL] = s.customDeviceLabel
        prefs[Keys.HISTOGRAM] = s.showHistogram
        prefs[Keys.VU_METER] = s.showVuMeter
        prefs[Keys.SHUTTER_SOUND] = s.shutterSound
        prefs[Keys.HAPTIC_ENABLED] = s.hapticEnabled
        prefs[Keys.MIRROR_SELFIE] = s.mirrorSelfie
        prefs[Keys.VIDEO_QUALITY] = s.videoQuality.name
        prefs[Keys.VIDEO_FPS] = s.videoFps.name
        prefs[Keys.VIDEO_CODEC] = s.videoCodec.name
        prefs[Keys.REAR_PHOTO_RESOLUTION] = s.rearPhotoResolution.name
        prefs[Keys.FRONT_PHOTO_RESOLUTION] = s.frontPhotoResolution.name
        prefs[Keys.VIDEO_DYNAMIC_RANGE] = s.videoDynamicRange.name
        prefs[Keys.VIDEO_BITRATE] = s.videoBitrate.name
        prefs[Keys.RECORD_LUT_TO_VIDEO] = s.recordLutToVideo
        prefs[Keys.FALSE_COLOR_ENABLED] = s.falseColorEnabled
        prefs[Keys.WAVEFORM_ENABLED] = s.waveformEnabled
        prefs[Keys.SHUTTER_ANGLE_DEG] = s.shutterAngleDeg.toString()
        prefs[Keys.MIC_GAIN_DB] = s.micGainDb
        prefs[Keys.WIND_REDUCTION] = s.windReductionEnabled
        prefs[Keys.SLATE_NAMING_TEMPLATE] = s.slateNamingTemplate
        prefs[Keys.ENABLE_RAW] = s.enableRaw
        prefs[Keys.ENABLE_MIRRORLESS] = s.enableMirrorless
        prefs[Keys.ENABLE_HI_RES] = s.enableHiRes
        prefs[Keys.HDR_MODE] = s.hdrMode.name
        prefs[Keys.ACTIVE_PROFILE_ID] = s.activeProfileId
        prefs[Keys.ACTIVE_LUT_ID] = s.activeLutId
        prefs[Keys.LUT_INTENSITY] = s.lutIntensity.coerceIn(0f, 1f)
        prefs[Keys.PEAKING_ENABLED] = s.peakingEnabled
        prefs[Keys.PEAKING_COLOR] = s.peakingColor.name
        prefs[Keys.PEAKING_SENSITIVITY] = s.peakingSensitivity
        prefs[Keys.ZEBRA_ENABLED] = s.zebraEnabled
        prefs[Keys.ZEBRA_THRESHOLD] = s.zebraThreshold
        prefs[Keys.FRAME_GUIDE] = s.frameGuide.name
        prefs[Keys.FRAME_GUIDE_OPACITY] = s.frameGuideOpacity
        prefs[Keys.ANAMORPHIC_FACTOR] = s.anamorphicFactor.name
        prefs[Keys.SHUTTER_DISPLAY_MODE] = s.shutterDisplayMode.name
        prefs[Keys.ENABLE_LIVE_PHOTO] = s.enableLivePhoto
        prefs[Keys.ENABLE_QR_SCAN] = s.enableQrScan
        prefs[Keys.ENABLE_QR_AUTO_ZOOM] = s.enableQrAutoZoom
        prefs[Keys.ENABLE_ASTRO_MODE] = s.enableAstroMode
        prefs[Keys.ACTIVE_SOOC_ID] = s.activeSoocId
        prefs[Keys.SOOC_INTENSITY] = s.soocIntensity
        prefs[Keys.SIMULATED_APERTURE] = s.simulatedAperture
        prefs[Keys.BOKEH_SHAPE] = s.bokehShape.name
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.luminaSettingsDataStore.edit(block)
    }
}
