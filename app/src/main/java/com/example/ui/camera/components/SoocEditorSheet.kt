package com.example.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CropOption
import com.example.data.model.HslChannel
import com.example.data.model.SoocCategory
import com.example.data.model.SoocParams
import com.example.data.model.SoocPreset
import com.example.data.model.SoocPresets
import com.example.data.model.WatermarkFrameMode
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import java.util.Locale

private val SOOC_TABS = listOf("PRESETS", "TONE", "HSL", "FX", "DETAIL", "CROP", "FRAME")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoocEditorSheet(
    activeSoocId: String,
    soocIntensity: Float,
    params: SoocParams,
    customRecipes: List<SoocPreset>,
    onSelectPreset: (SoocPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onParamsChange: (SoocParams) -> Unit,
    onSaveRecipe: (name: String) -> Unit,
    onImportRecipes: (() -> Unit)? = null,
    onExportRecipe: (() -> Unit)? = null,
    onApplyToGalleryPhoto: (() -> Unit)? = null,
    onResetToOriginal: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf(SoocCategory.ALL) }
    var selectedHsl by remember { mutableStateOf(HslChannel.RED) }
    var recipeName by remember { mutableStateOf("") }
    var showSaveDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonMatte,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "SOOC Color Lab",
                        color = InkPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Màu ảnh gốc trực tiếp từ cảm biến · 8 kênh HSL",
                        color = InkSecondary,
                        fontSize = 11.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(99.dp),
                        border = androidx.compose.foundation.BorderStroke(0.7.dp, CinemaAmber.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .clickable { onResetToOriginal() }
                            .padding(end = 2.dp)
                            .testTag("sooc_reset_original_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = "Về gốc", tint = CinemaAmber, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Về gốc", color = CinemaAmber, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    IconButton(onClick = { showSaveDialog = !showSaveDialog }) {
                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Lưu công thức", tint = CinemaAmber)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Đóng", tint = InkSecondary)
                    }
                }
            }

            if (showSaveDialog) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = recipeName,
                        onValueChange = { recipeName = it },
                        placeholder = { Text("Tên công thức màu...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CinemaAmber,
                            unfocusedBorderColor = GlassBorder,
                            focusedTextColor = InkPrimary,
                            unfocusedTextColor = InkPrimary
                        )
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CinemaAmber,
                        modifier = Modifier.clickable {
                            val clean = recipeName.trim()
                            if (clean.isNotEmpty()) {
                                onSaveRecipe(clean)
                                recipeName = ""
                                showSaveDialog = false
                            }
                        }
                    ) {
                        Text(
                            "Lưu",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            // 7 Tab Strip
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SOOC_TABS.indices.toList()) { idx ->
                    val active = idx == selectedTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(
                                0.7.dp,
                                if (active) CinemaAmber else GlassBorder,
                                RoundedCornerShape(999.dp)
                            )
                            .background(if (active) CinemaAmber else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("sooc_tab_${SOOC_TABS[idx].lowercase()}")
                    ) {
                        Text(
                            text = SOOC_TABS[idx],
                            color = if (active) Color.Black else InkSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> { // PRESETS
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(SoocCategory.entries) { cat ->
                                val active = cat == selectedCategory
                                Text(
                                    text = cat.label,
                                    color = if (active) CinemaAmber else InkSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) CinemaAmber.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                                        .clickable { selectedCategory = cat }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        val filtered = SoocPresets.filterByCategory(selectedCategory, customRecipes)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(filtered, key = { it.id }) { preset ->
                                val selected = preset.id == activeSoocId
                                Column(
                                    modifier = Modifier
                                        .width(74.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            if (selected) 1.2.dp else 0.6.dp,
                                            if (selected) CinemaAmber else GlassBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .background(if (selected) CinemaAmber.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.03f))
                                        .clickable { onSelectPreset(preset) }
                                        .padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    FilmCanisterIcon(
                                        bodyColor = preset.canisterColor,
                                        labelColor = preset.canisterLabelColor,
                                        shortCode = preset.shortCode,
                                        size = 42.dp
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        preset.name,
                                        color = if (selected) CinemaAmber else InkPrimary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        SoocSliderRow("Cường độ màu", soocIntensity, 0f..1f, onIntensityChange, "%")
                        if (onImportRecipes != null || onExportRecipe != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (onImportRecipes != null) {
                                    OutlinedButton(
                                        onClick = onImportRecipes,
                                        border = BorderStroke(0.7.dp, GlassBorder),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("sooc_import_recipes_button")
                                    ) {
                                        Icon(
                                            Icons.Outlined.FileDownload,
                                            contentDescription = "Nhập công thức SOOC",
                                            tint = CinemaAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text("Nhập JSON", color = InkPrimary, fontSize = 11.5.sp, maxLines = 1)
                                    }
                                }
                                if (onExportRecipe != null) {
                                    OutlinedButton(
                                        onClick = onExportRecipe,
                                        border = BorderStroke(0.7.dp, GlassBorder),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("sooc_export_recipe_button")
                                    ) {
                                        Icon(
                                            Icons.Outlined.FileUpload,
                                            contentDescription = "Xuất công thức SOOC",
                                            tint = CinemaAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text("Xuất JSON", color = InkPrimary, fontSize = 11.5.sp, maxLines = 1)
                                    }
                                }
                            }
                            if (onImportRecipes != null) {
                                Text(
                                    text = "Hỗ trợ chọn nhiều tệp công thức SOOC/HSL (.json) cùng lúc",
                                    color = InkSecondary,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }

                    1 -> { // TONE
                        SoocSliderRow("Exposure", params.exposure, -1f..1f, onChange = { onParamsChange(params.copy(exposure = it)) })
                        SoocSliderRow("Contrast", params.contrast, -1f..1f, onChange = { onParamsChange(params.copy(contrast = it)) })
                        SoocSliderRow("Highlights", params.highlights, -1f..1f, onChange = { onParamsChange(params.copy(highlights = it)) })
                        SoocSliderRow("Shadows", params.shadows, -1f..1f, onChange = { onParamsChange(params.copy(shadows = it)) })
                        SoocSliderRow("Whites", params.whites, -1f..1f, onChange = { onParamsChange(params.copy(whites = it)) })
                        SoocSliderRow("Blacks", params.blacks, -1f..1f, onChange = { onParamsChange(params.copy(blacks = it)) })
                        SoocSliderRow("Vibrance", params.vibrance, -1f..1f, onChange = { onParamsChange(params.copy(vibrance = it)) })
                        SoocSliderRow("Nhiệt độ (Temp)", params.temperature, -1f..1f, onChange = { onParamsChange(params.copy(temperature = it)) })
                        SoocSliderRow("Ám màu (Tint)", params.tint, -1f..1f, onChange = { onParamsChange(params.copy(tint = it)) })
                    }

                    2 -> { // HSL 8 channels
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HslChannel.entries.forEach { ch ->
                                    val active = ch == selectedHsl
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(ch.dotColor)
                                            .border(
                                                width = if (active) 2.5.dp else 0.dp,
                                                color = if (active) Color.White else Color.Transparent,
                                                shape = CircleShape
                                            )
                                            .clickable { selectedHsl = ch }
                                    )
                                }
                            }
                            IconButton(onClick = { onParamsChange(params.resetChannel(selectedHsl)) }) {
                                Icon(
                                    Icons.Outlined.RestartAlt,
                                    contentDescription = "Đặt lại kênh ${selectedHsl.label}",
                                    tint = InkSecondary
                                )
                            }
                        }
                        Text(
                            text = "Kênh ${selectedHsl.label} (${selectedHsl.code})",
                            color = selectedHsl.dotColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val adj = params.hsl.getOrNull(selectedHsl.ordinal) ?: return@Column
                        SoocSliderRow("Hue (Sắc độ)", adj.hue, -1f..1f, onChange = {
                            onParamsChange(params.withChannel(selectedHsl, adj.copy(hue = it)))
                        })
                        SoocSliderRow("Saturation (Bão hòa)", adj.saturation, -1f..1f, onChange = {
                            onParamsChange(params.withChannel(selectedHsl, adj.copy(saturation = it)))
                        })
                        SoocSliderRow("Luminance (Sáng)", adj.luminance, -1f..1f, onChange = {
                            onParamsChange(params.withChannel(selectedHsl, adj.copy(luminance = it)))
                        })
                        Text(
                            text = "Đặt lại cả 8 kênh HSL",
                            color = CinemaAmber,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onParamsChange(params.resetAllHsl()) }
                                .padding(vertical = 4.dp)
                        )
                    }

                    3 -> { // FX
                        SoocSliderRow("Film Grain (Hạt phim)", params.grain, 0f..1f, onChange = {
                            onParamsChange(params.copy(grain = it))
                        }, suffix = "%")
                        SoocSliderRow("Mist / Halation", params.mist, 0f..1f, onChange = {
                            onParamsChange(params.copy(mist = it))
                        }, suffix = "%")
                        SoocSliderRow("Fade (Phai phim)", params.fade, 0f..1f, onChange = {
                            onParamsChange(params.copy(fade = it))
                        }, suffix = "%")
                        SoocSliderRow("Vignette (Tối góc)", params.vignette, 0f..1f, onChange = {
                            onParamsChange(params.copy(vignette = it))
                        }, suffix = "%")
                    }

                    4 -> { // DETAIL
                        SoocSliderRow("Sharpness (Độ nét)", params.sharpness, 0f..1f, onChange = {
                            onParamsChange(params.copy(sharpness = it))
                        }, suffix = "%")
                        SoocSliderRow("Micro-Contrast", params.microContrast, 0f..1f, onChange = {
                            onParamsChange(params.copy(microContrast = it))
                        }, suffix = "%")
                        SoocSliderRow("Noise Reduction", params.noiseReduction, 0f..1f, onChange = {
                            onParamsChange(params.copy(noiseReduction = it))
                        }, suffix = "%")
                    }

                    5 -> { // CROP
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CropOption.entries.forEach { opt ->
                                val active = params.crop == opt
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(0.7.dp, if (active) CinemaAmber else GlassBorder, RoundedCornerShape(10.dp))
                                        .background(if (active) CinemaAmber.copy(alpha = 0.2f) else Color.Transparent)
                                        .clickable { onParamsChange(params.copy(crop = opt)) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        opt.label,
                                        color = if (active) CinemaAmber else InkPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    6 -> { // FRAME
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WatermarkFrameMode.entries.forEach { mode ->
                                val active = params.frameMode == mode
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(0.7.dp, if (active) CinemaAmber else GlassBorder, RoundedCornerShape(12.dp))
                                        .background(if (active) CinemaAmber.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.03f))
                                        .clickable { onParamsChange(params.copy(frameMode = mode)) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        mode.label,
                                        color = if (active) CinemaAmber else InkPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (active) Text("Đang dùng", color = CinemaAmber, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (onApplyToGalleryPhoto != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApplyToGalleryPhoto() }
                        .testTag("sooc_apply_gallery_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaAmber
                ) {
                    Text(
                        text = "Lưu bản sao đã chỉnh màu",
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 12.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun SoocSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    suffix: String = ""
) {
    val display = if (suffix == "%") {
        "${(value * 100f).toInt()}%"
    } else {
        String.format(Locale.US, "%+.0f", value * 100f)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = InkSecondary, fontSize = 11.sp)
            Text(display, color = InkPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CinemaAmber,
                activeTrackColor = CinemaAmber,
                inactiveTrackColor = InkSecondary.copy(alpha = 0.28f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        )
    }
}
