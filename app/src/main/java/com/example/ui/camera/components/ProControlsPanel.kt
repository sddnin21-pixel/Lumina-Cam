package com.example.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CameraCapabilities
import com.example.data.model.ProControlTab
import com.example.data.model.ProSettings
import com.example.data.model.WhiteBalancePreset
import com.example.ui.theme.AmberGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun ProControlsPanel(
    proSettings: ProSettings,
    capabilities: CameraCapabilities,
    activeTab: ProControlTab,
    rawEnabled: Boolean,
    onSelectTab: (ProControlTab) -> Unit,
    onEvChange: (Int) -> Unit,
    onIsoChange: (Int) -> Unit,
    onShutterChange: (Long) -> Unit,
    onFocusChange: (Float) -> Unit,
    onWbChange: (WhiteBalancePreset) -> Unit,
    onToggleRaw: () -> Unit,
    onResetAuto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        // Active RulerDial or White Balance selector
        AnimatedVisibility(
            visible = activeTab != ProControlTab.NONE,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.5.dp, GlassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                when (activeTab) {
                    ProControlTab.EV -> {
                        val range = capabilities.exposureCompRange
                        val low = range?.lower ?: -6
                        val high = range?.upper ?: 6
                        val span = (high - low).coerceAtLeast(1)
                        val fraction = (proSettings.evIndex - low).toFloat() / span.toFloat()
                        val evValue = proSettings.evIndex * (if (capabilities.exposureCompStep > 0f) capabilities.exposureCompStep else 0.33f)
                        RulerDial(
                            label = "EV",
                            valueText = String.format(Locale.US, "%+.1f", evValue),
                            fraction = fraction,
                            onFractionChange = { f ->
                                onEvChange((low + f * span).roundToInt())
                            },
                            tickCount = span * 2,
                            majorTickEvery = 2
                        )
                    }
                    ProControlTab.ISO -> {
                        val low = capabilities.isoRange?.lower ?: 100
                        val high = (capabilities.isoRange?.upper ?: 3200).coerceAtLeast(low + 1)
                        val logLow = kotlin.math.ln(low.toDouble())
                        val logHigh = kotlin.math.ln(high.toDouble())
                        val frac = ((kotlin.math.ln(proSettings.iso.coerceIn(low, high).toDouble()) - logLow) / (logHigh - logLow)).toFloat()
                        RulerDial(
                            label = "ISO",
                            valueText = if (proSettings.isManualIso) proSettings.iso.toString() else "AUTO",
                            fraction = frac.coerceIn(0f, 1f),
                            onFractionChange = { f ->
                                val raw = kotlin.math.exp(logLow + f * (logHigh - logLow)).roundToInt()
                                val stepped = ((raw / 50.0).roundToInt() * 50).coerceIn(low, high)
                                onIsoChange(stepped)
                            }
                        )
                    }
                    ProControlTab.SHUTTER -> {
                        val lowNs = (capabilities.exposureTimeRangeNs?.lower ?: 250_000L).coerceAtLeast(10_000L)
                        val highNs = (capabilities.exposureTimeRangeNs?.upper ?: 1_000_000_000L).coerceAtMost(4_000_000_000L)
                        val logLow = kotlin.math.ln(lowNs.toDouble())
                        val logHigh = kotlin.math.ln(highNs.toDouble())
                        val frac = ((kotlin.math.ln(proSettings.shutterSpeedNs.coerceIn(lowNs, highNs).toDouble()) - logLow) / (logHigh - logLow)).toFloat()
                        RulerDial(
                            label = "S",
                            valueText = if (proSettings.isManualShutter) formatShutterNs(proSettings.shutterSpeedNs) else "AUTO",
                            fraction = frac.coerceIn(0f, 1f),
                            onFractionChange = { f ->
                                val ns = kotlin.math.exp(logLow + f * (logHigh - logLow)).toLong().coerceIn(lowNs, highNs)
                                onShutterChange(ns)
                            }
                        )
                    }
                    ProControlTab.MF -> {
                        val maxDist = capabilities.minFocusDistance.takeIf { it > 0f } ?: 10f
                        val frac = (proSettings.focusDistance / maxDist).coerceIn(0f, 1f)
                        RulerDial(
                            label = "MF",
                            valueText = if (proSettings.isManualFocus) {
                                if (frac < 0.05f) "∞" else String.format(Locale.US, "%.2f", 1f - frac)
                            } else "AF",
                            fraction = frac,
                            onFractionChange = { f ->
                                onFocusChange((f.pow(1.0f) * maxDist).coerceIn(0f, maxDist))
                            }
                        )
                    }
                    ProControlTab.WB -> {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            WhiteBalancePreset.entries.forEach { preset ->
                                val selected = preset == proSettings.whiteBalance
                                Surface(
                                    color = if (selected) AmberGold.copy(alpha = 0.2f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                    border = if (selected) BorderStroke(0.8.dp, AmberGold) else null,
                                    modifier = Modifier.clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onWbChange(preset)
                                    }
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = preset.shortLabel,
                                            style = TelemetryTextStyle.copy(
                                                color = if (selected) AmberGold else TextPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                        Text(
                                            text = stringResource(preset.labelRes),
                                            color = if (selected) AmberGold else TextSecondary,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ProControlTab.NONE -> Unit
                }
            }
        }

        // Pro control pill bar
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(0.5.dp, GlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                val evDisplay = String.format(
                    Locale.US,
                    "%+.1f",
                    proSettings.evIndex * (if (capabilities.exposureCompStep > 0f) capabilities.exposureCompStep else 0.33f)
                )
                ProPill(
                    label = stringResource(R.string.pro_ev),
                    value = evDisplay,
                    isActive = activeTab == ProControlTab.EV || proSettings.evIndex != 0,
                    onClick = { onSelectTab(if (activeTab == ProControlTab.EV) ProControlTab.NONE else ProControlTab.EV) },
                    modifier = Modifier.testTag("pro_ev_pill")
                )
                ProPill(
                    label = stringResource(R.string.pro_iso),
                    value = if (proSettings.isManualIso) proSettings.iso.toString() else "A",
                    isActive = activeTab == ProControlTab.ISO || proSettings.isManualIso,
                    onClick = { onSelectTab(if (activeTab == ProControlTab.ISO) ProControlTab.NONE else ProControlTab.ISO) },
                    modifier = Modifier.testTag("pro_iso_pill")
                )
                ProPill(
                    label = stringResource(R.string.pro_shutter),
                    value = if (proSettings.isManualShutter) formatShutterNs(proSettings.shutterSpeedNs) else "A",
                    isActive = activeTab == ProControlTab.SHUTTER || proSettings.isManualShutter,
                    onClick = { onSelectTab(if (activeTab == ProControlTab.SHUTTER) ProControlTab.NONE else ProControlTab.SHUTTER) },
                    modifier = Modifier.testTag("pro_shutter_pill")
                )
                ProPill(
                    label = stringResource(R.string.pro_wb),
                    value = proSettings.whiteBalance.shortLabel,
                    isActive = activeTab == ProControlTab.WB || proSettings.whiteBalance != WhiteBalancePreset.AUTO,
                    onClick = { onSelectTab(if (activeTab == ProControlTab.WB) ProControlTab.NONE else ProControlTab.WB) },
                    modifier = Modifier.testTag("pro_wb_pill")
                )
                if (capabilities.minFocusDistance > 0f) {
                    ProPill(
                        label = stringResource(R.string.pro_mf),
                        value = if (proSettings.isManualFocus) "MAN" else "AF",
                        isActive = activeTab == ProControlTab.MF || proSettings.isManualFocus,
                        onClick = { onSelectTab(if (activeTab == ProControlTab.MF) ProControlTab.NONE else ProControlTab.MF) },
                        modifier = Modifier.testTag("pro_mf_pill")
                    )
                }
                if (capabilities.supportsRaw) {
                    ProPill(
                        label = stringResource(R.string.pro_raw),
                        value = if (rawEnabled) "ON" else "OFF",
                        isActive = rawEnabled,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleRaw()
                        },
                        modifier = Modifier.testTag("pro_raw_pill")
                    )
                }
                ProPill(
                    label = stringResource(R.string.pro_auto),
                    value = "RST",
                    isActive = proSettings.isFullyAuto,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onResetAuto()
                    },
                    modifier = Modifier.testTag("pro_auto_pill")
                )
            }
        }
    }
}

@Composable
private fun ProPill(
    label: String,
    value: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isActive) AmberGold else TextSecondary,
            letterSpacing = 0.6.sp
        )
        Text(
            text = value,
            style = TelemetryTextStyle.copy(
                fontSize = 11.sp,
                color = if (isActive) AmberGold else TextPrimary,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

private fun formatShutterNs(ns: Long): String {
    val sec = ns / 1_000_000_000.0
    return if (sec >= 0.4) {
        String.format(Locale.US, "%.1fs", sec)
    } else {
        val denom = (1.0 / sec).roundToInt().coerceAtLeast(1)
        "1/$denom"
    }
}
