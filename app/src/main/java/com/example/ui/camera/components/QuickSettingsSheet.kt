package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CameraCapabilities
import com.example.data.model.CameraSettings
import com.example.data.model.GridMode
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoQualityOption
import com.example.ui.theme.AmberGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSettingsSheet(
    settings: CameraSettings,
    capabilities: CameraCapabilities,
    onDismiss: () -> Unit,
    onGridChange: (GridMode) -> Unit,
    onHorizonToggle: (Boolean) -> Unit,
    onWatermarkToggle: (Boolean) -> Unit,
    onHistogramToggle: (Boolean) -> Unit,
    onShutterSoundToggle: (Boolean) -> Unit,
    onMirrorSelfieToggle: (Boolean) -> Unit,
    onVideoQualityChange: (VideoQualityOption) -> Unit,
    onVideoFpsChange: (VideoFpsOption) -> Unit,
    onRawToggle: (Boolean) -> Unit,
    onLivePhotoToggle: (Boolean) -> Unit,
    onQrScanToggle: (Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            // Grid selector
            Text(
                text = stringResource(R.string.settings_grid),
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                GridMode.entries.forEach { mode ->
                    val selected = settings.gridMode == mode
                    ChoiceChipPill(
                        label = stringResource(mode.labelRes),
                        selected = selected,
                        onClick = { onGridChange(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(14.dp))

            // Video Quality & FPS
            Text(
                text = stringResource(R.string.settings_video_quality),
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ChoiceChipPill(
                    label = VideoQualityOption.FHD_1080P.label,
                    selected = settings.videoQuality == VideoQualityOption.FHD_1080P,
                    onClick = { onVideoQualityChange(VideoQualityOption.FHD_1080P) },
                    modifier = Modifier.weight(1f)
                )
                ChoiceChipPill(
                    label = if (capabilities.supports4k) "4K UHD" else "4K (N/A)",
                    selected = settings.videoQuality == VideoQualityOption.UHD_4K && capabilities.supports4k,
                    onClick = { onVideoQualityChange(VideoQualityOption.UHD_4K) },
                    modifier = Modifier.weight(1f),
                    enabled = capabilities.supports4k
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_video_fps),
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ChoiceChipPill(
                    label = VideoFpsOption.FPS_30.label,
                    selected = settings.videoFps == VideoFpsOption.FPS_30,
                    onClick = { onVideoFpsChange(VideoFpsOption.FPS_30) },
                    modifier = Modifier.weight(1f)
                )
                ChoiceChipPill(
                    label = if (capabilities.supports60fps) "60fps" else "60 (N/A)",
                    selected = settings.videoFps == VideoFpsOption.FPS_60 && capabilities.supports60fps,
                    onClick = { onVideoFpsChange(VideoFpsOption.FPS_60) },
                    modifier = Modifier.weight(1f),
                    enabled = capabilities.supports60fps
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(8.dp))

            SettingsSwitchRow(
                title = stringResource(R.string.settings_horizon),
                checked = settings.showHorizonLevel,
                onCheckedChange = onHorizonToggle
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_histogram),
                checked = settings.showHistogram,
                onCheckedChange = onHistogramToggle
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_watermark),
                checked = settings.enableWatermark,
                onCheckedChange = onWatermarkToggle
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_sound),
                checked = settings.shutterSound,
                onCheckedChange = onShutterSoundToggle
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_mirror),
                checked = settings.mirrorSelfie,
                onCheckedChange = onMirrorSelfieToggle
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_live_photo),
                subtitle = stringResource(R.string.settings_live_photo_desc),
                checked = settings.enableLivePhoto,
                onCheckedChange = onLivePhotoToggle
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_qr_scan),
                subtitle = stringResource(R.string.settings_qr_scan_desc),
                checked = settings.enableQrScan,
                onCheckedChange = onQrScanToggle
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_raw),
                subtitle = if (!capabilities.supportsRaw) stringResource(R.string.settings_raw_unsupported) else null,
                checked = settings.enableRaw && capabilities.supportsRaw,
                enabled = capabilities.supportsRaw,
                onCheckedChange = onRawToggle
            )
        }
    }
}

@Composable
private fun ChoiceChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        color = if (selected) AmberGold.copy(alpha = 0.2f) else GlassSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 0.7.dp,
            color = if (selected) AmberGold else GlassBorder
        ),
        modifier = modifier
            .height(40.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Text(
                text = label,
                color = when {
                    !enabled -> TextSecondary.copy(alpha = 0.4f)
                    selected -> AmberGold
                    else -> TextPrimary
                },
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = if (enabled) TextPrimary else TextSecondary.copy(alpha = 0.5f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = TextSecondary.copy(alpha = 0.65f),
                    fontSize = 11.sp
                )
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = AmberGold,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = GlassSurfaceElevated,
                uncheckedBorderColor = GlassBorder
            )
        )
    }
}
