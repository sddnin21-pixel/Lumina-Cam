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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.example.data.model.AnamorphicFactor
import com.example.data.model.CameraSettings
import com.example.data.model.FrameGuideOption
import com.example.data.model.PeakingColor
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PeakingGreen
import com.example.ui.theme.PeakingRed
import com.example.ui.theme.PeakingYellow
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaAssistSheet(
    settings: CameraSettings,
    onPeakingToggle: (Boolean) -> Unit,
    onPeakingColorChange: (PeakingColor) -> Unit,
    onPeakingSensitivityChange: (Float) -> Unit,
    onZebraToggle: (Boolean) -> Unit,
    onZebraThresholdChange: (Float) -> Unit,
    onFrameGuideChange: (FrameGuideOption) -> Unit,
    onFrameOpacityChange: (Float) -> Unit,
    onAnamorphicChange: (AnamorphicFactor) -> Unit,
    onDismiss: () -> Unit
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
                text = stringResource(R.string.cinema_assist_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            Text(
                text = "Chỉ hiển thị trên màn hình ngắm — không dính vào file lưu",
                color = TextSecondary,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
            )

            // Focus Peaking
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.cinema_peaking), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = settings.peakingEnabled,
                    onCheckedChange = onPeakingToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = PeakingGreen)
                )
            }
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
                            modifier = Modifier.weight(1f).clickable { onPeakingColorChange(pc) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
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

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            // Zebra Stripes
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.cinema_zebra), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Switch(
                    checked = settings.zebraEnabled,
                    onCheckedChange = onZebraToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = CinemaAmber)
                )
            }
            if (settings.zebraEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    listOf(0.70f, 0.80f, 0.90f, 0.95f, 1.00f).forEach { level ->
                        val selected = kotlin.math.abs(settings.zebraThreshold - level) < 0.02f
                        Surface(
                            color = if (selected) CinemaAmber.copy(alpha = 0.2f) else CarbonMatte,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
                            modifier = Modifier.weight(1f).clickable { onZebraThresholdChange(level) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    "${(level * 100).roundToInt()}%",
                                    style = TelemetryTextStyle.copy(
                                        color = if (selected) CinemaAmber else TextPrimary,
                                        fontSize = 10.5.sp
                                    )
                                )
                            }
                        }
                    }
                }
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
                    val selected = settings.frameGuide == guide
                    Surface(
                        color = if (selected) CinemaAmber.copy(alpha = 0.2f) else CarbonMatte,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
                        modifier = Modifier.clickable { onFrameGuideChange(guide) }
                    ) {
                        Text(
                            text = guide.label,
                            style = TelemetryTextStyle.copy(
                                color = if (selected) CinemaAmber else TextPrimary,
                                fontSize = 11.sp
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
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
                    val selected = settings.anamorphicFactor == factor
                    Surface(
                        color = if (selected) CinemaAmber.copy(alpha = 0.2f) else CarbonMatte,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
                        modifier = Modifier.weight(1f).clickable { onAnamorphicChange(factor) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                factor.label,
                                style = TelemetryTextStyle.copy(
                                    color = if (selected) CinemaAmber else TextPrimary,
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
