package com.example.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.video.VideoRecordEvent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.AudioLevelMonitor
import com.example.camera.CameraManager
import com.example.camera.OrientationAndLevelMonitor
import com.example.camera.QrCodeActionHandler
import com.example.camera.RackFocusController
import com.example.camera.ThermalBatteryMonitor
import com.example.data.model.AiFramingStage
import com.example.data.model.CameraMode
import com.example.data.model.GCamPresets
import com.example.data.model.MainTab
import com.example.data.model.TopControlMenu
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoQualityOption
import com.example.gl.CameraGLSurfaceView
import com.example.gl.GlRenderParams
import com.example.gl.VideoGradeParams
import com.example.ui.camera.components.AiCompositionOverlay
import com.example.ui.camera.components.AudioVuMeter
import com.example.ui.camera.components.BottomControlDeck
import com.example.ui.camera.components.CinemaAssistSheet
import com.example.ui.camera.components.ConfigProfileSheet
import com.example.ui.camera.components.FocusReticleOverlay
import com.example.ui.camera.components.FrameGuidesOverlay
import com.example.ui.camera.components.GCamFloatingControls
import com.example.ui.camera.components.GridOverlay
import com.example.ui.camera.components.HistogramOverlay
import com.example.ui.camera.components.HorizonLevelOverlay
import com.example.ui.camera.components.LibPatcherSheet
import com.example.ui.camera.components.LutSelectorSheet
import com.example.ui.camera.components.QrDetectionOverlay
import com.example.ui.camera.components.SlateEditorDialog
import com.example.ui.camera.components.SoocEditorSheet
import com.example.ui.camera.components.TopControlBar
import com.example.ui.camera.components.TopControlMenuPanel
import com.example.ui.camera.components.WaveformOverlay
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureBlack
import com.example.ui.theme.RecCrimson
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onSelectMainTab: (MainTab) -> Unit,
    onOpenGallery: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val rootView = LocalView.current
    val scope = rememberCoroutineScope()

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latestState by rememberUpdatedState(state)
    val needsAiAnalysisRebind = !state.currentMode.isVideoGroup &&
        state.currentMode != CameraMode.PHOTO &&
        !(state.currentMode == CameraMode.PRO && state.settings.showHistogram) &&
        state.aiFraming.stage != AiFramingStage.OFF

    val cameraManager = remember(context) { CameraManager(context) }
    var isCameraReady by remember { mutableStateOf(false) }
    var glSurfaceTexture by remember { mutableStateOf<SurfaceTexture?>(null) }
    var viewfinderSize by remember { mutableStateOf(IntSize.Zero) }
    var wasLevelAligned by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var pendingRecordAfterAudio by remember { mutableStateOf(false) }

    val glSurfaceView = remember(context) {
        CameraGLSurfaceView(context).apply {
            setOnSurfaceTextureReadyListener { surfaceTex ->
                glSurfaceTexture = surfaceTex
            }
        }
    }

    val rackFocusController = remember(cameraManager) {
        RackFocusController(
            applyFocusDistance = { dist ->
                cameraManager.setManualFocusDistance(dist)
                viewModel.updateFocusDistance(dist)
            },
            onProgress = { pulling, target ->
                viewModel.setRackFocusProgress(pulling, target)
            }
        )
    }

    val audioMonitor = remember(scope) {
        AudioLevelMonitor(scope) { left, right, peak ->
            viewModel.updateAudioLevel(left, right, peak)
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.importConfigJsonBatch(uris) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportCurrentProfileJson) }

    val importCubeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.importCubeLutBatch(uris) }

    val importSoocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.importSoocRecipesBatch(uris) }

    val exportSoocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportCurrentSoocRecipe) }

    val importRigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importVideoRigPreset) }

    val exportRigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportCurrentVideoRigPreset) }

    LaunchedEffect(state.showCinemaAssistSheet) {
        if (state.showCinemaAssistSheet) viewModel.refreshAudioDevices()
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showBanner("Đã tắt thu âm — video sẽ quay không tiếng")
        }
        if (pendingRecordAfterAudio) {
            pendingRecordAfterAudio = false
            startVideoRecordingInternal(cameraManager, viewModel, withAudio = granted && state.isMicEnabled)
        }
    }

    LaunchedEffect(Unit) {
        isCameraReady = cameraManager.initialize()
    }

    LaunchedEffect(state.currentMode, state.isMicEnabled, state.isRecording, state.settings.showVuMeter) {
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (state.currentMode.isVideoGroup && state.isMicEnabled && state.settings.showVuMeter && hasAudio && !state.isRecording) {
            audioMonitor.start()
        } else {
            audioMonitor.stop()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val monitor = OrientationAndLevelMonitor(
            context = context,
            onRotationChanged = { surfaceRot, iconDeg ->
                cameraManager.currentTargetRotation = surfaceRot
                viewModel.updateDeviceRotation(iconDeg)
            },
            onLevelChanged = { rollDeg, pitchDeg, aligned ->
                if (aligned && !wasLevelAligned && state.settings.showHorizonLevel && state.settings.hapticEnabled) {
                    rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                wasLevelAligned = aligned
                viewModel.updateHorizonLevel(rollDeg, pitchDeg, aligned)
            }
        )
        val thermalMonitor = ThermalBatteryMonitor(context) { warning ->
            viewModel.updateThermalWarning(warning)
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView.onPause()
                else -> Unit
            }
        }
        monitor.start()
        thermalMonitor.start()
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        glSurfaceView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            rackFocusController.cancel()
            monitor.stop()
            thermalMonitor.stop()
            audioMonitor.stop()
            glSurfaceView.onPause()
            glSurfaceView.releaseResources()
            cameraManager.release()
        }
    }

    LaunchedEffect(
        isCameraReady,
        glSurfaceTexture,
        state.currentMode,
        state.isFrontCamera,
        state.settings.aspectRatio,
        state.settings.videoAspectRatio,
        state.settings.videoQuality,
        state.settings.videoFps,
        state.settings.videoCodec,
        state.settings.videoDynamicRange,
        state.settings.videoBitrate,
        state.settings.rearPhotoResolution,
        state.settings.frontPhotoResolution,
        state.settings.recordLutToVideo,
        state.settings.waveformEnabled,
        state.settings.selectedPhysicalLensId,
        state.settings.enableAstroMode,
        state.settings.showHistogram,
        state.settings.enableLivePhoto,
        state.settings.enableMirrorless,
        needsAiAnalysisRebind
    ) {
        val surfaceTex = glSurfaceTexture ?: return@LaunchedEffect
        if (!isCameraReady) return@LaunchedEffect
        val result = try {
            cameraManager.bindCamera(
                lifecycleOwner = lifecycleOwner,
                surfaceTexture = surfaceTex,
                mode = state.currentMode,
                isFrontCamera = state.isFrontCamera,
                settings = state.settings,
                flashMode = state.flashMode,
                isQrPaused = {
                    val s = latestState
                    s.isCapturing ||
                        s.countdownRemaining > 0 ||
                        s.isRecording ||
                        s.isRecordingLivePhoto ||
                        s.showQuickSettings ||
                        s.activeTopMenu != TopControlMenu.NONE ||
                        s.showConfigSheet ||
                        s.showLibPatcherSheet ||
                        s.showLutSheet ||
                        s.showSoocSheet ||
                        s.showCinemaAssistSheet ||
                        s.showSlateDialog ||
                        s.showAiConfigSheet ||
                        s.activeTab != MainTab.CAMERA
                },
                isAiActive = latestState.aiFraming.stage != AiFramingStage.OFF,
                onQrDetected = { qr ->
                    viewModel.onQrDetected(qr) { targetZoom -> cameraManager.setZoomRatio(targetZoom) }
                },
                onHistogramUpdate = viewModel::updateHistogram,
                onWaveformUpdate = viewModel::updateWaveform,
                onPreviewBufferChanged = { w, h, rot -> glSurfaceView.updatePreviewBuffer(w, h, rot) }
            )
        } catch (t: Throwable) {
            com.example.camera.AppCrashLogger.logError("CameraScreen", "bindCamera uncaught error", t)
            CameraManager.BindResult(
                capabilities = state.capabilities,
                activeExtensionBadge = null,
                fallbackMessage = "Không thể khởi tạo máy ảnh: ${t.localizedMessage ?: t.javaClass.simpleName}"
            )
        }
        viewModel.updateCapabilities(
            capabilities = result.capabilities,
            badge = result.activeExtensionBadge,
            fallbackMessage = result.fallbackMessage
        )
    }

    // Push live GLSL parameters incl. FilterPresets ColorMatrix, SOOC, 8-channel HSL, False Color & Video CameraEffect grade
    LaunchedEffect(
        state.activeFilterId,
        state.filterIntensity,
        state.libPatcher,
        state.activeProfileWarmTint,
        state.shadowSliderOffset,
        state.activeLutData,
        state.settings.lutIntensity,
        state.settings.peakingEnabled,
        state.settings.peakingColor,
        state.settings.peakingSensitivity,
        state.settings.zebraEnabled,
        state.settings.zebraThreshold,
        state.settings.falseColorEnabled,
        state.settings.anamorphicFactor,
        state.settings.recordLutToVideo,
        state.settings.videoAspectRatio,
        state.activeSoocParams,
        state.settings.soocIntensity
    ) {
        val filterPreset = com.example.data.model.FilterPresets.findById(state.activeFilterId)
        val filterEnabled = filterPreset.id != "original" && state.filterIntensity > 0.01f
        val (filterMat3, filterOffset) = if (filterEnabled) {
            com.example.data.model.FilterPresets.toGlMat3AndOffset(filterPreset, state.filterIntensity)
        } else {
            com.example.data.model.FilterPresets.IDENTITY_MAT3 to com.example.data.model.FilterPresets.ZERO_OFFSET
        }
        glSurfaceView.updateRenderParams(
            GlRenderParams(
                libPatcher = state.libPatcher,
                warmTint = state.activeProfileWarmTint,
                shadowOffset = state.shadowSliderOffset,
                lutIntensity = state.settings.lutIntensity,
                filterEnabled = filterEnabled,
                filterMatrix = filterMat3,
                filterOffset = filterOffset,
                peakingEnabled = state.settings.peakingEnabled,
                peakingSensitivity = state.settings.peakingSensitivity,
                peakingColorRgb = state.settings.peakingColor.rgb,
                zebraEnabled = state.settings.zebraEnabled,
                zebraThreshold = state.settings.zebraThreshold,
                falseColorEnabled = state.settings.falseColorEnabled,
                anamorphicFactor = state.settings.anamorphicFactor.factor,
                soocEnabled = true,
                soocParams = state.activeSoocParams,
                soocIntensity = state.settings.soocIntensity
            )
        )
        cameraManager.updateVideoGradeParams(
            VideoGradeParams(
                libPatcher = state.libPatcher,
                warmTint = state.activeProfileWarmTint,
                lut = state.activeLutData,
                lutIntensity = state.settings.lutIntensity,
                filterEnabled = filterEnabled,
                filterMatrix = filterMat3,
                filterOffset = filterOffset,
                soocParams = state.activeSoocParams,
                soocIntensity = state.settings.soocIntensity,
                applyColorGrade = state.settings.recordLutToVideo,
                cropTargetRatio = if (state.settings.videoAspectRatio.needsVideoMatteFrame) {
                    state.settings.videoAspectRatio.ratioValue
                } else null
            )
        )
    }

    LaunchedEffect(state.activeLutData) {
        glSurfaceView.setLut(state.activeLutData)
    }

    LaunchedEffect(state.flashMode, isCameraReady) {
        if (isCameraReady) cameraManager.applyFlashMode(state.flashMode)
    }

    LaunchedEffect(state.proSettings, state.currentMode, isCameraReady) {
        if (!isCameraReady) return@LaunchedEffect
        if (state.currentMode.isProControlsEnabled) {
            cameraManager.applyProSettings(state.proSettings)
        } else {
            cameraManager.setExposureCompensation(state.proSettings.evIndex)
        }
    }

    val performShutterAction: () -> Unit = {
        if (state.currentMode.isVideoGroup) {
            if (state.isRecording) {
                cameraManager.stopRecording()
            } else {
                val hasAudioPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (state.isMicEnabled && !hasAudioPerm) {
                    showAudioDialog = true
                } else {
                    startVideoRecordingInternal(
                        cameraManager = cameraManager,
                        viewModel = viewModel,
                        withAudio = hasAudioPerm && state.isMicEnabled
                    )
                }
            }
        } else {
            val shouldRecordLive = state.currentMode == CameraMode.PHOTO &&
                state.settings.enableLivePhoto &&
                !state.isRecordingLivePhoto
            val isHighResSelected = if (state.isFrontCamera) {
                (state.settings.frontPhotoResolution.targetMp ?: 0) >= 40
            } else {
                (state.settings.rearPhotoResolution.targetMp ?: 0) >= 40
            }
            val burstCount = when (state.currentMode) {
                CameraMode.NIGHT -> 5
                CameraMode.PHOTO -> if (isHighResSelected) 1 else state.settings.hdrMode.frameCount
                else -> 1
            }
            viewModel.triggerShutterEffects(isMultiFrame = burstCount > 1)
            var liveSessionActive = false
            if (shouldRecordLive) {
                val hasAudioPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
                val tempLiveFile = java.io.File(context.cacheDir, "motion_live_$ts.mp4")
                viewModel.beginLivePhotoSession(tempLiveFile)
                val startedLive = cameraManager.startLivePhotoClip(
                    withAudio = hasAudioPerm && state.isMicEnabled,
                    outputFile = tempLiveFile
                ) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> {
                            viewModel.startLivePhotoCountdown {
                                cameraManager.stopLivePhotoRecording()
                            }
                        }
                        is VideoRecordEvent.Finalize -> {
                            if (event.hasError()) {
                                viewModel.onLivePhotoFinalized("Lỗi Live Photo: mã ${event.error}")
                            } else {
                                viewModel.onLivePhotoFinalized()
                            }
                        }
                    }
                }
                if (startedLive) {
                    liveSessionActive = true
                } else {
                    viewModel.onLivePhotoFinalized("Không thể quay kèm Live Photo — chỉ lưu ảnh tĩnh")
                }
            }
            cameraManager.captureBurstFrames(
                frameCount = burstCount,
                onComplete = { frames -> viewModel.processBurstFrames(frames, saveForMotionPhoto = liveSessionActive) },
                onError = { err ->
                    if (liveSessionActive) cameraManager.stopLivePhotoRecording()
                    viewModel.onCaptureFinished(err)
                }
            )
        }
    }

    val activeProfile = remember(state.settings.activeProfileId, state.customProfiles, state.builtInProfiles) {
        GCamPresets.findById(state.settings.activeProfileId, state.customProfiles, state.builtInProfiles)
    }
    val profileShortTag = remember(activeProfile.name) {
        activeProfile.name.split(" ").firstOrNull()?.take(6)?.uppercase() ?: "CFG"
    }

    BackHandler(enabled = state.activeTopMenu != TopControlMenu.NONE) {
        viewModel.dismissTopMenu()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TopControlBar(
            flashMode = state.flashMode,
            hasFlash = state.capabilities.hasFlash,
            aspectRatio = state.activeAspectRatio,
            timerOption = state.timerOption,
            activeTopMenu = state.activeTopMenu,
            activeBadge = state.activeExtensionBadge,
            isRecording = state.isRecording,
            recordingDurationSec = state.recordingDurationSec,
            isVideoMode = state.currentMode.isVideoGroup,
            isPhotoMode = state.currentMode == CameraMode.PHOTO,
            livePhotoEnabled = state.settings.enableLivePhoto,
            isMicEnabled = state.isMicEnabled,
            iconRotationDeg = state.deviceRotationDeg,
            videoFps = state.settings.videoFps,
            videoQuality = state.settings.videoQuality,
            shutterDisplayMode = state.settings.shutterDisplayMode,
            proSettings = state.proSettings,
            zoomRatio = state.zoomRatio,
            storageFreeGb = state.storageFreeGb,
            storageEstMinutes = state.storageEstMinutes,
            onToggleShutterDisplayMode = viewModel::toggleShutterDisplayMode,
            onToggleTopMenu = { menu ->
                if (state.settings.hapticEnabled) {
                    rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                viewModel.toggleTopMenu(menu)
            },
            onToggleLivePhoto = viewModel::toggleLivePhoto,
            onToggleMic = viewModel::toggleMic,
            modifier = Modifier.zIndex(10f)
        )

        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(PureBlack)
        ) {
            val targetRatio = state.activeAspectRatio.ratioValue
            val sizeModifier = if (targetRatio != null) {
                val horizontalMargin = 4.dp
                val availW = (maxWidth - horizontalMargin).coerceAtLeast(1.dp)
                val availH = maxHeight.coerceAtLeast(1.dp)
                val (fittedW, fittedH) = if (availW / availH > targetRatio) {
                    (availH * targetRatio) to availH
                } else {
                    availW to (availW / targetRatio)
                }
                Modifier.size(width = fittedW, height = fittedH)
            } else {
                Modifier.fillMaxSize()
            }

            Box(
                modifier = sizeModifier
                    .clip(RoundedCornerShape(if (targetRatio != null) 16.dp else 0.dp))
                    .background(PureBlack)
                    .onSizeChanged { viewfinderSize = it }
                    .pointerInput(state.capabilities.minZoom, state.capabilities.maxZoom) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                val nextZoom = latestState.zoomRatio * zoomChange
                                viewModel.setZoomRatio(nextZoom)
                                cameraManager.setZoomRatio(nextZoom)
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (viewfinderSize.width > 0 && viewfinderSize.height > 0) {
                                    val xf = offset.x / viewfinderSize.width
                                    val yf = offset.y / viewfinderSize.height
                                    cameraManager.focusAtNormalizedPoint(xf, yf, lockAeAf = false)
                                    viewModel.showFocusReticle(xf, yf, locked = false)
                                    if (state.currentMode == CameraMode.PORTRAIT) {
                                        viewModel.setPortraitFocusPoint(xf, yf)
                                    }
                                }
                            },
                            onLongPress = { offset ->
                                if (viewfinderSize.width > 0 && viewfinderSize.height > 0) {
                                    val xf = offset.x / viewfinderSize.width
                                    val yf = offset.y / viewfinderSize.height
                                    if (state.settings.hapticEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    cameraManager.focusAtNormalizedPoint(xf, yf, lockAeAf = true)
                                    viewModel.showFocusReticle(xf, yf, locked = true)
                                }
                            }
                        )
                    }
            ) {
                AndroidView(
                    factory = { glSurfaceView },
                    modifier = Modifier.fillMaxSize()
                )

                FrameGuidesOverlay(
                    guide = state.settings.frameGuide,
                    maskOpacity = state.settings.frameGuideOpacity
                )

                GridOverlay(gridMode = state.settings.gridMode)

                if (state.settings.showHorizonLevel) {
                    HorizonLevelOverlay(
                        rollAngleDeg = state.rollAngleDeg,
                        isAligned = state.isLevelAligned
                    )
                }

                // Live-only Doka AI Composition Overlay
                AiCompositionOverlay(
                    state = state.aiFraming,
                    deviceRotationDeg = state.deviceRotationDeg,
                    onContinueZoom = {
                        val z = state.aiFraming.advice?.suggestedZoom ?: 2f
                        viewModel.setZoomRatio(z)
                        cameraManager.setZoomRatio(z)
                    },
                    onResetZoom = {
                        viewModel.animateZoomTo(1f, cameraManager::setZoomRatio)
                    },
                    onApplySuggestedPreset = viewModel::applyAiSuggestedPreset,
                    onUndoPreset = viewModel::undoAiSuggestedPreset,
                    onDismiss = viewModel::stopAiFraming
                )

                val showQrOverlay = state.currentMode == CameraMode.PHOTO &&
                    !state.isCapturing &&
                    state.countdownRemaining == 0 &&
                    !state.showQuickSettings &&
                    state.activeTopMenu == TopControlMenu.NONE &&
                    !state.showConfigSheet &&
                    !state.showSoocSheet &&
                    !state.showLibPatcherSheet &&
                    !state.showLutSheet &&
                    !state.showCinemaAssistSheet &&
                    !state.showSlateDialog &&
                    !state.showAiConfigSheet
                if (showQrOverlay) {
                    QrDetectionOverlay(
                        qr = state.qrDetection,
                        deviceRotationDeg = state.deviceRotationDeg,
                        autoZoomApplied = state.qrAutoZoomApplied,
                        showIdleReticle = false,
                        onActionClick = { qr ->
                            val msg = QrCodeActionHandler.performPrimaryAction(context, qr)
                            if (msg.isNotBlank()) viewModel.showBanner(msg)
                        },
                        onWifiSettingsClick = {
                            val msg = QrCodeActionHandler.openWifiSettings(context)
                            if (msg.isNotBlank()) viewModel.showBanner(msg)
                        },
                        onResetAutoZoom = {
                            viewModel.animateZoomTo(1f, cameraManager::setZoomRatio)
                        },
                        onDismiss = viewModel::dismissQrDetection
                    )
                }

                FocusReticleOverlay(
                    focusState = state.focusReticle,
                    onEvDrag = viewModel::dragFocusEv,
                    onShadowDrag = viewModel::dragFocusShadows
                )

                if (!state.currentMode.isVideoGroup) {
                    GCamFloatingControls(
                        hdrMode = state.settings.hdrMode,
                        whiteBalance = state.proSettings.whiteBalance,
                        activeProfileShort = profileShortTag,
                        watermarkEnabled = state.settings.enableWatermark,
                        onCycleHdr = viewModel::cycleHdrMode,
                        onCycleAwb = viewModel::cycleAwbQuick,
                        onOpenConfig = { viewModel.toggleConfigSheet(true) },
                        onToggleWatermark = viewModel::toggleWatermarkQuick,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp, start = 8.dp, end = 8.dp)
                    )
                }

                if (state.currentMode.isVideoGroup && state.settings.showVuMeter) {
                    AudioVuMeter(
                        leftDb = state.audioLeftDb,
                        rightDb = state.audioRightDb,
                        peakDb = state.audioPeakDb,
                        isMicEnabled = state.isMicEnabled,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    )
                }

                if (state.currentMode.isVideoGroup && state.settings.waveformEnabled) {
                    WaveformOverlay(
                        waveformData = state.waveformData,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    )
                }

                val thermalWarn = state.thermalWarning
                val demandingVideo = state.settings.videoQuality == VideoQualityOption.UHD_4K &&
                    state.settings.videoFps == VideoFpsOption.FPS_60 ||
                    state.settings.videoFps == VideoFpsOption.FPS_120
                if (state.currentMode.isVideoGroup && thermalWarn != null && (thermalWarn.severity >= 2 || demandingVideo)) {
                    Surface(
                        color = GlassSurface.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(
                            0.8.dp,
                            if (thermalWarn.severity >= 2) RecCrimson else CinemaAmber
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Text(
                            text = thermalWarn.message,
                            color = if (thermalWarn.severity >= 2) RecCrimson else CinemaAmber,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (state.currentMode == CameraMode.PRO && state.settings.showHistogram) {
                    HistogramOverlay(
                        bins = state.histogramBins,
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    )
                }

                val bannerText = when {
                    state.isRecordingLivePhoto -> "LIVE · ${state.livePhotoSecondsRemaining}s"
                    state.isStackingHdr -> stringResource(R.string.gcam_stacking_msg)
                    else -> state.statusBanner
                }
                val isHighlightBanner = state.isRecordingLivePhoto || state.isStackingHdr
                androidx.compose.animation.AnimatedVisibility(
                    visible = !bannerText.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp, start = 16.dp, end = 16.dp)
                ) {
                    Surface(
                        color = GlassSurface,
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(0.5.dp, if (isHighlightBanner) CinemaAmber else GlassBorder)
                    ) {
                        Text(
                            text = bannerText.orEmpty(),
                            color = if (isHighlightBanner) CinemaAmber else TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = state.countdownRemaining > 0,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = state.countdownRemaining.toString(),
                        color = AmberGold,
                        fontSize = 96.sp,
                        fontWeight = FontWeight.Light
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = state.showShutterFlash,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)))
                }
            }

            if (state.activeTopMenu != TopControlMenu.NONE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(19f)
                        .pointerInput(Unit) {
                            detectTapGestures { viewModel.dismissTopMenu() }
                        }
                )
            }

            TopControlMenuPanel(
                activeMenu = state.activeTopMenu,
                flashMode = state.flashMode,
                aspectRatio = state.activeAspectRatio,
                timerOption = state.timerOption,
                isVideoMode = state.currentMode.isVideoGroup,
                onSelectFlash = { mode ->
                    if (state.settings.hapticEnabled) {
                        rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    viewModel.selectFlashMode(mode)
                },
                onSelectAspectRatio = { option ->
                    if (state.settings.hapticEnabled) {
                        rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    viewModel.selectAspectRatio(option)
                },
                onSelectTimer = { option ->
                    if (state.settings.hapticEnabled) {
                        rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    viewModel.selectTimerOption(option)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp, start = 12.dp, end = 12.dp)
                    .zIndex(20f)
            )
        }

        BottomControlDeck(
            state = state,
            onSelectMode = { mode ->
                viewModel.selectMode(mode)
                if (mode.isVideoGroup) {
                    val hasAudio = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasAudio) audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onSelectMainTab = onSelectMainTab,
            onToggleFilterStrip = viewModel::toggleFilterStrip,
            onToggleFilmStrip = viewModel::toggleFilmStripQuick,
            onOpenSoocEditor = { viewModel.toggleSoocSheet(true) },
            onSelectSoocPreset = viewModel::selectSoocPreset,
            onToggleAiFraming = {
                viewModel.toggleAiFraming(
                    captureSmallFrame = { cb -> cameraManager.captureSmallBitmapForAi(cb) },
                    getLiveFrame = { cameraManager.getLatestLiveFrameBitmap(96) },
                    onAutoZoom = { targetZoom -> cameraManager.setZoomRatio(targetZoom) }
                )
            },
            onSelectFilter = viewModel::selectFilter,
            onFilterIntensityChange = {
                viewModel.setFilterIntensity(it)
                viewModel.persistFilterIntensity()
            },
            onSelectZoomPreset = { preset ->
                viewModel.animateZoomTo(preset, cameraManager::setZoomRatio)
            },
            onToggleZoomDial = viewModel::toggleZoomDial,
            onZoomChange = { ratio ->
                viewModel.setZoomRatio(ratio)
                cameraManager.setZoomRatio(ratio)
            },
            onSelectProTab = viewModel::selectProTab,
            onEvChange = viewModel::updateEvIndex,
            onIsoChange = viewModel::updateIso,
            onShutterChange = viewModel::updateShutter,
            onFocusChange = viewModel::updateFocusDistance,
            onWbChange = viewModel::updateWhiteBalance,
            onWbKelvinChange = viewModel::updateWbKelvin,
            onWbTintChange = viewModel::updateWbTint,
            onToggleAeLock = viewModel::toggleAeLock,
            onToggleWbLock = viewModel::toggleWbLock,
            onToggleRaw = viewModel::toggleRaw,
            onResetAuto = {
                viewModel.resetProToAuto()
                cameraManager.resetProSettings()
            },
            onOpenLutSheet = { viewModel.toggleLutSheet(true) },
            onOpenCinemaAssist = { viewModel.toggleCinemaAssistSheet(true) },
            onOpenSlateDialog = { viewModel.toggleSlateDialog(true) },
            onApertureChange = viewModel::setSimulatedAperture,
            onBokehShapeChange = viewModel::setBokehShape,
            onMarkRackA = viewModel::markRackPointA,
            onMarkRackB = viewModel::markRackPointB,
            onPullRackA = {
                val target = state.rackFocus.pointA ?: return@BottomControlDeck
                rackFocusController.pull(scope, state.proSettings.focusDistance, target, state.rackFocus.durationSec, "A")
            },
            onPullRackB = {
                val target = state.rackFocus.pointB ?: return@BottomControlDeck
                rackFocusController.pull(scope, state.proSettings.focusDistance, target, state.rackFocus.durationSec, "B")
            },
            onCycleRackDuration = viewModel::cycleRackDuration,
            onShutterClick = {
                viewModel.dismissTopMenu()
                viewModel.triggerTimerOrAction(performShutterAction)
            },
            onPauseResumeClick = {
                if (state.isRecordingPaused) cameraManager.resumeRecording()
                else cameraManager.pauseRecording()
            },
            onSnapshotClick = {
                viewModel.triggerShutterEffects(isMultiFrame = false)
                cameraManager.captureDirectToMediaStore(
                    onSaved = { viewModel.onCaptureFinished() },
                    onError = { viewModel.onCaptureFinished(it) }
                )
            },
            onSwitchCamera = {
                viewModel.dismissTopMenu()
                viewModel.switchCamera()
            },
            onOpenGallery = onOpenGallery,
            modifier = Modifier.zIndex(10f)
        )
    }

    // Sheets & Dialogs
    if (state.showConfigSheet) {
        ConfigProfileSheet(
            activeProfileId = state.settings.activeProfileId,
            customProfiles = state.customProfiles,
            watermarkStyle = state.settings.watermarkStyle,
            customDeviceLabel = state.settings.customDeviceLabel,
            onSelectProfile = viewModel::selectConfigProfile,
            onOpenLibPatcher = {
                viewModel.toggleConfigSheet(false)
                viewModel.toggleLibPatcherSheet(true)
            },
            onImportJson = { importJsonLauncher.launch(arrayOf("*/*")) },
            onExportJson = { exportJsonLauncher.launch("lumina_config_${activeProfile.id}.json") },
            onWatermarkStyleChange = viewModel::setWatermarkStyle,
            onCustomDeviceLabelChange = viewModel::setCustomDeviceLabel,
            onResetToOriginal = viewModel::resetConfigToOriginal,
            onDismiss = { viewModel.toggleConfigSheet(false) }
        )
    }

    if (state.showLibPatcherSheet) {
        LibPatcherSheet(
            params = state.libPatcher,
            onParamsChange = viewModel::updateLibPatcher,
            onReset = viewModel::resetLibPatcher,
            onDismiss = { viewModel.toggleLibPatcherSheet(false) }
        )
    }

    if (state.showLutSheet) {
        LutSelectorSheet(
            activeLutId = state.settings.activeLutId,
            lutIntensity = state.settings.lutIntensity,
            customLuts = state.customLuts,
            onSelectLut = viewModel::selectLut,
            onIntensityChange = viewModel::setLutIntensity,
            onImportCubeLut = { importCubeLauncher.launch(arrayOf("*/*")) },
            onResetToOriginal = viewModel::resetLutToOriginal,
            onDismiss = { viewModel.toggleLutSheet(false) }
        )
    }

    if (state.showSoocSheet) {
        SoocEditorSheet(
            activeSoocId = state.settings.activeSoocId,
            soocIntensity = state.settings.soocIntensity,
            params = state.activeSoocParams,
            customRecipes = state.customSoocRecipes,
            onSelectPreset = viewModel::selectSoocPreset,
            onIntensityChange = viewModel::updateSoocIntensity,
            onParamsChange = viewModel::updateSoocParams,
            onSaveRecipe = viewModel::saveCustomSoocRecipe,
            onImportRecipes = { importSoocLauncher.launch(arrayOf("application/json", "text/plain")) },
            onExportRecipe = { exportSoocLauncher.launch("lumina_sooc_${state.settings.activeSoocId}.json") },
            onResetToOriginal = viewModel::resetSoocToOriginal,
            onDismiss = { viewModel.toggleSoocSheet(false) }
        )
    }

    if (state.showCinemaAssistSheet) {
        CinemaAssistSheet(
            settings = state.settings,
            capabilities = state.capabilities,
            audioInputDevices = state.audioInputDevices,
            videoRigPresets = state.videoRigPresets,
            onPeakingToggle = viewModel::setPeakingEnabled,
            onPeakingColorChange = viewModel::setPeakingColor,
            onPeakingSensitivityChange = viewModel::setPeakingSensitivity,
            onZebraToggle = viewModel::setZebraEnabled,
            onZebraThresholdChange = viewModel::setZebraThreshold,
            onFalseColorToggle = viewModel::setFalseColorEnabled,
            onWaveformToggle = viewModel::setWaveformEnabled,
            onRecordLutToVideoToggle = viewModel::setRecordLutToVideo,
            onDynamicRangeChange = viewModel::setVideoDynamicRange,
            onCodecChange = viewModel::setVideoCodec,
            onBitrateChange = viewModel::setVideoBitrate,
            onFpsChange = viewModel::setVideoFps,
            onShutterAngleChange = viewModel::setShutterAngleDeg,
            onWindReductionToggle = viewModel::setWindReductionEnabled,
            onMicGainChange = viewModel::setMicGainDb,
            onAudioDeviceChange = viewModel::setPreferredAudioDeviceId,
            onApplyRigPreset = viewModel::applyVideoRigPreset,
            onSaveRigPreset = viewModel::saveCurrentVideoRigPreset,
            onImportRigPreset = { importRigLauncher.launch(arrayOf("application/json", "text/plain")) },
            onExportRigPreset = { exportRigLauncher.launch("lumina_rig_${state.settings.videoFps.fps}fps.json") },
            onFrameGuideChange = viewModel::setFrameGuide,
            onFrameOpacityChange = viewModel::setFrameGuideOpacity,
            onAnamorphicChange = viewModel::setAnamorphicFactor,
            onDismiss = { viewModel.toggleCinemaAssistSheet(false) }
        )
    }

    if (state.showSlateDialog) {
        SlateEditorDialog(
            current = state.slate,
            namingTemplate = state.settings.slateNamingTemplate,
            onSave = { slate, tmpl ->
                viewModel.updateSlate(slate)
                viewModel.setSlateNamingTemplate(tmpl)
            },
            onDismiss = { viewModel.toggleSlateDialog(false) }
        )
    }

    if (showAudioDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            containerColor = ObsidianSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text(stringResource(R.string.permission_audio_title)) },
            text = { Text(stringResource(R.string.permission_audio_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        showAudioDialog = false
                        pendingRecordAfterAudio = true
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = PureBlack)
                ) {
                    Text(stringResource(R.string.permission_audio_allow))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAudioDialog = false
                        startVideoRecordingInternal(cameraManager, viewModel, withAudio = false)
                    }
                ) {
                    Text(stringResource(R.string.permission_audio_skip), color = TextSecondary)
                }
            }
        )
    }
}

private fun startVideoRecordingInternal(
    cameraManager: CameraManager,
    viewModel: CameraViewModel,
    withAudio: Boolean
) {
    val s = viewModel.uiState.value
    val started = cameraManager.startRecording(
        withAudio = withAudio,
        slate = s.slate,
        namingTemplate = s.settings.slateNamingTemplate
    ) { event ->
        when (event) {
            is VideoRecordEvent.Start -> viewModel.setRecordingStarted()
            is VideoRecordEvent.Pause -> viewModel.setRecordingPaused(true)
            is VideoRecordEvent.Resume -> viewModel.setRecordingPaused(false)
            is VideoRecordEvent.Finalize -> {
                if (event.hasError()) viewModel.setRecordingFinalized("Lỗi quay video: mã ${event.error}")
                else viewModel.setRecordingFinalized()
            }
        }
    }
    if (!started) viewModel.showBanner("Không thể bắt đầu quay video trên thiết bị này")
}
