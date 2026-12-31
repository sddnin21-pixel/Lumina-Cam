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
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import com.example.data.model.GCamConfigProfile
import com.example.data.model.GCamPresets
import com.example.data.model.WatermarkStyle
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigProfileSheet(
    activeProfileId: String,
    customProfiles: List<GCamConfigProfile>,
    watermarkStyle: WatermarkStyle,
    customDeviceLabel: String,
    onSelectProfile: (GCamConfigProfile) -> Unit,
    onOpenLibPatcher: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onWatermarkStyleChange: (WatermarkStyle) -> Unit,
    onCustomDeviceLabelChange: (String) -> Unit,
    onResetToOriginal: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allProfiles = listOf(GCamPresets.STOCK_ORIGINAL) + GCamPresets.ALL + customProfiles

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
                    text = stringResource(R.string.gcam_config_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                OutlinedButton(
                    onClick = onResetToOriginal,
                    border = BorderStroke(0.7.dp, if (activeProfileId == GCamPresets.STOCK_ID) GlassBorder else CinemaAmber.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Về gốc", color = CinemaAmber, fontSize = 11.5.sp)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Import / Export JSON actions
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onImportJson,
                    border = BorderStroke(0.7.dp, GlassBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.gcam_import_json), color = TextPrimary, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onExportJson,
                    border = BorderStroke(0.7.dp, GlassBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.gcam_export_json), color = TextPrimary, fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Hỗ trợ nhấn giữ để chọn nhiều tệp .json và .cube cùng lúc",
                color = TextSecondary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            allProfiles.forEach { profile ->
                val selected = profile.id == activeProfileId
                Surface(
                    color = if (selected) profile.accentColor.copy(alpha = 0.14f) else CarbonMatte,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 0.8.dp,
                        color = if (selected) profile.accentColor else GlassBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { onSelectProfile(profile) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(profile.accentColor, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (profile.isCustom) "${profile.name} · JSON" else profile.name,
                                color = if (selected) profile.accentColor else TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = profile.subtitle,
                                color = TextSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        Text(
                            text = "${profile.libPatcher.hdrFrameCount}F",
                            color = if (selected) CinemaAmber else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                onClick = onOpenLibPatcher,
                color = GlassSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.7.dp, CinemaAmber.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.gcam_open_lib_patcher),
                        color = CinemaAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(12.dp))

            // Leica Watermark Frame customization
            Text(
                text = stringResource(R.string.gcam_watermark_style),
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                WatermarkStyle.entries.forEach { style ->
                    val selected = style == watermarkStyle
                    Surface(
                        color = if (selected) CinemaAmber.copy(alpha = 0.18f) else CarbonMatte,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.7.dp, if (selected) CinemaAmber else GlassBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onWatermarkStyleChange(style) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                            Text(
                                text = stringResource(style.labelRes),
                                color = if (selected) CinemaAmber else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = customDeviceLabel,
                onValueChange = onCustomDeviceLabelChange,
                label = { Text(stringResource(R.string.gcam_custom_device), fontSize = 12.sp) },
                placeholder = { Text("VD: Lumina 14 Ultra · Summilux", fontSize = 12.sp, color = TextSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinemaAmber,
                    unfocusedBorderColor = GlassBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = CinemaAmber,
                    unfocusedLabelColor = TextSecondary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
