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
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.example.data.model.VideoFpsOption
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
    shutterDisplayMode: ShutterDisplayMode,
    proSettings: ProSettings,
    zoomRatio: Float,
    storageFreeGb: Float,
    storageEstMinutes: Int,
    onToggleShutterDisplayMode: () -> Unit,
    onCycleFlash: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleLivePhoto: () -> Unit,
    onToggleMic: () -> Unit,
    onOpenQuickSettings: () -> Unit,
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
            shutterDisplayMode = shutterDisplayMode,
            proSettings = proSettings,
            zoomRatio = zoomRatio,
            recordingDurationSec = recordingDurationSec,
            isRecording = isRecording,
            isMicEnabled = isMicEnabled,
            hasFlash = hasFlash,
            flashMode = flashMode,
            storageFreeGb = storageFreeGb,
            storageEstMinutes = storageEstMinutes,
            onToggleShutterDisplayMode = onToggleShutterDisplayMode,
            onCycleFlash = onCycleFlash,
            onToggleMic = onToggleMic,
            onOpenQuickSettings = onOpenQuickSettings,
            modifier = modifier
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(PureBlack)
            .padding(horizontal = 12.dp, vertical = 8.dp)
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
                IconButton(
                    onClick = onCycleFlash,
                    enabled = hasFlash,
                    modifier = Modifier.testTag("flash_button")
                ) {
                    FlashIcon(flashMode = flashMode, rotation = animatedRotation, enabled = hasFlash)
                }

                val aspectCd = stringResource(R.string.cd_aspect_ratio)
                IconButton(
                    onClick = onCycleAspectRatio,
                    modifier = Modifier
                        .semantics { contentDescription = "$aspectCd ${aspectRatio.label}" }
                        .testTag("aspect_ratio_button")
                ) {
                    Text(
                        text = aspectRatio.label,
                        style = TelemetryTextStyle.copy(
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.rotate(animatedRotation)
                    )
                }

                IconButton(
                    onClick = onCycleTimer,
                    modifier = Modifier.testTag("timer_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (timerOption == TimerOption.OFF) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = stringResource(R.string.cd_timer),
                                tint = TextPrimary,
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

                IconButton(
                    onClick = onOpenQuickSettings,
                    modifier = Modifier.testTag("quick_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_quick_settings),
                        tint = TextPrimary,
                        modifier = Modifier.size(21.dp).rotate(animatedRotation)
                    )
                }
            }
        }
    }
}

@Composable
private fun CinemaHudTelemetryBar(
    videoFps: VideoFpsOption,
    shutterDisplayMode: ShutterDisplayMode,
    proSettings: ProSettings,
    zoomRatio: Float,
    recordingDurationSec: Long,
    isRecording: Boolean,
    isMicEnabled: Boolean,
    hasFlash: Boolean,
    flashMode: FlashMode,
    storageFreeGb: Float,
    storageEstMinutes: Int,
    onToggleShutterDisplayMode: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleMic: () -> Unit,
    onOpenQuickSettings: () -> Unit,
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
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Surface(
            color = CarbonMatte.copy(alpha = 0.92f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(0.6.dp, if (isRecording) RecCrimson.copy(alpha = 0.7f) else GlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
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

        // Secondary compact strip: Timecode + Torch + Mic + Settings
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp)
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
                if (hasFlash) {
                    IconButton(onClick = onCycleFlash) {
                        FlashIcon(flashMode = flashMode, rotation = 0f, enabled = hasFlash)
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
                IconButton(onClick = onOpenQuickSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_quick_settings),
                        tint = TextPrimary,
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
    enabled: Boolean = true
) {
    val tint by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.3f)
            flashMode == FlashMode.OFF -> TextPrimary
            else -> AmberGold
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
