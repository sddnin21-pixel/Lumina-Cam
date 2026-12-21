package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.LibPatcherParams
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibPatcherSheet(
    params: LibPatcherParams,
    onParamsChange: (LibPatcherParams) -> Unit,
    onReset: () -> Unit,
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
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.gcam_lib_patcher_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                TextButton(onClick = onReset) {
                    Text("Đặt lại", color = CinemaAmber, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // HDR Frame Count selector
            Text("Số khung gộp HDR+", color = TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(1 to "ZSL (1F)", 3 to "HDR+ (3F)", 5 to "Night (5F)").forEach { (count, label) ->
                    val selected = params.hdrFrameCount == count
                    Surface(
                        color = if (selected) CinemaAmber.copy(alpha = 0.2f) else CarbonMatte,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onParamsChange(params.copy(hdrFrameCount = count)) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                            Text(
                                text = label,
                                style = TelemetryTextStyle.copy(
                                    color = if (selected) CinemaAmber else TextPrimary,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            PatcherSlider("Sharpness", params.sharpness, 0f..1f) {
                onParamsChange(params.copy(sharpness = it))
            }
            PatcherSlider("Contrast", params.contrast, -1f..1f, signed = true) {
                onParamsChange(params.copy(contrast = it))
            }
            PatcherSlider("Shadow Lift", params.shadowLift, 0f..1f) {
                onParamsChange(params.copy(shadowLift = it))
            }
            PatcherSlider("Highlight Roll-off", params.highlightRolloff, 0f..1f) {
                onParamsChange(params.copy(highlightRolloff = it))
            }
            PatcherSlider("Saturation", params.saturation, -1f..1f, signed = true) {
                onParamsChange(params.copy(saturation = it))
            }
            PatcherSlider("Vignette", params.vignette, 0f..1f) {
                onParamsChange(params.copy(vignette = it))
            }
            PatcherSlider("Film Grain", params.filmGrain, 0f..1f) {
                onParamsChange(params.copy(filmGrain = it))
            }
            PatcherSlider("Ấm màu da (Skin Warmth)", params.skinToneWarmth, -1f..1f, signed = true) {
                onParamsChange(params.copy(skinToneWarmth = it))
            }
            PatcherSlider("Bảo vệ màu da (Skin Protection)", params.skinToneProtection, 0f..1f) {
                onParamsChange(params.copy(skinToneProtection = it))
            }
        }
    }
}

@Composable
private fun PatcherSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    signed: Boolean = false,
    onChange: (Float) -> Unit
) {
    val display = if (signed) {
        String.format(Locale.US, "%+.0f%%", value * 100f)
    } else {
        String.format(Locale.US, "%.0f%%", value * 100f)
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, color = TextPrimary, fontSize = 12.5.sp)
            Text(display, style = TelemetryTextStyle.copy(color = CinemaAmber, fontSize = 11.5.sp))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CinemaAmber,
                activeTrackColor = CinemaAmber,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier.height(28.dp)
        )
    }
}
