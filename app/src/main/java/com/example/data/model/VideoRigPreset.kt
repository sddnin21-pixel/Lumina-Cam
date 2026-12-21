package com.example.data.model

import org.json.JSONObject

/**
 * Complete Blackmagic-style video rig preset capturing recording pipeline settings,
 * color/LUT selection, monitoring tools, shutter angle, and audio preferences.
 */
data class VideoRigPreset(
    val id: String,
    val name: String,
    val videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P,
    val videoFps: VideoFpsOption = VideoFpsOption.FPS_24,
    val videoCodec: VideoCodecOption = VideoCodecOption.HEVC,
    val videoDynamicRange: VideoDynamicRangeOption = VideoDynamicRangeOption.SDR_8BIT,
    val videoBitrate: VideoBitrateOption = VideoBitrateOption.HIGH_35M,
    val shutterAngleDeg: Int = 180,
    val activeLutId: String = BuiltInLuts.ID_NONE,
    val lutIntensity: Float = 1f,
    val recordLutToVideo: Boolean = false,
    val frameGuide: FrameGuideOption = FrameGuideOption.OFF,
    val anamorphicFactor: AnamorphicFactor = AnamorphicFactor.X1_0,
    val peakingEnabled: Boolean = false,
    val zebraEnabled: Boolean = false,
    val falseColorEnabled: Boolean = false,
    val waveformEnabled: Boolean = false,
    val windReductionEnabled: Boolean = false,
    val micGainDb: Float = 0f,
    val slateNamingTemplate: String = SlateMetadata.DEFAULT_TEMPLATE,
    val isCustom: Boolean = true
) {
    fun toJsonString(): String = JSONObject().apply {
        put("schemaVersion", 1)
        put("app", "LuminaCam")
        put("type", "video_rig_preset")
        put("id", id)
        put("name", name)
        put("videoQuality", videoQuality.name)
        put("videoFps", videoFps.name)
        put("videoCodec", videoCodec.name)
        put("videoDynamicRange", videoDynamicRange.name)
        put("videoBitrate", videoBitrate.name)
        put("shutterAngleDeg", shutterAngleDeg)
        put("activeLutId", activeLutId)
        put("lutIntensity", lutIntensity.toDouble())
        put("recordLutToVideo", recordLutToVideo)
        put("frameGuide", frameGuide.name)
        put("anamorphicFactor", anamorphicFactor.name)
        put("peakingEnabled", peakingEnabled)
        put("zebraEnabled", zebraEnabled)
        put("falseColorEnabled", falseColorEnabled)
        put("waveformEnabled", waveformEnabled)
        put("windReductionEnabled", windReductionEnabled)
        put("micGainDb", micGainDb.toDouble())
        put("slateNamingTemplate", slateNamingTemplate)
    }.toString(2)

    companion object {
        val BUILT_INS: List<VideoRigPreset> = listOf(
            VideoRigPreset(
                id = "cinema_24_hlg",
                name = "Cinema 4K 24 HLG",
                videoQuality = VideoQualityOption.UHD_4K,
                videoFps = VideoFpsOption.FPS_24,
                videoCodec = VideoCodecOption.HEVC,
                videoDynamicRange = VideoDynamicRangeOption.HLG_10BIT,
                videoBitrate = VideoBitrateOption.ULTRA_60M,
                shutterAngleDeg = 180,
                frameGuide = FrameGuideOption.SCOPE_239,
                zebraEnabled = true,
                waveformEnabled = true,
                isCustom = false
            ),
            VideoRigPreset(
                id = "run_and_gun_30",
                name = "Run & Gun 1080p30",
                videoQuality = VideoQualityOption.FHD_1080P,
                videoFps = VideoFpsOption.FPS_30,
                videoCodec = VideoCodecOption.H264,
                videoDynamicRange = VideoDynamicRangeOption.SDR_8BIT,
                videoBitrate = VideoBitrateOption.HIGH_35M,
                shutterAngleDeg = 180,
                windReductionEnabled = true,
                recordLutToVideo = true,
                isCustom = false
            ),
            VideoRigPreset(
                id = "slowmo_60",
                name = "Slow-Mo 60fps",
                videoQuality = VideoQualityOption.FHD_1080P,
                videoFps = VideoFpsOption.FPS_60,
                videoCodec = VideoCodecOption.HEVC,
                videoDynamicRange = VideoDynamicRangeOption.SDR_8BIT,
                videoBitrate = VideoBitrateOption.ULTRA_60M,
                shutterAngleDeg = 180,
                peakingEnabled = true,
                isCustom = false
            )
        )

        fun fromJsonString(raw: String, isCustom: Boolean = true): Result<VideoRigPreset> = runCatching {
            val obj = JSONObject(raw)
            val name = obj.optString("name").trim().ifBlank { "Rig Preset" }
            val id = obj.optString("id").trim().ifBlank { "rig_${System.currentTimeMillis()}" }
            VideoRigPreset(
                id = id,
                name = name,
                videoQuality = enumOr(obj.optString("videoQuality"), VideoQualityOption.FHD_1080P),
                videoFps = enumOr(obj.optString("videoFps"), VideoFpsOption.FPS_30),
                videoCodec = enumOr(obj.optString("videoCodec"), VideoCodecOption.H264),
                videoDynamicRange = enumOr(obj.optString("videoDynamicRange"), VideoDynamicRangeOption.SDR_8BIT),
                videoBitrate = enumOr(obj.optString("videoBitrate"), VideoBitrateOption.AUTO),
                shutterAngleDeg = obj.optInt("shutterAngleDeg", 180).coerceIn(45, 360),
                activeLutId = obj.optString("activeLutId", BuiltInLuts.ID_NONE),
                lutIntensity = obj.optDouble("lutIntensity", 1.0).toFloat().coerceIn(0f, 1f),
                recordLutToVideo = obj.optBoolean("recordLutToVideo", false),
                frameGuide = enumOr(obj.optString("frameGuide"), FrameGuideOption.OFF),
                anamorphicFactor = enumOr(obj.optString("anamorphicFactor"), AnamorphicFactor.X1_0),
                peakingEnabled = obj.optBoolean("peakingEnabled", false),
                zebraEnabled = obj.optBoolean("zebraEnabled", false),
                falseColorEnabled = obj.optBoolean("falseColorEnabled", false),
                waveformEnabled = obj.optBoolean("waveformEnabled", false),
                windReductionEnabled = obj.optBoolean("windReductionEnabled", false),
                micGainDb = obj.optDouble("micGainDb", 0.0).toFloat().coerceIn(-12f, 12f),
                slateNamingTemplate = obj.optString("slateNamingTemplate", SlateMetadata.DEFAULT_TEMPLATE)
                    .ifBlank { SlateMetadata.DEFAULT_TEMPLATE },
                isCustom = isCustom
            )
        }

        private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
            runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
    }
}
