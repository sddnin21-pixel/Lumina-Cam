package com.example.ui.camera

import android.app.Application
import android.media.MediaActionSound
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.LuminaCamApp
import com.example.camera.ImagePostProcessor
import com.example.data.model.AnamorphicFactor
import com.example.data.model.AspectRatioOption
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
import com.example.data.model.MediaItem
import com.example.data.model.PeakingColor
import com.example.data.model.ProControlTab
import com.example.data.model.ProSettings
import com.example.data.model.ShutterDisplayMode
import com.example.data.model.SlateMetadata
import com.example.data.model.TimerOption
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoQualityOption
import com.example.data.model.WatermarkStyle
import com.example.data.model.WhiteBalancePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LuminaCamApp
    private val settingsRepo = app.settingsRepository
    private val mediaRepo = app.mediaStoreRepository
    private val configRepo = app.configProfileRepository

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var livePhotoJob: Job? = null
    private var bannerJob: Job? = null
    private var reticleClearJob: Job? = null

    private val actionSound: MediaActionSound? = runCatching {
        MediaActionSound().apply {
            load(MediaActionSound.SHUTTER_CLICK)
            load(MediaActionSound.START_VIDEO_RECORDING)
            load(MediaActionSound.STOP_VIDEO_RECORDING)
        }
    }.getOrNull()

    init {
        viewModelScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            val customs = configRepo.loadCustomProfiles()
            val activeProfile = GCamPresets.findById(initial.activeProfileId, customs)
            val customLuts = configRepo.loadCustomLutList()
            val lutData = configRepo.resolveLutData(initial.activeLutId)

            _uiState.update {
                it.copy(
                    settings = initial,
                    activeFilterId = initial.defaultFilterId,
                    filterIntensity = initial.defaultFilterIntensity,
                    customProfiles = customs,
                    libPatcher = activeProfile.libPatcher,
                    activeProfileWarmTint = activeProfile.warmTint,
                    customLuts = customLuts,
                    activeLutData = lutData
                )
            }
            settingsRepo.settingsFlow.collect { latest ->
                _uiState.update { it.copy(settings = latest) }
            }
        }
        refreshGallery()
        refreshStorageInfo()
    }

    fun refreshGallery() {
        viewModelScope.launch {
            val items = mediaRepo.loadGalleryItems()
            _uiState.update {
                it.copy(galleryItems = items, latestMedia = items.firstOrNull())
            }
        }
    }

    fun refreshStorageInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val stat = StatFs(Environment.getDataDirectory().path)
                val freeGb = stat.availableBytes / (1024f * 1024f * 1024f)
                val bitrateMbps = if (_uiState.value.settings.videoQuality == VideoQualityOption.UHD_4K) 55f else 22f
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
        _uiState.update {
            it.copy(
                currentMode = mode,
                activeProTab = ProControlTab.NONE,
                showFilterStrip = false,
                showZoomDial = false,
                focusReticle = null
            )
        }
        if (mode == CameraMode.VIDEO) refreshStorageInfo()
    }

    fun cycleFlash() {
        val current = _uiState.value.flashMode
        val isVideo = _uiState.value.currentMode == CameraMode.VIDEO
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
        val options = AspectRatioOption.entries
        val next = options[(options.indexOf(_uiState.value.settings.aspectRatio) + 1) % options.size]
        viewModelScope.launch { settingsRepo.updateAspectRatio(next) }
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

    fun setZoomRatio(ratio: Float) {
        val caps = _uiState.value.capabilities
        _uiState.update {
            it.copy(zoomRatio = ratio.coerceIn(caps.minZoom, caps.maxZoom.coerceAtLeast(caps.minZoom)))
        }
    }

    fun toggleZoomDial() {
        _uiState.update {
            it.copy(showZoomDial = !it.showZoomDial, showFilterStrip = false, activeProTab = ProControlTab.NONE)
        }
    }

    fun toggleFilterStrip() {
        _uiState.update {
            it.copy(showFilterStrip = !it.showFilterStrip, showZoomDial = false, activeProTab = ProControlTab.NONE)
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

    // Pro controls
    fun selectProTab(tab: ProControlTab) {
        _uiState.update { it.copy(activeProTab = tab, showFilterStrip = false, showZoomDial = false) }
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
            it.copy(proSettings = it.proSettings.copy(whiteBalance = preset, wbKelvin = preset.kelvin))
        }
    }

    fun resetProToAuto() {
        _uiState.update {
            it.copy(proSettings = ProSettings(), activeProTab = ProControlTab.NONE, shadowSliderOffset = 0f)
        }
    }

    // GCam Profile & Lib Patcher
    fun toggleConfigSheet(show: Boolean) = _uiState.update { it.copy(showConfigSheet = show) }
    fun toggleLibPatcherSheet(show: Boolean) = _uiState.update { it.copy(showLibPatcherSheet = show) }

    fun selectConfigProfile(profile: GCamConfigProfile) {
        _uiState.update {
            it.copy(
                libPatcher = profile.libPatcher,
                activeProfileWarmTint = profile.warmTint,
                activeFilterId = profile.linkedFilterId,
                showConfigSheet = false
            )
        }
        viewModelScope.launch {
            settingsRepo.updateActiveProfileId(profile.id)
            settingsRepo.updateDefaultFilter(profile.linkedFilterId, _uiState.value.filterIntensity)
        }
        showBanner("Profile: ${profile.name}")
    }

    fun updateLibPatcher(params: LibPatcherParams) {
        _uiState.update { it.copy(libPatcher = params.clamped()) }
    }

    fun resetLibPatcher() {
        val current = GCamPresets.findById(_uiState.value.settings.activeProfileId, _uiState.value.customProfiles)
        _uiState.update { it.copy(libPatcher = current.libPatcher, activeProfileWarmTint = current.warmTint) }
    }

    fun importConfigJson(uri: Uri) {
        viewModelScope.launch {
            configRepo.importProfileFromUri(uri).fold(
                onSuccess = { imported ->
                    val customs = configRepo.loadCustomProfiles()
                    _uiState.update { it.copy(customProfiles = customs) }
                    selectConfigProfile(imported)
                },
                onFailure = { err -> showBanner("Lỗi nhập JSON: ${err.localizedMessage}") }
            )
        }
    }

    fun exportCurrentProfileJson(uri: Uri) {
        viewModelScope.launch {
            val base = GCamPresets.findById(_uiState.value.settings.activeProfileId, _uiState.value.customProfiles)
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

    // Blackmagic Cinema LUT / Assist / Slate / Audio
    fun toggleLutSheet(show: Boolean) = _uiState.update { it.copy(showLutSheet = show) }
    fun toggleCinemaAssistSheet(show: Boolean) = _uiState.update { it.copy(showCinemaAssistSheet = show) }
    fun toggleSlateDialog(show: Boolean) = _uiState.update { it.copy(showSlateDialog = show) }

    fun selectLut(lutId: String) {
        viewModelScope.launch {
            val lutData = configRepo.resolveLutData(lutId)
            settingsRepo.updateActiveLutId(lutId)
            _uiState.update { it.copy(activeLutData = lutData) }
            showBanner(if (lutData != null) "LUT: ${lutData.name}" else "Đã tắt 3D LUT")
        }
    }

    fun setLutIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        viewModelScope.launch { settingsRepo.updateLutIntensity(clamped) }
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
    fun setCustomDeviceLabel(label: String) = viewModelScope.launch { settingsRepo.updateCustomDeviceLabel(label) }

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
    fun updateDeviceRotation(iconDeg: Int) = _uiState.update { it.copy(deviceRotationDeg = iconDeg) }
    fun updateHorizonLevel(rollDeg: Float, aligned: Boolean) = _uiState.update {
        it.copy(rollAngleDeg = rollDeg, isLevelAligned = aligned)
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
    fun setVideoFps(fps: VideoFpsOption) = viewModelScope.launch { settingsRepo.updateVideoFps(fps) }
    fun toggleRaw() {
        val next = !_uiState.value.settings.enableRaw
        viewModelScope.launch { settingsRepo.updateRaw(next) }
        showBanner(if (next) "RAW đã sẵn sàng (JPEG chất lượng cao + metadata)" else "Đã tắt RAW")
    }
    fun setRawEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.updateRaw(enabled) }

    fun toggleLivePhoto() {
        val next = !_uiState.value.settings.enableLivePhoto
        viewModelScope.launch { settingsRepo.updateLivePhoto(next) }
        showBanner(if (next) "Live Photo: BẬT (quay kèm 3 giây)" else "Live Photo: TẮT")
    }

    fun setLivePhotoEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateLivePhoto(enabled) }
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
        if (error != null) showBanner(error) else refreshGallery()
    }

    fun triggerTimerOrAction(executeAction: () -> Unit) {
        if (timerJob?.isActive == true) {
            timerJob?.cancel()
            _uiState.update { it.copy(countdownRemaining = 0) }
            return
        }
        val seconds = _uiState.value.timerOption.seconds
        if (_uiState.value.currentMode == CameraMode.VIDEO || seconds <= 0) {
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

    fun processBurstFrames(frames: List<ByteArray>) {
        val state = _uiState.value
        val preset = FilterPresets.findById(state.activeFilterId)
        val profile = GCamPresets.findById(state.settings.activeProfileId, state.customProfiles)
        val shouldMirror = state.isFrontCamera && state.settings.mirrorSelfie

        viewModelScope.launch {
            val result = ImagePostProcessor.processAndSave(
                context = app,
                frames = frames,
                filterPreset = preset,
                filterIntensity = state.filterIntensity,
                libPatcher = state.libPatcher,
                warmTint = state.activeProfileWarmTint,
                shadowOffset = state.shadowSliderOffset,
                lut = state.activeLutData,
                lutIntensity = state.settings.lutIntensity,
                mirrorHorizontally = shouldMirror,
                enableWatermark = state.settings.enableWatermark,
                watermarkStyle = state.settings.watermarkStyle,
                customDeviceLabel = state.settings.customDeviceLabel,
                profileName = profile.name,
                targetAspectRatio = state.settings.aspectRatio.ratioValue
            )
            _uiState.update { it.copy(isCapturing = false, isStackingHdr = false) }
            if (result.error != null) showBanner(result.error) else refreshGallery()
        }
    }

    fun onCaptureFinished(error: String? = null) {
        _uiState.update { it.copy(isCapturing = false, isStackingHdr = false) }
        if (error != null) showBanner(error) else refreshGallery()
    }

    fun setRecordingStarted() {
        if (_uiState.value.settings.shutterSound) {
            runCatching { actionSound?.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
        _uiState.update { it.copy(isRecording = true, isRecordingPaused = false, recordingDurationSec = 0L) }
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
        runCatching { actionSound?.release() }
    }
}
