package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.BuiltInLuts
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LutSelectorSheet(
    activeLutId: String,
    lutIntensity: Float,
    customLuts: List<Pair<String, String>>,
    onSelectLut: (String) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onImportCubeLut: () -> Unit,
    onResetToOriginal: () -> Unit = {},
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
                    text = stringResource(R.string.cinema_lut_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onResetToOriginal,
                        border = BorderStroke(0.7.dp, if (activeLutId == BuiltInLuts.ID_NONE) GlassBorder else CinemaAmber.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Về gốc", color = CinemaAmber, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onImportCubeLut,
                        border = BorderStroke(0.7.dp, CinemaAmber.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.cinema_import_cube), color = CinemaAmber, fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Hỗ trợ nhấn giữ để chọn nhiều tệp .cube và .json cùng lúc",
                color = TextSecondary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (activeLutId != BuiltInLuts.ID_NONE) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Text(stringResource(R.string.filter_intensity), color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Slider(
                        value = lutIntensity,
                        onValueChange = onIntensityChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = CinemaAmber,
                            activeTrackColor = CinemaAmber,
                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier.weight(1f).height(28.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${(lutIntensity * 100).roundToInt()}%",
                        style = TelemetryTextStyle.copy(color = CinemaAmber, fontSize = 11.5.sp),
                        modifier = Modifier.width(38.dp)
                    )
                }
            } else {
                Text(
                    text = "Chạm một LUT bên dưới để áp màu trực tiếp lên khung ngắm",
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            BuiltInLuts.PRESETS.forEach { preset ->
                val selected = preset.id == activeLutId
                Surface(
                    color = if (selected) CinemaAmber.copy(alpha = 0.15f) else CarbonMatte,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { onSelectLut(preset.id) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(Brush.linearGradient(preset.swatchColors), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                color = if (selected) CinemaAmber else TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(preset.description, color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            if (customLuts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("LUT đã nạp (.cube)", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(6.dp))
                customLuts.forEach { (id, title) ->
                    val selected = id == activeLutId
                    Surface(
                        color = if (selected) CinemaAmber.copy(alpha = 0.15f) else CarbonMatte,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { onSelectLut(id) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = title,
                                color = if (selected) CinemaAmber else TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(".cube", style = TelemetryTextStyle.copy(color = TextSecondary, fontSize = 10.sp))
                        }
                    }
                }
            }
        }
    }
}
