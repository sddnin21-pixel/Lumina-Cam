package com.example.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AiFramingStage
import com.example.data.model.BuiltInLuts
import com.example.data.model.CameraMode
import com.example.data.model.CameraUiState
import com.example.data.model.FilterPreset
import com.example.data.model.MainTab
import com.example.data.model.ProControlTab
import com.example.data.model.SoocPreset
import com.example.data.model.SoocPresets
import com.example.data.model.WhiteBalancePreset
import com.example.ui.settings.MainTabPillBar
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BottomControlDeck(
    state: CameraUiState,
    onSelectMode: (CameraMode) -> Unit,
    onSelectMainTab: (MainTab) -> Unit,
    onToggleFilterStrip: () -> Unit,
    onToggleFilmStrip: () -> Unit,
    onOpenSoocEditor: () -> Unit,
    onSelectSoocPreset: (SoocPreset) -> Unit,
    onToggleAiFraming: () -> Unit,
    onSelectFilter: (FilterPreset) -> Unit,
    onFilterIntensityChange: (Float) -> Unit,
    onSelectZoomPreset: (Float) -> Unit,
    onToggleZoomDial: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onSelectProTab: (ProControlTab) -> Unit,
    onEvChange: (Int) -> Unit,
    onIsoChange: (Int) -> Unit,
    onShutterChange: (Long) -> Unit,
    onFocusChange: (Float) -> Unit,
    onWbChange: (WhiteBalancePreset) -> Unit,
    onWbKelvinChange: (Int) -> Unit = {},
    onWbTintChange: (Float) -> Unit = {},
    onToggleAeLock: () -> Unit = {},
    onToggleWbLock: () -> Unit = {},
    onToggleRaw: () -> Unit,
    onResetAuto: () -> Unit,
    onOpenLutSheet: () -> Unit,
    onOpenCinemaAssist: () -> Unit,
    onOpenSlateDialog: () -> Unit,
    onApertureChange: (Float) -> Unit,
    onBokehShapeChange: (com.example.data.model.BokehShape) -> Unit,
    onMarkRackA: () -> Unit,
    onMarkRackB: () -> Unit,
    onPullRackA: () -> Unit,
    onPullRackB: () -> Unit,
    onCycleRackDuration: () -> Unit,
    onShutterClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onSnapshotClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isVideo = state.currentMode.isVideoGroup
    val isVideoPro = state.currentMode == CameraMode.VIDEO_PRO
    val isPro = state.currentMode.isProControlsEnabled
    val isPortrait = state.currentMode == CameraMode.PORTRAIT
    val aiActive = state.aiFraming.stage != AiFramingStage.OFF
    var isProPanelExpanded by remember(state.currentMode.isVideoGroup) { mutableStateOf(false) }

    val iconRotation by animateFloatAsState(
        targetValue = -state.deviceRotationDeg.toFloat(),
        animationSpec = tween(260),
        label = "bottom_icon_rot"
    )
    var flipDegrees by remember { mutableFloatStateOf(0f) }
    val animatedFlip by animateFloatAsState(
        targetValue = flipDegrees,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "camera_flip_3d"
    )

    val activeSoocPreset = remember(state.settings.activeSoocId, state.customSoocRecipes) {
        SoocPresets.findById(state.settings.activeSoocId, state.customSoocRecipes)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .background(PureBlack)
            .padding(bottom = 4.dp)
    ) {
        // Quick 35mm Film Canister Strip (Doka SOOC)
        AnimatedVisibility(
            visible = state.showFilmStripQuick && !isVideo,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            QuickFilmCanisterStrip(
                presets = SoocPresets.ALL + state.customSoocRecipes,
                activeId = state.settings.activeSoocId,
                onSelect = onSelectSoocPreset,
                onOpenSoocEditor = onOpenSoocEditor,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // DSLR Simulated Aperture & Bokeh controls in PORTRAIT mode
        AnimatedVisibility(
            visible = isPortrait && !state.showFilmStripQuick && !state.showFilterStrip,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            DslrApertureControls(
                aperture = state.settings.simulatedAperture,
                bokehShape = state.settings.bokehShape,
                onApertureChange = onApertureChange,
                onBokehShapeChange = onBokehShapeChange,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // Single permanently-mounted RotaryZoomControl (pill bar never unmounts mid-drag when wheel opens)
        val zoomWheelExpanded = state.showZoomDial &&
            !state.showFilterStrip &&
            !state.showFilmStripQuick &&
            (!isProPanelExpanded || state.activeProTab == ProControlTab.NONE)
        RotaryZoomControl(
            zoomRatio = state.zoomRatio,
            minZoom = state.capabilities.minZoom,
            maxZoom = state.capabilities.maxZoom,
            presets = state.capabilities.availableZoomPresets,
            expanded = zoomWheelExpanded,
            hapticEnabled = state.settings.hapticEnabled,
            iconRotationDeg = iconRotation,
            onSelectPreset = { preset ->
                if (state.settings.hapticEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onSelectZoomPreset(preset)
            },
            onZoomChange = onZoomChange,
            onToggleExpanded = onToggleZoomDial,
            leadingContent = {
                if (!isVideo) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (state.settings.hapticEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleFilmStrip()
                            }
                            .testTag("film_canister_button")
                    ) {
                        FilmCanisterIcon(
                            bodyColor = activeSoocPreset.canisterColor,
                            labelColor = activeSoocPreset.canisterLabelColor,
                            shortCode = activeSoocPreset.shortCode,
                            size = 34.dp,
                            modifier = Modifier.rotate(iconRotation)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            },
            trailingContent = {
                if (isVideo) {
                    IconButton(
                        onClick = onOpenLutSheet,
                        modifier = Modifier.testTag("filter_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_filters),
                            tint = if (state.settings.activeLutId != BuiltInLuts.ID_NONE) AmberGold else TextPrimary,
                            modifier = Modifier.size(22.dp).rotate(iconRotation)
                        )
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onToggleAiFraming() }
                            .testTag("ai_framing_toggle_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (aiActive) CinemaAmber else GlassSurface,
                            border = BorderStroke(0.6.dp, if (aiActive) CinemaAmber else GlassBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = "AI Bố cục",
                                    tint = if (aiActive) Color.Black else AmberGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (aiActive) "✕" else "AI",
                                    color = if (aiActive) Color.Black else TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            modifier = Modifier.padding(bottom = 2.dp)
        )

        // Collapsible Filter Strip
        AnimatedVisibility(
            visible = state.showFilterStrip && !isVideo,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            FilterStrip(
                activeFilterId = state.activeFilterId,
                intensity = state.filterIntensity,
                onSelectFilter = onSelectFilter,
                onIntensityChange = onFilterIntensityChange,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Samsung-style compact Pro / Video Pro summary bar + collapsible drawer
        AnimatedVisibility(
            visible = isPro && !state.showFilterStrip && !state.showFilmStripQuick,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                CompactProSummaryBar(
                    isVideoPro = isVideoPro,
                    expanded = isProPanelExpanded,
                    state = state,
                    onToggleExpand = {
                        if (state.settings.hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        if (isProPanelExpanded && state.activeProTab != ProControlTab.NONE) {
                            onSelectProTab(ProControlTab.NONE)
                        }
                        isProPanelExpanded = !isProPanelExpanded
                    },
                    onQuickOpenTab = { tab ->
                        if (state.settings.hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        isProPanelExpanded = true
                        onSelectProTab(tab)
                    },
                    onQuickOpenLut = {
                        if (state.settings.hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onOpenLutSheet()
                    }
                )

                AnimatedVisibility(
                    visible = isProPanelExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Unified compact Cinema rig strip (LUT, ASSIST, SLATE, Rack Focus A↔B) in VIDEO PRO mode
                        if (isVideoPro) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                CinemaDeckChip(
                                    label = "LUT",
                                    active = state.settings.activeLutId != BuiltInLuts.ID_NONE,
                                    onClick = onOpenLutSheet,
                                    modifier = Modifier.testTag("cinema_lut_button")
                                )
                                CinemaDeckChip(
                                    label = "ASSIST",
                                    active = state.settings.peakingEnabled ||
                                        state.settings.zebraEnabled ||
                                        state.settings.falseColorEnabled ||
                                        state.settings.waveformEnabled ||
                                        state.settings.recordLutToVideo ||
                                        state.settings.frameGuide.ratio != null,
                                    onClick = onOpenCinemaAssist,
                                    modifier = Modifier.testTag("cinema_assist_button")
                                )
                                CinemaDeckChip(
                                    label = "SLATE ${state.slate.scene}/${state.slate.take}",
                                    active = false,
                                    onClick = onOpenSlateDialog,
                                    modifier = Modifier.testTag("cinema_slate_button")
                                )
                                RackFocusControls(
                                    state = state.rackFocus,
                                    enabled = state.capabilities.minFocusDistance > 0f,
                                    onMarkA = onMarkRackA,
                                    onMarkB = onMarkRackB,
                                    onPullToA = onPullRackA,
                                    onPullToB = onPullRackB,
                                    onCycleDuration = onCycleRackDuration
                                )
                            }
                        }

                        ProControlsPanel(
                            proSettings = state.proSettings,
                            capabilities = state.capabilities,
                            activeTab = state.activeProTab,
                            rawEnabled = state.settings.enableRaw,
                            onSelectTab = onSelectProTab,
                            onEvChange = onEvChange,
                            onIsoChange = onIsoChange,
                            onShutterChange = onShutterChange,
                            onFocusChange = onFocusChange,
                            onWbChange = onWbChange,
                            onWbKelvinChange = onWbKelvinChange,
                            onWbTintChange = onWbTintChange,
                            onToggleAeLock = onToggleAeLock,
                            onToggleWbLock = onToggleWbLock,
                            onToggleRaw = onToggleRaw,
                            onResetAuto = onResetAuto,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            }
        }

        // Sub-mode segmented toggle: [ Ảnh | Pro ] or [ Video | Video Pro ]
        AnimatedVisibility(
            visible = !state.isRecording && (state.currentMode.isPhotoGroup || state.currentMode.isVideoGroup),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            SubModeSegmentedToggle(
                isVideoGroup = state.currentMode.isVideoGroup,
                isProActive = state.currentMode.isProControlsEnabled,
                onSelectStandard = {
                    val target = if (state.currentMode.isVideoGroup) CameraMode.VIDEO else CameraMode.PHOTO
                    if (state.currentMode != target) {
                        if (state.settings.hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelectMode(target)
                    }
                },
                onSelectPro = {
                    val target = if (state.currentMode.isVideoGroup) CameraMode.VIDEO_PRO else CameraMode.PRO
                    if (state.currentMode != target) {
                        if (state.settings.hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSelectMode(target)
                    }
                },
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }

        // Mode Carousel
        AnimatedVisibility(
            visible = !state.isRecording,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            ModeCarousel(
                selectedMode = state.currentMode,
                enabled = !state.isRecording,
                onSelectMode = onSelectMode,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }

        // Primary Shutter Row (balanced spacing on narrow & tall phones)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp)
        ) {
            Box(modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp)) {
                if (state.isRecording) {
                    Surface(
                        onClick = onPauseResumeClick,
                        color = GlassSurface,
                        shape = CircleShape,
                        border = BorderStroke(0.5.dp, GlassBorder),
                        modifier = Modifier.size(48.dp).testTag("pause_resume_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (state.isRecordingPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.cd_pause_resume),
                                tint = TextPrimary,
                                modifier = Modifier.size(24.dp).rotate(iconRotation)
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = onOpenGallery,
                        color = GlassSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        modifier = Modifier.size(48.dp).testTag("gallery_thumbnail_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val latest = state.latestMedia
                            if (latest != null) {
                                AsyncImage(
                                    model = latest.uri,
                                    contentDescription = stringResource(R.string.cd_gallery),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .rotate(iconRotation)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoLibrary,
                                    contentDescription = stringResource(R.string.cd_gallery),
                                    tint = TextPrimary.copy(alpha = 0.75f),
                                    modifier = Modifier.size(22.dp).rotate(iconRotation)
                                )
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.align(Alignment.Center)) {
                ShutterButton(
                    isVideoMode = isVideo,
                    isRecording = state.isRecording,
                    isBusy = state.isCapturing,
                    onClick = {
                        if (state.settings.hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onShutterClick()
                    }
                )
            }

            Box(modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                if (state.isRecording) {
                    Surface(
                        onClick = onSnapshotClick,
                        color = GlassSurface,
                        shape = CircleShape,
                        border = BorderStroke(0.5.dp, GlassBorder),
                        modifier = Modifier.size(48.dp).testTag("video_snapshot_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = stringResource(R.string.cd_snapshot),
                                tint = TextPrimary,
                                modifier = Modifier.size(22.dp).rotate(iconRotation)
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = {
                            if (state.settings.hapticEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            flipDegrees += 180f
                            onSwitchCamera()
                        },
                        color = GlassSurface,
                        shape = CircleShape,
                        border = BorderStroke(0.5.dp, GlassBorder),
                        modifier = Modifier.size(48.dp).testTag("switch_camera_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Cameraswitch,
                                contentDescription = stringResource(R.string.cd_switch_camera),
                                tint = TextPrimary,
                                modifier = Modifier
                                    .size(24.dp)
                                    .rotate(iconRotation)
                                    .graphicsLayer { rotationY = animatedFlip }
                            )
                        }
                    }
                }
            }
        }

        // Bottom pill navigation: Máy ảnh | Thư viện | Cài đặt
        if (!state.isRecording) {
            Spacer(Modifier.height(4.dp))
            MainTabPillBar(
                activeTab = MainTab.CAMERA,
                onSelectTab = onSelectMainTab
            )
        }
    }
}

@Composable
private fun SubModeSegmentedToggle(
    isVideoGroup: Boolean,
    isProActive: Boolean,
    onSelectStandard: () -> Unit,
    onSelectPro: () -> Unit,
    modifier: Modifier = Modifier
) {
    val standardLabel = if (isVideoGroup) "Video" else "Ảnh"
    val proLabel = if (isVideoGroup) "Video Pro" else "Pro"

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = GlassSurface,
        border = BorderStroke(0.6.dp, GlassBorder),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(3.dp)
        ) {
            SubModePillOption(
                label = standardLabel,
                selected = !isProActive,
                onClick = onSelectStandard,
                tag = if (isVideoGroup) "submode_video_standard" else "submode_photo_standard"
            )
            SubModePillOption(
                label = proLabel,
                selected = isProActive,
                onClick = onSelectPro,
                tag = if (isVideoGroup) "submode_video_pro" else "submode_photo_pro"
            )
        }
    }
}

@Composable
private fun SubModePillOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) CinemaAmber else Color.Transparent,
        animationSpec = tween(180),
        label = "submode_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.Black else TextPrimary.copy(alpha = 0.78f),
        animationSpec = tween(180),
        label = "submode_text"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .testTag(tag)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactProSummaryBar(
    isVideoPro: Boolean,
    expanded: Boolean,
    state: CameraUiState,
    onToggleExpand: () -> Unit,
    onQuickOpenTab: (ProControlTab) -> Unit,
    onQuickOpenLut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pro = state.proSettings
    val isoText = if (pro.isManualIso) "ISO ${pro.iso}" else "ISO A"
    val shutterText = if (pro.isManualShutter) {
        val sec = pro.shutterSpeedNs / 1_000_000_000.0
        if (sec >= 0.4) String.format(Locale.US, "%.1fs", sec)
        else "1/${(1.0 / sec).roundToInt().coerceAtLeast(1)}"
    } else "S A"
    val wbText = if (pro.isManualWb) "${pro.wbKelvin}K" else pro.whiteBalance.shortLabel
    val evStep = if (state.capabilities.exposureCompStep > 0f) state.capabilities.exposureCompStep else 0.33f
    val evVal = pro.evIndex * evStep

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 1.dp)
    ) {
        Surface(
            color = if (expanded) CinemaAmber.copy(alpha = 0.22f) else GlassSurface,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.6.dp, if (expanded) CinemaAmber else GlassBorder),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onToggleExpand)
                .testTag("pro_drawer_toggle")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isVideoPro) "PRO · RIG" else "PRO",
                    style = TelemetryTextStyle.copy(
                        color = if (expanded) CinemaAmber else TextPrimary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                    contentDescription = if (expanded) "Thu gọn bảng Pro" else "Mở rộng bảng Pro",
                    tint = if (expanded) CinemaAmber else TextPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
        ) {
            CompactProChip(
                text = isoText,
                active = pro.isManualIso,
                onClick = { onQuickOpenTab(ProControlTab.ISO) }
            )
            CompactProChip(
                text = shutterText,
                active = pro.isManualShutter,
                onClick = { onQuickOpenTab(ProControlTab.SHUTTER) }
            )
            CompactProChip(
                text = wbText,
                active = pro.isManualWb || pro.whiteBalance != WhiteBalancePreset.AUTO,
                onClick = { onQuickOpenTab(ProControlTab.WB) }
            )
            if (pro.evIndex != 0) {
                CompactProChip(
                    text = String.format(Locale.US, "EV %+.1f", evVal),
                    active = true,
                    onClick = { onQuickOpenTab(ProControlTab.EV) }
                )
            }
            if (isVideoPro) {
                CompactProChip(
                    text = "LUT",
                    active = state.settings.activeLutId != BuiltInLuts.ID_NONE,
                    onClick = onQuickOpenLut
                )
            }
        }
    }
}

@Composable
private fun CompactProChip(
    text: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) AmberGold.copy(alpha = 0.2f) else GlassSurface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.5.dp, if (active) AmberGold.copy(alpha = 0.85f) else GlassBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = TelemetryTextStyle.copy(
                color = if (active) AmberGold else TextPrimary.copy(alpha = 0.88f),
                fontSize = 9.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CinemaDeckChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) CinemaAmber.copy(alpha = 0.2f) else GlassSurface,
        shape = RoundedCornerShape(99.dp),
        border = BorderStroke(0.7.dp, if (active) CinemaAmber else GlassBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = TelemetryTextStyle.copy(
                color = if (active) CinemaAmber else TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ShutterButton(
    isVideoMode: Boolean,
    isRecording: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.88f
            isBusy -> 0.94f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutter_scale"
    )
    val innerColor by animateColorAsState(
        targetValue = if (isVideoMode) CinemaRed else Color.White,
        animationSpec = tween(220),
        label = "shutter_inner_color"
    )
    val innerSize by animateDpAsState(
        targetValue = if (isRecording) 24.dp else 54.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutter_inner_size"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 7.dp else 27.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutter_inner_corner"
    )

    val shutterCd = stringResource(R.string.cd_shutter)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(66.dp)
            .scale(scale)
            .border(width = 3.dp, color = Color.White, shape = CircleShape)
            .clip(CircleShape)
            .semantics {
                contentDescription = shutterCd
                role = Role.Button
            }
            .pointerInput(isBusy) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { if (!isBusy) onClick() }
                )
            }
            .testTag("shutter_button")
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(innerColor)
        )
    }
}
