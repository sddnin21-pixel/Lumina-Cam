package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.HdrMode
import com.example.data.model.WhiteBalancePreset
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.LeicaRed
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary

@Composable
fun GCamFloatingControls(
    hdrMode: HdrMode,
    whiteBalance: WhiteBalancePreset,
    activeProfileShort: String,
    watermarkEnabled: Boolean,
    onCycleHdr: () -> Unit,
    onCycleAwb: () -> Unit,
    onOpenConfig: () -> Unit,
    onToggleWatermark: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = GlassSurface.copy(alpha = 0.86f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.6.dp, GlassBorder),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            FloatingTogglePill(
                label = if (hdrMode == HdrMode.HDR_PLUS) stringResource(R.string.gcam_hdr_label) else hdrMode.label,
                sublabel = "${hdrMode.frameCount}F",
                active = hdrMode != HdrMode.ZSL,
                accent = CinemaAmber,
                onClick = onCycleHdr,
                modifier = Modifier.testTag("gcam_hdr_toggle")
            )
            CapsuleDivider()
            FloatingTogglePill(
                label = "AWB",
                sublabel = whiteBalance.shortLabel,
                active = whiteBalance != WhiteBalancePreset.AUTO,
                accent = CinemaAmber,
                onClick = onCycleAwb,
                modifier = Modifier.testTag("gcam_awb_toggle")
            )
            CapsuleDivider()
            FloatingTogglePill(
                label = "CFG",
                sublabel = activeProfileShort,
                active = true,
                accent = Color.White,
                onClick = onOpenConfig,
                modifier = Modifier.testTag("gcam_config_toggle")
            )
            CapsuleDivider()
            FloatingTogglePill(
                label = "LEICA",
                sublabel = if (watermarkEnabled) "ON" else "OFF",
                active = watermarkEnabled,
                accent = LeicaRed,
                onClick = onToggleWatermark,
                modifier = Modifier.testTag("gcam_leica_frame_toggle")
            )
        }
    }
}

@Composable
private fun CapsuleDivider() {
    Box(
        modifier = Modifier
            .width(0.6.dp)
            .height(20.dp)
            .background(GlassBorder)
    )
}

@Composable
private fun FloatingTogglePill(
    label: String,
    sublabel: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) accent.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = TelemetryTextStyle.copy(
                    color = if (active) accent else TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = sublabel,
                style = TelemetryTextStyle.copy(
                    color = TextPrimary.copy(alpha = 0.85f),
                    fontSize = 8.sp
                ),
                maxLines = 1
            )
        }
    }
}
