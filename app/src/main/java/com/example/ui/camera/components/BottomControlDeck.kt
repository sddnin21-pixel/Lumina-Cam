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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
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
import com.example.data.model.BuiltInLuts
import com.example.data.model.CameraMode
import com.example.data.model.CameraUiState
import com.example.data.model.FilterPreset
import com.example.data.model.ProControlTab
import com.example.data.model.WhiteBalancePreset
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
    onToggleFilterStrip: () -> Unit,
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
    onToggleRaw: () -> Unit,
    onResetAuto: () -> Unit,
    onOpenLutSheet: () -> Unit,
    onOpenCinemaAssist: () -> Unit,
    onOpenSlateDialog: () -> Unit,
    onShutterClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onSnapshotClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isVideo = state.currentMode == CameraMode.VIDEO
    val isPro = state.currentMode == CameraMode.PRO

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

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .background(PureBlack)
            .padding(bottom = 12.dp)
    ) {
        // Optional Zoom RulerDial
        AnimatedVisibility(
            visible = state.showZoomDial && !state.showFilterStrip && state.activeProTab == ProControlTab.NONE,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val min = state.capabilities.minZoom
            val max = state.capabilities.maxZoom.coerceAtLeast(min + 0.1f)
            val logMin = kotlin.math.ln(min.coerceAtLeast(0.1f).toDouble())
            val logMax = kotlin.math.ln(max.toDouble())
            val frac = ((kotlin.math.ln(state.zoomRatio.coerceIn(min, max).toDouble()) - logMin) / (logMax - logMin)).toFloat()
            val eqMm = (state.zoomRatio * 23f).roundToInt()
            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.5.dp, GlassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                RulerDial(
                    label = "LENS",
                    valueText = "${eqMm}mm · ${String.format(Locale.US, "%.1f×", state.zoomRatio)}",
                    fraction = frac.coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        val ratio = kotlin.math.exp(logMin + f * (logMax - logMin)).toFloat()
                        onZoomChange(ratio.coerceIn(min, max))
                    }
                )
            }
        }

        // Blackmagic Cinema quick strip when in VIDEO mode
        if (isVideo) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                CinemaDeckChip(
                    label = "LUT",
                    active = state.settings.activeLutId != BuiltInLuts.ID_NONE,
                    onClick = onOpenLutSheet,
                    modifier = Modifier.testTag("cinema_lut_button")
                )
                CinemaDeckChip(
                    label = "ASSIST",
                    active = state.settings.peakingEnabled || state.settings.zebraEnabled || state.settings.frameGuide.ratio != null,
                    onClick = onOpenCinemaAssist,
                    modifier = Modifier.testTag("cinema_assist_button")
                )
                CinemaDeckChip(
                    label = "SLATE · ${state.slate.scene}/${state.slate.take}",
                    active = false,
                    onClick = onOpenSlateDialog,
                    modifier = Modifier.testTag("cinema_slate_button")
                )
            }
        }

        // Focal-length equivalent Zoom pills (16mm / 23mm / 48mm / 75mm / 120mm) + LUT/Filter button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Spacer(modifier = Modifier.size(48.dp))

            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(0.5.dp, GlassBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    state.capabilities.availableZoomPresets.forEach { preset ->
                        val isActive = kotlin.math.abs(state.zoomRatio - preset) < 0.25f
                        val label = mapZoomToFocalMm(preset)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(if (isActive) AmberGold.copy(alpha = 0.22f) else Color.Transparent)
                                .pointerInput(preset) {
                                    detectTapGestures(
                                        onTap = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectZoomPreset(preset)
                                        },
                                        onLongPress = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onToggleZoomDial()
                                        }
                                    )
                                }
                                .padding(horizontal = 9.dp)
                        ) {
                            Text(
                                text = label,
                                style = TelemetryTextStyle.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActive) AmberGold else TextPrimary
                                ),
                                modifier = Modifier.rotate(iconRotation)
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (isVideo) onOpenLutSheet() else onToggleFilterStrip()
                },
                modifier = Modifier.testTag("filter_toggle_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = stringResource(R.string.cd_filters),
                    tint = if (state.showFilterStrip || state.activeFilterId != "original" || state.settings.activeLutId != BuiltInLuts.ID_NONE) AmberGold else TextPrimary,
                    modifier = Modifier.size(22.dp).rotate(iconRotation)
                )
            }
        }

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

        // Pro Controls Panel (visible only in PRO mode)
        AnimatedVisibility(
            visible = isPro && !state.showFilterStrip,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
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
                onToggleRaw = onToggleRaw,
                onResetAuto = onResetAuto,
                modifier = Modifier.padding(bottom = 8.dp)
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
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Primary Shutter Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp)
        ) {
            if (state.isRecording) {
                Surface(
                    onClick = onPauseResumeClick,
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(0.5.dp, GlassBorder),
                    modifier = Modifier.size(54.dp).testTag("pause_resume_button")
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
                    modifier = Modifier.size(54.dp).testTag("gallery_thumbnail_button")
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

            ShutterButton(
                isVideoMode = isVideo,
                isRecording = state.isRecording,
                isBusy = state.isCapturing,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onShutterClick()
                }
            )

            if (state.isRecording) {
                Surface(
                    onClick = onSnapshotClick,
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(0.5.dp, GlassBorder),
                    modifier = Modifier.size(54.dp).testTag("video_snapshot_button")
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
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        flipDegrees += 180f
                        onSwitchCamera()
                    },
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(0.5.dp, GlassBorder),
                    modifier = Modifier.size(54.dp).testTag("switch_camera_button")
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
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = TelemetryTextStyle.copy(
                color = if (active) CinemaAmber else TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun mapZoomToFocalMm(zoom: Float): String = when {
    zoom < 0.8f -> "16mm"
    zoom < 1.5f -> "23mm"
    zoom < 2.6f -> "48mm"
    zoom < 4.2f -> "75mm"
    else -> "120mm"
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
        targetValue = if (isRecording) 28.dp else 62.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutter_inner_size"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 8.dp else 31.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "shutter_inner_corner"
    )

    val shutterCd = stringResource(R.string.cd_shutter)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(78.dp)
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
