package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera.AppCrashLogger
import com.example.data.model.AiConnectionState
import com.example.data.model.CameraUiState
import com.example.data.model.MainTab
import com.example.data.model.VideoCodecOption
import com.example.data.model.WatermarkFrameMode
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PeakingGreen
import com.example.ui.theme.PureBlack
import com.example.ui.theme.RecCrimson
import java.util.Locale

/**
 * Dark Luxury "Của tôi / Settings" tab featuring 5 clean groups:
 * 1. AI cá nhân BYOK
 * 2. Ống kính & RAW (Mirrorless, Hi-Res, Live Photo)
 * 3. Video & Cinema Rig (Codec, VU Meter, Zebra/Peaking)
 * 4. Preset / Recipes / LUTs & Cache Cleanup
 * 5. Giao diện, Quyền riêng tư & Thông tin phiên bản
 */
@Composable
fun SettingsScreen(
    state: CameraUiState,
    onSelectTab: (MainTab) -> Unit,
    onToggleAiEnabled: (Boolean) -> Unit,
    onOpenAiConfig: () -> Unit,
    onToggleMirrorless: (Boolean) -> Unit,
    onToggleHiRes: (Boolean) -> Unit,
    onToggleRaw: (Boolean) -> Unit,
    onToggleLivePhoto: (Boolean) -> Unit,
    onToggleQrScan: (Boolean) -> Unit,
    onToggleQrAutoZoom: (Boolean) -> Unit = {},
    onSelectCodec: (VideoCodecOption) -> Unit,
    onToggleVuMeter: (Boolean) -> Unit,
    onToggleShutterSound: (Boolean) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onToggleMirrorSelfie: (Boolean) -> Unit,
    onSelectFrameMode: (WatermarkFrameMode) -> Unit,
    onOpenConfigs: () -> Unit,
    onOpenLuts: () -> Unit,
    onOpenSooc: () -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {}
) {
    val context = LocalContext.current
    var showLogDialog by remember { mutableStateOf(false) }
    var logContent by remember { mutableStateOf("") }
    var logSizeBytes by remember { mutableStateOf(AppCrashLogger.getLogSizeBytes(context)) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Lumina Cam",
                    color = InkPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Cài đặt chuyên nghiệp & AI cá nhân",
                    color = InkSecondary,
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .border(0.6.dp, CinemaAmber.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .background(CinemaAmber.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = state.capabilities.rawBitDepthBadge,
                    color = CinemaAmber,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Group 1: AI cá nhân BYOK
            SettingsGroup(title = "TRỢ LÝ AI CÁ NHÂN (BYOK)", icon = Icons.Outlined.AutoAwesome) {
                val aiCfg = state.aiConfig
                val statusColor = when (aiCfg.connectionState) {
                    AiConnectionState.CONNECTED -> PeakingGreen
                    AiConnectionState.SLOW -> CinemaAmber
                    AiConnectionState.ERROR -> RecCrimson
                    AiConnectionState.OFFLINE -> InkSecondary
                }
                val statusLabel = when (aiCfg.connectionState) {
                    AiConnectionState.CONNECTED -> "Sẵn sàng"
                    AiConnectionState.SLOW -> "Phản hồi chậm"
                    AiConnectionState.ERROR -> "Lỗi kết nối"
                    AiConnectionState.OFFLINE -> if (state.hasApiKey) "Chưa kiểm tra" else "Chưa cấu hình"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAiConfig() }
                        .padding(vertical = 8.dp)
                        .testTag("settings_ai_config_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = aiCfg.providerName,
                                color = InkPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = statusLabel,
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (aiCfg.modelId.isNotBlank()) {
                                "${aiCfg.modelId} · Key ${if (state.hasApiKey) state.apiKeyMasked else "trống"}"
                            } else "Chạm để nhập Endpoint, API Key & kiểm tra Vision 3 bước",
                            color = InkSecondary,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Cấu hình AI",
                        tint = InkSecondary
                    )
                }

                DividerLine()
                SettingsToggleRow(
                    title = "Bật AI gợi ý bố cục & nhận xét ảnh",
                    subtitle = "Tắt để dùng phân tích offline nội bộ",
                    checked = aiCfg.onlineEnabled,
                    onCheckedChange = onToggleAiEnabled
                )
            }

            // Group 2: Ống kính & RAW
            SettingsGroup(title = "ỐNG KÍNH & CẢM BIẾN RAW", icon = Icons.Outlined.CameraAlt) {
                SettingsToggleRow(
                    title = "Chế độ Mirrorless (Bypass làm nét gắt)",
                    subtitle = if (state.capabilities.supportsEdgeOff) "Phần cứng hỗ trợ EDGE_MODE_OFF" else "Áp dụng mức lọc tối ưu phần mềm",
                    checked = state.settings.enableMirrorless,
                    onCheckedChange = onToggleMirrorless
                )
                DividerLine()
                SettingsToggleRow(
                    title = "Ưu tiên chụp Bayer RAW (DNG)",
                    subtitle = if (state.capabilities.supportsRaw) "Hỗ trợ ${state.capabilities.rawBitDepthBadge}" else "Cảm biến không mở RAW — dùng YUV Clean",
                    checked = state.settings.enableRaw,
                    enabled = state.capabilities.supportsRaw,
                    onCheckedChange = onToggleRaw
                )
                DividerLine()
                SettingsToggleRow(
                    title = "Hi-Res (≥12MP / Chi tiết cao)",
                    subtitle = if (state.capabilities.supportsHiRes) "Tự kiểm tra an toàn RAM trước khi chụp" else "Thiết bị giới hạn RAM / cảm biến",
                    checked = state.settings.enableHiRes,
                    enabled = state.capabilities.supportsHiRes,
                    onCheckedChange = onToggleHiRes
                )
                DividerLine()
                SettingsToggleRow(
                    title = "Motion Photo (Live Photo)",
                    subtitle = "Nhúng video ngắn vào ảnh JPEG chuẩn _MP.jpg (có nút xuất MP4 trong Thư viện)",
                    checked = state.settings.enableLivePhoto,
                    onCheckedChange = onToggleLivePhoto
                )
                DividerLine()
                SettingsToggleRow(
                    title = androidx.compose.ui.res.stringResource(com.example.R.string.settings_qr_scan),
                    subtitle = androidx.compose.ui.res.stringResource(com.example.R.string.settings_qr_scan_desc),
                    checked = state.settings.enableQrScan,
                    onCheckedChange = onToggleQrScan
                )
                DividerLine()
                SettingsToggleRow(
                    title = "Tự động thu phóng mã QR",
                    subtitle = "Zoom nhẹ lại gần khi mã QR quá nhỏ hoặc ở xa",
                    checked = state.settings.enableQrAutoZoom,
                    enabled = state.settings.enableQrScan,
                    onCheckedChange = onToggleQrAutoZoom
                )
            }

            // Group 3: Video & Cinema Rig
            SettingsGroup(title = "VIDEO & CINEMA RIG", icon = Icons.Outlined.Videocam) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Codec ghi hình ưu tiên", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("H.264 tương thích rộng · HEVC dung lượng nhẹ", color = InkSecondary, fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoCodecOption.entries.forEach { codec ->
                            val active = state.settings.videoCodec == codec
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(0.6.dp, if (active) CinemaAmber else GlassBorder, RoundedCornerShape(8.dp))
                                    .background(if (active) CinemaAmber else Color.Transparent)
                                    .clickable { onSelectCodec(codec) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    codec.label,
                                    color = if (active) Color.Black else InkSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                DividerLine()
                SettingsToggleRow(
                    title = "Thanh đo âm lượng VU Meter",
                    subtitle = "Hiển thị cường độ micro L/R khi quay",
                    checked = state.settings.showVuMeter,
                    onCheckedChange = onToggleVuMeter
                )
            }

            // Group 4: Preset / Recipes / LUTs & Cache
            SettingsGroup(title = "MÀU SẮC, PRESET & BỘ NHỚ ĐỆM", icon = Icons.Outlined.Palette) {
                SettingsActionRow(
                    title = "GCam Config JSON (10 preset có sẵn)",
                    subtitle = "Đang dùng: ${state.settings.activeProfileId}",
                    onClick = onOpenConfigs
                )
                DividerLine()
                SettingsActionRow(
                    title = "Thư viện Cinema 3D LUT (.cube)",
                    subtitle = "${state.customLuts.size} LUT nhập ngoài · 8 LUT gốc",
                    onClick = onOpenLuts
                )
                DividerLine()
                SettingsActionRow(
                    title = "Công thức SOOC & 8 kênh HSL",
                    subtitle = "${state.customSoocRecipes.size} công thức tự lưu",
                    onClick = onOpenSooc
                )
                DividerLine()
                val cacheMb = state.cacheSizeBytes / (1024.0 * 1024.0)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClearCache() }
                        .padding(vertical = 10.dp)
                        .testTag("settings_clear_cache_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Xóa bộ nhớ đệm Refocus & ảnh tạm", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                String.format(Locale.US, "Đang chiếm %.2f MB (không xóa ảnh thư viện)", cacheMb),
                                color = InkSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Text("Dọn ngay", color = CinemaAmber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Group 5: Interface & Privacy
            SettingsGroup(title = "GIAO DIỆN & BẢO MẬT", icon = Icons.Outlined.Tune) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text("Khung ảnh Watermark mặc định", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatermarkFrameMode.entries.forEach { mode ->
                            val active = state.settings.watermarkFrameMode == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(0.6.dp, if (active) CinemaAmber else GlassBorder, RoundedCornerShape(8.dp))
                                    .background(if (active) CinemaAmber.copy(alpha = 0.2f) else Color.Transparent)
                                    .clickable { onSelectFrameMode(mode) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    mode.label,
                                    color = if (active) CinemaAmber else InkSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                DividerLine()
                SettingsToggleRow(
                    title = "Âm thanh màn trập",
                    subtitle = "Phát tiếng tách nhẹ khi chụp ảnh",
                    checked = state.settings.shutterSound,
                    onCheckedChange = onToggleShutterSound
                )
                DividerLine()
                SettingsToggleRow(
                    title = "Rung phản hồi (Haptic)",
                    subtitle = "Rung nhẹ khi xoay thước & bấm màn trập",
                    checked = state.settings.hapticEnabled,
                    onCheckedChange = onToggleHaptic
                )
                DividerLine()
                SettingsToggleRow(
                    title = "Lật ảnh camera trước",
                    subtitle = "Giữ ảnh selfie đúng hướng nhìn gương",
                    checked = state.settings.mirrorSelfie,
                    onCheckedChange = onToggleMirrorSelfie
                )
                DividerLine()
                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = PeakingGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "API Key AI được mã hóa AES/GCM trong Android Keystore và loại trừ khỏi Cloud Backup. Ảnh không bao giờ tự gửi lên máy chủ nếu bạn không kích hoạt tính năng AI.",
                        color = InkSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            // Group 6: Sao lưu & Nhật ký lỗi (Tier 4)
            SettingsGroup(title = "SAO LƯU & CHẨN ĐOÁN", icon = Icons.Outlined.SaveAlt) {
                SettingsActionRow(
                    title = "Sao lưu toàn bộ cài đặt (JSON)",
                    subtitle = "Gồm cấu hình, Profile, SOOC & Rig presets (không xuất API Key AI)",
                    onClick = onExportBackup
                )
                DividerLine()
                SettingsActionRow(
                    title = "Khôi phục cài đặt từ file sao lưu",
                    subtitle = "Ghi đè cài đặt hiện tại và nạp lại preset tùy chỉnh",
                    onClick = onImportBackup
                )
                DividerLine()
                val logKb = logSizeBytes / 1024.0
                SettingsActionRow(
                    title = "Nhật ký lỗi (Crash / Error Log)",
                    subtitle = String.format(Locale.US, "Đang lưu %.1f KB trên máy — chạm để xem hoặc gửi", logKb),
                    onClick = {
                        logContent = AppCrashLogger.readLogs(context)
                        logSizeBytes = AppCrashLogger.getLogSizeBytes(context)
                        showLogDialog = true
                    }
                )
            }

            Spacer(Modifier.height(10.dp))
        }

        // Bottom pill navigation mirroring CameraScreen
        MainTabPillBar(
            activeTab = MainTab.SETTINGS,
            onSelectTab = onSelectTab,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 12.dp)
        )
    }

    if (showLogDialog) {
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            containerColor = CarbonMatte,
            titleContentColor = InkPrimary,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.BugReport, contentDescription = null, tint = CinemaAmber)
                    Text("Nhật ký lỗi Lumina Cam", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PureBlack)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = logContent,
                        color = InkSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 14.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        runCatching {
                            val share = android.content.Intent.createChooser(
                                AppCrashLogger.buildShareIntent(context),
                                "Gửi nhật ký lỗi Lumina Cam"
                            )
                            context.startActivity(share)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = PureBlack)
                ) {
                    Text("Gửi log")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            AppCrashLogger.clearLogs(context)
                            logContent = AppCrashLogger.readLogs(context)
                            logSizeBytes = AppCrashLogger.getLogSizeBytes(context)
                        }
                    ) {
                        Text("Xóa", color = RecCrimson)
                    }
                    TextButton(onClick = { showLogDialog = false }) {
                        Text("Đóng", color = InkSecondary)
                    }
                }
            }
        )
    }
}

@Composable
fun MainTabPillBar(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = CarbonMatte,
        border = androidx.compose.foundation.BorderStroke(0.7.dp, GlassBorder)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) CinemaAmber else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("main_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) Color.Black else InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CarbonMatte,
        border = androidx.compose.foundation.BorderStroke(0.6.dp, GlassBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    color = CinemaAmber,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = if (enabled) InkPrimary else InkSecondary.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = InkSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = CinemaAmber,
                uncheckedThumbColor = InkSecondary,
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = InkSecondary, fontSize = 11.sp)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = InkSecondary)
    }
}

@Composable
private fun DividerLine() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(GlassBorder)
    )
}
