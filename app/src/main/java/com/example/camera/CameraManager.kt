package com.example.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.media.CamcorderProfile
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.data.model.AspectRatioOption
import com.example.data.model.CameraCapabilities
import com.example.data.model.CameraMode
import com.example.data.model.CameraSettings
import com.example.data.model.FlashMode
import com.example.data.model.ProSettings
import com.example.data.model.QrDetectionState
import com.example.data.model.SlateMetadata
import com.example.data.model.VideoQualityOption
import com.example.data.repository.MediaStoreRepository
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
class CameraManager(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var qrAnalysis: ImageAnalysis? = null
    private var qrAnalyzer: QrAndFrameAnalyzer? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var videoLutProcessor: com.example.gl.VideoLutEffectProcessor? = null
    private var activeRecording: Recording? = null
    private var activeLivePhotoRecording: Recording? = null
    private var previewSurface: Surface? = null
    private var lastRawSupport: RawSensorSupport? = null
    private val videoCapsCache = ConcurrentHashMap<String, CachedVideoCaps>()
    @Volatile
    private var cachedRearPhotoRes: Set<com.example.data.model.RearPhotoResolutionOption>? = null
    @Volatile
    private var cachedFrontPhotoRes: Set<com.example.data.model.FrontPhotoResolutionOption>? = null
    private val rearJpegSizes = mutableMapOf<com.example.data.model.RearPhotoResolutionOption, Size>()
    private val frontJpegSizes = mutableMapOf<com.example.data.model.FrontPhotoResolutionOption, Size>()

    private data class CachedVideoCaps(
        val hasAnyEncoderProfile: Boolean,
        val supportedQualities: List<Quality> = emptyList(),
        val supports480p: Boolean = false,
        val supports720p: Boolean = false,
        val supports1080p: Boolean = false,
        val supports2k: Boolean = false,
        val supports4k: Boolean = false,
        val supportsHlg10Bit: Boolean = false
    )

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    @Volatile
    private var lastVideoBufferRotationDeg: Int = 90
    @Volatile
    private var lastVideoGradeParams: com.example.gl.VideoGradeParams = com.example.gl.VideoGradeParams()

    fun updateVideoGradeParams(params: com.example.gl.VideoGradeParams) {
        val merged = params.copy(cropBufferRotationDeg = lastVideoBufferRotationDeg)
        lastVideoGradeParams = merged
        videoLutProcessor?.updateGradeParams(merged)
    }

    var currentTargetRotation: Int = Surface.ROTATION_0
        set(value) {
            field = value
            imageCapture?.targetRotation = value
            videoCapture?.targetRotation = value
            qrAnalysis?.targetRotation = value
            camera?.cameraInfo?.let { info ->
                lastVideoBufferRotationDeg = runCatching { info.getSensorRotationDegrees(value) }.getOrDefault(90)
                videoLutProcessor?.updateGradeParams(
                    lastVideoGradeParams.copy(cropBufferRotationDeg = lastVideoBufferRotationDeg)
                )
            }
        }

    suspend fun initialize(): Boolean {
        return try {
            val provider = getCameraProvider()
            cameraProvider = provider
            extensionsManager = runCatching { getExtensionsManager(provider) }.getOrNull()
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun getCameraProvider(): ProcessCameraProvider =
        suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    if (cont.isActive) cont.cancel(e)
                }
            }, ContextCompat.getMainExecutor(context))
        }

    private suspend fun getExtensionsManager(provider: ProcessCameraProvider): ExtensionsManager =
        suspendCancellableCoroutine { cont ->
            val future = ExtensionsManager.getInstanceAsync(context, provider)
            future.addListener({
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    if (cont.isActive) cont.cancel(e)
                }
            }, ContextCompat.getMainExecutor(context))
        }

    data class BindResult(
        val capabilities: CameraCapabilities,
        val activeExtensionBadge: String?,
        val fallbackMessage: String? = null
    )

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        surfaceTexture: SurfaceTexture,
        mode: CameraMode,
        isFrontCamera: Boolean,
        settings: CameraSettings,
        flashMode: FlashMode,
        isQrPaused: () -> Boolean = { false },
        isAiActive: Boolean = false,
        onQrDetected: (QrDetectionState?) -> Unit = {},
        onHistogramUpdate: (List<Float>) -> Unit,
        onWaveformUpdate: ((List<Float>) -> Unit)? = null,
        onPreviewBufferChanged: (width: Int, height: Int, rotationDegrees: Int) -> Unit = { _, _, _ -> }
    ): BindResult {
        val provider = cameraProvider ?: return BindResult(CameraCapabilities(), null, "Camera chưa sẵn sàng")
        val baseSelector = if (isFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        val resolvedBaseSelector = when {
            runCatching { provider.hasCamera(baseSelector) }.getOrDefault(false) -> baseSelector
            runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) ->
                CameraSelector.DEFAULT_BACK_CAMERA
            runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) ->
                CameraSelector.DEFAULT_FRONT_CAMERA
            else -> return BindResult(CameraCapabilities(), null, "Không tìm thấy cảm biến máy ảnh")
        }

        val extMgr = extensionsManager
        val supportsBokeh = runCatching {
            extMgr?.isExtensionAvailable(resolvedBaseSelector, ExtensionMode.BOKEH) == true
        }.getOrElse {
            AppCrashLogger.logError("CameraManager", "isExtensionAvailable(BOKEH) failed", it)
            false
        }
        val supportsNight = runCatching {
            extMgr?.isExtensionAvailable(resolvedBaseSelector, ExtensionMode.NIGHT) == true
        }.getOrElse {
            AppCrashLogger.logError("CameraManager", "isExtensionAvailable(NIGHT) failed", it)
            false
        }
        val supportsHdr = runCatching {
            extMgr?.isExtensionAvailable(resolvedBaseSelector, ExtensionMode.HDR) == true
        }.getOrElse {
            AppCrashLogger.logError("CameraManager", "isExtensionAvailable(HDR) failed", it)
            false
        }

        var activeBadge: String? = null
        var fallbackMsg: String? = null

        val targetSelector = when (mode) {
            CameraMode.PORTRAIT -> if (supportsBokeh) {
                val extSelector = runCatching {
                    extMgr?.getExtensionEnabledCameraSelector(resolvedBaseSelector, ExtensionMode.BOKEH)
                }.onFailure {
                    AppCrashLogger.logError("CameraManager", "getExtensionEnabledCameraSelector(BOKEH) failed", it)
                }.getOrNull()
                if (extSelector != null) {
                    activeBadge = "BOKEH"
                    extSelector
                } else {
                    fallbackMsg = "Thiết bị không hỗ trợ Bokeh phần cứng — đang dùng chế độ tối ưu"
                    resolvedBaseSelector
                }
            } else {
                fallbackMsg = "Thiết bị không hỗ trợ Bokeh phần cứng — đang dùng chế độ tối ưu"
                resolvedBaseSelector
            }
            CameraMode.NIGHT -> if (supportsNight && !settings.enableAstroMode) {
                val extSelector = runCatching {
                    extMgr?.getExtensionEnabledCameraSelector(resolvedBaseSelector, ExtensionMode.NIGHT)
                }.onFailure {
                    AppCrashLogger.logError("CameraManager", "getExtensionEnabledCameraSelector(NIGHT) failed", it)
                }.getOrNull()
                if (extSelector != null) {
                    activeBadge = "NIGHT"
                    extSelector
                } else {
                    fallbackMsg = "Thiết bị không hỗ trợ Night Extension — đang dùng gộp khung HDR+E"
                    resolvedBaseSelector
                }
            } else if (settings.enableAstroMode) {
                activeBadge = "ASTRO"
                resolvedBaseSelector
            } else {
                fallbackMsg = "Thiết bị không hỗ trợ Night Extension — đang dùng gộp khung HDR+E"
                resolvedBaseSelector
            }
            CameraMode.PHOTO -> {
                val wantsHighResCapture = if (isFrontCamera) {
                    (settings.frontPhotoResolution.targetMp ?: 0) >= 40
                } else {
                    (settings.rearPhotoResolution.targetMp ?: 0) >= 40
                }
                if (settings.enableLivePhoto) {
                    activeBadge = "LIVE"
                    resolvedBaseSelector
                } else if (wantsHighResCapture) {
                    activeBadge = if (isFrontCamera) settings.frontPhotoResolution.label else settings.rearPhotoResolution.label
                    resolvedBaseSelector
                } else if (supportsHdr) {
                    val extSelector = runCatching {
                        extMgr?.getExtensionEnabledCameraSelector(resolvedBaseSelector, ExtensionMode.HDR)
                    }.onFailure {
                        AppCrashLogger.logError("CameraManager", "getExtensionEnabledCameraSelector(HDR) failed", it)
                    }.getOrNull()
                    if (extSelector != null) {
                        activeBadge = "HDR"
                        extSelector
                    } else {
                        resolvedBaseSelector
                    }
                } else {
                    resolvedBaseSelector
                }
            }
            CameraMode.PRO, CameraMode.VIDEO, CameraMode.VIDEO_PRO -> {
                val physicalId = settings.selectedPhysicalLensId
                if (!physicalId.isNullOrBlank() && !isFrontCamera) {
                    CameraSelector.Builder()
                        .addCameraFilter { infos ->
                            val match = infos.filter { info ->
                                runCatching { Camera2CameraInfo.from(info).cameraId == physicalId }.getOrDefault(false)
                            }
                            match.ifEmpty { infos }
                        }
                        .build()
                } else {
                    resolvedBaseSelector
                }
            }
        }

        val effectiveAspectOption = if (mode.isVideoGroup) settings.videoAspectRatio else settings.aspectRatio
        val aspectStrategy = if (effectiveAspectOption.usesWideSensor) {
            AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
        } else {
            AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }

        val resolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(aspectStrategy)
            .build()

        // Connect CameraX Preview directly to the OpenGL ES SurfaceTexture
        val preview = Preview.Builder()
            .setResolutionSelector(resolutionSelector)
            .build()
            .also { prev ->
                prev.setSurfaceProvider(ContextCompat.getMainExecutor(context)) { request ->
                    try {
                        val res = request.resolution
                        surfaceTexture.setDefaultBufferSize(res.width, res.height)
                        // Initial report assuming upright portrait display before TransformationInfo arrives.
                        val fallbackRot = if (res.width > res.height) 90 else 0
                        onPreviewBufferChanged(res.width, res.height, fallbackRot)
                        request.setTransformationInfoListener(cameraExecutor) { info ->
                            val crop = info.cropRect
                            val w = if (crop.width() > 0) crop.width() else res.width
                            val h = if (crop.height() > 0) crop.height() else res.height
                            onPreviewBufferChanged(w, h, info.rotationDegrees)
                        }
                        runCatching { previewSurface?.release() }
                        val surface = Surface(surfaceTexture)
                        previewSurface = surface
                        request.provideSurface(surface, cameraExecutor) { result ->
                            if (result.surface === previewSurface) {
                                runCatching { previewSurface?.release() }
                                previewSurface = null
                            }
                        }
                    } catch (t: Throwable) {
                        AppCrashLogger.logError("CameraManager", "Preview surface provider failed", t)
                        runCatching { request.willNotProvideSurface() }
                    }
                }
            }

        val targetAspectInt = if (effectiveAspectOption.usesWideSensor) {
            AspectRatio.RATIO_16_9
        } else {
            AspectRatio.RATIO_4_3
        }

        val captureResolutionSelector = runCatching {
            ensurePhotoResolutionsInspected(provider)
            val targetOptMp = if (isFrontCamera) {
                settings.frontPhotoResolution.targetMp
            } else {
                settings.rearPhotoResolution.targetMp
            }
            val targetSize = if (isFrontCamera) {
                frontJpegSizes[settings.frontPhotoResolution]
            } else {
                rearJpegSizes[settings.rearPhotoResolution]
            }
            if (targetSize != null && targetOptMp != null) {
                val captureAspect = if (targetOptMp >= 40) {
                    // Keep native 4:3 sensor aspect so 50MP/108MP doesn't drop down to 12MP 16:9.
                    AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                } else {
                    aspectStrategy
                }
                ResolutionSelector.Builder()
                    .setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
                    .setAspectRatioStrategy(captureAspect)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            targetSize,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
            } else {
                ResolutionSelector.Builder()
                    .setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
                    .setAspectRatioStrategy(aspectStrategy)
                    .build()
            }
        }.onFailure {
            AppCrashLogger.logError("CameraManager", "captureResolutionSelector fallback to default", it)
        }.getOrDefault(resolutionSelector)

        val capture = runCatching {
            val captureBuilder = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setTargetRotation(currentTargetRotation)
                .setResolutionSelector(captureResolutionSelector)
                .setFlashMode(mapFlashMode(flashMode))
            val c2Extender = androidx.camera.camera2.interop.Camera2Interop.Extender(captureBuilder)
            if (settings.enableMirrorless && lastRawSupport != null) {
                runCatching {
                    RawPipelineHelper.applyMirrorlessOptions(c2Extender, true, lastRawSupport)
                }.onFailure {
                    AppCrashLogger.logError("CameraManager", "applyMirrorlessOptions failed", it)
                }
            }
            captureBuilder.build()
        }.getOrElse { err ->
            AppCrashLogger.logError("CameraManager", "ImageCapture.build fallback", err)
            fallbackMsg = fallbackMsg ?: "Đang dùng độ phân giải ảnh mặc định tương thích"
            ImageCapture.Builder()
                .setTargetRotation(currentTargetRotation)
                .setFlashMode(mapFlashMode(flashMode))
                .build()
        }
        imageCapture = capture

        val useCaseGroupBuilder = UseCaseGroup.Builder().addUseCase(preview)
        var boundVideo = false

        val baseCameraInfo = runCatching {
            resolvedBaseSelector.filter(provider.availableCameraInfos).firstOrNull()
        }.getOrNull()
        val cachedVideoCaps = baseCameraInfo?.let(::getCachedVideoCaps)
            ?: CachedVideoCaps(hasAnyEncoderProfile = false)

        var boundVideoEffect = false
        if (mode.isVideoGroup) {
            if (cachedVideoCaps.hasAnyEncoderProfile) {
                val videoBuildResult = runCatching {
                    // CameraX 1.5.0 exposes SD/HD/FHD/UHD (no Quality.QHD constant).
                    val orderedQualities = when (settings.videoQuality) {
                        VideoQualityOption.SD_480P -> listOf(Quality.SD, Quality.HD, Quality.FHD)
                        VideoQualityOption.HD_720P -> listOf(Quality.HD, Quality.SD, Quality.FHD)
                        VideoQualityOption.FHD_1080P -> listOf(Quality.FHD, Quality.HD, Quality.SD)
                        VideoQualityOption.QHD_2K -> listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD)
                        VideoQualityOption.UHD_4K -> listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD)
                    }
                    val preferredQuality = orderedQualities.first()
                    val availQualities = cachedVideoCaps.supportedQualities
                    val fallbackAnchor = when (settings.videoQuality) {
                        VideoQualityOption.SD_480P -> Quality.SD
                        VideoQualityOption.HD_720P -> Quality.HD
                        VideoQualityOption.UHD_4K -> if (availQualities.contains(Quality.UHD)) Quality.UHD else Quality.FHD
                        else -> Quality.FHD
                    }
                    if (settings.videoQuality == VideoQualityOption.QHD_2K) {
                        val mappedLabel = if (availQualities.contains(Quality.UHD)) "4K" else "1080p"
                        fallbackMsg = fallbackMsg ?: "CameraX chưa có mức 2K riêng — đang quay $mappedLabel"
                    } else if (availQualities.isNotEmpty() && !availQualities.contains(preferredQuality)) {
                        fallbackMsg = fallbackMsg ?: "Thiết bị không hỗ trợ ${settings.videoQuality.label} — đang chọn mức gần nhất"
                    }

                    val qualitySelector = QualitySelector.fromOrderedList(
                        orderedQualities,
                        FallbackStrategy.lowerQualityOrHigherThan(fallbackAnchor)
                    )
                    val recorderBuilder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .setAspectRatio(targetAspectInt)
                    if (settings.videoBitrate.bps > 0) {
                        recorderBuilder.setTargetVideoEncodingBitRate(settings.videoBitrate.bps)
                    }
                    val recorder = recorderBuilder.build()

                    val vcBuilder = VideoCapture.Builder(recorder)
                        .setTargetRotation(currentTargetRotation)

                    // Only lock an AE target FPS range actually advertised by this sensor.
                    val requestedFps = settings.videoFps.fps
                    val fpsRanges = runCatching {
                        val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
                        val cid = baseCameraInfo?.let { Camera2CameraInfo.from(it).cameraId }
                        if (camMgr != null && cid != null) {
                            camMgr.getCameraCharacteristics(cid)
                                .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                                ?.toList().orEmpty()
                        } else emptyList()
                    }.getOrDefault(emptyList())
                    val matchedFpsRange = fpsRanges.firstOrNull { it.lower == requestedFps && it.upper == requestedFps }
                        ?: fpsRanges.filter { it.upper == requestedFps }.maxByOrNull { it.lower }
                        ?: fpsRanges.filter { it.lower <= requestedFps && it.upper >= requestedFps }
                            .minByOrNull { it.upper - it.lower }
                    if (matchedFpsRange != null) {
                        vcBuilder.setTargetFrameRate(matchedFpsRange)
                    } else if (fpsRanges.isNotEmpty() && requestedFps > 30) {
                        fallbackMsg = fallbackMsg ?: "Thiết bị không hỗ trợ quay ${requestedFps}fps trên ống kính này"
                    }

                    if (settings.videoDynamicRange == com.example.data.model.VideoDynamicRangeOption.HLG_10BIT) {
                        if (cachedVideoCaps.supportsHlg10Bit) {
                            vcBuilder.setDynamicRange(androidx.camera.core.DynamicRange.HLG_10_BIT)
                            activeBadge = "HLG 10-BIT"
                        } else {
                            fallbackMsg = "Thiết bị không hỗ trợ quay HLG 10-bit — đang dùng SDR 8-bit"
                        }
                    }
                    vcBuilder.build()
                }.onFailure { err ->
                    AppCrashLogger.logError("CameraManager", "VideoCapture.build failed", err)
                }.getOrNull()

                if (videoBuildResult != null) {
                    videoCapture = videoBuildResult
                    useCaseGroupBuilder.addUseCase(videoBuildResult)
                    boundVideo = true

                    val needsVideoMatte = settings.videoAspectRatio.needsVideoMatteFrame
                    if (settings.recordLutToVideo || needsVideoMatte) {
                        runCatching {
                            val proc = videoLutProcessor ?: com.example.gl.VideoLutEffectProcessor().also {
                                videoLutProcessor = it
                            }
                            lastVideoBufferRotationDeg = baseCameraInfo?.let {
                                runCatching { it.getSensorRotationDegrees(currentTargetRotation) }.getOrDefault(90)
                            } ?: 90
                            proc.updateGradeParams(
                                lastVideoGradeParams.copy(
                                    applyColorGrade = settings.recordLutToVideo,
                                    cropTargetRatio = if (needsVideoMatte) settings.videoAspectRatio.ratioValue else null,
                                    cropBufferRotationDeg = lastVideoBufferRotationDeg
                                )
                            )
                            useCaseGroupBuilder.addEffect(
                                proc.createCameraEffect { err ->
                                    AppCrashLogger.logError("VideoLutEffect", "Effect runtime failure", err)
                                }
                            )
                            boundVideoEffect = true
                        }.onFailure { err ->
                            AppCrashLogger.logError("CameraManager", "addEffect(VideoLut/Matte) failed", err)
                            fallbackMsg = if (settings.recordLutToVideo) {
                                "Thiết bị không hỗ trợ ghi LUT trực tiếp — đang quay video thường"
                            } else {
                                "Thiết bị không hỗ trợ khung viền tỉ lệ trực tiếp — đang quay tỉ lệ cảm biến gốc"
                            }
                        }
                    }
                } else {
                    videoCapture = null
                    fallbackMsg = "Không khởi tạo được bộ quay video — thử hạ độ phân giải/FPS"
                }
            } else {
                videoCapture = null
                fallbackMsg = "Thiết bị không cung cấp cấu hình mã hóa video (EncoderProfiles)"
            }
        } else if (mode == CameraMode.PHOTO && settings.enableLivePhoto && cachedVideoCaps.hasAnyEncoderProfile) {
            val liveVc = runCatching {
                val liveQualitySelector = QualitySelector.fromOrderedList(
                    listOf(Quality.HD, Quality.FHD, Quality.SD),
                    FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                )
                val recorder = Recorder.Builder()
                    .setQualitySelector(liveQualitySelector)
                    .setAspectRatio(targetAspectInt)
                    .build()
                VideoCapture.withOutput(recorder).apply {
                    targetRotation = currentTargetRotation
                }
            }.onFailure { err ->
                AppCrashLogger.logError("CameraManager", "LivePhoto VideoCapture.build failed", err)
            }.getOrNull()
            useCaseGroupBuilder.addUseCase(capture)
            if (liveVc != null) {
                videoCapture = liveVc
                useCaseGroupBuilder.addUseCase(liveVc)
                boundVideo = true
            } else {
                videoCapture = null
                if (activeBadge == "LIVE") activeBadge = null
                fallbackMsg = "Thiết bị không hỗ trợ Live Photo song song — chỉ chụp ảnh tĩnh"
            }
        } else {
            if (mode == CameraMode.PHOTO && settings.enableLivePhoto && !cachedVideoCaps.hasAnyEncoderProfile && activeBadge == "LIVE") {
                activeBadge = null
            }
            videoCapture = null
            useCaseGroupBuilder.addUseCase(capture)
        }

        val wantsHistogram = (mode == CameraMode.PRO && settings.showHistogram) ||
            (mode.isVideoGroup && settings.waveformEnabled)
        val wantsQrOrFrameAnalysis = (mode == CameraMode.PHOTO) ||
            (!mode.isVideoGroup && !wantsHistogram && isAiActive)
        var boundQrAnalysis = false

        if (wantsHistogram) {
            qrAnalysis?.clearAnalyzer()
            qrAnalysis = null
            qrAnalyzer?.close()
            qrAnalyzer = null

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(resolutionSelector)
                .build()
                .also {
                    it.setAnalyzer(
                        cameraExecutor,
                        HistogramAnalyzer(
                            onHistogramReady = onHistogramUpdate,
                            onWaveformReady = if (mode.isVideoGroup && settings.waveformEnabled) onWaveformUpdate else null
                        )
                    )
                }
            imageAnalysis = analysis
            useCaseGroupBuilder.addUseCase(analysis)
        } else if (wantsQrOrFrameAnalysis) {
            imageAnalysis?.clearAnalyzer()
            imageAnalysis = null
            qrAnalysis?.clearAnalyzer()
            qrAnalyzer?.close()

            val analyzer = QrAndFrameAnalyzer(
                context = context,
                isQrEnabled = { mode == CameraMode.PHOTO && settings.enableQrScan },
                isPaused = isQrPaused,
                isFrontCamera = { isFrontCamera },
                aspectRatioProvider = { settings.aspectRatio },
                anamorphicProvider = { settings.anamorphicFactor },
                onQrDetected = onQrDetected
            )
            qrAnalyzer = analyzer

            val lowResSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                    )
                )
                .build()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .setResolutionSelector(lowResSelector)
                .setTargetRotation(currentTargetRotation)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, analyzer)
                }
            qrAnalysis = analysis
            useCaseGroupBuilder.addUseCase(analysis)
            boundQrAnalysis = true
        } else {
            imageAnalysis?.clearAnalyzer()
            imageAnalysis = null
            qrAnalysis?.clearAnalyzer()
            qrAnalysis = null
            qrAnalyzer?.close()
            qrAnalyzer = null
        }

        runCatching { provider.unbindAll() }.onFailure {
            AppCrashLogger.logError("CameraManager", "unbindAll failed", it)
        }

        val boundCamera = try {
            val groupWithSnapshot = if (boundVideo && mode.isVideoGroup && !boundVideoEffect && !wantsHistogram) {
                runCatching {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        targetSelector,
                        UseCaseGroup.Builder()
                            .addUseCase(preview)
                            .addUseCase(videoCapture!!)
                            .addUseCase(capture)
                            .build()
                    )
                }.getOrNull()
            } else null

            groupWithSnapshot ?: try {
                provider.bindToLifecycle(
                    lifecycleOwner,
                    targetSelector,
                    useCaseGroupBuilder.build()
                )
            } catch (ex: Exception) {
                // Retry cleanly without optional ImageAnalysis or CameraEffect so capture stays intact.
                if (boundQrAnalysis || boundVideoEffect) {
                    if (boundVideoEffect) {
                        fallbackMsg = if (settings.recordLutToVideo) {
                            "Thiết bị từ chối ghi LUT trực tiếp — đang quay video thường"
                        } else {
                            "Thiết bị từ chối khung viền tỉ lệ trực tiếp — đang quay tỉ lệ cảm biến gốc"
                        }
                    }
                    qrAnalysis?.clearAnalyzer()
                    qrAnalysis = null
                    qrAnalyzer?.close()
                    qrAnalyzer = null
                    val retryGroup = UseCaseGroup.Builder().addUseCase(preview)
                    if (mode.isVideoGroup && videoCapture != null) {
                        retryGroup.addUseCase(videoCapture!!)
                    } else {
                        retryGroup.addUseCase(capture)
                        if (boundVideo && videoCapture != null) retryGroup.addUseCase(videoCapture!!)
                    }
                    provider.bindToLifecycle(lifecycleOwner, targetSelector, retryGroup.build())
                } else {
                    throw ex
                }
            }
        } catch (_: Exception) {
            activeBadge = null
            fallbackMsg = if (mode == CameraMode.PHOTO && settings.enableLivePhoto) {
                "Thiết bị không hỗ trợ quay Live Photo song song — chỉ chụp ảnh tĩnh"
            } else {
                fallbackMsg ?: "Đang dùng cấu hình camera tương thích"
            }
            if (mode == CameraMode.PHOTO) videoCapture = null
            runCatching {
                provider.unbindAll()
                val simpleGroup = UseCaseGroup.Builder().addUseCase(preview)
                if (mode.isVideoGroup && videoCapture != null) {
                    simpleGroup.addUseCase(videoCapture!!)
                } else {
                    simpleGroup.addUseCase(capture)
                }
                provider.bindToLifecycle(lifecycleOwner, resolvedBaseSelector, simpleGroup.build())
            }.getOrNull()
        }

        camera = boundCamera
        if (boundCamera != null) {
            runCatching {
                boundCamera.cameraControl.enableTorch(flashMode == FlashMode.TORCH && boundCamera.cameraInfo.hasFlashUnit())
            }.onFailure {
                AppCrashLogger.logError("CameraManager", "enableTorch failed", it)
            }
        }

        val capabilities = inspectCapabilities(
            boundCamera = boundCamera,
            supportsHdr = supportsHdr,
            supportsBokeh = supportsBokeh,
            supportsNight = supportsNight
        )

        if (settings.enableMirrorless && capabilities.supportsRaw) {
            activeBadge = capabilities.rawBitDepthBadge
        } else if (mode == CameraMode.PRO && settings.enableRaw && capabilities.supportsRaw) {
            activeBadge = "RAW"
        }

        return BindResult(
            capabilities = capabilities,
            activeExtensionBadge = activeBadge,
            fallbackMessage = fallbackMsg
        )
    }

    private fun inspectCapabilities(
        boundCamera: Camera?,
        supportsHdr: Boolean,
        supportsBokeh: Boolean,
        supportsNight: Boolean
    ): CameraCapabilities {
        if (boundCamera == null) return CameraCapabilities()
        val info = boundCamera.cameraInfo
        val zoomState = info.zoomState.value
        val minZoom = zoomState?.minZoomRatio ?: 1f
        val maxZoom = (zoomState?.maxZoomRatio ?: 4f).coerceAtLeast(1f)
        val hasFlash = info.hasFlashUnit()
        val supportsUltraWide = minZoom < 0.85f

        val zoomPresets = buildList {
            if (supportsUltraWide) add(0.5f.coerceAtLeast(minZoom))
            add(1f)
            if (maxZoom >= 2f) add(2f)
            if (maxZoom >= 3.2f) add(3.2f)
            if (maxZoom >= 5f) add(5f)
        }

        val expState = info.exposureState
        val expRange = if (expState.isExposureCompensationSupported) {
            expState.exposureCompensationRange
        } else null
        val expStep = expState.exposureCompensationStep.toFloat()

        var isoRange: Range<Int>? = null
        var shutterRange: Range<Long>? = null
        var minFocusDist = 0f
        var supports60fps = false
        var supports120fps = false
        val physicalLenses = mutableListOf<com.example.data.model.PhysicalLensInfo>()
        var rawSupport = RawSensorSupport(
            supportsRaw = false,
            rawBitDepthBadge = "YUV CLEAN",
            supportsEdgeOff = false,
            supportsNoiseOff = false,
            supportsHiRes = false,
            isLowRamDevice = false
        )

        runCatching {
            val c2Info = Camera2CameraInfo.from(info)
            isoRange = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            shutterRange = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            minFocusDist = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            val fpsRanges = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            supports60fps = fpsRanges?.any { it.upper >= 60 } == true
            supports120fps = fpsRanges?.any { it.upper >= 120 } == true

            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
            val chars = camMgr?.getCameraCharacteristics(c2Info.cameraId)
            if (chars != null) {
                rawSupport = RawPipelineHelper.inspect(context, chars)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val pIds = chars.physicalCameraIds
                    pIds.forEach { pid ->
                        runCatching {
                            val pChars = camMgr.getCameraCharacteristics(pid)
                            val focals = pChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                            val focalMm = focals?.firstOrNull() ?: 0f
                            val label = if (focalMm > 0f) "ID $pid · ${"%.1f".format(focalMm)}mm" else "Lens $pid"
                            physicalLenses.add(com.example.data.model.PhysicalLensInfo(pid, label, focalMm))
                        }
                    }
                }
            }
        }
        lastRawSupport = rawSupport

        val videoCaps = getCachedVideoCaps(info)

        return CameraCapabilities(
            minZoom = minZoom,
            maxZoom = maxZoom,
            hasFlash = hasFlash,
            supportsUltraWide = supportsUltraWide,
            supportsRaw = rawSupport.supportsRaw,
            rawBitDepthBadge = rawSupport.rawBitDepthBadge,
            supportsEdgeOff = rawSupport.supportsEdgeOff,
            supportsNoiseOff = rawSupport.supportsNoiseOff,
            supportsHiRes = rawSupport.supportsHiRes,
            supportsHdrExtension = supportsHdr,
            supportsBokehExtension = supportsBokeh,
            supportsNightExtension = supportsNight,
            supports480p = videoCaps.supports480p,
            supports720p = videoCaps.supports720p,
            supports1080p = videoCaps.supports1080p,
            supports2k = videoCaps.supports2k,
            supports4k = videoCaps.supports4k,
            supports60fps = supports60fps,
            supports120fps = supports120fps,
            supportsHlg10Bit = videoCaps.supportsHlg10Bit,
            supportedRearPhotoResolutions = cachedRearPhotoRes ?: setOf(com.example.data.model.RearPhotoResolutionOption.AUTO),
            supportedFrontPhotoResolutions = cachedFrontPhotoRes ?: setOf(com.example.data.model.FrontPhotoResolutionOption.AUTO),
            physicalLensIds = physicalLenses,
            isoRange = isoRange,
            exposureTimeRangeNs = shutterRange,
            minFocusDistance = minFocusDist,
            exposureCompRange = expRange,
            exposureCompStep = expStep,
            availableZoomPresets = zoomPresets
        )
    }

    private fun ensurePhotoResolutionsInspected(provider: ProcessCameraProvider) {
        if (cachedRearPhotoRes != null && cachedFrontPhotoRes != null) return
        val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
            ?: return

        fun collectJpegSizesForFacing(targetFacing: Int): List<Size> = runCatching {
            val list = mutableListOf<Size>()
            val allIds = runCatching { camMgr.cameraIdList }.getOrDefault(emptyArray())
            allIds.forEach { camId ->
                runCatching {
                    val chars = camMgr.getCameraCharacteristics(camId)
                    val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: return@runCatching
                    if (facing != targetFacing) return@runCatching
                    val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    if (map != null) {
                        runCatching { map.getOutputSizes(ImageFormat.JPEG)?.let { list.addAll(it) } }
                        runCatching { map.getHighResolutionOutputSizes(ImageFormat.JPEG)?.let { list.addAll(it) } }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val maxResMap = chars.get(
                            CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION
                        )
                        if (maxResMap != null) {
                            runCatching { maxResMap.getOutputSizes(ImageFormat.JPEG)?.let { list.addAll(it) } }
                            runCatching { maxResMap.getHighResolutionOutputSizes(ImageFormat.JPEG)?.let { list.addAll(it) } }
                        }
                    }
                }
            }
            list.distinct()
        }.onFailure {
            AppCrashLogger.logError("CameraManager", "collectJpegSizesForFacing failed", it)
        }.getOrDefault(emptyList())

        if (cachedRearPhotoRes == null) {
            val rearSizes = collectJpegSizesForFacing(CameraCharacteristics.LENS_FACING_BACK)
            val rearPairs = rearSizes.map { it.width to it.height }
            val supported = mutableSetOf(com.example.data.model.RearPhotoResolutionOption.AUTO)
            com.example.data.model.RearPhotoResolutionOption.entries.forEach { opt ->
                val target = opt.targetMp ?: return@forEach
                matchSizeForTargetMp(rearPairs, target)?.let { (w, h) ->
                    supported.add(opt)
                    rearJpegSizes[opt] = Size(w, h)
                }
            }
            cachedRearPhotoRes = supported
        }

        if (cachedFrontPhotoRes == null) {
            val frontSizes = collectJpegSizesForFacing(CameraCharacteristics.LENS_FACING_FRONT)
            val frontPairs = frontSizes.map { it.width to it.height }
            val supported = mutableSetOf(com.example.data.model.FrontPhotoResolutionOption.AUTO)
            com.example.data.model.FrontPhotoResolutionOption.entries.forEach { opt ->
                val target = opt.targetMp ?: return@forEach
                matchSizeForTargetMp(frontPairs, target)?.let { (w, h) ->
                    supported.add(opt)
                    frontJpegSizes[opt] = Size(w, h)
                }
            }
            cachedFrontPhotoRes = supported
        }
    }

    private fun getCachedVideoCaps(info: androidx.camera.core.CameraInfo): CachedVideoCaps {
        val cameraId = runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
            ?: return CachedVideoCaps(hasAnyEncoderProfile = false)
        videoCapsCache[cameraId]?.let { return it }

        val hasProfiles = hasAnyEncoderProfile(cameraId)
        val computed = if (!hasProfiles) {
            CachedVideoCaps(hasAnyEncoderProfile = false)
        } else {
            val videoCaps = runCatching { Recorder.getVideoCapabilities(info) }.getOrNull()
            val supportedQualities = runCatching {
                videoCaps?.getSupportedQualities(androidx.camera.core.DynamicRange.SDR).orEmpty()
            }.getOrDefault(emptyList())
            val supports480p = supportedQualities.contains(Quality.SD)
            val supports720p = supportedQualities.contains(Quality.HD)
            val supports1080p = supportedQualities.contains(Quality.FHD)
            val supports4k = supportedQualities.contains(Quality.UHD)
            val supports2k = detectSupports2k(cameraId) || supports4k
            val supportsHlg10Bit = if (supportedQualities.isNotEmpty()) {
                runCatching {
                    videoCaps?.supportedDynamicRanges?.contains(androidx.camera.core.DynamicRange.HLG_10_BIT) == true
                }.getOrDefault(false)
            } else false
            CachedVideoCaps(
                hasAnyEncoderProfile = supportedQualities.isNotEmpty(),
                supportedQualities = supportedQualities,
                supports480p = supports480p,
                supports720p = supports720p,
                supports1080p = supports1080p,
                supports2k = supports2k,
                supports4k = supports4k,
                supportsHlg10Bit = supportsHlg10Bit
            )
        }
        videoCapsCache[cameraId] = computed
        return computed
    }

    @Suppress("DEPRECATION")
    private fun detectSupports2k(cameraId: String): Boolean {
        val hasOutputSize2k = runCatching {
            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
            val chars = camMgr?.getCameraCharacteristics(cameraId) ?: return false
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return false
            map.getOutputSizes(MediaRecorder::class.java)?.any { s ->
                val longSide = maxOf(s.width, s.height)
                val shortSide = minOf(s.width, s.height)
                longSide >= 2000 && shortSide >= 1080 && shortSide <= 1600
            } == true
        }.getOrDefault(false)
        if (hasOutputSize2k) return true

        val intId = cameraId.toIntOrNull() ?: return false
        val probeQualities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            intArrayOf(CamcorderProfile.QUALITY_2K, CamcorderProfile.QUALITY_QHD)
        } else {
            intArrayOf(CamcorderProfile.QUALITY_QHD)
        }
        for (q in probeQualities) {
            val exists = runCatching { CamcorderProfile.hasProfile(intId, q) }.getOrDefault(false)
            if (!exists) continue
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val p = runCatching { CamcorderProfile.getAll(cameraId, q) }.getOrNull()
                if (p?.videoProfiles?.isNotEmpty() == true) return true
            } else {
                return true
            }
        }
        return false
    }

    @Suppress("DEPRECATION")
    private fun hasAnyEncoderProfile(cameraId: String): Boolean {
        val intId = cameraId.toIntOrNull() ?: return false
        val qualities = intArrayOf(
            CamcorderProfile.QUALITY_HIGH,
            CamcorderProfile.QUALITY_LOW,
            CamcorderProfile.QUALITY_2160P,
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_720P,
            CamcorderProfile.QUALITY_480P,
            CamcorderProfile.QUALITY_CIF,
            CamcorderProfile.QUALITY_QVGA,
            CamcorderProfile.QUALITY_QCIF
        )
        for (q in qualities) {
            val exists = runCatching { CamcorderProfile.hasProfile(intId, q) }.getOrDefault(false)
            if (!exists) continue
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val profiles = runCatching { CamcorderProfile.getAll(cameraId, q) }.getOrNull()
                if (profiles != null && profiles.videoProfiles.isNotEmpty()) {
                    return true
                }
            } else {
                return true
            }
        }
        return false
    }

    fun applyFlashMode(flashMode: FlashMode) {
        imageCapture?.flashMode = mapFlashMode(flashMode)
        camera?.let { cam ->
            if (cam.cameraInfo.hasFlashUnit()) {
                cam.cameraControl.enableTorch(flashMode == FlashMode.TORCH)
            }
        }
    }

    fun setZoomRatio(ratio: Float) {
        camera?.let { cam ->
            val range = cam.cameraInfo.zoomState.value
            val min = range?.minZoomRatio ?: 1f
            val max = range?.maxZoomRatio ?: 4f
            cam.cameraControl.setZoomRatio(ratio.coerceIn(min, max))
        }
    }

    fun setExposureCompensation(evIndex: Int) {
        camera?.let { cam ->
            val state = cam.cameraInfo.exposureState
            if (state.isExposureCompensationSupported) {
                val range = state.exposureCompensationRange
                cam.cameraControl.setExposureCompensationIndex(evIndex.coerceIn(range.lower, range.upper))
            }
        }
    }

    fun focusAtNormalizedPoint(xFraction: Float, yFraction: Float, lockAeAf: Boolean) {
        val cam = camera ?: return
        runCatching {
            val factory = SurfaceOrientedMeteringPointFactory(1f, 1f)
            val point = factory.createPoint(xFraction.coerceIn(0f, 1f), yFraction.coerceIn(0f, 1f))
            val actionBuilder = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            )
            if (lockAeAf) {
                actionBuilder.disableAutoCancel()
            } else {
                actionBuilder.setAutoCancelDuration(4, TimeUnit.SECONDS)
            }
            cam.cameraControl.startFocusAndMetering(actionBuilder.build())
        }
    }

    fun applyProSettings(pro: ProSettings) {
        val cam = camera ?: return
        setExposureCompensation(pro.evIndex)
        runCatching {
            val c2Control = Camera2CameraControl.from(cam.cameraControl)
            val optionsBuilder = CaptureRequestOptions.Builder()

            if (pro.isManualIso || pro.isManualShutter) {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_OFF
                )
                if (pro.isManualIso) {
                    optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, pro.iso)
                }
                if (pro.isManualShutter) {
                    optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, pro.shutterSpeedNs)
                }
            } else {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON
                )
            }

            if (pro.isManualFocus) {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_OFF
                )
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.LENS_FOCUS_DISTANCE,
                    pro.focusDistance
                )
            } else {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            }

            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_LOCK,
                pro.isAeLocked
            )
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AWB_LOCK,
                pro.isWbLocked
            )

            if (pro.isManualWb) {
                val gains = ManualWbHelper.kelvinAndTintToGains(pro.wbKelvin, pro.wbTint)
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CaptureRequest.CONTROL_AWB_MODE_OFF
                )
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_MODE,
                    CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
                )
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_GAINS,
                    gains.toRggbVector()
                )
            } else {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    pro.whiteBalance.awbMode
                )
            }

            c2Control.setCaptureRequestOptions(optionsBuilder.build())
        }
    }

    fun setManualFocusDistance(distance: Float) {
        val cam = camera ?: return
        runCatching {
            val c2Control = Camera2CameraControl.from(cam.cameraControl)
            val opts = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, distance.coerceAtLeast(0f))
                .build()
            c2Control.setCaptureRequestOptions(opts)
        }
    }

    /**
     * Returns the most recent cached live frame bitmap without triggering shutter or flash.
     * Used by AI Framing GUIDING live subject tracking.
     */
    fun getLatestLiveFrameBitmap(maxDim: Int = 96): Bitmap? =
        qrAnalyzer?.getLatestBitmap(maxDim = maxDim)

    /**
     * Captures a small, properly rotated bitmap for AI Framing.
     * Prefers the cached ImageAnalysis YUV frame (zero shutter sound, zero flash);
     * falls back to ImageCapture with flash temporarily OFF and applies rotationDegrees.
     */
    fun captureSmallBitmapForAi(onBitmap: (Bitmap?) -> Unit) {
        val liveBmp = qrAnalyzer?.getLatestBitmap(maxDim = 640)
        if (liveBmp != null) {
            onBitmap(liveBmp)
            return
        }
        val capture = imageCapture ?: run {
            onBitmap(null)
            return
        }
        val previousFlash = capture.flashMode
        capture.flashMode = ImageCapture.FLASH_MODE_OFF
        capture.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                        val raw = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (raw != null) {
                            QrAndFrameAnalyzer.rotateAndMirrorBitmap(
                                src = raw,
                                rotationDegrees = image.imageInfo.rotationDegrees,
                                mirror = false
                            )
                        } else null
                    } catch (_: Exception) {
                        null
                    } finally {
                        capture.flashMode = previousFlash
                        image.close()
                    }
                    onBitmap(bmp)
                }

                override fun onError(exception: ImageCaptureException) {
                    capture.flashMode = previousFlash
                    onBitmap(null)
                }
            }
        )
    }

    fun resetProSettings() {
        val cam = camera ?: return
        setExposureCompensation(0)
        runCatching {
            Camera2CameraControl.from(cam.cameraControl).clearCaptureRequestOptions()
        }
    }

    /**
     * Captures [frameCount] JPEG frames sequentially for multi-frame HDR+ / Night stacking.
     */
    fun captureBurstFrames(
        frameCount: Int,
        onComplete: (List<ByteArray>) -> Unit,
        onError: (String) -> Unit
    ) {
        val target = frameCount.coerceIn(1, 5)
        val captured = ArrayList<ByteArray>(target)

        fun captureNext() {
            val capture = imageCapture ?: run {
                if (captured.isNotEmpty()) onComplete(captured)
                else onError("Camera chưa sẵn sàng để chụp")
                return
            }
            capture.takePicture(
                cameraExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        try {
                            val buffer: ByteBuffer = image.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            captured.add(bytes)
                        } catch (_: Exception) {
                            // Continue with remaining burst frames.
                        } finally {
                            image.close()
                        }
                        if (captured.size >= target) {
                            onComplete(captured)
                        } else {
                            captureNext()
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (captured.isNotEmpty()) onComplete(captured)
                        else onError(exception.localizedMessage ?: "Chụp ảnh thất bại")
                    }
                }
            )
        }

        captureNext()
    }

    fun captureDirectToMediaStore(
        onSaved: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture ?: run {
            onError("Camera chưa sẵn sàng")
            return
        }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val name = "LUMINA_$timestamp.jpg"
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, MediaStoreRepository.ALBUM_PICTURES)
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES
                ).resolve("LuminaCam")
                dir.mkdirs()
                put(MediaStore.Images.Media.DATA, dir.resolve(name).absolutePath)
            }
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    outputFileResults.savedUri?.let(onSaved) ?: onError("Không lưu được ảnh")
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception.localizedMessage ?: "Chụp ảnh thất bại")
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        withAudio: Boolean,
        slate: SlateMetadata,
        namingTemplate: String = SlateMetadata.DEFAULT_TEMPLATE,
        onEvent: (VideoRecordEvent) -> Unit
    ): Boolean {
        val vc = videoCapture ?: return false
        val name = slate.buildVideoFileName(template = namingTemplate)

        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, MediaStoreRepository.ALBUM_MOVIES)
            }
        }

        val mediaStoreOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(contentValues).build()

        return try {
            var pending = vc.output.prepareRecording(context, mediaStoreOptions)
            if (withAudio) pending = pending.withAudioEnabled()
            activeRecording = pending.start(ContextCompat.getMainExecutor(context), onEvent)
            true
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun startLivePhotoClip(
        withAudio: Boolean,
        outputFile: File,
        onEvent: (VideoRecordEvent) -> Unit
    ): Boolean {
        val vc = videoCapture ?: return false
        if (activeLivePhotoRecording != null) return false

        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val fileOutputOptions = FileOutputOptions.Builder(outputFile).build()

        return try {
            var pending = vc.output.prepareRecording(context, fileOutputOptions)
            if (withAudio) pending = pending.withAudioEnabled()
            activeLivePhotoRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                if (event is VideoRecordEvent.Finalize) {
                    activeLivePhotoRecording = null
                }
                onEvent(event)
            }
            true
        } catch (_: Exception) {
            activeLivePhotoRecording = null
            runCatching { outputFile.delete() }
            false
        }
    }

    fun stopLivePhotoRecording() {
        runCatching { activeLivePhotoRecording?.stop() }
        activeLivePhotoRecording = null
    }

    fun pauseRecording() {
        runCatching { activeRecording?.pause() }
    }

    fun resumeRecording() {
        runCatching { activeRecording?.resume() }
    }

    fun stopRecording() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
    }

    fun release() {
        runCatching { stopLivePhotoRecording() }
        runCatching { stopRecording() }
        runCatching { imageAnalysis?.clearAnalyzer() }
        runCatching { qrAnalysis?.clearAnalyzer() }
        runCatching { qrAnalyzer?.close() }
        qrAnalysis = null
        qrAnalyzer = null
        runCatching { previewSurface?.release() }
        previewSurface = null
        runCatching { videoLutProcessor?.release() }
        videoLutProcessor = null
        runCatching { cameraProvider?.unbindAll() }
        runCatching { cameraExecutor.shutdown() }
    }

    private fun mapFlashMode(mode: FlashMode): Int = when (mode) {
        FlashMode.OFF, FlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
        FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashMode.ON -> ImageCapture.FLASH_MODE_ON
    }

    companion object {
        /**
         * Matches the closest sensor JPEG output size within [targetMp * 0.75, targetMp * 1.25].
         * Returns null when the sensor does not expose a native output in that MP tier.
         */
        fun matchSizeForTargetMp(sizes: List<Pair<Int, Int>>, targetMp: Int): Pair<Int, Int>? {
            if (targetMp <= 0 || sizes.isEmpty()) return null
            val minPx = targetMp * 750_000.0
            val maxPx = targetMp * 1_250_000.0
            val targetPx = targetMp * 1_000_000.0
            return sizes
                .filter { (w, h) ->
                    val px = w.toDouble() * h.toDouble()
                    px in minPx..maxPx
                }
                .minByOrNull { (w, h) ->
                    kotlin.math.abs(w.toDouble() * h.toDouble() - targetPx)
                }
        }
    }
}
