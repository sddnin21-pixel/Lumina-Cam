package com.example.data.model

import android.net.Uri
import android.util.Range
import androidx.annotation.StringRes
import com.example.R

enum class MainTab(val label: String) {
    CAMERA("Máy ảnh"),
    GALLERY("Thư viện"),
    SETTINGS("Cài đặt")
}

enum class CameraMode(@StringRes val labelRes: Int) {
    PRO(R.string.mode_pro),
    PHOTO(R.string.mode_photo),
    PORTRAIT(R.string.mode_portrait),
    VIDEO(R.string.mode_video),
    VIDEO_PRO(R.string.mode_video_pro),
    NIGHT(R.string.mode_night);

    val isVideoGroup: Boolean
        get() = this == VIDEO || this == VIDEO_PRO

    val isPhotoGroup: Boolean
        get() = this == PHOTO || this == PRO

    val isProControlsEnabled: Boolean
        get() = this == PRO || this == VIDEO_PRO

    companion object {
        val CAROUSEL_MODES: List<CameraMode> = listOf(PHOTO, PORTRAIT, VIDEO, NIGHT)
    }
}

enum class FlashMode {
    OFF, AUTO, ON, TORCH
}

enum class AspectRatioCategory {
    PORTRAIT, SQUARE, LANDSCAPE, CINEMA, FULL
}

enum class AspectRatioOption(
    val label: String,
    val ratioValue: Float?,
    val category: AspectRatioCategory,
    val isNativeVideoSensorRatio: Boolean = false
) {
    RATIO_4_3("3:4", 3f / 4f, AspectRatioCategory.PORTRAIT, isNativeVideoSensorRatio = true),
    RATIO_16_9("9:16", 9f / 16f, AspectRatioCategory.PORTRAIT, isNativeVideoSensorRatio = true),
    RATIO_4_5("4:5", 4f / 5f, AspectRatioCategory.PORTRAIT),
    RATIO_2_3("2:3", 2f / 3f, AspectRatioCategory.PORTRAIT),
    RATIO_1_1("1:1", 1f, AspectRatioCategory.SQUARE),
    RATIO_4_3_LAND("4:3", 4f / 3f, AspectRatioCategory.LANDSCAPE),
    RATIO_3_2("3:2", 3f / 2f, AspectRatioCategory.LANDSCAPE),
    RATIO_16_9_LAND("16:9", 16f / 9f, AspectRatioCategory.LANDSCAPE),
    RATIO_21_9("21:9", 21f / 9f, AspectRatioCategory.CINEMA),
    RATIO_239_1("2.39:1", 2.39f, AspectRatioCategory.CINEMA),
    FULL("Full", null, AspectRatioCategory.FULL, isNativeVideoSensorRatio = true);

    val usesWideSensor: Boolean
        get() = when (this) {
            RATIO_16_9, RATIO_16_9_LAND, RATIO_21_9, RATIO_239_1, FULL -> true
            else -> false
        }

    val needsVideoMatteFrame: Boolean
        get() = ratioValue != null && !isNativeVideoSensorRatio
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3s"),
    SEC_5(5, "5s"),
    SEC_10(10, "10s")
}

enum class TopControlMenu {
    NONE, FLASH, ASPECT_RATIO, TIMER
}

enum class GridMode(@StringRes val labelRes: Int) {
    OFF(R.string.grid_off),
    THIRDS(R.string.grid_thirds),
    GOLDEN(R.string.grid_golden),
    DIAGONAL(R.string.grid_diagonal)
}

enum class HdrMode(val label: String, val frameCount: Int) {
    ZSL("ZSL", 1),
    HDR_PLUS("HDR+", 3),
    HDR_ENHANCED("HDR+E", 5)
}

enum class WatermarkStyle(@StringRes val labelRes: Int) {
    WHITE(R.string.watermark_white),
    MATTE_BLACK(R.string.watermark_matte_black)
}

enum class BokehShape(val label: String) {
    CIRCULAR("Tròn"),
    OCTAGON("Bát giác"),
    SWIRLY("Xoáy nhẹ")
}

enum class VideoCodecOption(val label: String) {
    H264("H.264"),
    HEVC("HEVC")
}

enum class VideoDynamicRangeOption(val label: String) {
    SDR_8BIT("SDR 8-bit"),
    HLG_10BIT("HLG 10-bit")
}

enum class VideoBitrateOption(val label: String, val bps: Int) {
    AUTO("Tự động", 0),
    HIGH_35M("35 Mbps", 35_000_000),
    ULTRA_60M("60 Mbps", 60_000_000),
    PRO_100M("100 Mbps", 100_000_000)
}

enum class ShutterAngleOption(val degrees: Int, val label: String) {
    A45(45, "45°"),
    A90(90, "90°"),
    A180(180, "180°"),
    A270(270, "270°"),
    A360(360, "360°")
}

data class PhysicalLensInfo(
    val cameraId: String,
    val label: String,
    val focalLengthMm: Float
)

data class AudioDeviceInfoUi(
    val id: Int,
    val label: String,
    val isExternal: Boolean
)

data class ThermalWarningState(
    val severity: Int, // 0=ok, 1=warm, 2=hot/critical
    val batteryPercent: Int,
    val batteryTempC: Float,
    val message: String
)

enum class PeakingColor(val label: String, val rgb: Triple<Float, Float, Float>) {
    GREEN("Xanh lá", Triple(0.19f, 0.82f, 0.35f)),
    RED("Đỏ", Triple(1.0f, 0.27f, 0.23f)),
    YELLOW("Vàng", Triple(1.0f, 0.84f, 0.04f))
}

enum class FrameGuideOption(val label: String, val ratio: Float?) {
    OFF("Tắt", null),
    SCOPE_239("2.39:1", 2.39f),
    CINEMA_235("2.35:1", 2.35f),
    FLAT_185("1.85:1", 1.85f),
    HD_16_9("16:9", 16f / 9f),
    VERTICAL_9_16("9:16", 9f / 16f)
}

enum class AnamorphicFactor(val label: String, val factor: Float) {
    X1_0("1.0×", 1.0f),
    X1_33("1.33×", 1.33f),
    X1_55("1.55×", 1.55f),
    X2_0("2.0×", 2.0f)
}

enum class ShutterDisplayMode {
    SPEED, ANGLE
}

enum class WhiteBalancePreset(
    @StringRes val labelRes: Int,
    val shortLabel: String,
    val awbMode: Int,
    val kelvin: Int
) {
    AUTO(R.string.wb_auto, "AWB", 1, 5500),
    DAYLIGHT(R.string.wb_daylight, "5500K", 5, 5500),
    CLOUDY(R.string.wb_cloudy, "6500K", 6, 6500),
    TUNGSTEN(R.string.wb_tungsten, "3200K", 2, 3200),
    FLUORESCENT(R.string.wb_fluorescent, "4000K", 3, 4000)
}

enum class RearPhotoResolutionOption(val label: String, val targetMp: Int?) {
    AUTO("Tự động", null),
    MP_12("12MP", 12),
    MP_50("50MP", 50),
    MP_108("108MP", 108)
}

enum class FrontPhotoResolutionOption(val label: String, val targetMp: Int?) {
    AUTO("Tự động", null),
    MP_8("8MP", 8),
    MP_12("12MP", 12),
    MP_50("50MP", 50)
}

enum class VideoQualityOption(val label: String, val approxBitrateMbps: Float) {
    SD_480P("480p", 5f),
    HD_720P("720p", 10f),
    FHD_1080P("1080p", 22f),
    QHD_2K("2K", 36f),
    UHD_4K("4K", 55f)
}

enum class VideoFpsOption(val fps: Int, val label: String) {
    FPS_24(24, "24fps"),
    FPS_25(25, "25fps"),
    FPS_30(30, "30fps"),
    FPS_60(60, "60fps"),
    FPS_120(120, "120fps")
}

enum class ProControlTab {
    NONE, EV, ISO, SHUTTER, WB, MF
}

enum class AiFramingStage {
    OFF,
    ANALYZING,
    GUIDING,
    LOCKED_ZOOM,
    SUGGESTION
}

enum class QrContentType {
    URL, WIFI, PHONE, SMS, EMAIL, GEO, CONTACT, CALENDAR, TEXT
}

data class QrDetectionState(
    val rawValue: String,
    val contentType: QrContentType,
    val displayTitle: String,
    val displaySubtitle: String,
    val actionLabel: String,
    val wifiPassword: String? = null,
    val normCenterX: Float? = null,
    val normCenterY: Float? = null,
    val normLeft: Float? = null,
    val normTop: Float? = null,
    val normRight: Float? = null,
    val normBottom: Float? = null,
    val boxWidthFraction: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AiFramingState(
    val stage: AiFramingStage = AiFramingStage.OFF,
    val advice: AiSceneAdvice? = null,
    val subjectX: Float = 0.5f,
    val subjectY: Float = 0.5f,
    val targetX: Float = 0.333f,
    val targetY: Float = 0.333f,
    val targetOffsetX: Float = 0f,
    val targetOffsetY: Float = 0f,
    val isAligned: Boolean = false,
    val autoZoomApplied: Boolean = false,
    val previousSoocId: String? = null,
    val errorText: String? = null
)

data class RackFocusState(
    val pointA: Float? = null,
    val pointB: Float? = null,
    val durationSec: Int = 2,
    val isPulling: Boolean = false,
    val activeTarget: String? = null
)

data class RefocusSidecarMeta(
    val originalPath: String,
    val maskPath: String,
    val aperture: Float,
    val bokehShape: BokehShape,
    val focusX: Float,
    val focusY: Float,
    val focusDepth: Float // 0 = foreground, 1 = background
)

data class CameraCapabilities(
    val minZoom: Float = 1f,
    val maxZoom: Float = 4f,
    val hasFlash: Boolean = false,
    val supportsUltraWide: Boolean = false,
    val supportsRaw: Boolean = false,
    val rawBitDepthBadge: String = "YUV CLEAN",
    val supportsEdgeOff: Boolean = false,
    val supportsNoiseOff: Boolean = false,
    val supportsHiRes: Boolean = false,
    val supportsHdrExtension: Boolean = false,
    val supportsBokehExtension: Boolean = false,
    val supportsNightExtension: Boolean = false,
    val supports480p: Boolean = true,
    val supports720p: Boolean = true,
    val supports1080p: Boolean = true,
    val supports2k: Boolean = false,
    val supports4k: Boolean = false,
    val supports60fps: Boolean = false,
    val supports120fps: Boolean = false,
    val supportsHlg10Bit: Boolean = false,
    val supportedRearPhotoResolutions: Set<RearPhotoResolutionOption> = setOf(RearPhotoResolutionOption.AUTO),
    val supportedFrontPhotoResolutions: Set<FrontPhotoResolutionOption> = setOf(FrontPhotoResolutionOption.AUTO),
    val physicalLensIds: List<PhysicalLensInfo> = emptyList(),
    val isoRange: Range<Int>? = null,
    val exposureTimeRangeNs: Range<Long>? = null,
    val minFocusDistance: Float = 0f,
    val exposureCompRange: Range<Int>? = null,
    val exposureCompStep: Float = 0f,
    val availableZoomPresets: List<Float> = listOf(1f, 2f)
)

data class ProSettings(
    val isManualIso: Boolean = false,
    val iso: Int = 100,
    val isManualShutter: Boolean = false,
    val shutterSpeedNs: Long = 8_333_333L,
    val isManualFocus: Boolean = false,
    val focusDistance: Float = 0f,
    val whiteBalance: WhiteBalancePreset = WhiteBalancePreset.AUTO,
    val isManualWb: Boolean = false,
    val wbKelvin: Int = 5500,
    val wbTint: Float = 0f,
    val isAeLocked: Boolean = false,
    val isWbLocked: Boolean = false,
    val evIndex: Int = 0
) {
    val isFullyAuto: Boolean
        get() = !isManualIso && !isManualShutter && !isManualFocus && !isManualWb &&
            !isAeLocked && !isWbLocked &&
            whiteBalance == WhiteBalancePreset.AUTO && evIndex == 0 && wbTint == 0f
}

data class CameraSettings(
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val videoAspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val gridMode: GridMode = GridMode.THIRDS,
    val showHorizonLevel: Boolean = true,
    val enableWatermark: Boolean = false,
    val watermarkStyle: WatermarkStyle = WatermarkStyle.WHITE,
    val watermarkFrameMode: WatermarkFrameMode = WatermarkFrameMode.OFF,
    val customDeviceLabel: String = "",
    val showHistogram: Boolean = true,
    val showVuMeter: Boolean = true,
    val shutterSound: Boolean = true,
    val hapticEnabled: Boolean = true,
    val mirrorSelfie: Boolean = true,
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P,
    val videoFps: VideoFpsOption = VideoFpsOption.FPS_30,
    val videoCodec: VideoCodecOption = VideoCodecOption.H264,
    val rearPhotoResolution: RearPhotoResolutionOption = RearPhotoResolutionOption.AUTO,
    val frontPhotoResolution: FrontPhotoResolutionOption = FrontPhotoResolutionOption.AUTO,
    val enableRaw: Boolean = false,
    val enableMirrorless: Boolean = false,
    val enableHiRes: Boolean = false,
    val defaultFilterId: String = "original",
    val defaultFilterIntensity: Float = 1f,
    // GCam & Blackmagic upgrades
    val hdrMode: HdrMode = HdrMode.HDR_PLUS,
    val activeProfileId: String = "leica_vibrant",
    val activeLutId: String = BuiltInLuts.ID_NONE,
    val lutIntensity: Float = 1f,
    val peakingEnabled: Boolean = false,
    val peakingColor: PeakingColor = PeakingColor.GREEN,
    val peakingSensitivity: Float = 0.55f,
    val zebraEnabled: Boolean = false,
    val zebraThreshold: Float = 0.90f,
    val frameGuide: FrameGuideOption = FrameGuideOption.OFF,
    val frameGuideOpacity: Float = 0.55f,
    val anamorphicFactor: AnamorphicFactor = AnamorphicFactor.X1_0,
    val shutterDisplayMode: ShutterDisplayMode = ShutterDisplayMode.ANGLE,
    val enableLivePhoto: Boolean = false,
    val enableQrScan: Boolean = true,
    val enableQrAutoZoom: Boolean = true,
    // Tier 1: Video LUT bake & 10-bit
    val recordLutToVideo: Boolean = false,
    val videoDynamicRange: VideoDynamicRangeOption = VideoDynamicRangeOption.SDR_8BIT,
    val videoBitrate: VideoBitrateOption = VideoBitrateOption.AUTO,
    // Tier 2: Cinema monitoring, shutter angle, audio & naming template
    val falseColorEnabled: Boolean = false,
    val waveformEnabled: Boolean = false,
    val shutterAngleDeg: Int = 180,
    val micGainDb: Float = 0f,
    val windReductionEnabled: Boolean = false,
    val preferredAudioDeviceId: Int = -1,
    val slateNamingTemplate: String = "{REEL}_S{SCENE}_T{TAKE}_{DATE}",
    // Tier 3: Physical lens & Astro
    val selectedPhysicalLensId: String? = null,
    val enableAstroMode: Boolean = false,
    // Stage 2: SOOC & DSLR Bokeh
    val activeSoocId: String = "natural",
    val soocIntensity: Float = 1f,
    val simulatedAperture: Float = 2.8f,
    val bokehShape: BokehShape = BokehShape.CIRCULAR
)

data class FocusReticleState(
    val xFraction: Float,
    val yFraction: Float,
    val isLocked: Boolean = false,
    val evOffset: Float = 0f,
    val shadowOffset: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val isVideo: Boolean = false,
    val hasRefocusData: Boolean = false,
    val isMotionPhoto: Boolean = false,
    val dateModifiedSec: Long = 0L
) {
    val stableKey: String
        get() = "${if (isVideo) "v" else "i"}_$id"
}

data class ExifMetadata(
    val resolution: String = "—",
    val fileSize: String = "—",
    val format: String = "—",
    val focalLength: String = "—",
    val aperture: String = "—",
    val shutterSpeed: String = "—",
    val iso: String = "—",
    val dateTime: String = "—",
    val device: String = "—",
    val profileOrLut: String = "—",
    val slateOrCodec: String = "—"
)

data class CameraUiState(
    val activeTab: MainTab = MainTab.CAMERA,
    val currentMode: CameraMode = CameraMode.PHOTO,
    val isFrontCamera: Boolean = false,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val activeTopMenu: TopControlMenu = TopControlMenu.NONE,
    val countdownRemaining: Int = 0,
    val zoomRatio: Float = 1f,
    val showZoomDial: Boolean = false,
    val activeFilterId: String = "original",
    val filterIntensity: Float = 1f,
    val showFilterStrip: Boolean = false,
    val activeProTab: ProControlTab = ProControlTab.NONE,
    val proSettings: ProSettings = ProSettings(),
    val settings: CameraSettings = CameraSettings(),
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val recordingDurationSec: Long = 0L,
    val isMicEnabled: Boolean = true,
    val isCapturing: Boolean = false,
    val isRecordingLivePhoto: Boolean = false,
    val livePhotoSecondsRemaining: Int = 0,
    val showShutterFlash: Boolean = false,
    val activeExtensionBadge: String? = null,
    val focusReticle: FocusReticleState? = null,
    val showQuickSettings: Boolean = false,
    val statusBanner: String? = null,
    val latestMedia: MediaItem? = null,
    val galleryItems: List<MediaItem> = emptyList(),
    val histogramBins: List<Float> = emptyList(),
    val deviceRotationDeg: Int = 0,
    val rollAngleDeg: Float = 0f,
    val pitchAngleDeg: Float = 0f,
    val isLevelAligned: Boolean = false,
    // GCam Mod China state
    val builtInProfiles: List<GCamConfigProfile> = GCamPresets.ALL,
    val customProfiles: List<GCamConfigProfile> = emptyList(),
    val libPatcher: LibPatcherParams = GCamPresets.ALL.first().libPatcher,
    val activeProfileWarmTint: Float = GCamPresets.ALL.first().warmTint,
    val shadowSliderOffset: Float = 0f,
    val showConfigSheet: Boolean = false,
    val showLibPatcherSheet: Boolean = false,
    val isStackingHdr: Boolean = false,
    // Blackmagic Cinema state
    val customLuts: List<Pair<String, String>> = emptyList(),
    val activeLutData: LutData3D? = null,
    val showLutSheet: Boolean = false,
    val showCinemaAssistSheet: Boolean = false,
    val showSlateDialog: Boolean = false,
    val slate: SlateMetadata = SlateMetadata(),
    val rackFocus: RackFocusState = RackFocusState(),
    val audioLeftDb: Float = -40f,
    val audioRightDb: Float = -40f,
    val audioPeakDb: Float = -40f,
    val storageFreeGb: Float = 0f,
    val storageEstMinutes: Int = 0,
    // Stage 2: Doka AI Framing, Film Canister & SOOC
    val aiFraming: AiFramingState = AiFramingState(),
    val customSoocRecipes: List<SoocPreset> = emptyList(),
    val activeSoocParams: SoocParams = SoocPresets.ALL.first().params,
    val showSoocSheet: Boolean = false,
    val showFilmStripQuick: Boolean = false,
    val portraitFocusX: Float = 0.5f,
    val portraitFocusY: Float = 0.45f,
    // Stage 3: Settings & BYOK AI
    val aiConfig: AiConfig = AiConfig(),
    val hasApiKey: Boolean = false,
    val apiKeyMasked: String = "",
    val showAiConfigSheet: Boolean = false,
    val aiTestInProgress: Boolean = false,
    val aiTestResult: AiTestResult? = null,
    val aiFetchedModels: List<AiModelInfo> = emptyList(),
    val aiFetchingModels: Boolean = false,
    val aiModelsError: String? = null,
    val galleryCritique: AiPhotoCritique? = null,
    val galleryCritiqueLoading: Boolean = false,
    val galleryCritiqueError: String? = null,
    val cacheSizeBytes: Long = 0L,
    val qrDetection: QrDetectionState? = null,
    val qrAutoZoomApplied: Boolean = false,
    // Tier 2/3/4 runtime state
    val waveformData: List<Float> = emptyList(),
    val audioInputDevices: List<AudioDeviceInfoUi> = emptyList(),
    val videoRigPresets: List<VideoRigPreset> = emptyList(),
    val astroProgress: Float = 0f,
    val thermalWarning: ThermalWarningState? = null
) {
    val activeAspectRatio: AspectRatioOption
        get() = if (currentMode.isVideoGroup) settings.videoAspectRatio else settings.aspectRatio
}
