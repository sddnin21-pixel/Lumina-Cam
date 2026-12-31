package com.example.ui.camera

import android.app.Application
import android.graphics.Bitmap
import android.media.MediaActionSound
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.LuminaCamApp
import com.example.ai.CompositionAnalyzer
import com.example.ai.OpenAiCompatibleAdvisorProvider
import com.example.camera.ImagePostProcessor
import com.example.camera.MotionPhotoMuxer
import com.example.camera.ProcessedCaptureResult
import com.example.data.model.AiConfig
import com.example.data.model.AiConnectionState
import com.example.data.model.AiFramingStage
import com.example.data.model.AiFramingState
import com.example.data.model.AiUrlValidator
import com.example.data.model.AnamorphicFactor
import com.example.data.model.AspectRatioOption
import com.example.data.model.BokehShape
import com.example.data.model.CameraCapabilities
import com.example.data.model.CameraMode
import com.example.data.model.CameraUiState
import com.example.data.model.FilterPreset
import com.example.data.model.FilterPresets
import com.example.data.model.FlashMode
import com.example.data.model.FocusReticleState
import com.example.data.model.FrameGuideOption
import com.example.data.model.GCamConfigProfile
import com.example.data.model.GCamPresets
import com.example.data.model.GridMode
import com.example.data.model.HdrMode
import com.example.data.model.LibPatcherParams
import com.example.data.model.MainTab
import com.example.data.model.MediaItem
import com.example.data.model.PeakingColor
import com.example.data.model.ProControlTab
import com.example.data.model.ProSettings
import com.example.data.model.QrDetectionState
import com.example.data.model.RefocusSidecarMeta
import com.example.data.model.ShutterDisplayMode
import com.example.data.model.SlateMetadata
import com.example.data.model.SoocParams
import com.example.data.model.SoocPreset
import com.example.data.model.SoocPresets
import com.example.data.model.TimerOption
import com.example.data.model.TopControlMenu
import com.example.data.model.VideoCodecOption
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoQualityOption
import com.example.data.model.WatermarkFrameMode
import com.example.data.model.WatermarkStyle
import com.example.data.model.WhiteBalancePreset
import com.example.data.repository.ConfigProfileRepository
import com.example.gl.OffscreenImageRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LuminaCamApp
    private val settingsRepo = app.settingsRepository
    private val mediaRepo = app.mediaStoreRepository
    private val configRepo = app.configProfileRepository
    private val aiSettingsRepo = app.aiSettingsRepository
    private val aiProvider = OpenAiCompatibleAdvisorProvider()

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var livePhotoJob: Job? = null
    private var bannerJob: Job? = null
    private var reticleClearJob: Job? = null
    private var qrAutoHideJob: Job? = null
    private var zoomAnimJob: Job? = null
    private var lastQrAutoZoomPayload: String? = null
    private var lastQrAutoZoomMs: Long = 0L
    private var aiFramingJob: Job? = null
    private var aiSessionToken: Long = 0L
    private var lastAiCallMs: Long = 0L
    private val galleryRefreshSeq = java.util.concurrent.atomic.AtomicInteger(0)

    private class LiveCaptureSession(
        val videoFile: File,
        var stillResult: ProcessedCaptureResult? = null,
        var videoDone: Boolean = false,
        var videoOk: Boolean = false,
        var videoError: String? = null
    )

    private var pendingLiveSession: LiveCaptureSession? = null

    private val actionSound: MediaActionSound? = runCatching {
        MediaActionSound().apply {
            load(MediaActionSound.SHUTTER_CLICK)
            load(MediaActionSound.START_VIDEO_RECORDING)
            load(MediaActionSound.STOP_VIDEO_RECORDING)
        }
    }.getOrNull()

    init {
        viewModelScope.launch {
            val initial = runCatching { settingsRepo.settingsFlow.first() }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "settings load failed", it)
                }
                .getOrDefault(com.example.data.model.CameraSettings())
            val builtIns = runCatching { configRepo.loadBuiltInProfilesFromAssets() }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "builtInProfiles load failed", it)
                }
                .getOrDefault(emptyList())
            val customs = runCatching { configRepo.loadCustomProfiles() }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "customProfiles load failed", it)
                }
                .getOrDefault(emptyList())
            val customRecipes = runCatching { configRepo.loadCustomSoocRecipes() }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "customSoocRecipes load failed", it)
                }
                .getOrDefault(emptyList())
            val activeProfile = GCamPresets.findById(initial.activeProfileId, customs, builtIns)
            val activeSooc = SoocPresets.findById(initial.activeSoocId, customRecipes)
            val customLuts = runCatching { configRepo.loadCustomLutList() }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "customLuts load failed", it)
                }
                .getOrDefault(emptyList())
            val customRigs = runCatching { configRepo.loadCustomRigPresets() }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "customRigs load failed", it)
                }
                .getOrDefault(emptyList())
            val lutData = runCatching { configRepo.resolveLutData(initial.activeLutId) }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "lutData load failed", it)
                }
                .getOrNull()
            val aiCfg = runCatching { aiSettingsRepo.configFlow.first() }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "aiConfig load failed", it)
                }
                .getOrDefault(com.example.data.model.AiConfig())
            val cacheBytes = runCatching { configRepo.getCacheSizeBytes() }.getOrDefault(0L)
            val audioDevs = runCatching { com.example.camera.AudioDeviceHelper.listInputDevices(app) }
                .onFailure { com.example.camera.AppCrashLogger.logError("CameraViewModel", "listInputDevices failed", it) }
                .getOrDefault(emptyList())

            _uiState.update {
                it.copy(
                    settings = initial,
                    activeFilterId = initial.defaultFilterId,
                    filterIntensity = initial.defaultFilterIntensity,
                    builtInProfiles = builtIns,
                    customProfiles = customs,
                    customSoocRecipes = customRecipes,
                    videoRigPresets = com.example.data.model.VideoRigPreset.BUILT_INS + customRigs,
                    activeSoocParams = activeSooc.params,
                    libPatcher = activeProfile.libPatcher,
                    activeProfileWarmTint = activeProfile.warmTint,
                    customLuts = customLuts,
                    activeLutData = lutData,
                    aiConfig = aiCfg,
                    hasApiKey = runCatching { aiSettingsRepo.hasApiKey() }.getOrDefault(false),
                    apiKeyMasked = runCatching { aiSettingsRepo.getMaskedApiKey() }.getOrDefault(""),
                    cacheSizeBytes = cacheBytes,
                    audioInputDevices = audioDevs
                )
            }
            launch {
                try {
                    settingsRepo.settingsFlow.collect { latest ->
                        _uiState.update { it.copy(settings = latest) }
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "settingsFlow collect failed", t)
                }
            }
            launch {
                try {
                    aiSettingsRepo.configFlow.collect { latestAi ->
                        _uiState.update { it.copy(aiConfig = latestAi) }
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    com.example.camera.AppCrashLogger.logError("CameraViewModel", "aiConfigFlow collect failed", t)
                }
            }
        }
        refreshGallery()
        refreshStorageInfo()
    }

    // ---- Navigation ----
    fun selectMainTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == MainTab.GALLERY) refreshGallery()
        if (tab == MainTab.SETTINGS) refreshCacheSize()
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val size = configRepo.getCacheSizeBytes()
            _uiState.update { it.copy(cacheSizeBytes = size) }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val remaining = configRepo.clearCache()
            _uiState.update { it.copy(cacheSizeBytes = remaining) }
            showBanner("Đã dọn sạch bộ nhớ đệm tạm")
        }
    }

    fun refreshGallery() {
        val seq = galleryRefreshSeq.incrementAndGet()
        viewModelScope.launch {
            try {
                val items = mediaRepo.loadGalleryItems().distinctBy { it.uri }
                if (seq == galleryRefreshSeq.get()) {
                    _uiState.update {
                        it.copy(galleryItems = items, latestMedia = items.firstOrNull())
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                com.example.camera.AppCrashLogger.logError("CameraViewModel", "refreshGallery failed", t)
            }
        }
    }

    fun importGalleryPhoto(uri: Uri) {
        viewModelScope.launch {
            mediaRepo.importImageToGallery(uri).fold(
                onSuccess = {
                    refreshGallery()
                    showBanner("Đã nhập ảnh vào thư viện Lumina Cam")
                },
                onFailure = { e -> showBanner("Lỗi nhập ảnh: ${e.localizedMessage}") }
            )
        }
    }

    fun refreshStorageInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val stat = StatFs(Environment.getDataDirectory().path)
                val freeGb = stat.availableBytes / (1024f * 1024f * 1024f)
                val bitrateMbps = _uiState.value.settings.videoQuality.approxBitrateMbps
                val mbPerMin = (bitrateMbps * 60f) / 8f
                val estMin = ((stat.availableBytes / (1024f * 1024f)) / mbPerMin).toInt().coerceAtLeast(0)
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(storageFreeGb = freeGb, storageEstMinutes = estMin) }
                }
            }
        }
    }

    fun selectMode(mode: CameraMode) {
        if (_uiState.value.isRecording || _uiState.value.isRecordingLivePhoto) return
        if (mode != CameraMode.PHOTO) dismissQrDetection()
        _uiState.update {
            it.copy(
                currentMode = mode,
                activeProTab = ProControlTab.NONE,
                showFilterStrip = false,
                showFilmStripQuick = false,
                showZoomDial = false,
                activeTopMenu = TopControlMenu.NONE,
                focusReticle = null
            )
        }
        if (mode.isVideoGroup) refreshStorageInfo()
    }

    fun toggleTopMenu(menu: TopControlMenu) {
        if (menu == TopControlMenu.NONE) {
            dismissTopMenu()
            return
        }
        val state = _uiState.value
        if (menu == TopControlMenu.ASPECT_RATIO && state.isRecording) return
        if (menu == TopControlMenu.TIMER && state.currentMode.isVideoGroup) return
        if (menu == TopControlMenu.FLASH && !state.capabilities.hasFlash) return
        _uiState.update {
            it.copy(
                activeTopMenu = if (it.activeTopMenu == menu) TopControlMenu.NONE else menu,
                showFilterStrip = false,
                showFilmStripQuick = false,
                showZoomDial = false,
                activeProTab = ProControlTab.NONE
            )
        }
    }

    fun dismissTopMenu() {
        if (_uiState.value.activeTopMenu != TopControlMenu.NONE) {
            _uiState.update { it.copy(activeTopMenu = TopControlMenu.NONE) }
        }
    }

    fun selectFlashMode(mode: FlashMode) {
        val state = _uiState.value
        if (!state.capabilities.hasFlash) return
        val allowedMode = if (state.currentMode.isVideoGroup && mode != FlashMode.TORCH) {
            FlashMode.OFF
        } else {
            mode
        }
        _uiState.update { it.copy(flashMode = allowedMode, activeTopMenu = TopControlMenu.NONE) }
    }

    fun selectAspectRatio(option: AspectRatioOption) {
        val state = _uiState.value
        if (state.isRecording) return
        viewModelScope.launch {
            if (state.currentMode.isVideoGroup) {
                settingsRepo.updateVideoAspectRatio(option)
            } else {
                settingsRepo.updateAspectRatio(option)
            }
        }
        _uiState.update { it.copy(activeTopMenu = TopControlMenu.NONE) }
    }

    fun selectTimerOption(option: TimerOption) {
        _uiState.update { it.copy(timerOption = option, activeTopMenu = TopControlMenu.NONE) }
    }

    fun cycleFlash() {
        val current = _uiState.value.flashMode
        val isVideo = _uiState.value.currentMode.isVideoGroup
        val next = if (isVideo) {
            if (current == FlashMode.TORCH) FlashMode.OFF else FlashMode.TORCH
        } else {
            when (current) {
                FlashMode.OFF -> FlashMode.AUTO
                FlashMode.AUTO -> FlashMode.ON
                FlashMode.ON -> FlashMode.TORCH
                FlashMode.TORCH -> FlashMode.OFF
            }
        }
        _uiState.update { it.copy(flashMode = next) }
    }

    fun cycleAspectRatio() {
        val state = _uiState.value
        val options = AspectRatioOption.entries
        val current = state.activeAspectRatio
        val next = options[(options.indexOf(current) + 1) % options.size]
        viewModelScope.launch {
            if (state.currentMode.isVideoGroup) {
                settingsRepo.updateVideoAspectRatio(next)
            } else {
                settingsRepo.updateAspectRatio(next)
            }
        }
    }

    fun cycleTimer() {
        val options = TimerOption.entries
        val next = options[(options.indexOf(_uiState.value.timerOption) + 1) % options.size]
        _uiState.update { it.copy(timerOption = next) }
    }

    fun cycleHdrMode() {
        val options = HdrMode.entries
        val next = options[(options.indexOf(_uiState.value.settings.hdrMode) + 1) % options.size]
        viewModelScope.launch { settingsRepo.updateHdrMode(next) }
        _uiState.update {
            it.copy(libPatcher = it.libPatcher.copy(hdrFrameCount = next.frameCount))
        }
        showBanner("HDR Mode: ${next.label} (${next.frameCount} frame)")
    }

    fun cycleAwbQuick() {
        val options = WhiteBalancePreset.entries
        val next = options[(options.indexOf(_uiState.value.proSettings.whiteBalance) + 1) % options.size]
        updateWhiteBalance(next)
        showBanner("AWB: ${next.shortLabel}")
    }

    fun switchCamera() {
        if (_uiState.value.isRecording || _uiState.value.isRecordingLivePhoto) return
        _uiState.update {
            it.copy(
                isFrontCamera = !it.isFrontCamera,
                zoomRatio = 1f,
                flashMode = FlashMode.OFF,
                focusReticle = null,
                shadowSliderOffset = 0f,
                proSettings = ProSettings()
            )
        }
    }

    fun setZoomRatio(ratio: Float, fromUser: Boolean = true) {
        if (fromUser) zoomAnimJob?.cancel()
        val caps = _uiState.value.capabilities
        _uiState.update {
            it.copy(
                zoomRatio = ratio.coerceIn(caps.minZoom, caps.maxZoom.coerceAtLeast(caps.minZoom)),
                qrAutoZoomApplied = if (fromUser) false else it.qrAutoZoomApplied
            )
        }
    }

    /** Smooth animated optical/digital zoom transition for rotary presets & QR auto-zoom. */
    fun animateZoomTo(
        targetRatio: Float,
        applyHardwareZoom: (Float) -> Unit,
        durationMs: Long = 280L,
        markQrAutoZoom: Boolean = false
    ) {
        zoomAnimJob?.cancel()
        val caps = _uiState.value.capabilities
        val start = _uiState.value.zoomRatio
        val end = targetRatio.coerceIn(caps.minZoom, caps.maxZoom.coerceAtLeast(caps.minZoom))
        if (abs(end - start) < 0.02f) {
            setZoomRatio(end, fromUser = !markQrAutoZoom)
            applyHardwareZoom(end)
            return
        }
        zoomAnimJob = viewModelScope.launch {
            val steps = 14
            val stepDelay = (durationMs / steps).coerceAtLeast(12L)
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                // Smooth cubic ease-out for flagship lens-switch feel
                val eased = 1f - (1f - t) * (1f - t) * (1f - t)
                val value = start + (end - start) * eased
                _uiState.update {
                    it.copy(
                        zoomRatio = value,
                        qrAutoZoomApplied = if (markQrAutoZoom) true else it.qrAutoZoomApplied
                    )
                }
                applyHardwareZoom(value)
                delay(stepDelay)
            }
        }
    }

    fun toggleZoomDial() {
        _uiState.update {
            it.copy(
                showZoomDial = !it.showZoomDial,
                showFilterStrip = false,
                showFilmStripQuick = false,
                activeTopMenu = TopControlMenu.NONE,
                activeProTab = ProControlTab.NONE
            )
        }
    }

    fun toggleFilterStrip() {
        _uiState.update {
            it.copy(
                showFilterStrip = !it.showFilterStrip,
                showFilmStripQuick = false,
                showZoomDial = false,
                activeTopMenu = TopControlMenu.NONE,
                activeProTab = ProControlTab.NONE
            )
        }
    }

    fun toggleFilmStripQuick() {
        _uiState.update {
            it.copy(
                showFilmStripQuick = !it.showFilmStripQuick,
                showFilterStrip = false,
                showZoomDial = false,
                activeTopMenu = TopControlMenu.NONE,
                activeProTab = ProControlTab.NONE
            )
        }
    }

    fun selectFilter(preset: FilterPreset) {
        _uiState.update { it.copy(activeFilterId = preset.id) }
        viewModelScope.launch { settingsRepo.updateDefaultFilter(preset.id, _uiState.value.filterIntensity) }
    }

    fun setFilterIntensity(intensity: Float) {
        _uiState.update { it.copy(filterIntensity = intensity.coerceIn(0f, 1f)) }
    }

    fun persistFilterIntensity() {
        val state = _uiState.value
        viewModelScope.launch { settingsRepo.updateDefaultFilter(state.activeFilterId, state.filterIntensity) }
    }

    // ---- SOOC / Film Canister ----
    fun toggleSoocSheet(show: Boolean) = _uiState.update { it.copy(showSoocSheet = show) }

    fun selectSoocPreset(preset: SoocPreset) {
        _uiState.update { it.copy(activeSoocParams = preset.params) }
        viewModelScope.launch {
            settingsRepo.updateActiveSoocId(preset.id)
            if (_uiState.value.settings.soocIntensity <= 0.01f) {
                settingsRepo.updateSoocIntensity(1f)
            }
        }
        showBanner("Cuộn phim: ${preset.name}")
    }

    fun updateSoocIntensity(intensity: Float) {
        val c = intensity.coerceIn(0f, 1f)
        viewModelScope.launch { settingsRepo.updateSoocIntensity(c) }
    }

    fun updateSoocParams(params: SoocParams) {
        _uiState.update { it.copy(activeSoocParams = params.clamped()) }
        if (_uiState.value.settings.soocIntensity <= 0.01f) {
            viewModelScope.launch { settingsRepo.updateSoocIntensity(1f) }
        }
    }

    fun saveCustomSoocRecipe(name: String) {
        val current = _uiState.value.activeSoocParams
        val id = "recipe_${System.currentTimeMillis()}"
        val recipe = SoocPreset(
            id = id,
            name = name.uppercase(),
            shortCode = name.take(3).uppercase(),
            category = com.example.data.model.SoocCategory.FILM,
            canisterColor = androidx.compose.ui.graphics.Color(0xFFFF9F0A),
            description = "Công thức SOOC tự lưu",
            params = current,
            isCustom = true
        )
        viewModelScope.launch {
            configRepo.saveCustomSoocRecipe(recipe).fold(
                onSuccess = {
                    val list = configRepo.loadCustomSoocRecipes()
                    settingsRepo.updateActiveSoocId(recipe.id)
                    _uiState.update { it.copy(customSoocRecipes = list) }
                    showBanner("Đã lưu công thức: ${recipe.name}")
                },
                onFailure = { e -> showBanner("Lỗi lưu công thức: ${e.localizedMessage}") }
            )
        }
    }

    fun importSoocRecipesBatch(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = configRepo.importSoocRecipesFromUris(uris)
            val okCount = result.imported.size
            val failCount = result.failed.size
            if (okCount > 0) {
                val list = configRepo.loadCustomSoocRecipes()
                val last = result.imported.last()
                settingsRepo.updateActiveSoocId(last.id)
                _uiState.update {
                    it.copy(
                        customSoocRecipes = list,
                        activeSoocParams = last.params
                    )
                }
            }
            val msg = when {
                okCount == 0 && failCount > 0 -> {
                    val first = result.failed.first()
                    if (failCount == 1) "Lỗi nạp ${first.first}: ${first.second}"
                    else "Lỗi nạp $failCount công thức SOOC (${first.first}: ${first.second})"
                }
                okCount == 1 && failCount == 0 -> "Đã nạp công thức: ${result.imported.first().name}"
                failCount > 0 -> "Đã nạp $okCount công thức SOOC (lỗi $failCount tệp)"
                else -> "Đã nạp $okCount công thức SOOC"
            }
            showBanner(msg)
        }
    }

    fun exportCurrentSoocRecipe(uri: Uri) {
        viewModelScope.launch {
            val base = SoocPresets.findById(
                _uiState.value.settings.activeSoocId,
                _uiState.value.customSoocRecipes
            )
            val snapshot = base.copy(params = _uiState.value.activeSoocParams)
            configRepo.exportSoocRecipeToUri(snapshot, uri).fold(
                onSuccess = { showBanner("Đã xuất công thức SOOC: ${snapshot.name}") },
                onFailure = { err -> showBanner("Lỗi xuất công thức: ${err.localizedMessage}") }
            )
        }
    }

    fun applySoocToGalleryPhoto(item: MediaItem) {
        viewModelScope.launch {
            val src = mediaRepo.loadBitmapFromUri(item.uri, maxDim = 2048) ?: run {
                showBanner("Không tải được ảnh gốc")
                return@launch
            }
            val state = _uiState.value
            val graded = withContext(Dispatchers.Default) {
                OffscreenImageRenderer.render(
                    source = src,
                    libPatcher = state.libPatcher,
                    warmTint = state.activeProfileWarmTint,
                    lut = state.activeLutData,
                    lutIntensity = state.settings.lutIntensity,
                    soocParams = state.activeSoocParams,
                    soocIntensity = state.settings.soocIntensity
                )
            }
            val cropped = state.activeSoocParams.crop.ratio?.let { ImagePostProcessor.cropToRatio(graded, it) } ?: graded
            val framed = if (state.activeSoocParams.frameMode != WatermarkFrameMode.OFF) {
                ImagePostProcessor.drawFrame(
                    src = cropped,
                    exif = null,
                    mode = state.activeSoocParams.frameMode,
                    customDeviceLabel = state.settings.customDeviceLabel,
                    profileTag = state.settings.activeSoocId.uppercase()
                )
            } else cropped
            mediaRepo.saveEditedBitmap(framed, "LUMINA_SOOC", "SOOC: ${state.settings.activeSoocId}").fold(
                onSuccess = {
                    refreshGallery()
                    showBanner("Đã lưu bản sao chỉnh màu SOOC")
                },
                onFailure = { e -> showBanner("Lỗi lưu ảnh: ${e.localizedMessage}") }
            )
            if (framed !== cropped) framed.recycle()
            if (cropped !== graded) cropped.recycle()
            if (graded !== src) graded.recycle()
            src.recycle()
        }
    }

    // ---- DSLR Bokeh & Refocus ----
    fun setSimulatedAperture(aperture: Float) {
        viewModelScope.launch { settingsRepo.updateSimulatedAperture(aperture.coerceIn(1.4f, 16f)) }
    }

    fun setBokehShape(shape: BokehShape) {
        viewModelScope.launch { settingsRepo.updateBokehShape(shape) }
    }

    fun setPortraitFocusPoint(xf: Float, yf: Float) {
        _uiState.update { it.copy(portraitFocusX = xf.coerceIn(0f, 1f), portraitFocusY = yf.coerceIn(0f, 1f)) }
    }

    suspend fun loadRefocusMeta(item: MediaItem): RefocusSidecarMeta? =
        mediaRepo.loadRefocusSidecar(item.displayName)

    fun saveRefocusCopy(bitmap: Bitmap) {
        viewModelScope.launch {
            mediaRepo.saveEditedBitmap(bitmap, "LUMINA_REFOCUS", "Refocus Edit").fold(
                onSuccess = {
                    refreshGallery()
                    showBanner("Đã lưu bản sao xóa phông mới")
                },
                onFailure = { e -> showBanner("Lỗi lưu bản sao: ${e.localizedMessage}") }
            )
            bitmap.recycle()
        }
    }

    fun overwriteWithRefocus(item: MediaItem, bitmap: Bitmap) {
        viewModelScope.launch {
            mediaRepo.overwriteBitmap(item.uri, bitmap).fold(
                onSuccess = {
                    refreshGallery()
                    showBanner("Đã cập nhật nét ảnh")
                },
                onFailure = { e -> showBanner("Lỗi ghi đè: ${e.localizedMessage}") }
            )
            bitmap.recycle()
        }
    }

    // ---- Rack Focus A ↔ B ----
    fun markRackPointA() {
        val dist = _uiState.value.proSettings.focusDistance
        _uiState.update { it.copy(rackFocus = it.rackFocus.copy(pointA = dist)) }
        showBanner("Đã đánh dấu điểm nét A")
    }

    fun markRackPointB() {
        val dist = _uiState.value.proSettings.focusDistance
        _uiState.update { it.copy(rackFocus = it.rackFocus.copy(pointB = dist)) }
        showBanner("Đã đánh dấu điểm nét B")
    }

    fun cycleRackDuration() {
        _uiState.update { state ->
            val next = when (state.rackFocus.durationSec) {
                1 -> 2
                2 -> 3
                else -> 1
            }
            state.copy(rackFocus = state.rackFocus.copy(durationSec = next))
        }
    }

    fun setRackFocusProgress(isPulling: Boolean, target: String?) {
        _uiState.update { it.copy(rackFocus = it.rackFocus.copy(isPulling = isPulling, activeTarget = target)) }
    }

    // ---- Doka AI Framing (4 stages w/ session token, cooldown, live tracking & cancellation) ----
    fun toggleAiFraming(
        captureSmallFrame: ((Bitmap?) -> Unit) -> Unit,
        getLiveFrame: () -> Bitmap? = { null },
        onAutoZoom: ((Float) -> Unit)? = null
    ) {
        val current = _uiState.value.aiFraming.stage
        if (current != AiFramingStage.OFF) {
            stopAiFraming()
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastAiCallMs < 4000L) {
            showBanner("Đợi vài giây trước khi phân tích lại bố cục")
            return
        }

        val token = ++aiSessionToken
        aiFramingJob?.cancel()
        val scanStartedMs = System.currentTimeMillis()
        _uiState.update { it.copy(aiFraming = AiFramingState(stage = AiFramingStage.ANALYZING)) }

        aiFramingJob = viewModelScope.launch {
            val bmp = suspendCancellableCoroutine<Bitmap?> { cont ->
                cont.invokeOnCancellation { /* caller frame is checked and recycled below */ }
                captureSmallFrame { captured ->
                    if (cont.isActive) {
                        cont.resume(captured)
                    } else {
                        if (captured != null && !captured.isRecycled) captured.recycle()
                    }
                }
            }

            if (token != aiSessionToken || _uiState.value.aiFraming.stage != AiFramingStage.ANALYZING) {
                if (bmp != null && !bmp.isRecycled) bmp.recycle()
                return@launch
            }

            if (bmp == null) {
                _uiState.update { it.copy(aiFraming = AiFramingState(stage = AiFramingStage.OFF)) }
                showBanner("Chưa lấy được khung hình phân tích")
                return@launch
            }

            // Record cooldown only after a frame was captured and analysis truly begins
            lastAiCallMs = System.currentTimeMillis()

            try {
                val state = _uiState.value
                val isLocal = AiUrlValidator.isLocalOrPrivateUrl(state.aiConfig.baseUrl)
                val hasAuth = state.hasApiKey || state.aiConfig.noKeyRequired || isLocal
                val useCloud = state.aiConfig.onlineEnabled &&
                    (state.aiConfig.connectionState == AiConnectionState.CONNECTED ||
                        state.aiConfig.connectionState == AiConnectionState.SLOW ||
                        isLocal) &&
                    hasAuth

                val offlineAdvice = CompositionAnalyzer.analyzeOffline(bmp, state.rollAngleDeg, state.pitchAngleDeg)
                val advice = if (useCloud) {
                    val key = aiSettingsRepo.readApiKey().orEmpty()
                    val cloudResult = aiProvider.analyzeFrame(bmp, state.aiConfig, key)
                    cloudResult.fold(
                        onSuccess = { cloud ->
                            val validIds = (SoocPresets.ALL + state.customSoocRecipes).map { it.id }.toSet()
                            val normalized = cloud.recommendedSoocId.trim().lowercase()
                            val finalPreset = if (normalized in validIds) normalized else offlineAdvice.recommendedSoocId
                            cloud.copy(
                                recommendedPresetId = finalPreset,
                                recommendedSoocId = finalPreset
                            )
                        },
                        onFailure = { e ->
                            if (token == aiSessionToken) {
                                val reason = e.localizedMessage?.take(48) ?: "không rõ lỗi"
                                showBanner("AI đám mây lỗi ($reason), đang dùng chế độ offline")
                            }
                            offlineAdvice
                        }
                    )
                } else {
                    offlineAdvice
                }

                if (token != aiSessionToken || _uiState.value.aiFraming.stage != AiFramingStage.ANALYZING) {
                    return@launch
                }

                // Keep scanning laser animation visible briefly so users see clear visual feedback
                val elapsedScanMs = System.currentTimeMillis() - scanStartedMs
                if (elapsedScanMs < 950L) {
                    delay(950L - elapsedScanMs)
                }
                if (token != aiSessionToken || _uiState.value.aiFraming.stage != AiFramingStage.ANALYZING) {
                    return@launch
                }

                val currentZoom = _uiState.value.zoomRatio
                val minZoom = _uiState.value.capabilities.minZoom
                val maxZoom = _uiState.value.capabilities.maxZoom
                val targetZoom = advice.suggestedZoom.coerceIn(minZoom, maxZoom)
                val shouldAutoZoom = onAutoZoom != null && (targetZoom - currentZoom) >= 0.12f
                if (shouldAutoZoom) {
                    animateZoomTo(targetZoom, onAutoZoom)
                    showBanner("AI tự phóng to ${String.format(Locale.US, "%.1f×", targetZoom)}")
                }

                val initialDist = hypot(advice.targetX - advice.subjectX, advice.targetY - advice.subjectY)
                val initialAligned = initialDist <= 0.08f && abs(_uiState.value.rollAngleDeg) <= 4.0f
                _uiState.update { st ->
                    if (token == aiSessionToken && st.aiFraming.stage == AiFramingStage.ANALYZING) {
                        st.copy(
                            aiFraming = AiFramingState(
                                stage = AiFramingStage.GUIDING,
                                advice = advice,
                                subjectX = advice.subjectX,
                                subjectY = advice.subjectY,
                                targetX = advice.targetX,
                                targetY = advice.targetY,
                                targetOffsetX = advice.targetX - advice.subjectX,
                                targetOffsetY = advice.targetY - advice.subjectY,
                                isAligned = initialAligned,
                                autoZoomApplied = shouldAutoZoom
                            )
                        )
                    } else st
                }

                // Live GUIDING subject tracking (~3 fps for ~2.6s) before advancing to LOCKED_ZOOM
                val guidingStart = System.currentTimeMillis()
                while (token == aiSessionToken &&
                    _uiState.value.aiFraming.stage == AiFramingStage.GUIDING &&
                    System.currentTimeMillis() - guidingStart < 2600L
                ) {
                    delay(330L)
                    if (token != aiSessionToken || _uiState.value.aiFraming.stage != AiFramingStage.GUIDING) break
                    val liveBmp = getLiveFrame()
                    if (liveBmp != null) {
                        val (sx, sy) = try {
                            CompositionAnalyzer.trackSubjectOffline(liveBmp)
                        } finally {
                            if (!liveBmp.isRecycled) liveBmp.recycle()
                        }
                        _uiState.update { st ->
                            if (token == aiSessionToken && st.aiFraming.stage == AiFramingStage.GUIDING) {
                                val tx = st.aiFraming.targetX
                                val ty = st.aiFraming.targetY
                                val dist = hypot(tx - sx, ty - sy)
                                val aligned = dist <= 0.08f && abs(st.rollAngleDeg) <= 4.0f
                                st.copy(
                                    aiFraming = st.aiFraming.copy(
                                        subjectX = sx,
                                        subjectY = sy,
                                        targetOffsetX = tx - sx,
                                        targetOffsetY = ty - sy,
                                        isAligned = aligned
                                    )
                                )
                            } else st
                        }
                    }
                }

                _uiState.update { st ->
                    if (token == aiSessionToken && st.aiFraming.stage == AiFramingStage.GUIDING) {
                        st.copy(aiFraming = st.aiFraming.copy(stage = AiFramingStage.LOCKED_ZOOM))
                    } else st
                }
                delay(2000L)
                _uiState.update { st ->
                    if (token == aiSessionToken && st.aiFraming.stage == AiFramingStage.LOCKED_ZOOM) {
                        st.copy(aiFraming = st.aiFraming.copy(stage = AiFramingStage.SUGGESTION))
                    } else st
                }
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    fun applyAiSuggestedPreset(presetId: String) {
        val currentId = _uiState.value.settings.activeSoocId
        val target = SoocPresets.findById(presetId, _uiState.value.customSoocRecipes)
        _uiState.update {
            it.copy(
                activeSoocParams = target.params,
                aiFraming = it.aiFraming.copy(previousSoocId = currentId)
            )
        }
        viewModelScope.launch { settingsRepo.updateActiveSoocId(target.id) }
        showBanner("Đã áp dụng gợi ý AI: ${target.name}")
    }

    fun undoAiSuggestedPreset() {
        val prevId = _uiState.value.aiFraming.previousSoocId ?: return
        val prev = SoocPresets.findById(prevId, _uiState.value.customSoocRecipes)
        _uiState.update {
            it.copy(
                activeSoocParams = prev.params,
                aiFraming = it.aiFraming.copy(previousSoocId = null)
            )
        }
        viewModelScope.launch { settingsRepo.updateActiveSoocId(prev.id) }
        showBanner("Đã hoàn tác về ${prev.name}")
    }

    fun stopAiFraming() {
        aiSessionToken++
        aiFramingJob?.cancel()
        aiFramingJob = null
        _uiState.update { it.copy(aiFraming = AiFramingState(stage = AiFramingStage.OFF)) }
    }

    // ---- BYOK AI Config & Gallery Critique ----
    fun toggleAiConfigSheet(show: Boolean) = _uiState.update { it.copy(showAiConfigSheet = show) }

    fun setAiEnabled(enabled: Boolean) {
        viewModelScope.launch { aiSettingsRepo.updateEnabled(enabled) }
    }

    fun saveAiConfig(config: AiConfig, newApiKey: String?) {
        viewModelScope.launch {
            if (!newApiKey.isNullOrBlank()) {
                aiSettingsRepo.saveApiKey(newApiKey.trim())
            }
            aiSettingsRepo.saveConfig(config)
            _uiState.update {
                it.copy(
                    aiConfig = config,
                    hasApiKey = aiSettingsRepo.hasApiKey(),
                    apiKeyMasked = aiSettingsRepo.getMaskedApiKey(),
                    showAiConfigSheet = false
                )
            }
            showBanner("Đã lưu cấu hình AI (Key mã hóa Keystore)")
        }
    }

    fun deleteAiApiKey() {
        viewModelScope.launch {
            aiSettingsRepo.clearApiKey()
            _uiState.update { it.copy(hasApiKey = false, apiKeyMasked = "") }
            showBanner("Đã xóa API Key khỏi thiết bị")
        }
    }

    fun fetchAiModels(draft: AiConfig, pendingKey: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(aiFetchingModels = true, aiModelsError = null) }
            val key = pendingKey?.takeIf { it.isNotBlank() } ?: aiSettingsRepo.readApiKey().orEmpty()
            aiProvider.fetchModels(draft, key).fold(
                onSuccess = { models ->
                    _uiState.update { it.copy(aiFetchedModels = models, aiFetchingModels = false) }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(aiFetchingModels = false, aiModelsError = e.localizedMessage) }
                }
            )
        }
    }

    fun runAiVisionTest(draft: AiConfig, pendingKey: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(aiTestInProgress = true, aiTestResult = null) }
            val key = pendingKey?.takeIf { it.isNotBlank() } ?: aiSettingsRepo.readApiKey().orEmpty()
            val result = aiProvider.testConnectionAndVision(draft, key)
            aiSettingsRepo.updateConnectionResult(
                ok = result.ok,
                latencyMs = result.latencyMs,
                supportsResponseFormat = result.supportsResponseFormat,
                useMaxCompletionTokens = result.useMaxCompletionTokens,
                errorSummary = result.errorSummary
            )
            _uiState.update {
                it.copy(
                    aiTestInProgress = false,
                    aiTestResult = result,
                    aiConfig = draft.copy(
                        lastTestedOk = result.ok,
                        lastLatencyMs = result.latencyMs,
                        supportsResponseFormat = result.supportsResponseFormat,
                        useMaxCompletionTokens = result.useMaxCompletionTokens,
                        lastError = result.errorSummary
                    )
                )
            }
        }
    }

    fun requestGalleryCritique(item: MediaItem) {
        val state = _uiState.value
        val hasAuth = state.hasApiKey ||
            state.aiConfig.noKeyRequired ||
            AiUrlValidator.isLocalOrPrivateUrl(state.aiConfig.baseUrl)
        if (!state.aiConfig.onlineEnabled || !hasAuth) {
            showBanner("Hãy cấu hình & bật AI BYOK trong Cài đặt trước")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(galleryCritiqueLoading = true, galleryCritiqueError = null, galleryCritique = null) }
            val bmp = mediaRepo.loadBitmapFromUri(item.uri, maxDim = 1024)
            if (bmp == null) {
                _uiState.update { it.copy(galleryCritiqueLoading = false, galleryCritiqueError = "Không đọc được ảnh") }
                return@launch
            }
            try {
                val key = aiSettingsRepo.readApiKey().orEmpty()
                aiProvider.critiquePhoto(bmp, state.aiConfig, key).fold(
                    onSuccess = { critique ->
                        _uiState.update { it.copy(galleryCritique = critique, galleryCritiqueLoading = false) }
                    },
                    onFailure = { e ->
                        _uiState.update { it.copy(galleryCritiqueLoading = false, galleryCritiqueError = e.localizedMessage) }
                    }
                )
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    fun dismissGalleryCritique() {
        _uiState.update { it.copy(galleryCritique = null, galleryCritiqueError = null) }
    }

    // ---- Pro controls ----
    fun selectProTab(tab: ProControlTab) {
        _uiState.update {
            it.copy(
                activeProTab = tab,
                showFilterStrip = false,
                showFilmStripQuick = false,
                showZoomDial = false,
                activeTopMenu = TopControlMenu.NONE
            )
        }
    }

    fun updateEvIndex(evIndex: Int) {
        val range = _uiState.value.capabilities.exposureCompRange
        val clamped = if (range != null) evIndex.coerceIn(range.lower, range.upper) else evIndex
        _uiState.update { it.copy(proSettings = it.proSettings.copy(evIndex = clamped)) }
    }

    fun updateIso(iso: Int) {
        _uiState.update { it.copy(proSettings = it.proSettings.copy(isManualIso = true, iso = iso)) }
    }

    fun updateShutter(shutterNs: Long) {
        _uiState.update { it.copy(proSettings = it.proSettings.copy(isManualShutter = true, shutterSpeedNs = shutterNs)) }
    }

    fun updateFocusDistance(dist: Float) {
        _uiState.update { it.copy(proSettings = it.proSettings.copy(isManualFocus = true, focusDistance = dist)) }
    }

    fun updateWhiteBalance(preset: WhiteBalancePreset) {
        _uiState.update {
            it.copy(
                proSettings = it.proSettings.copy(
                    whiteBalance = preset,
                    isManualWb = false,
                    wbKelvin = preset.kelvin
                )
            )
        }
    }

    fun updateWbKelvin(kelvin: Int) {
        _uiState.update {
            it.copy(
                proSettings = it.proSettings.copy(
                    isManualWb = true,
                    wbKelvin = kelvin.coerceIn(2000, 10000)
                )
            )
        }
    }

    fun updateWbTint(tint: Float) {
        _uiState.update {
            it.copy(
                proSettings = it.proSettings.copy(
                    isManualWb = true,
                    wbTint = tint.coerceIn(-1f, 1f)
                )
            )
        }
    }

    fun toggleAeLock() {
        val next = !_uiState.value.proSettings.isAeLocked
        _uiState.update { it.copy(proSettings = it.proSettings.copy(isAeLocked = next)) }
        showBanner(if (next) "Đã khóa AE" else "Đã mở khóa AE")
    }

    fun toggleWbLock() {
        val next = !_uiState.value.proSettings.isWbLocked
        _uiState.update { it.copy(proSettings = it.proSettings.copy(isWbLocked = next)) }
        showBanner(if (next) "Đã khóa AWB" else "Đã mở khóa AWB")
    }

    fun resetProToAuto() {
        _uiState.update {
            it.copy(proSettings = ProSettings(), activeProTab = ProControlTab.NONE, shadowSliderOffset = 0f)
        }
    }

    // ---- GCam Profile & Lib Patcher ----
    fun toggleConfigSheet(show: Boolean) = _uiState.update { it.copy(showConfigSheet = show) }
    fun toggleLibPatcherSheet(show: Boolean) = _uiState.update { it.copy(showLibPatcherSheet = show) }

    fun selectConfigProfile(profile: GCamConfigProfile) {
        val sooc = SoocPresets.findById(profile.linkedSoocId, _uiState.value.customSoocRecipes)
        _uiState.update {
            it.copy(
                libPatcher = profile.libPatcher,
                activeProfileWarmTint = profile.warmTint,
                activeFilterId = profile.linkedFilterId,
                activeSoocParams = sooc.params,
                showConfigSheet = false
            )
        }
        viewModelScope.launch {
            val lutData = configRepo.resolveLutData(profile.linkedLutId)
            settingsRepo.updateActiveProfileId(profile.id)
            settingsRepo.updateActiveSoocId(sooc.id)
            settingsRepo.updateDefaultFilter(profile.linkedFilterId, _uiState.value.filterIntensity)
            settingsRepo.updateActiveLutId(profile.linkedLutId)
            settingsRepo.updateLutIntensity(profile.lutIntensity.coerceIn(0f, 1f))
            _uiState.update { it.copy(activeLutData = lutData) }
        }
        val lutSuffix = if (profile.linkedLutId != com.example.data.model.BuiltInLuts.ID_NONE) " + LUT" else ""
        showBanner("Profile: ${profile.name}$lutSuffix")
    }

    fun updateLibPatcher(params: LibPatcherParams) {
        _uiState.update { it.copy(libPatcher = params.clamped()) }
    }

    fun resetLibPatcher() {
        val current = GCamPresets.findById(
            _uiState.value.settings.activeProfileId,
            _uiState.value.customProfiles,
            _uiState.value.builtInProfiles
        )
        _uiState.update { it.copy(libPatcher = current.libPatcher, activeProfileWarmTint = current.warmTint) }
    }

    fun resetConfigToOriginal() {
        _uiState.update {
            it.copy(
                libPatcher = LibPatcherParams.NEUTRAL,
                activeProfileWarmTint = 0f,
                shadowSliderOffset = 0f,
                activeFilterId = "original"
            )
        }
        viewModelScope.launch {
            settingsRepo.updateActiveProfileId(GCamPresets.STOCK_ID)
            settingsRepo.updateHdrMode(HdrMode.ZSL)
            settingsRepo.updateDefaultFilter("original", 1f)
        }
        showBanner("Đã đưa Config & Lib Patcher về chế độ gốc (vẫn chỉnh tay được)")
    }

    fun resetLutToOriginal() {
        viewModelScope.launch {
            settingsRepo.updateActiveLutId(com.example.data.model.BuiltInLuts.ID_NONE)
            settingsRepo.updateLutIntensity(1f)
            _uiState.update { it.copy(activeLutData = null) }
            showBanner("Đã tắt 3D LUT — về màu gốc")
        }
    }

    fun resetSoocToOriginal() {
        _uiState.update {
            it.copy(activeSoocParams = SoocParams.NEUTRAL)
        }
        viewModelScope.launch {
            settingsRepo.updateActiveSoocId("natural")
            settingsRepo.updateSoocIntensity(1f)
        }
        showBanner("Đã đưa SOOC & 8 kênh HSL về trung tính 0% (vẫn chỉnh tay được)")
    }

    fun resetAllLooksToOriginal() {
        _uiState.update {
            it.copy(
                libPatcher = LibPatcherParams.NEUTRAL,
                activeProfileWarmTint = 0f,
                shadowSliderOffset = 0f,
                activeFilterId = "original",
                activeLutData = null,
                activeSoocParams = SoocParams.NEUTRAL
            )
        }
        viewModelScope.launch {
            settingsRepo.updateActiveProfileId(GCamPresets.STOCK_ID)
            settingsRepo.updateHdrMode(HdrMode.ZSL)
            settingsRepo.updateDefaultFilter("original", 1f)
            settingsRepo.updateActiveLutId(com.example.data.model.BuiltInLuts.ID_NONE)
            settingsRepo.updateLutIntensity(1f)
            settingsRepo.updateActiveSoocId("natural")
            settingsRepo.updateSoocIntensity(1f)
        }
        showBanner("Đã đưa toàn bộ Config, LUT & SOOC về trung tính gốc")
    }

    fun importConfigJson(uri: Uri) {
        importConfigJsonBatch(listOf(uri))
    }

    fun importConfigJsonBatch(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importBatchInternal(uris, ConfigProfileRepository.BatchImportHint.JSON)
    }

    fun exportCurrentProfileJson(uri: Uri) {
        viewModelScope.launch {
            val base = GCamPresets.findById(
                _uiState.value.settings.activeProfileId,
                _uiState.value.customProfiles,
                _uiState.value.builtInProfiles
            )
            val snapshot = base.copy(
                libPatcher = _uiState.value.libPatcher,
                warmTint = _uiState.value.activeProfileWarmTint
            )
            configRepo.exportProfileToUri(snapshot, uri).fold(
                onSuccess = { showBanner("Đã xuất config JSON thành công") },
                onFailure = { err -> showBanner("Lỗi xuất JSON: ${err.localizedMessage}") }
            )
        }
    }

    // ---- Blackmagic Cinema LUT / Assist / Slate / Audio ----
    fun toggleLutSheet(show: Boolean) = _uiState.update { it.copy(showLutSheet = show) }
    fun toggleCinemaAssistSheet(show: Boolean) = _uiState.update { it.copy(showCinemaAssistSheet = show) }
    fun toggleSlateDialog(show: Boolean) = _uiState.update { it.copy(showSlateDialog = show) }

    fun selectLut(lutId: String) {
        viewModelScope.launch {
            val lutData = configRepo.resolveLutData(lutId)
            settingsRepo.updateActiveLutId(lutId)
            if (lutData != null && _uiState.value.settings.lutIntensity <= 0.01f) {
                settingsRepo.updateLutIntensity(1f)
            }
            _uiState.update { it.copy(activeLutData = lutData) }
            showBanner(if (lutData != null) "LUT: ${lutData.name}" else "Đã tắt 3D LUT")
        }
    }

    fun setLutIntensity(intensity: Float) {
        viewModelScope.launch { settingsRepo.updateLutIntensity(intensity.coerceIn(0f, 1f)) }
    }

    fun importCubeLut(uri: Uri, name: String) {
        viewModelScope.launch {
            configRepo.importCubeLutFromUri(uri, name).fold(
                onSuccess = { lut ->
                    val list = configRepo.loadCustomLutList()
                    settingsRepo.updateActiveLutId(lut.id)
                    _uiState.update { it.copy(customLuts = list, activeLutData = lut) }
                    showBanner("Đã nạp LUT: ${lut.name}")
                },
                onFailure = { err -> showBanner("Lỗi đọc .cube: ${err.localizedMessage}") }
            )
        }
    }

    fun importCubeLutBatch(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importBatchInternal(uris, ConfigProfileRepository.BatchImportHint.CUBE)
    }

    private fun importBatchInternal(
        uris: List<Uri>,
        hint: ConfigProfileRepository.BatchImportHint
    ) {
        viewModelScope.launch {
            val result = configRepo.importProfilesAndLutsFromUris(uris, hint)
            val profileCount = result.importedProfiles.size
            val lutCount = result.importedLuts.size
            val failCount = result.failed.size

            if (profileCount > 0) {
                val customs = configRepo.loadCustomProfiles()
                val lastProfile = result.importedProfiles.last()
                val sooc = SoocPresets.findById(lastProfile.linkedSoocId, _uiState.value.customSoocRecipes)
                _uiState.update {
                    it.copy(
                        customProfiles = customs,
                        libPatcher = lastProfile.libPatcher,
                        activeProfileWarmTint = lastProfile.warmTint,
                        activeFilterId = lastProfile.linkedFilterId,
                        activeSoocParams = sooc.params,
                        showConfigSheet = false
                    )
                }
                settingsRepo.updateActiveProfileId(lastProfile.id)
                settingsRepo.updateActiveSoocId(sooc.id)
                settingsRepo.updateDefaultFilter(lastProfile.linkedFilterId, _uiState.value.filterIntensity)
                if (lutCount == 0) {
                    val lutData = configRepo.resolveLutData(lastProfile.linkedLutId)
                    settingsRepo.updateActiveLutId(lastProfile.linkedLutId)
                    settingsRepo.updateLutIntensity(lastProfile.lutIntensity.coerceIn(0f, 1f))
                    _uiState.update { it.copy(activeLutData = lutData) }
                }
            }
            if (lutCount > 0) {
                val list = configRepo.loadCustomLutList()
                val lastLut = result.importedLuts.last()
                settingsRepo.updateActiveLutId(lastLut.id)
                if (_uiState.value.settings.lutIntensity <= 0.01f) {
                    settingsRepo.updateLutIntensity(1f)
                }
                _uiState.update { it.copy(customLuts = list, activeLutData = lastLut) }
            }

            if (profileCount == 0 && lutCount == 0 && failCount > 0) {
                val firstErr = result.failed.first()
                showBanner(
                    if (failCount == 1) "Lỗi nạp ${firstErr.first}: ${firstErr.second}"
                    else "Lỗi nạp $failCount tệp (${firstErr.first}: ${firstErr.second})"
                )
            } else {
                val parts = buildList {
                    if (profileCount > 0) add("$profileCount JSON")
                    if (lutCount > 0) add("$lutCount .cube")
                }
                val summary = "Đã nạp ${parts.joinToString(" & ")}"
                val message = if (failCount > 0) {
                    "$summary (lỗi $failCount tệp)"
                } else if (profileCount == 1 && lutCount == 0) {
                    "Đã nạp JSON: ${result.importedProfiles.first().name}"
                } else if (lutCount == 1 && profileCount == 0) {
                    "Đã nạp LUT: ${result.importedLuts.first().name}"
                } else {
                    summary
                }
                showBanner(message)
            }
        }
    }

    fun updateSlate(slate: SlateMetadata) {
        _uiState.update { it.copy(slate = slate, showSlateDialog = false) }
        showBanner("Slate: ${slate.displayTag()}")
    }

    fun updateAudioLevel(leftDb: Float, rightDb: Float, peakDb: Float) {
        _uiState.update { it.copy(audioLeftDb = leftDb, audioRightDb = rightDb, audioPeakDb = peakDb) }
    }

    fun toggleShutterDisplayMode() {
        val next = if (_uiState.value.settings.shutterDisplayMode == ShutterDisplayMode.ANGLE) {
            ShutterDisplayMode.SPEED
        } else {
            ShutterDisplayMode.ANGLE
        }
        viewModelScope.launch { settingsRepo.updateShutterDisplayMode(next) }
    }

    fun setPeakingEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updatePeakingEnabled(enabled) }
    fun setPeakingColor(color: PeakingColor) = viewModelScope.launch { settingsRepo.updatePeakingColor(color) }
    fun setPeakingSensitivity(sens: Float) = viewModelScope.launch { settingsRepo.updatePeakingSensitivity(sens) }
    fun setZebraEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateZebraEnabled(enabled) }
    fun setZebraThreshold(threshold: Float) = viewModelScope.launch { settingsRepo.updateZebraThreshold(threshold) }
    fun setFrameGuide(guide: FrameGuideOption) = viewModelScope.launch { settingsRepo.updateFrameGuide(guide) }
    fun setFrameGuideOpacity(opacity: Float) = viewModelScope.launch { settingsRepo.updateFrameGuideOpacity(opacity) }
    fun setAnamorphicFactor(factor: AnamorphicFactor) = viewModelScope.launch { settingsRepo.updateAnamorphicFactor(factor) }
    fun setWatermarkStyle(style: WatermarkStyle) = viewModelScope.launch { settingsRepo.updateWatermarkStyle(style) }
    fun setWatermarkFrameMode(mode: WatermarkFrameMode) = viewModelScope.launch { settingsRepo.updateWatermarkFrameMode(mode) }
    fun setCustomDeviceLabel(label: String) = viewModelScope.launch { settingsRepo.updateCustomDeviceLabel(label) }
    fun setMirrorlessEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateMirrorless(enabled) }
    fun setHiResEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateHiRes(enabled) }
    fun setVideoCodec(codec: VideoCodecOption) = viewModelScope.launch { settingsRepo.updateVideoCodec(codec) }
    fun setRecordLutToVideo(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateRecordLutToVideo(enabled) }
        showBanner(if (enabled) "Ghi LUT vào clip: BẬT" else "Ghi LUT vào clip: TẮT")
    }
    fun setVideoDynamicRange(range: com.example.data.model.VideoDynamicRangeOption) =
        viewModelScope.launch { settingsRepo.updateVideoDynamicRange(range) }
    fun setVideoBitrate(bitrate: com.example.data.model.VideoBitrateOption) =
        viewModelScope.launch { settingsRepo.updateVideoBitrate(bitrate) }
    fun setFalseColorEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepo.updateFalseColorEnabled(enabled) }
    fun setWaveformEnabled(enabled: Boolean) =
        viewModelScope.launch { settingsRepo.updateWaveformEnabled(enabled) }
    fun setShutterAngleDeg(angle: Int) {
        val clamped = angle.coerceIn(45, 360)
        viewModelScope.launch { settingsRepo.updateShutterAngleDeg(clamped) }
        val fps = _uiState.value.settings.videoFps.fps
        val ns = com.example.camera.ManualWbHelper.shutterAngleToExposureNs(clamped, fps)
        _uiState.update { it.copy(proSettings = it.proSettings.copy(isManualShutter = true, shutterSpeedNs = ns)) }
    }
    fun setMicGainDb(gainDb: Float) = viewModelScope.launch { settingsRepo.updateMicGainDb(gainDb) }
    fun setWindReductionEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateWindReduction(enabled) }
    fun setPreferredAudioDeviceId(id: Int) = viewModelScope.launch { settingsRepo.updatePreferredAudioDeviceId(id) }
    fun refreshAudioDevices() {
        val list = com.example.camera.AudioDeviceHelper.listInputDevices(app)
        _uiState.update { it.copy(audioInputDevices = list) }
    }
    fun setSlateNamingTemplate(template: String) = viewModelScope.launch { settingsRepo.updateSlateNamingTemplate(template) }
    fun setSelectedPhysicalLensId(id: String?) = viewModelScope.launch { settingsRepo.updateSelectedPhysicalLensId(id) }
    fun setAstroModeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateAstroMode(enabled) }
        showBanner(if (enabled) "Chế độ Thiên văn (Astro): BẬT" else "Chế độ Thiên văn: TẮT")
    }
    fun setQrAutoZoomEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateQrAutoZoomEnabled(enabled) }

    // ---- Video Rig Presets (Tier 2 #9) ----
    fun applyVideoRigPreset(preset: com.example.data.model.VideoRigPreset) {
        viewModelScope.launch {
            settingsRepo.updateVideoQuality(preset.videoQuality)
            settingsRepo.updateVideoFps(preset.videoFps)
            settingsRepo.updateVideoCodec(preset.videoCodec)
            settingsRepo.updateVideoDynamicRange(preset.videoDynamicRange)
            settingsRepo.updateVideoBitrate(preset.videoBitrate)
            settingsRepo.updateShutterAngleDeg(preset.shutterAngleDeg)
            settingsRepo.updateActiveLutId(preset.activeLutId)
            settingsRepo.updateLutIntensity(preset.lutIntensity)
            settingsRepo.updateRecordLutToVideo(preset.recordLutToVideo)
            settingsRepo.updateFrameGuide(preset.frameGuide)
            settingsRepo.updateAnamorphicFactor(preset.anamorphicFactor)
            settingsRepo.updatePeakingEnabled(preset.peakingEnabled)
            settingsRepo.updateZebraEnabled(preset.zebraEnabled)
            settingsRepo.updateFalseColorEnabled(preset.falseColorEnabled)
            settingsRepo.updateWaveformEnabled(preset.waveformEnabled)
            settingsRepo.updateWindReduction(preset.windReductionEnabled)
            settingsRepo.updateMicGainDb(preset.micGainDb)
            settingsRepo.updateSlateNamingTemplate(preset.slateNamingTemplate)
            val lutData = configRepo.resolveLutData(preset.activeLutId)
            _uiState.update { it.copy(activeLutData = lutData) }
            showBanner("Đã áp dụng rig: ${preset.name}")
        }
    }

    fun saveCurrentVideoRigPreset(name: String) {
        val s = _uiState.value.settings
        val preset = com.example.data.model.VideoRigPreset(
            id = "rig_${System.currentTimeMillis()}",
            name = name.trim().ifBlank { "Rig ${System.currentTimeMillis() % 1000}" },
            videoQuality = s.videoQuality,
            videoFps = s.videoFps,
            videoCodec = s.videoCodec,
            videoDynamicRange = s.videoDynamicRange,
            videoBitrate = s.videoBitrate,
            shutterAngleDeg = s.shutterAngleDeg,
            activeLutId = s.activeLutId,
            lutIntensity = s.lutIntensity,
            recordLutToVideo = s.recordLutToVideo,
            frameGuide = s.frameGuide,
            anamorphicFactor = s.anamorphicFactor,
            peakingEnabled = s.peakingEnabled,
            zebraEnabled = s.zebraEnabled,
            falseColorEnabled = s.falseColorEnabled,
            waveformEnabled = s.waveformEnabled,
            windReductionEnabled = s.windReductionEnabled,
            micGainDb = s.micGainDb,
            slateNamingTemplate = s.slateNamingTemplate,
            isCustom = true
        )
        viewModelScope.launch {
            configRepo.saveCustomRigPreset(preset).fold(
                onSuccess = {
                    val custom = configRepo.loadCustomRigPresets()
                    _uiState.update { it.copy(videoRigPresets = com.example.data.model.VideoRigPreset.BUILT_INS + custom) }
                    showBanner("Đã lưu rig: ${preset.name}")
                },
                onFailure = { e -> showBanner("Lỗi lưu rig: ${e.localizedMessage}") }
            )
        }
    }

    fun importVideoRigPreset(uri: Uri) {
        viewModelScope.launch {
            configRepo.importRigPresetFromUri(uri).fold(
                onSuccess = { imported ->
                    val custom = configRepo.loadCustomRigPresets()
                    _uiState.update { it.copy(videoRigPresets = com.example.data.model.VideoRigPreset.BUILT_INS + custom) }
                    applyVideoRigPreset(imported)
                },
                onFailure = { e -> showBanner("Lỗi nhập rig JSON: ${e.localizedMessage}") }
            )
        }
    }

    fun exportCurrentVideoRigPreset(uri: Uri) {
        val s = _uiState.value.settings
        val snapshot = com.example.data.model.VideoRigPreset(
            id = "export_${System.currentTimeMillis()}",
            name = "Lumina Rig",
            videoQuality = s.videoQuality,
            videoFps = s.videoFps,
            videoCodec = s.videoCodec,
            videoDynamicRange = s.videoDynamicRange,
            videoBitrate = s.videoBitrate,
            shutterAngleDeg = s.shutterAngleDeg,
            activeLutId = s.activeLutId,
            lutIntensity = s.lutIntensity,
            recordLutToVideo = s.recordLutToVideo,
            frameGuide = s.frameGuide,
            anamorphicFactor = s.anamorphicFactor,
            peakingEnabled = s.peakingEnabled,
            zebraEnabled = s.zebraEnabled,
            falseColorEnabled = s.falseColorEnabled,
            waveformEnabled = s.waveformEnabled,
            windReductionEnabled = s.windReductionEnabled,
            micGainDb = s.micGainDb,
            slateNamingTemplate = s.slateNamingTemplate
        )
        viewModelScope.launch {
            configRepo.exportRigPresetToUri(snapshot, uri).fold(
                onSuccess = { showBanner("Đã xuất video rig JSON") },
                onFailure = { e -> showBanner("Lỗi xuất rig: ${e.localizedMessage}") }
            )
        }
    }

    // ---- Full Settings Backup & Restore (Tier 4 #16) ----
    fun exportFullBackup(uri: Uri) {
        viewModelScope.launch {
            configRepo.exportBackupToUri(_uiState.value.settings, uri).fold(
                onSuccess = { showBanner("Đã sao lưu toàn bộ cài đặt (không gồm API Key)") },
                onFailure = { e -> showBanner("Lỗi sao lưu: ${e.localizedMessage}") }
            )
        }
    }

    fun importFullBackup(uri: Uri) {
        viewModelScope.launch {
            configRepo.importBackupFromUri(uri).fold(
                onSuccess = { bundle ->
                    settingsRepo.restoreFromBackup(bundle.settings)
                    val customs = configRepo.loadCustomProfiles()
                    val recipes = configRepo.loadCustomSoocRecipes()
                    val rigs = configRepo.loadCustomRigPresets()
                    val lutData = configRepo.resolveLutData(bundle.settings.activeLutId)
                    _uiState.update {
                        it.copy(
                            customProfiles = customs,
                            customSoocRecipes = recipes,
                            videoRigPresets = com.example.data.model.VideoRigPreset.BUILT_INS + rigs,
                            activeLutData = lutData
                        )
                    }
                    showBanner("Đã khôi phục cài đặt (+${bundle.customProfilesCount} profile, +${bundle.customRecipesCount} SOOC, +${bundle.customRigsCount} rig)")
                },
                onFailure = { e -> showBanner("Lỗi khôi phục: ${e.localizedMessage}") }
            )
        }
    }

    fun setVuMeterEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateVuMeter(enabled) }
    fun setHapticEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateHapticEnabled(enabled) }

    fun updateCapabilities(capabilities: CameraCapabilities, badge: String?, fallbackMessage: String?) {
        _uiState.update {
            it.copy(
                capabilities = capabilities,
                activeExtensionBadge = badge,
                zoomRatio = it.zoomRatio.coerceIn(capabilities.minZoom, capabilities.maxZoom.coerceAtLeast(capabilities.minZoom))
            )
        }
        if (!fallbackMessage.isNullOrBlank()) showBanner(fallbackMessage)
    }

    fun updateHistogram(bins: List<Float>) = _uiState.update { it.copy(histogramBins = bins) }
    fun updateWaveform(data: List<Float>) = _uiState.update { it.copy(waveformData = data) }
    fun updateThermalWarning(warning: com.example.data.model.ThermalWarningState?) =
        _uiState.update { it.copy(thermalWarning = warning) }
    fun updateDeviceRotation(iconDeg: Int) = _uiState.update { it.copy(deviceRotationDeg = iconDeg) }
    fun updateHorizonLevel(rollDeg: Float, pitchDeg: Float, aligned: Boolean) = _uiState.update {
        val updatedAi = if (it.aiFraming.stage == AiFramingStage.GUIDING) {
            val dist = hypot(
                it.aiFraming.targetX - it.aiFraming.subjectX,
                it.aiFraming.targetY - it.aiFraming.subjectY
            )
            it.aiFraming.copy(isAligned = dist <= 0.08f && abs(rollDeg) <= 4.0f)
        } else it.aiFraming
        it.copy(
            rollAngleDeg = rollDeg,
            pitchAngleDeg = pitchDeg,
            isLevelAligned = aligned,
            aiFraming = updatedAi
        )
    }

    fun showFocusReticle(xFraction: Float, yFraction: Float, locked: Boolean) {
        val prev = _uiState.value.focusReticle
        _uiState.update {
            it.copy(
                focusReticle = FocusReticleState(
                    xFraction = xFraction,
                    yFraction = yFraction,
                    isLocked = locked,
                    evOffset = if (locked) prev?.evOffset ?: 0f else 0f,
                    shadowOffset = if (locked) prev?.shadowOffset ?: 0f else _uiState.value.shadowSliderOffset
                )
            )
        }
        scheduleReticleAutoHide(locked)
    }

    fun dragFocusEv(deltaFraction: Float) {
        val reticle = _uiState.value.focusReticle ?: return
        val newOffset = (reticle.evOffset + deltaFraction).coerceIn(-1f, 1f)
        val range = _uiState.value.capabilities.exposureCompRange
        if (range != null) {
            val evIdx = if (newOffset >= 0f) (newOffset * range.upper).toInt() else (-newOffset * range.lower).toInt()
            updateEvIndex(evIdx)
        }
        _uiState.update { it.copy(focusReticle = reticle.copy(evOffset = newOffset)) }
        scheduleReticleAutoHide(reticle.isLocked)
    }

    fun dragFocusShadows(deltaFraction: Float) {
        val reticle = _uiState.value.focusReticle ?: return
        val newShadow = (reticle.shadowOffset + deltaFraction).coerceIn(-0.5f, 1f)
        _uiState.update {
            it.copy(
                shadowSliderOffset = newShadow,
                focusReticle = reticle.copy(shadowOffset = newShadow)
            )
        }
        scheduleReticleAutoHide(reticle.isLocked)
    }

    private fun scheduleReticleAutoHide(locked: Boolean) {
        reticleClearJob?.cancel()
        if (!locked) {
            reticleClearJob = viewModelScope.launch {
                delay(3500L)
                _uiState.update { state ->
                    if (state.focusReticle?.isLocked == false) state.copy(focusReticle = null) else state
                }
            }
        }
    }

    fun toggleQuickSettings(show: Boolean) = _uiState.update { it.copy(showQuickSettings = show) }
    fun toggleMic() = _uiState.update { it.copy(isMicEnabled = !it.isMicEnabled) }
    fun setGridMode(mode: GridMode) = viewModelScope.launch { settingsRepo.updateGridMode(mode) }
    fun setHorizonEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateHorizonLevel(enabled) }
    fun setWatermarkEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateWatermark(enabled) }
    fun toggleWatermarkQuick() = setWatermarkEnabled(!_uiState.value.settings.enableWatermark)
    fun setHistogramEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateHistogram(enabled) }
    fun setShutterSoundEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateShutterSound(enabled) }
    fun setMirrorSelfieEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateMirrorSelfie(enabled) }
    fun setVideoQuality(quality: VideoQualityOption) = viewModelScope.launch {
        settingsRepo.updateVideoQuality(quality)
        refreshStorageInfo()
    }
    fun setRearPhotoResolution(resolution: com.example.data.model.RearPhotoResolutionOption) = viewModelScope.launch {
        settingsRepo.updateRearPhotoResolution(resolution)
        showBanner("Độ phân giải cam sau: ${resolution.label}")
    }
    fun setFrontPhotoResolution(resolution: com.example.data.model.FrontPhotoResolutionOption) = viewModelScope.launch {
        settingsRepo.updateFrontPhotoResolution(resolution)
        showBanner("Độ phân giải cam trước: ${resolution.label}")
    }
    fun setVideoFps(fps: VideoFpsOption) = viewModelScope.launch { settingsRepo.updateVideoFps(fps) }
    fun toggleRaw() {
        val next = !_uiState.value.settings.enableRaw
        viewModelScope.launch { settingsRepo.updateRaw(next) }
        showBanner(if (next) "RAW đã sẵn sàng (${_uiState.value.capabilities.rawBitDepthBadge})" else "Đã tắt RAW")
    }
    fun setRawEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateRaw(enabled) }

    fun toggleLivePhoto() {
        val next = !_uiState.value.settings.enableLivePhoto
        viewModelScope.launch { settingsRepo.updateLivePhoto(next) }
        showBanner(if (next) "Motion Photo: BẬT (ảnh kèm video nhúng)" else "Motion Photo: TẮT")
    }

    fun setLivePhotoEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateLivePhoto(enabled) }
    }

    fun setQrScanEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateQrScanEnabled(enabled) }
        if (!enabled) dismissQrDetection()
    }

    fun onQrDetected(qr: QrDetectionState?, applyHardwareZoom: (Float) -> Unit = {}) {
        val state = _uiState.value
        if (state.currentMode != CameraMode.PHOTO) {
            if (state.qrDetection != null) dismissQrDetection()
            return
        }
        if (qr == null) {
            if (state.qrDetection != null && qrAutoHideJob?.isActive != true) {
                qrAutoHideJob = viewModelScope.launch {
                    delay(2000L)
                    lastQrAutoZoomPayload = null
                    _uiState.update { it.copy(qrDetection = null) }
                }
            }
            return
        }
        qrAutoHideJob?.cancel()
        qrAutoHideJob = null
        val prev = state.qrDetection
        val sameContent = prev != null && prev.rawValue == qr.rawValue
        val movedLittle = if (prev != null && sameContent) {
            if (prev.normCenterX != null && qr.normCenterX != null &&
                prev.normCenterY != null && qr.normCenterY != null
            ) {
                abs(prev.normCenterX - qr.normCenterX) < 0.04f &&
                    abs(prev.normCenterY - qr.normCenterY) < 0.04f
            } else {
                prev.normCenterX == qr.normCenterX && prev.normCenterY == qr.normCenterY
            }
        } else false
        if (!sameContent || !movedLittle) {
            _uiState.update { it.copy(qrDetection = qr) }
        }

        // Gentle QR auto-zoom once per detected payload if code appears small/distant
        val now = System.currentTimeMillis()
        if (state.settings.enableQrAutoZoom &&
            qr.rawValue != lastQrAutoZoomPayload &&
            now - lastQrAutoZoomMs > 1800L
        ) {
            val targetZoom = com.example.camera.QrCodeActionHandler.computeQrAutoZoomTarget(
                boxWidthFraction = qr.boxWidthFraction,
                currentZoom = state.zoomRatio,
                minZoom = state.capabilities.minZoom,
                maxZoom = state.capabilities.maxZoom
            )
            if (targetZoom != null) {
                lastQrAutoZoomPayload = qr.rawValue
                lastQrAutoZoomMs = now
                animateZoomTo(targetZoom, applyHardwareZoom, durationMs = 340L, markQrAutoZoom = true)
            }
        }
    }

    fun dismissQrDetection() {
        qrAutoHideJob?.cancel()
        qrAutoHideJob = null
        lastQrAutoZoomPayload = null
        _uiState.update { it.copy(qrDetection = null) }
    }

    fun beginLivePhotoSession(videoFile: File) {
        pendingLiveSession = LiveCaptureSession(videoFile = videoFile)
    }

    fun startLivePhotoCountdown(onTimeUp: () -> Unit) {
        livePhotoJob?.cancel()
        livePhotoJob = viewModelScope.launch {
            for (sec in 3 downTo 1) {
                _uiState.update { it.copy(isRecordingLivePhoto = true, livePhotoSecondsRemaining = sec) }
                delay(1000L)
            }
            onTimeUp()
        }
    }

    fun onLivePhotoFinalized(error: String? = null) {
        livePhotoJob?.cancel()
        _uiState.update { it.copy(isRecordingLivePhoto = false, livePhotoSecondsRemaining = 0) }
        val session = pendingLiveSession
        if (session != null) {
            session.videoDone = true
            session.videoOk = (error == null)
            session.videoError = error
            tryFinalizeLiveSession()
        } else if (error != null) {
            showBanner(error)
        } else {
            refreshGallery()
        }
    }

    private fun tryFinalizeLiveSession() {
        val session = pendingLiveSession ?: return
        val still = session.stillResult ?: return
        if (!session.videoDone) return

        pendingLiveSession = null
        viewModelScope.launch {
            val stillFile = still.tempJpegFile
            try {
                if (stillFile == null || !stillFile.exists()) {
                    showBanner(still.error ?: "Lỗi xử lý ảnh Motion Photo")
                    return@launch
                }

                if (session.videoOk && session.videoFile.exists() && session.videoFile.length() > 0L) {
                    val muxResult = MotionPhotoMuxer.muxToMediaStore(
                        context = app,
                        stillJpegFile = stillFile,
                        videoFile = session.videoFile,
                        displayName = still.displayName,
                        width = still.width,
                        height = still.height,
                        presentationTimestampUs = 0L
                    )
                    muxResult.fold(
                        onSuccess = {
                            refreshGallery()
                            showBanner("Đã lưu Motion Photo (.MP.jpg)")
                        },
                        onFailure = { e ->
                            mediaRepo.saveJpegFileToPictures(stillFile, still.displayName)
                            refreshGallery()
                            showBanner("Lỗi gộp Motion Photo — đã lưu ảnh tĩnh: ${e.localizedMessage}")
                        }
                    )
                } else {
                    mediaRepo.saveJpegFileToPictures(stillFile, still.displayName)
                    refreshGallery()
                    showBanner(session.videoError ?: "Không quay được clip — đã lưu ảnh tĩnh")
                }
            } finally {
                runCatching { stillFile?.delete() }
                runCatching { session.videoFile.delete() }
                _uiState.update { it.copy(isCapturing = false, isStackingHdr = false) }
            }
        }
    }

    fun triggerTimerOrAction(executeAction: () -> Unit) {
        if (timerJob?.isActive == true) {
            timerJob?.cancel()
            _uiState.update { it.copy(countdownRemaining = 0) }
            return
        }
        val seconds = _uiState.value.timerOption.seconds
        if (_uiState.value.currentMode.isVideoGroup || seconds <= 0) {
            executeAction()
            return
        }
        timerJob = viewModelScope.launch {
            for (remaining in seconds downTo 1) {
                _uiState.update { it.copy(countdownRemaining = remaining) }
                delay(1000L)
            }
            _uiState.update { it.copy(countdownRemaining = 0) }
            executeAction()
        }
    }

    fun triggerShutterEffects(isMultiFrame: Boolean) {
        if (_uiState.value.settings.shutterSound) {
            runCatching { actionSound?.play(MediaActionSound.SHUTTER_CLICK) }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(showShutterFlash = true, isCapturing = true, isStackingHdr = isMultiFrame) }
            delay(100L)
            _uiState.update { it.copy(showShutterFlash = false) }
        }
    }

    fun processBurstFrames(frames: List<ByteArray>, saveForMotionPhoto: Boolean = false) {
        val state = _uiState.value
        val preset = FilterPresets.findById(state.activeFilterId)
        val profile = GCamPresets.findById(state.settings.activeProfileId, state.customProfiles, state.builtInProfiles)
        val shouldMirror = state.isFrontCamera && state.settings.mirrorSelfie
        val hasLiveSession = saveForMotionPhoto && pendingLiveSession != null

        viewModelScope.launch {
            val result = ImagePostProcessor.processAndSave(
                context = app,
                mediaStoreRepository = mediaRepo,
                frames = frames,
                filterPreset = preset,
                filterIntensity = state.filterIntensity,
                libPatcher = state.libPatcher,
                warmTint = state.activeProfileWarmTint,
                shadowOffset = state.shadowSliderOffset,
                lut = state.activeLutData,
                lutIntensity = state.settings.lutIntensity,
                soocParams = state.activeSoocParams,
                soocIntensity = state.settings.soocIntensity,
                mirrorHorizontally = shouldMirror,
                enableWatermark = state.settings.enableWatermark,
                watermarkStyle = state.settings.watermarkStyle,
                watermarkFrameMode = state.settings.watermarkFrameMode,
                customDeviceLabel = state.settings.customDeviceLabel,
                profileName = profile.name,
                targetAspectRatio = state.settings.aspectRatio.ratioValue,
                applyPortraitBokeh = state.currentMode == CameraMode.PORTRAIT,
                simulatedAperture = state.settings.simulatedAperture,
                bokehShape = state.settings.bokehShape,
                portraitFocusX = state.portraitFocusX,
                portraitFocusY = state.portraitFocusY,
                saveToTempFileOnly = hasLiveSession
            )
            val session = pendingLiveSession
            if (hasLiveSession && session != null) {
                session.stillResult = result
                tryFinalizeLiveSession()
            } else {
                _uiState.update { it.copy(isCapturing = false, isStackingHdr = false) }
                if (result.error != null) showBanner(result.error) else refreshGallery()
            }
        }
    }

    fun onCaptureFinished(error: String? = null) {
        val session = pendingLiveSession
        if (session != null && error != null) {
            session.stillResult = ProcessedCaptureResult(null, "", error = error)
            tryFinalizeLiveSession()
            return
        }
        _uiState.update { it.copy(isCapturing = false, isStackingHdr = false) }
        if (error != null) showBanner(error) else refreshGallery()
    }

    fun setRecordingStarted() {
        if (_uiState.value.settings.shutterSound) {
            runCatching { actionSound?.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
        _uiState.update {
            it.copy(
                isRecording = true,
                isRecordingPaused = false,
                recordingDurationSec = 0L,
                activeTopMenu = TopControlMenu.NONE
            )
        }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                if (!_uiState.value.isRecordingPaused) {
                    _uiState.update { it.copy(recordingDurationSec = it.recordingDurationSec + 1L) }
                }
            }
        }
    }

    fun setRecordingPaused(paused: Boolean) = _uiState.update { it.copy(isRecordingPaused = paused) }

    fun setRecordingFinalized(error: String? = null) {
        recordingTimerJob?.cancel()
        if (_uiState.value.settings.shutterSound) {
            runCatching { actionSound?.play(MediaActionSound.STOP_VIDEO_RECORDING) }
        }
        _uiState.update { state ->
            state.copy(
                isRecording = false,
                isRecordingPaused = false,
                recordingDurationSec = 0L,
                slate = if (error == null) state.slate.incrementedTake() else state.slate
            )
        }
        if (error != null) showBanner(error) else refreshGallery()
        refreshStorageInfo()
    }

    fun showBanner(message: String) {
        bannerJob?.cancel()
        _uiState.update { it.copy(statusBanner = message) }
        bannerJob = viewModelScope.launch {
            delay(2800L)
            _uiState.update { it.copy(statusBanner = null) }
        }
    }

    suspend fun loadExif(item: MediaItem) = mediaRepo.readExifMetadata(item)
    suspend fun extractMotionPhotoToCache(item: MediaItem) = mediaRepo.extractMotionPhotoToCache(item)
    fun exportMotionPhotoVideo(item: MediaItem) {
        viewModelScope.launch {
            mediaRepo.exportMotionPhotoVideo(item).fold(
                onSuccess = {
                    refreshGallery()
                    showBanner("Đã xuất video MP4 vào Movies/LuminaCam")
                },
                onFailure = { e -> showBanner("Lỗi xuất MP4: ${e.localizedMessage}") }
            )
        }
    }
    fun deleteMedia(item: MediaItem) = mediaRepo.deleteItem(item)
    fun buildShareIntent(item: MediaItem) = mediaRepo.buildShareIntent(item)
    fun buildOpenVideoIntent(item: MediaItem) = mediaRepo.buildOpenVideoIntent(item)

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        recordingTimerJob?.cancel()
        livePhotoJob?.cancel()
        bannerJob?.cancel()
        reticleClearJob?.cancel()
        qrAutoHideJob?.cancel()
        zoomAnimJob?.cancel()
        aiFramingJob?.cancel()
        pendingLiveSession?.let { runCatching { it.videoFile.delete() } }
        pendingLiveSession = null
        runCatching { actionSound?.release() }
    }
}
