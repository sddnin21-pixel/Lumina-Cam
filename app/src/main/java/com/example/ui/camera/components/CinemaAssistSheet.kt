package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AnamorphicFactor
import com.example.data.model.AudioDeviceInfoUi
import com.example.data.model.CameraCapabilities
import com.example.data.model.CameraSettings
import com.example.data.model.FrameGuideOption
import com.example.data.model.PeakingColor
import com.example.data.model.ShutterAngleOption
import com.example.data.model.VideoBitrateOption
import com.example.data.model.VideoCodecOption
import com.example.data.model.VideoDynamicRangeOption
import com.example.data.model.VideoFpsOption
import com.example.data.model.VideoRigPreset
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PeakingGreen
import com.example.ui.theme.PeakingRed
import com.example.ui.theme.PeakingYellow
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaAssistSheet(
    settings: CameraSettings,
    capabilities: CameraCapabilities,
    audioInputDevices: List<AudioDeviceInfoUi>,
    videoRigPresets: List<VideoRigPreset>,
    onPeakingToggle: (Boolean) -> Unit,
    onPeakingColorChange: (PeakingColor) -> Unit,
    onPeakingSensitivityChange: (Float) -> Unit,
    onZebraToggle: (Boolean) -> Unit,
    onZebraThresholdChange: (Float) -> Unit,
    onFalseColorToggle: (Boolean) -> Unit,
    onWaveformToggle: (Boolean) -> Unit,
    onRecordLutToVideoToggle: (Boolean) -> Unit,
    onDynamicRangeChange: (VideoDynamicRangeOption) -> Unit,
    onCodecChange: (VideoCodecOption) -> Unit,
    onBitrateChange: (VideoBitrateOption) -> Unit,
    onFpsChange: (VideoFpsOption) -> Unit,
    onShutterAngleChange: (Int) -> Unit,
    onWindReductionToggle: (Boolean) -> Unit,
    onMicGainChange: (Float) -> Unit,
    onAudioDeviceChange: (Int) -> Unit,
    onApplyRigPreset: (VideoRigPreset) -> Unit,
    onSaveRigPreset: (String) -> Unit,
    onImportRigPreset: () -> Unit,
    onExportRigPreset: () -> Unit,
    onFrameGuideChange: (FrameGuideOption) -> Unit,
    onFrameOpacityChange: (Float) -> Unit,
    onAnamorphicChange: (AnamorphicFactor) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }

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
                text = stringResource(R.string.cinema_assist_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = "Công cụ giám sát chỉ hiển thị trên màn ngắm (trừ khi bật Ghi LUT vào video)",
                color = TextSecondary,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
            )

            // Tier 1: Record LUT / Lib Patcher into video clip
            CinemaToggleRow(
                title = "Ghi LUT & màu vào clip video",
                subtitle = "Nhúng 3D LUT + Lib Patcher + SOOC qua CameraEffect GPU (không dính Peaking/Zebra/False Color)",
                checked = settings.recordLutToVideo,
                onCheckedChange = onRecordLutToVideoToggle,
                testTag = "cinema_record_lut_switch"
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Tier 1: Dynamic Range, Codec & Bitrate
            Text("Dải động & Mã hóa video", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                VideoDynamicRangeOption.entries.forEach { dr ->
                    val enabled = dr == VideoDynamicRangeOption.SDR_8BIT || capabilities.supportsHlg10Bit
                    val label = if (dr == VideoDynamicRangeOption.HLG_10BIT && !capabilities.supportsHlg10Bit) {
                        "HLG 10-bit (N/A)"
                    } else dr.label
                    CinemaOptionChip(
                        label = label,
                        selected = settings.videoDynamicRange == dr && enabled,
                        enabled = enabled,
                        onClick = { onDynamicRangeChange(dr) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                VideoCodecOption.entries.forEach { codec ->
                    CinemaOptionChip(
                        label = codec.label,
                        selected = settings.videoCodec == codec,
                        onClick = { onCodecChange(codec) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                VideoBitrateOption.entries.forEach { br ->
                    CinemaOptionChip(
                        label = br.label,
                        selected = settings.videoBitrate == br,
                        onClick = { onBitrateChange(br) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Tier 2: FPS & Shutter Angle
            Text("Tốc độ khung hình (FPS)", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                VideoFpsOption.entries.forEach { fps ->
                    val supported = when (fps) {
                        VideoFpsOption.FPS_60 -> capabilities.supports60fps
                        VideoFpsOption.FPS_120 -> capabilities.supports120fps
                        else -> true
                    }
                    CinemaOptionChip(
                        label = if (supported) fps.label else "${fps.fps} (N/A)",
                        selected = settings.videoFps == fps && supported,
                        enabled = supported,
                        onClick = { onFpsChange(fps) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Góc màn trập (Shutter Angle)", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ShutterAngleOption.entries.forEach { angle ->
                    CinemaOptionChip(
                        label = angle.label,
                        selected = settings.shutterAngleDeg == angle.degrees,
                        onClick = { onShutterAngleChange(angle.degrees) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Focus Peaking
            CinemaToggleRow(
                title = stringResource(R.string.cinema_peaking),
                checked = settings.peakingEnabled,
                onCheckedChange = onPeakingToggle,
                trackColor = PeakingGreen
            )
            if (settings.peakingEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    PeakingColor.entries.forEach { pc ->
                        val c = when (pc) {
                            PeakingColor.GREEN -> PeakingGreen
                            PeakingColor.RED -> PeakingRed
                            PeakingColor.YELLOW -> PeakingYellow
                        }
                        val selected = settings.peakingColor == pc
                        Surface(
                            color = if (selected) c.copy(alpha = 0.22f) else CarbonMatte,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, if (selected) c else GlassBorder),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clickable { onPeakingColorChange(pc) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(pc.label, color = if (selected) c else TextPrimary, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cinema_peaking_sensitivity), color = TextSecondary, fontSize = 11.5.sp)
                    Slider(
                        value = settings.peakingSensitivity,
                        onValueChange = onPeakingSensitivityChange,
                        colors = SliderDefaults.colors(thumbColor = CinemaAmber, activeTrackColor = CinemaAmber),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).height(28.dp)
                    )
                    Text("${(settings.peakingSensitivity * 100).roundToInt()}%", style = TelemetryTextStyle.copy(color = CinemaAmber, fontSize = 11.sp))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            // Zebra Stripes
            CinemaToggleRow(
                title = stringResource(R.string.cinema_zebra),
                checked = settings.zebraEnabled,
                onCheckedChange = onZebraToggle
            )
            if (settings.zebraEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    listOf(0.70f, 0.80f, 0.90f, 0.95f, 1.00f).forEach { level ->
                        CinemaOptionChip(
                            label = "${(level * 100).roundToInt()}%",
                            selected = kotlin.math.abs(settings.zebraThreshold - level) < 0.02f,
                            onClick = { onZebraThresholdChange(level) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Tier 2: False Color & Waveform
            CinemaToggleRow(
                title = "False Color (Bản đồ IRE)",
                subtitle = "Tím/Xanh: tối · Xanh lá: da/mid · Đỏ: cháy sáng (chỉ màn ngắm)",
                checked = settings.falseColorEnabled,
                onCheckedChange = onFalseColorToggle,
                testTag = "cinema_false_color_switch"
            )
            CinemaToggleRow(
                title = "Waveform (Biểu đồ sóng độ sáng)",
                subtitle = "Hiển thị phân bố độ sáng 32 cột theo thời gian thực",
                checked = settings.waveformEnabled,
                onCheckedChange = onWaveformToggle,
                testTag = "cinema_waveform_switch"
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Tier 2: Audio input, Wind reduction & Gain
            Text("Âm thanh & Micro", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
            if (audioInputDevices.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp)
                ) {
                    CinemaOptionChip(
                        label = "Tự động",
                        selected = settings.preferredAudioDeviceId < 0,
                        onClick = { onAudioDeviceChange(-1) }
                    )
                    audioInputDevices.forEach { dev ->
                        CinemaOptionChip(
                            label = dev.label,
                            selected = settings.preferredAudioDeviceId == dev.id,
                            onClick = { onAudioDeviceChange(dev.id) }
                        )
                    }
                }
            }
            CinemaToggleRow(
                title = "Lọc tiếng gió",
                subtitle = "Áp dụng cờ ưu tiên cho cấu hình âm thanh ngoài",
                checked = settings.windReductionEnabled,
                onCheckedChange = onWindReductionToggle
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Gain micro", color = TextSecondary, fontSize = 11.5.sp)
                Slider(
                    value = settings.micGainDb,
                    onValueChange = onMicGainChange,
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(thumbColor = CinemaAmber, activeTrackColor = CinemaAmber),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp).height(28.dp)
                )
                Text(
                    String.format(Locale.US, "%+.0f dB", settings.micGainDb),
                    style = TelemetryTextStyle.copy(color = CinemaAmber, fontSize = 11.sp)
                )
            }
            Text(
                text = "Lưu ý: CameraX Recorder không mở chỉnh PCM gain thô trên mọi máy — mức gain/lọc gió được lưu kèm Video Rig preset.",
                color = TextSecondary.copy(alpha = 0.72f),
                fontSize = 10.sp,
                lineHeight = 13.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Tier 2: Video Rig Presets
            Text("Preset cài đặt quay (Video Rig)", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                videoRigPresets.forEach { preset ->
                    CinemaOptionChip(
                        label = preset.name,
                        selected = false,
                        onClick = { onApplyRigPreset(preset) }
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                CinemaOptionChip(
                    label = "Lưu hiện tại",
                    selected = false,
                    onClick = { showSavePresetDialog = true },
                    modifier = Modifier.weight(1f)
                )
                CinemaOptionChip(
                    label = "Nhập JSON",
                    selected = false,
                    onClick = onImportRigPreset,
                    modifier = Modifier.weight(1f)
                )
                CinemaOptionChip(
                    label = "Xuất JSON",
                    selected = false,
                    onClick = onExportRigPreset,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Frame Guides
            Text(stringResource(R.string.cinema_frame_guides), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                FrameGuideOption.entries.forEach { guide ->
                    CinemaOptionChip(
                        label = guide.label,
                        selected = settings.frameGuide == guide,
                        onClick = { onFrameGuideChange(guide) }
                    )
                }
            }
            if (settings.frameGuide != FrameGuideOption.OFF) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(stringResource(R.string.cinema_frame_opacity), color = TextSecondary, fontSize = 11.5.sp)
                    Slider(
                        value = settings.frameGuideOpacity,
                        onValueChange = onFrameOpacityChange,
                        valueRange = 0.1f..0.92f,
                        colors = SliderDefaults.colors(thumbColor = CinemaAmber, activeTrackColor = CinemaAmber),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).height(28.dp)
                    )
                    Text("${(settings.frameGuideOpacity * 100).roundToInt()}%", style = TelemetryTextStyle.copy(color = CinemaAmber, fontSize = 11.sp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Anamorphic De-squeeze
            Text(stringResource(R.string.cinema_anamorphic), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AnamorphicFactor.entries.forEach { factor ->
                    CinemaOptionChip(
                        label = factor.label,
                        selected = settings.anamorphicFactor == factor,
                        onClick = { onAnamorphicChange(factor) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = ObsidianSurface,
            titleContentColor = TextPrimary,
            title = { Text("Lưu Video Rig Preset", fontSize = 16.sp) },
            text = {
                OutlinedTextField(
                    value = newPresetName,
                    onValueChange = { newPresetName = it.take(28) },
                    label = { Text("Tên preset", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CinemaAmber,
                        unfocusedBorderColor = GlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveRigPreset(newPresetName)
                        newPresetName = ""
                        showSavePresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = PureBlack)
                ) {
                    Text(stringResource(R.string.cinema_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CinemaToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    trackColor: Color = CinemaAmber,
    testTag: String? = null
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
            if (subtitle != null) {
                Text(subtitle, fontSize = 10.5.sp, color = TextSecondary, lineHeight = 13.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = trackColor)
        )
    }
}

@Composable
private fun CinemaOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        color = if (selected) CinemaAmber.copy(alpha = 0.2f) else CarbonMatte,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 40.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = TelemetryTextStyle.copy(
                    color = when {
                        !enabled -> TextSecondary.copy(alpha = 0.45f)
                        selected -> CinemaAmber
                        else -> TextPrimary
                    },
                    fontSize = 10.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

