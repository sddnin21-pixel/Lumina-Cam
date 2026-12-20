package com.example.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.view.HapticFeedbackConstants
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.camera.AudioLevelMonitor
import com.example.camera.CameraManager
import com.example.camera.OrientationAndLevelMonitor
import com.example.data.model.CameraMode
import com.example.data.model.GCamPresets
import com.example.gl.CameraGLSurfaceView
import com.example.gl.GlRenderParams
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
import com.example.ui.camera.components.QuickSettingsSheet
import com.example.ui.camera.components.SlateEditorDialog
import com.example.ui.camera.components.TopControlBar
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenGallery: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val rootView = LocalView.current
    val scope = rememberCoroutineScope()

    val state by viewModel.uiState.collectAsStateWithLifecycle()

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

    val audioMonitor = remember(scope) {
        AudioLevelMonitor(scope) { left, right, peak ->
            viewModel.updateAudioLevel(left, right, peak)
        }
    }

    // SAF Launchers for GCam JSON Import/Export & Cinema .cube LUT import
    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importConfigJson) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportCurrentProfileJson) }

    val importCubeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            val name = it.lastPathSegment?.substringAfterLast('/') ?: "custom_lut.cube"
            viewModel.importCubeLut(it, name)
        }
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

    // Manage AudioRecord VU monitor cleanly in VIDEO mode when mic permission granted and not recording.
    LaunchedEffect(state.currentMode, state.isMicEnabled, state.isRecording) {
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (state.currentMode == CameraMode.VIDEO && state.isMicEnabled && hasAudio && !state.isRecording) {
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
            onLevelChanged = { rollDeg, aligned ->
                if (aligned && !wasLevelAligned && state.settings.showHorizonLevel) {
                    rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                wasLevelAligned = aligned
                viewModel.updateHorizonLevel(rollDeg, aligned)
            }
        )
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView.onPause()
                else -> Unit
            }
        }
        monitor.start()
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        glSurfaceView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            monitor.stop()
            audioMonitor.stop()
            glSurfaceView.onPause()
            glSurfaceView.releaseResources()
            cameraManager.release()
        }
    }

    // Bind CameraX to the OpenGL ES SurfaceTexture whenever mode/lens/ratio/quality/histogram/livePhoto change
    LaunchedEffect(
        isCameraReady,
        glSurfaceTexture,
        state.currentMode,
        state.isFrontCamera,
        state.settings.aspectRatio,
        state.settings.videoQuality,
        state.settings.showHistogram,
        state.settings.enableLivePhoto
    ) {
        val surfaceTex = glSurfaceTexture ?: return@LaunchedEffect
        if (!isCameraReady) return@LaunchedEffect
        val result = cameraManager.bindCamera(
            lifecycleOwner = lifecycleOwner,
            surfaceTexture = surfaceTex,
            mode = state.currentMode,
            isFrontCamera = state.isFrontCamera,
            settings = state.settings,
            flashMode = state.flashMode,
            onHistogramUpdate = viewModel::updateHistogram
        )
        viewModel.updateCapabilities(
            capabilities = result.capabilities,
            badge = result.activeExtensionBadge,
            fallbackMessage = result.fallbackMessage
        )
    }

    // Push live GLSL parameters to GPU renderer
    LaunchedEffect(
        state.libPatcher,
        state.activeProfileWarmTint,
        state.shadowSliderOffset,
        state.settings.lutIntensity,
        state.settings.peakingEnabled,
        state.settings.peakingColor,
        state.settings.peakingSensitivity,
        state.settings.zebraEnabled,
        state.settings.zebraThreshold,
        state.settings.anamorphicFactor
    ) {
        glSurfaceView.updateRenderParams(
            GlRenderParams(
                libPatcher = state.libPatcher,
                warmTint = state.activeProfileWarmTint,
                shadowOffset = state.shadowSliderOffset,
                lutIntensity = state.settings.lutIntensity,
                peakingEnabled = state.settings.peakingEnabled,
                peakingSensitivity = state.settings.peakingSensitivity,
                peakingColorRgb = state.settings.peakingColor.rgb,
                zebraEnabled = state.settings.zebraEnabled,
                zebraThreshold = state.settings.zebraThreshold,
                anamorphicFactor = state.settings.anamorphicFactor.factor
            )
        )
    }

    // Push active 3D LUT texture to GPU renderer
    LaunchedEffect(state.activeLutData) {
        glSurfaceView.setLut(state.activeLutData)
    }

    LaunchedEffect(state.flashMode, isCameraReady) {
        if (isCameraReady) cameraManager.applyFlashMode(state.flashMode)
    }

    LaunchedEffect(state.proSettings, state.currentMode, isCameraReady) {
        if (!isCameraReady) return@LaunchedEffect
        if (state.currentMode == CameraMode.PRO) {
            cameraManager.applyProSettings(state.proSettings)
        } else {
            cameraManager.setExposureCompensation(state.proSettings.evIndex)
        }
    }

    val performShutterAction: () -> Unit = {
        if (state.currentMode == CameraMode.VIDEO) {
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
            val burstCount = when (state.currentMode) {
                CameraMode.NIGHT -> 5
                CameraMode.PHOTO -> state.settings.hdrMode.frameCount
                else -> 1
            }
            viewModel.triggerShutterEffects(isMultiFrame = burstCount > 1)
            if (shouldRecordLive) {
                val hasAudioPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
                val liveFileName = "LUMINA_LIVE_$ts.mp4"
                val startedLive = cameraManager.startLivePhotoClip(
                    withAudio = hasAudioPerm && state.isMicEnabled,
                    fileName = liveFileName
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
                if (!startedLive) {
                    viewModel.showBanner("Không thể quay kèm Live Photo trên thiết bị này")
                }
            }
            cameraManager.captureBurstFrames(
                frameCount = burstCount,
                onComplete = { frames -> viewModel.processBurstFrames(frames) },
                onError = { err -> viewModel.onCaptureFinished(err) }
            )
        }
    }

    val activeProfile = remember(state.settings.activeProfileId, state.customProfiles) {
        GCamPresets.findById(state.settings.activeProfileId, state.customProfiles)
    }
    val profileShortTag = remember(activeProfile.name) {
        activeProfile.name.split(" ").firstOrNull()?.take(6)?.uppercase() ?: "CFG"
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
            aspectRatio = state.settings.aspectRatio,
            timerOption = state.timerOption,
            activeBadge = state.activeExtensionBadge,
            isRecording = state.isRecording,
            recordingDurationSec = state.recordingDurationSec,
            isVideoMode = state.currentMode == CameraMode.VIDEO,
            isPhotoMode = state.currentMode == CameraMode.PHOTO,
            livePhotoEnabled = state.settings.enableLivePhoto,
            isMicEnabled = state.isMicEnabled,
            iconRotationDeg = state.deviceRotationDeg,
            videoFps = state.settings.videoFps,
            shutterDisplayMode = state.settings.shutterDisplayMode,
            proSettings = state.proSettings,
            zoomRatio = state.zoomRatio,
            storageFreeGb = state.storageFreeGb,
            storageEstMinutes = state.storageEstMinutes,
            onToggleShutterDisplayMode = viewModel::toggleShutterDisplayMode,
            onCycleFlash = viewModel::cycleFlash,
            onCycleAspectRatio = viewModel::cycleAspectRatio,
            onCycleTimer = viewModel::cycleTimer,
            onToggleLivePhoto = viewModel::toggleLivePhoto,
            onToggleMic = viewModel::toggleMic,
            onOpenQuickSettings = { viewModel.toggleQuickSettings(true) },
            modifier = Modifier.zIndex(10f)
        )

        // Viewfinder with OpenGL ES GPU pipeline + overlays strictly bounded so GLSurfaceView
        // can NEVER overlap TopControlBar or BottomControlDeck.
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(PureBlack)
        ) {
            val targetRatio = state.settings.aspectRatio.ratioValue
            val sizeModifier = if (targetRatio != null) {
                val horizontalMargin = 8.dp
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
                    .clip(RoundedCornerShape(if (targetRatio != null) 18.dp else 0.dp))
                    .background(PureBlack)
                    .onSizeChanged { viewfinderSize = it }
                    .pointerInput(state.capabilities.minZoom, state.capabilities.maxZoom) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                val nextZoom = state.zoomRatio * zoomChange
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
                                }
                            },
                            onLongPress = { offset ->
                                if (viewfinderSize.width > 0 && viewfinderSize.height > 0) {
                                    val xf = offset.x / viewfinderSize.width
                                    val yf = offset.y / viewfinderSize.height
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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

                // Viewfinder-only Cinema Frame Guides
                FrameGuidesOverlay(
                    guide = state.settings.frameGuide,
                    maskOpacity = state.settings.frameGuideOpacity
                )

                // Composition Grid Overlay
                GridOverlay(gridMode = state.settings.gridMode)

                // Virtual Horizon Level
                if (state.settings.showHorizonLevel) {
                    HorizonLevelOverlay(
                        rollAngleDeg = state.rollAngleDeg,
                        isAligned = state.isLevelAligned
                    )
                }

                // Dual On-Screen Sliders Focus Reticle (Shadows Left + EV Right)
                FocusReticleOverlay(
                    focusState = state.focusReticle,
                    onEvDrag = viewModel::dragFocusEv,
                    onShadowDrag = viewModel::dragFocusShadows
                )

                // GCam Floating Edge Toggles (Photo / Pro / Night modes)
                if (state.currentMode != CameraMode.VIDEO) {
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
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                    )
                }

                // Live Audio VU Meter (Video mode)
                if (state.currentMode == CameraMode.VIDEO) {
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

                // Real-time Histogram in Pro Mode
                if (state.currentMode == CameraMode.PRO && state.settings.showHistogram) {
                    HistogramOverlay(
                        bins = state.histogramBins,
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    )
                }

                // Live Photo 3s recording / Stacking HDR+ indicator / Status banner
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

                // Timer Countdown Center Display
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

                // Fast Shutter Flash (< 120ms)
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.showShutterFlash,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)))
                }
            }
        }

        BottomControlDeck(
            state = state,
            onSelectMode = { mode ->
                viewModel.selectMode(mode)
                if (mode == CameraMode.VIDEO) {
                    val hasAudio = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasAudio) audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onToggleFilterStrip = viewModel::toggleFilterStrip,
            onSelectFilter = viewModel::selectFilter,
            onFilterIntensityChange = {
                viewModel.setFilterIntensity(it)
                viewModel.persistFilterIntensity()
            },
            onSelectZoomPreset = { preset ->
                viewModel.setZoomRatio(preset)
                cameraManager.setZoomRatio(preset)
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
            onToggleRaw = viewModel::toggleRaw,
            onResetAuto = {
                viewModel.resetProToAuto()
                cameraManager.resetProSettings()
            },
            onOpenLutSheet = { viewModel.toggleLutSheet(true) },
            onOpenCinemaAssist = { viewModel.toggleCinemaAssistSheet(true) },
            onOpenSlateDialog = { viewModel.toggleSlateDialog(true) },
            onShutterClick = { viewModel.triggerTimerOrAction(performShutterAction) },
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
            onSwitchCamera = viewModel::switchCamera,
            onOpenGallery = onOpenGallery,
            modifier = Modifier.zIndex(10f)
        )
    }

    // Sheets & Dialogs
    if (state.showQuickSettings) {
        QuickSettingsSheet(
            settings = state.settings,
            capabilities = state.capabilities,
            onDismiss = { viewModel.toggleQuickSettings(false) },
            onGridChange = viewModel::setGridMode,
            onHorizonToggle = viewModel::setHorizonEnabled,
            onWatermarkToggle = viewModel::setWatermarkEnabled,
            onHistogramToggle = viewModel::setHistogramEnabled,
            onShutterSoundToggle = viewModel::setShutterSoundEnabled,
            onMirrorSelfieToggle = viewModel::setMirrorSelfieEnabled,
            onVideoQualityChange = viewModel::setVideoQuality,
            onVideoFpsChange = viewModel::setVideoFps,
            onRawToggle = viewModel::setRawEnabled,
            onLivePhotoToggle = viewModel::setLivePhotoEnabled
        )
    }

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
            onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
            onExportJson = { exportJsonLauncher.launch("lumina_config_${activeProfile.id}.json") },
            onWatermarkStyleChange = viewModel::setWatermarkStyle,
            onCustomDeviceLabelChange = viewModel::setCustomDeviceLabel,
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
            onDismiss = { viewModel.toggleLutSheet(false) }
        )
    }

    if (state.showCinemaAssistSheet) {
        CinemaAssistSheet(
            settings = state.settings,
            onPeakingToggle = viewModel::setPeakingEnabled,
            onPeakingColorChange = viewModel::setPeakingColor,
            onPeakingSensitivityChange = viewModel::setPeakingSensitivity,
            onZebraToggle = viewModel::setZebraEnabled,
            onZebraThresholdChange = viewModel::setZebraThreshold,
            onFrameGuideChange = viewModel::setFrameGuide,
            onFrameOpacityChange = viewModel::setFrameGuideOpacity,
            onAnamorphicChange = viewModel::setAnamorphicFactor,
            onDismiss = { viewModel.toggleCinemaAssistSheet(false) }
        )
    }

    if (state.showSlateDialog) {
        SlateEditorDialog(
            current = state.slate,
            onSave = viewModel::updateSlate,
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
    val slate = viewModel.uiState.value.slate
    val started = cameraManager.startRecording(withAudio = withAudio, slate = slate) { event ->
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
