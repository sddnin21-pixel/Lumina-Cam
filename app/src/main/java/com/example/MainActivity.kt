package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.GCamPresets
import com.example.data.model.MainTab
import com.example.ui.camera.CameraScreen
import com.example.ui.camera.CameraViewModel
import com.example.ui.camera.components.ConfigProfileSheet
import com.example.ui.camera.components.LibPatcherSheet
import com.example.ui.camera.components.LutSelectorSheet
import com.example.ui.camera.components.SoocEditorSheet
import com.example.ui.gallery.GalleryViewerScreen
import com.example.ui.permissions.PermissionScreen
import com.example.ui.settings.AiConfigSheet
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.LuminaCamTheme

class MainActivity : ComponentActivity() {

    private val cameraViewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            LuminaCamTheme {
                var hasCameraPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }
                var isPermanentlyDenied by remember { mutableStateOf(false) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val granted = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            hasCameraPermission = granted
                            if (granted) isPermanentlyDenied = false
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasCameraPermission = granted
                    if (!granted) {
                        val canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(
                            this@MainActivity,
                            Manifest.permission.CAMERA
                        )
                        isPermanentlyDenied = !canAskAgain
                    }
                }

                val importJsonLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris -> if (uris.isNotEmpty()) cameraViewModel.importConfigJsonBatch(uris) }

                val exportJsonLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri -> uri?.let(cameraViewModel::exportCurrentProfileJson) }

                val importCubeLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris -> if (uris.isNotEmpty()) cameraViewModel.importCubeLutBatch(uris) }

                val importSoocLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris -> if (uris.isNotEmpty()) cameraViewModel.importSoocRecipesBatch(uris) }

                val exportSoocLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri -> uri?.let(cameraViewModel::exportCurrentSoocRecipe) }

                val exportBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri -> uri?.let(cameraViewModel::exportFullBackup) }

                val importBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri -> uri?.let(cameraViewModel::importFullBackup) }

                val uiState by cameraViewModel.uiState.collectAsStateWithLifecycle()

                if (!hasCameraPermission) {
                    PermissionScreen(
                        isPermanentlyDenied = isPermanentlyDenied,
                        onRequestPermission = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onOpenSettings = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", packageName, null)
                            }
                            startActivity(intent)
                        }
                    )
                } else {
                    when (uiState.activeTab) {
                        MainTab.CAMERA -> {
                            CameraScreen(
                                viewModel = cameraViewModel,
                                onSelectMainTab = cameraViewModel::selectMainTab,
                                onOpenGallery = { cameraViewModel.selectMainTab(MainTab.GALLERY) }
                            )
                        }
                        MainTab.GALLERY -> {
                            GalleryViewerScreen(
                                items = uiState.galleryItems,
                                viewModel = cameraViewModel,
                                onSelectTab = cameraViewModel::selectMainTab,
                                onBack = { cameraViewModel.selectMainTab(MainTab.CAMERA) }
                            )
                        }
                        MainTab.SETTINGS -> {
                            BackHandler { cameraViewModel.selectMainTab(MainTab.CAMERA) }
                            SettingsScreen(
                                state = uiState,
                                onSelectTab = cameraViewModel::selectMainTab,
                                onToggleAiEnabled = cameraViewModel::setAiEnabled,
                                onOpenAiConfig = { cameraViewModel.toggleAiConfigSheet(true) },
                                onToggleMirrorless = cameraViewModel::setMirrorlessEnabled,
                                onToggleHiRes = cameraViewModel::setHiResEnabled,
                                onToggleRaw = cameraViewModel::setRawEnabled,
                                onToggleLivePhoto = cameraViewModel::setLivePhotoEnabled,
                                onToggleQrScan = cameraViewModel::setQrScanEnabled,
                                onToggleQrAutoZoom = cameraViewModel::setQrAutoZoomEnabled,
                                onSelectCodec = cameraViewModel::setVideoCodec,
                                onToggleVuMeter = cameraViewModel::setVuMeterEnabled,
                                onToggleShutterSound = cameraViewModel::setShutterSoundEnabled,
                                onToggleHaptic = cameraViewModel::setHapticEnabled,
                                onToggleMirrorSelfie = cameraViewModel::setMirrorSelfieEnabled,
                                onSelectFrameMode = cameraViewModel::setWatermarkFrameMode,
                                onOpenConfigs = { cameraViewModel.toggleConfigSheet(true) },
                                onOpenLuts = { cameraViewModel.toggleLutSheet(true) },
                                onOpenSooc = { cameraViewModel.toggleSoocSheet(true) },
                                onResetConfigToOriginal = cameraViewModel::resetConfigToOriginal,
                                onResetLutToOriginal = cameraViewModel::resetLutToOriginal,
                                onResetSoocToOriginal = cameraViewModel::resetSoocToOriginal,
                                onResetAllLooksToOriginal = cameraViewModel::resetAllLooksToOriginal,
                                onGridChange = cameraViewModel::setGridMode,
                                onToggleHorizon = cameraViewModel::setHorizonEnabled,
                                onToggleHistogram = cameraViewModel::setHistogramEnabled,
                                onToggleWatermark = cameraViewModel::setWatermarkEnabled,
                                onVideoQualityChange = cameraViewModel::setVideoQuality,
                                onVideoFpsChange = cameraViewModel::setVideoFps,
                                onRearPhotoResolutionChange = cameraViewModel::setRearPhotoResolution,
                                onFrontPhotoResolutionChange = cameraViewModel::setFrontPhotoResolution,
                                onPhysicalLensSelect = cameraViewModel::setSelectedPhysicalLensId,
                                onToggleAstroMode = cameraViewModel::setAstroModeEnabled,
                                onClearCache = cameraViewModel::clearCache,
                                onExportBackup = { exportBackupLauncher.launch("lumina_cam_backup.json") },
                                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain")) }
                            )

                            val activeProfile = GCamPresets.findById(
                                uiState.settings.activeProfileId,
                                uiState.customProfiles,
                                uiState.builtInProfiles
                            )
                            if (uiState.showConfigSheet) {
                                ConfigProfileSheet(
                                    activeProfileId = uiState.settings.activeProfileId,
                                    customProfiles = uiState.customProfiles,
                                    watermarkStyle = uiState.settings.watermarkStyle,
                                    customDeviceLabel = uiState.settings.customDeviceLabel,
                                    onSelectProfile = cameraViewModel::selectConfigProfile,
                                    onOpenLibPatcher = {
                                        cameraViewModel.toggleConfigSheet(false)
                                        cameraViewModel.toggleLibPatcherSheet(true)
                                    },
                                    onImportJson = { importJsonLauncher.launch(arrayOf("*/*")) },
                                    onExportJson = { exportJsonLauncher.launch("lumina_config_${activeProfile.id}.json") },
                                    onWatermarkStyleChange = cameraViewModel::setWatermarkStyle,
                                    onCustomDeviceLabelChange = cameraViewModel::setCustomDeviceLabel,
                                    onResetToOriginal = cameraViewModel::resetConfigToOriginal,
                                    onDismiss = { cameraViewModel.toggleConfigSheet(false) }
                                )
                            }
                            if (uiState.showLibPatcherSheet) {
                                LibPatcherSheet(
                                    params = uiState.libPatcher,
                                    onParamsChange = cameraViewModel::updateLibPatcher,
                                    onReset = cameraViewModel::resetLibPatcher,
                                    onDismiss = { cameraViewModel.toggleLibPatcherSheet(false) }
                                )
                            }
                            if (uiState.showLutSheet) {
                                LutSelectorSheet(
                                    activeLutId = uiState.settings.activeLutId,
                                    lutIntensity = uiState.settings.lutIntensity,
                                    customLuts = uiState.customLuts,
                                    onSelectLut = cameraViewModel::selectLut,
                                    onIntensityChange = cameraViewModel::setLutIntensity,
                                    onImportCubeLut = { importCubeLauncher.launch(arrayOf("*/*")) },
                                    onResetToOriginal = cameraViewModel::resetLutToOriginal,
                                    onDismiss = { cameraViewModel.toggleLutSheet(false) }
                                )
                            }
                            if (uiState.showSoocSheet) {
                                SoocEditorSheet(
                                    activeSoocId = uiState.settings.activeSoocId,
                                    soocIntensity = uiState.settings.soocIntensity,
                                    params = uiState.activeSoocParams,
                                    customRecipes = uiState.customSoocRecipes,
                                    onSelectPreset = cameraViewModel::selectSoocPreset,
                                    onIntensityChange = cameraViewModel::updateSoocIntensity,
                                    onParamsChange = cameraViewModel::updateSoocParams,
                                    onSaveRecipe = cameraViewModel::saveCustomSoocRecipe,
                                    onImportRecipes = { importSoocLauncher.launch(arrayOf("application/json", "text/plain")) },
                                    onExportRecipe = { exportSoocLauncher.launch("lumina_sooc_${uiState.settings.activeSoocId}.json") },
                                    onResetToOriginal = cameraViewModel::resetSoocToOriginal,
                                    onDismiss = { cameraViewModel.toggleSoocSheet(false) }
                                )
                            }
                        }
                    }

                    // Global AI Config Sheet (accessible from Settings)
                    if (uiState.showAiConfigSheet) {
                        AiConfigSheet(
                            config = uiState.aiConfig,
                            hasApiKey = uiState.hasApiKey,
                            apiKeyMasked = uiState.apiKeyMasked,
                            fetchedModels = uiState.aiFetchedModels,
                            fetchingModels = uiState.aiFetchingModels,
                            modelsError = uiState.aiModelsError,
                            testInProgress = uiState.aiTestInProgress,
                            testResult = uiState.aiTestResult,
                            onSaveConfig = cameraViewModel::saveAiConfig,
                            onDeleteApiKey = cameraViewModel::deleteAiApiKey,
                            onFetchModels = cameraViewModel::fetchAiModels,
                            onRunVisionTest = cameraViewModel::runAiVisionTest,
                            onDismiss = { cameraViewModel.toggleAiConfigSheet(false) }
                        )
                    }
                }
            }
        }
    }
}
