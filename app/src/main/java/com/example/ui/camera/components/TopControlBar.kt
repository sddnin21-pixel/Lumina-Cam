package com.example.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.MotionPhotosOff
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AspectRatioOption
import com.example.data.model.FlashMode
import com.example.data.model.ProSettings
import com.example.data.model.ShutterDisplayMode
import com.example.data.model.TimerOption
import com.example.data.model.TopControlMenu
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoQualityOption
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.PureBlack
import com.example.ui.theme.RecCrimson
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TopControlBar(
    flashMode: FlashMode,
    hasFlash: Boolean,
    aspectRatio: AspectRatioOption,
    timerOption: TimerOption,
    activeTopMenu: TopControlMenu = TopControlMenu.NONE,
    activeBadge: String?,
    isRecording: Boolean,
    recordingDurationSec: Long,
    isVideoMode: Boolean,
    isPhotoMode: Boolean,
    livePhotoEnabled: Boolean,
    isMicEnabled: Boolean,
    iconRotationDeg: Int,
    // Cinema HUD Telemetry params
    videoFps: VideoFpsOption,
    videoQuality: VideoQualityOption = VideoQualityOption.FHD_1080P,
    shutterDisplayMode: ShutterDisplayMode,
    proSettings: ProSettings,
    zoomRatio: Float,
    storageFreeGb: Float,
    storageEstMinutes: Int,
    onToggleShutterDisplayMode: () -> Unit,
    onToggleTopMenu: (TopControlMenu) -> Unit,
    onToggleLivePhoto: () -> Unit,
    onToggleMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedRotation by animateFloatAsState(
        targetValue = -iconRotationDeg.toFloat(),
        animationSpec = tween(260),
        label = "top_icon_rot"
    )

    if (isVideoMode) {
        CinemaHudTelemetryBar(
            videoFps = videoFps,
            videoQuality = videoQuality,
            aspectRatio = aspectRatio,
            shutterDisplayMode = shutterDisplayMode,
            proSettings = proSettings,
            zoomRatio = zoomRatio,
            recordingDurationSec = recordingDurationSec,
            isRecording = isRecording,
            isMicEnabled = isMicEnabled,
            hasFlash = hasFlash,
            flashMode = flashMode,
            activeTopMenu = activeTopMenu,
            storageFreeGb = storageFreeGb,
            storageEstMinutes = storageEstMinutes,
            onToggleShutterDisplayMode = onToggleShutterDisplayMode,
            onToggleTopMenu = onToggleTopMenu,
            onToggleMic = onToggleMic,
            modifier = modifier
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(PureBlack)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(0.5.dp, GlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                val flashMenuOpen = activeTopMenu == TopControlMenu.FLASH
                IconButton(
                    onClick = { onToggleTopMenu(TopControlMenu.FLASH) },
                    enabled = hasFlash,
                    modifier = Modifier.testTag("flash_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                color = if (flashMenuOpen) AmberGold.copy(alpha = 0.20f) else Color.Transparent,
                                shape = CircleShape
                            )
                            .border(
                                width = if (flashMenuOpen) 0.8.dp else 0.dp,
                                color = if (flashMenuOpen) AmberGold else Color.Transparent,
                                shape = CircleShape
                            )
                    ) {
                        FlashIcon(
                            flashMode = flashMode,
                            rotation = animatedRotation,
                            enabled = hasFlash,
                            highlighted = flashMenuOpen
                        )
                    }
                }

                val aspectCd = stringResource(R.string.cd_aspect_ratio)
                val aspectMenuOpen = activeTopMenu == TopControlMenu.ASPECT_RATIO
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onToggleTopMenu(TopControlMenu.ASPECT_RATIO) }
                        .semantics { contentDescription = "$aspectCd ${aspectRatio.label}" }
                        .testTag("aspect_ratio_button")
                        .padding(horizontal = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .background(
                                color = if (aspectMenuOpen) AmberGold.copy(alpha = 0.20f) else Color.Transparent,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .border(
                                width = if (aspectMenuOpen) 0.8.dp else 0.dp,
                                color = if (aspectMenuOpen) AmberGold else Color.Transparent,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.rotate(animatedRotation)
                        ) {
                            Text(
                                text = aspectRatio.label,
                                style = TelemetryTextStyle.copy(
                                    color = if (aspectMenuOpen) AmberGold else TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = if (aspectMenuOpen) AmberGold else TextSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .rotate(if (aspectMenuOpen) 180f else 0f)
                            )
                        }
                    }
                }

                val timerMenuOpen = activeTopMenu == TopControlMenu.TIMER
                IconButton(
                    onClick = { onToggleTopMenu(TopControlMenu.TIMER) },
                    modifier = Modifier.testTag("timer_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                color = if (timerMenuOpen) AmberGold.copy(alpha = 0.20f) else Color.Transparent,
                                shape = CircleShape
                            )
                            .border(
                                width = if (timerMenuOpen) 0.8.dp else 0.dp,
                                color = if (timerMenuOpen) AmberGold else Color.Transparent,
                                shape = CircleShape
                            )
                    ) {
                        if (timerOption == TimerOption.OFF) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = stringResource(R.string.cd_timer),
                                tint = if (timerMenuOpen) AmberGold else TextPrimary,
                                modifier = Modifier.size(21.dp).rotate(animatedRotation)
                            )
                        } else {
                            Text(
                                text = timerOption.label,
                                style = TelemetryTextStyle.copy(
                                    color = AmberGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.rotate(animatedRotation)
                            )
                        }
                    }
                }

                if (isPhotoMode) {
                    IconButton(
                        onClick = onToggleLivePhoto,
                        modifier = Modifier.testTag("live_photo_button")
                    ) {
                        Icon(
                            imageVector = if (livePhotoEnabled) Icons.Outlined.MotionPhotosOn else Icons.Outlined.MotionPhotosOff,
                            contentDescription = stringResource(R.string.cd_live_photo),
                            tint = if (livePhotoEnabled) AmberGold else TextPrimary,
                            modifier = Modifier.size(21.dp).rotate(animatedRotation)
                        )
                    }
                }

                if (!activeBadge.isNullOrBlank()) {
                    Surface(
                        color = AmberGold.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(0.5.dp, AmberGold.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = activeBadge,
                            style = TelemetryTextStyle.copy(
                                color = AmberGold,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaHudTelemetryBar(
    videoFps: VideoFpsOption,
    videoQuality: VideoQualityOption,
    aspectRatio: AspectRatioOption,
    shutterDisplayMode: ShutterDisplayMode,
    proSettings: ProSettings,
    zoomRatio: Float,
    recordingDurationSec: Long,
    isRecording: Boolean,
    isMicEnabled: Boolean,
    hasFlash: Boolean,
    flashMode: FlashMode,
    activeTopMenu: TopControlMenu,
    storageFreeGb: Float,
    storageEstMinutes: Int,
    onToggleShutterDisplayMode: () -> Unit,
    onToggleTopMenu: (TopControlMenu) -> Unit,
    onToggleMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "cinema_rec_pulse")
    val dotAlpha by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "cinema_dot_alpha"
    )

    val fpsVal = videoFps.fps
    val shutterSec = proSettings.shutterSpeedNs / 1_000_000_000.0
    val shutterText = if (shutterDisplayMode == ShutterDisplayMode.ANGLE) {
        val deg = (shutterSec * fpsVal * 360.0).roundToInt().coerceIn(1, 360)
        if (proSettings.isManualShutter) "${deg}°" else "180°"
    } else {
        if (proSettings.isManualShutter) "1/${(1.0 / shutterSec).roundToInt().coerceAtLeast(1)}"
        else "1/${fpsVal * 2}"
    }
    val focalMm = (zoomRatio * 23f).roundToInt().coerceIn(12, 240)
    val totalFrames = recordingDurationSec * fpsVal
    val hh = recordingDurationSec / 3600
    val mm = (recordingDurationSec % 3600) / 60
    val ss = recordingDurationSec % 60
    val ff = totalFrames % fpsVal
    val timecode = String.format(Locale.US, "%02d:%02d:%02d:%02d", hh, mm, ss, ff)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PureBlack)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Surface(
            color = CarbonMatte.copy(alpha = 0.92f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(0.6.dp, if (isRecording) RecCrimson.copy(alpha = 0.7f) else GlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                TelemetryCell("RES", videoQuality.label, CinemaAmber)
                Spacer(modifier = Modifier.width(10.dp))
                TelemetryCell("FPS", "$fpsVal", CinemaAmber)
                Spacer(modifier = Modifier.width(10.dp))
                TelemetryCell(
                    label = if (shutterDisplayMode == ShutterDisplayMode.ANGLE) "SHUTTER ∠" else "SHUTTER",
                    value = shutterText,
                    accent = TextPrimary,
                    modifier = Modifier.clickable(onClick = onToggleShutterDisplayMode)
                )
                Spacer(modifier = Modifier.width(10.dp))
                TelemetryCell("ISO", if (proSettings.isManualIso) "${proSettings.iso}" else "AUTO", TextPrimary)
                Spacer(modifier = Modifier.width(10.dp))
                val tintSign = if (proSettings.wbTint >= 0f) "+" else ""
                val tintVal = (proSettings.wbTint * 10).roundToInt()
                TelemetryCell("WB", "${proSettings.wbKelvin}K $tintSign$tintVal", TextPrimary)
                Spacer(modifier = Modifier.width(10.dp))
                TelemetryCell("LENS", "${focalMm}mm", CinemaAmber)
                Spacer(modifier = Modifier.width(10.dp))
                TelemetryCell(
                    label = "STORAGE",
                    value = String.format(Locale.US, "%.1fG·%dm", storageFreeGb, storageEstMinutes),
                    accent = TextSecondary
                )
            }
        }

        // Secondary compact strip: Timecode + Torch + Mic
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(if (isRecording) dotAlpha else 0.35f)
                        .background(RecCrimson, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = timecode,
                    style = TelemetryTextStyle.copy(
                        color = if (isRecording) RecCrimson else TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val aspectCd = stringResource(R.string.cd_aspect_ratio)
                val videoAspectOpen = activeTopMenu == TopControlMenu.ASPECT_RATIO
                Surface(
                    color = if (videoAspectOpen) AmberGold.copy(alpha = 0.20f) else GlassSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        if (videoAspectOpen) 0.8.dp else 0.5.dp,
                        if (videoAspectOpen) AmberGold else GlassBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .alpha(if (isRecording) 0.45f else 1f)
                        .clickable(enabled = !isRecording) { onToggleTopMenu(TopControlMenu.ASPECT_RATIO) }
                        .semantics { contentDescription = "$aspectCd ${aspectRatio.label}" }
                        .testTag("video_aspect_ratio_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = aspectRatio.label,
                            style = TelemetryTextStyle.copy(
                                color = if (videoAspectOpen) AmberGold else TextPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (videoAspectOpen) AmberGold else TextSecondary,
                            modifier = Modifier
                                .size(13.dp)
                                .rotate(if (videoAspectOpen) 180f else 0f)
                        )
                    }
                }
                if (hasFlash) {
                    val videoFlashOpen = activeTopMenu == TopControlMenu.FLASH
                    IconButton(
                        onClick = { onToggleTopMenu(TopControlMenu.FLASH) },
                        modifier = Modifier.testTag("video_flash_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .background(
                                    color = if (videoFlashOpen) AmberGold.copy(alpha = 0.20f) else Color.Transparent,
                                    shape = CircleShape
                                )
                                .border(
                                    width = if (videoFlashOpen) 0.8.dp else 0.dp,
                                    color = if (videoFlashOpen) AmberGold else Color.Transparent,
                                    shape = CircleShape
                                )
                        ) {
                            FlashIcon(
                                flashMode = flashMode,
                                rotation = 0f,
                                enabled = hasFlash,
                                highlighted = videoFlashOpen
                            )
                        }
                    }
                }
                IconButton(onClick = onToggleMic) {
                    Icon(
                        imageVector = if (isMicEnabled) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                        contentDescription = stringResource(R.string.cd_mic_toggle),
                        tint = if (isMicEnabled) TextPrimary else RecCrimson,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryCell(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(horizontalAlignment = Alignment.Start, modifier = modifier) {
        Text(
            text = label,
            fontSize = 7.5.sp,
            color = TextSecondary,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
        Text(
            text = value,
            style = TelemetryTextStyle.copy(
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun FlashIcon(
    flashMode: FlashMode,
    rotation: Float,
    enabled: Boolean = true,
    highlighted: Boolean = false
) {
    val tint by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.3f)
            highlighted || flashMode != FlashMode.OFF -> AmberGold
            else -> TextPrimary
        },
        label = "flash_tint"
    )
    val icon = when (flashMode) {
        FlashMode.OFF -> Icons.Filled.FlashOff
        FlashMode.AUTO -> Icons.Filled.FlashAuto
        FlashMode.ON -> Icons.Filled.FlashOn
        FlashMode.TORCH -> Icons.Filled.Highlight
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(R.string.cd_flash),
        tint = tint,
        modifier = Modifier.size(20.dp).rotate(rotation)
    )
}
