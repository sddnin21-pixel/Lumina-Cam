package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
    onQrScanToggle: (Boolean) -> Unit,
    onQrAutoZoomToggle: (Boolean) -> Unit = {},
    onAstroModeToggle: (Boolean) -> Unit = {},
    onPhysicalLensSelect: (String?) -> Unit = {}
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                VideoQualityOption.entries.forEach { quality ->
                    val supported = when (quality) {
                        VideoQualityOption.SD_480P -> capabilities.supports480p
                        VideoQualityOption.HD_720P -> capabilities.supports720p
                        VideoQualityOption.FHD_1080P -> capabilities.supports1080p
                        VideoQualityOption.QHD_2K -> capabilities.supports2k
                        VideoQualityOption.UHD_4K -> capabilities.supports4k
                    }
                    ChoiceChipPill(
                        label = if (supported) quality.label else "${quality.label} (N/A)",
                        selected = settings.videoQuality == quality && supported,
                        onClick = { onVideoQualityChange(quality) },
                        enabled = supported,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                VideoFpsOption.entries.forEach { fps ->
                    val supported = when (fps) {
                        VideoFpsOption.FPS_60 -> capabilities.supports60fps
                        VideoFpsOption.FPS_120 -> capabilities.supports120fps
                        else -> true
                    }
                    ChoiceChipPill(
                        label = if (supported) fps.label else "${fps.fps} (N/A)",
                        selected = settings.videoFps == fps && supported,
                        onClick = { onVideoFpsChange(fps) },
                        enabled = supported,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            if (capabilities.physicalLensIds.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Ống kính vật lý (Lens ID)",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    ChoiceChipPill(
                        label = "Tự động",
                        selected = settings.selectedPhysicalLensId == null,
                        onClick = { onPhysicalLensSelect(null) }
                    )
                    capabilities.physicalLensIds.forEach { lens ->
                        ChoiceChipPill(
                            label = lens.label,
                            selected = settings.selectedPhysicalLensId == lens.cameraId,
                            onClick = { onPhysicalLensSelect(lens.cameraId) }
                        )
                    }
                }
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
                title = "Tự động thu phóng mã QR",
                subtitle = "Nhẹ nhàng zoom lại gần khi phát hiện mã QR nhỏ/ở xa",
                checked = settings.enableQrAutoZoom,
                enabled = settings.enableQrScan,
                onCheckedChange = onQrAutoZoomToggle
            )
            SettingsSwitchRow(
                title = "Chế độ Thiên văn (Astro)",
                subtitle = "Ưu tiên xếp chồng nhiều khung & căn chỉnh thay vì Extension đêm mặc định",
                checked = settings.enableAstroMode,
                onCheckedChange = onAstroModeToggle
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
            .height(44.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp)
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
