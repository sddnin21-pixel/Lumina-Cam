package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AiConfig
import com.example.data.model.AiDetailLevel
import com.example.data.model.AiJsonMode
import com.example.data.model.AiModelInfo
import com.example.data.model.AiProviderTemplate
import com.example.data.model.AiTestResult
import com.example.data.model.AiTestStepResult
import com.example.data.model.AiUrlValidator
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PeakingGreen
import com.example.ui.theme.RecCrimson

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiConfigSheet(
    config: AiConfig,
    hasApiKey: Boolean,
    apiKeyMasked: String,
    fetchedModels: List<AiModelInfo>,
    fetchingModels: Boolean,
    modelsError: String?,
    testInProgress: Boolean,
    testResult: AiTestResult?,
    onSaveConfig: (AiConfig, newApiKey: String?) -> Unit,
    onDeleteApiKey: () -> Unit,
    onFetchModels: (AiConfig, pendingKey: String?) -> Unit,
    onRunVisionTest: (AiConfig, pendingKey: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(config) { mutableStateOf(config) }
    var apiKeyInput by remember { mutableStateOf("") }
    var revealKey by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var modelFilter by remember { mutableStateOf("") }

    val normalizedUrl = AiUrlValidator.normalizeBaseUrl(draft.baseUrl)
    val isPublicHttp = normalizedUrl.startsWith("http://", ignoreCase = true) &&
        !AiUrlValidator.isLocalOrPrivateUrl(normalizedUrl)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CinemaAmber,
        unfocusedBorderColor = GlassBorder,
        focusedTextColor = InkPrimary,
        unfocusedTextColor = InkPrimary,
        focusedLabelColor = CinemaAmber,
        unfocusedLabelColor = InkSecondary
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonMatte,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Cấu hình AI cá nhân (BYOK)", color = InkPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("OpenAI-compatible · Key mã hóa Android Keystore", color = InkSecondary, fontSize = 11.sp)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Đóng", tint = InkSecondary)
                }
            }

            // Provider templates
            Text("MẪU NHÀ CUNG CẤP", color = InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AiProviderTemplate.entries) { tpl ->
                    val active = draft.providerName == tpl.label
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(0.7.dp, if (active) CinemaAmber else GlassBorder, RoundedCornerShape(999.dp))
                            .background(if (active) CinemaAmber else Color.Transparent)
                            .clickable {
                                draft = draft.copy(
                                    providerName = tpl.label,
                                    baseUrl = tpl.defaultBaseUrl.ifEmpty { draft.baseUrl },
                                    modelId = tpl.defaultModel.ifEmpty { draft.modelId },
                                    noKeyRequired = !tpl.requiresKeyDefault
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            tpl.label,
                            color = if (active) Color.Black else InkPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Base URL
            OutlinedTextField(
                value = draft.baseUrl,
                onValueChange = { draft = draft.copy(baseUrl = it) },
                label = { Text("Base URL (tự chuẩn hóa /v1)") },
                placeholder = { Text("https://api.openai.com/v1") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_base_url_input")
            )
            if (isPublicHttp) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RecCrimson.copy(alpha = 0.14f),
                    border = androidx.compose.foundation.BorderStroke(0.7.dp, RecCrimson.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = RecCrimson, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "HTTP công khai không mã hóa có thể lộ API Key. Hãy dùng HTTPS hoặc bật cho phép ở mục Nâng cao.",
                            color = InkPrimary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // API Key (never shows existing plain key!)
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = {
                    Text(if (hasApiKey) "API Key mới (đang lưu: $apiKeyMasked)" else "API Key")
                },
                placeholder = { Text(if (hasApiKey) "Để trống để giữ key cũ" else "sk-...") },
                singleLine = true,
                visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { revealKey = !revealKey }) {
                        Icon(
                            if (revealKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "Hiện/ẩn key",
                            tint = InkSecondary
                        )
                    }
                },
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("ai_api_key_input")
            )
            if (hasApiKey) {
                Text(
                    "Xóa API Key đang lưu",
                    color = RecCrimson,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDeleteApiKey() }
                        .padding(vertical = 2.dp)
                )
            }

            // Model ID + Fetch /models
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft.modelId,
                    onValueChange = { draft = draft.copy(modelId = it) },
                    label = { Text("Model ID (ưu tiên Vision)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f).testTag("ai_model_id_input")
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = androidx.compose.foundation.BorderStroke(0.6.dp, GlassBorder),
                    modifier = Modifier
                        .clickable(enabled = !fetchingModels) {
                            onFetchModels(draft, apiKeyInput.takeIf { it.isNotBlank() })
                        }
                        .testTag("ai_fetch_models_button")
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                        if (fetchingModels) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = CinemaAmber)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Lấy danh sách model", tint = CinemaAmber, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (!modelsError.isNullOrBlank()) {
                Text("Lỗi tải /models: $modelsError", color = RecCrimson, fontSize = 11.sp)
            }
            if (fetchedModels.isNotEmpty()) {
                OutlinedTextField(
                    value = modelFilter,
                    onValueChange = { modelFilter = it },
                    label = { Text("Lọc ${fetchedModels.size} model...") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                val shown = fetchedModels.filter {
                    modelFilter.isBlank() || it.id.contains(modelFilter, ignoreCase = true)
                }.take(12)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(shown, key = { it.id }) { m ->
                        val active = draft.modelId == m.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(0.6.dp, if (active) CinemaAmber else GlassBorder, RoundedCornerShape(8.dp))
                                .background(if (active) CinemaAmber.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.04f))
                                .clickable { draft = draft.copy(modelId = m.id) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (m.isLikelyVision) "★ ${m.id}" else m.id,
                                color = if (active) CinemaAmber else InkPrimary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // 5-condition checklist box
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.04f),
                border = androidx.compose.foundation.BorderStroke(0.6.dp, GlassBorder)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("ĐIỀU KIỆN ĐỂ AI VISION CHẠY ỔN ĐỊNH", color = CinemaAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("1. Endpoint tương thích chuẩn /chat/completions.", color = InkSecondary, fontSize = 10.sp)
                    Text("2. Model hỗ trợ đọc ảnh (image_url base64).", color = InkSecondary, fontSize = 10.sp)
                    Text("3. API Key còn hạn mức và đúng quyền model.", color = InkSecondary, fontSize = 10.sp)
                    Text("4. Dùng HTTPS với server công khai (HTTP chỉ khuyên cho LAN/Ollama).", color = InkSecondary, fontSize = 10.sp)
                    Text("5. Chạy Test 3 bước bên dưới để xác nhận Vision thật.", color = InkSecondary, fontSize = 10.sp)
                }
            }

            // Real 3-step Vision Test result
            if (testResult != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (testResult.ok) PeakingGreen.copy(alpha = 0.1f) else RecCrimson.copy(alpha = 0.1f),
                    border = androidx.compose.foundation.BorderStroke(
                        0.7.dp,
                        if (testResult.ok) PeakingGreen.copy(alpha = 0.5f) else RecCrimson.copy(alpha = 0.5f)
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        testResult.steps.forEach { step ->
                            StepRow(step.stepTitle, step)
                        }
                    }
                }
            }

            // Advanced toggle
            Text(
                text = if (showAdvanced) "▾ Ẩn tùy chọn nâng cao" else "▸ Tùy chọn nâng cao (Timeout, Detail, JSON, HTTP)",
                color = CinemaAmber,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(vertical = 4.dp)
            )
            if (showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Detail ảnh", color = InkSecondary, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AiDetailLevel.entries.forEach { d ->
                                val active = draft.detailLevel == d
                                Text(
                                    d.label,
                                    color = if (active) Color.Black else InkPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) CinemaAmber else Color.White.copy(alpha = 0.08f))
                                        .clickable { draft = draft.copy(detailLevel = d) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Chế độ JSON", color = InkSecondary, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AiJsonMode.entries.forEach { jm ->
                                val active = draft.jsonMode == jm
                                Text(
                                    jm.label,
                                    color = if (active) Color.Black else InkPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) CinemaAmber else Color.White.copy(alpha = 0.08f))
                                        .clickable { draft = draft.copy(jsonMode = jm) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Text("Timeout: ${draft.timeoutSec}s", color = InkSecondary, fontSize = 11.sp)
                    Slider(
                        value = draft.timeoutSec.toFloat(),
                        onValueChange = { draft = draft.copy(timeoutSec = it.toInt()) },
                        valueRange = 8f..60f,
                        colors = SliderDefaults.colors(thumbColor = CinemaAmber, activeTrackColor = CinemaAmber)
                    )
                    Text("Nén JPEG gửi đi: ${draft.jpegQuality}%", color = InkSecondary, fontSize = 11.sp)
                    Slider(
                        value = draft.jpegQuality.toFloat(),
                        onValueChange = { draft = draft.copy(jpegQuality = it.toInt()) },
                        valueRange = 50f..95f,
                        colors = SliderDefaults.colors(thumbColor = CinemaAmber, activeTrackColor = CinemaAmber)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Cho phép HTTP công khai (không khuyên dùng)", color = InkSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = draft.allowPublicHttpOverride,
                            onCheckedChange = { draft = draft.copy(allowPublicHttpOverride = it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = RecCrimson)
                        )
                    }
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = androidx.compose.foundation.BorderStroke(0.7.dp, CinemaAmber.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = !testInProgress) {
                            onRunVisionTest(draft, apiKeyInput.takeIf { it.isNotBlank() })
                        }
                        .testTag("ai_test_vision_button")
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (testInProgress) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = CinemaAmber)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Test Vision 3 bước", color = CinemaAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaAmber,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            onSaveConfig(draft.copy(baseUrl = normalizedUrl), apiKeyInput.takeIf { it.isNotBlank() })
                            apiKeyInput = ""
                        }
                        .testTag("ai_save_config_button")
                ) {
                    Text(
                        "Lưu cấu hình",
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StepRow(label: String, result: AiTestStepResult) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (result.passed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = if (result.passed) PeakingGreen else RecCrimson,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            val ms = if (result.latencyMs > 0) " (${result.latencyMs}ms)" else ""
            Text("$label$ms", color = InkPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(result.detail, color = InkSecondary, fontSize = 10.sp)
        }
    }
}
