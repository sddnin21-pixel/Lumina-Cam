package com.example.ui.camera.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import kotlin.math.atan2
import kotlin.math.hypot
import com.example.data.model.AiFramingStage
import com.example.data.model.AiFramingState
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PeakingGreen
import kotlin.math.cos
import kotlin.math.sin

import androidx.compose.material3.minimumInteractiveComponentSize

/**
 * Live-only Doka-style AI Framing overlay rendered strictly above the viewfinder
 * (never baked into saved captures). Covers all 4 stages:
 * 1. ANALYZING — glowing vertical laser scanline + breathing corner brackets + radar pulse
 * 2. GUIDING — dashed guide line + Target Ring + star reticle
 * 3. LOCKED_ZOOM — rainbow rounded zoom-lock frame + auto-zoom badge / reset 1×
 * 4. SUGGESTION — bottom banner with suggested SOOC preset + Undo
 */
@Composable
fun AiCompositionOverlay(
    state: AiFramingState,
    deviceRotationDeg: Int = 0,
    onContinueZoom: () -> Unit,
    onResetZoom: () -> Unit = {},
    onApplySuggestedPreset: (String) -> Unit,
    onUndoPreset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.stage == AiFramingStage.OFF) return

    val uiRotation by animateFloatAsState(
        targetValue = -deviceRotationDeg.toFloat(),
        animationSpec = tween(260),
        label = "ai_ui_rot"
    )
    val infinite = rememberInfiniteTransition(label = "ai_framing_anim")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Box(modifier = modifier.fillMaxSize()) {
        when (state.stage) {
            AiFramingStage.ANALYZING -> {
                val scanProgress by infinite.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1250, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "ai_scan_sweep"
                )
                val radarPulse by infinite.animateFloat(
                    initialValue = 0.2f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1100, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "ai_radar_pulse"
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cx = w / 2f
                    val cy = h / 2f
                    val padX = w * 0.12f
                    val padY = h * 0.14f
                    val bracketLen = 28.dp.toPx()
                    val strokeW = 2.6.dp.toPx()
                    val breath = sin(phase * 2f) * 6.dp.toPx()

                    // Soft vertical glowing laser scan band
                    val sweepY = padY + (h - padY * 2f) * scanProgress
                    val bandH = 64.dp.toPx()
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                CinemaAmber.copy(alpha = 0.22f),
                                CinemaAmber.copy(alpha = 0.42f),
                                Color.Transparent
                            ),
                            startY = sweepY - bandH / 2f,
                            endY = sweepY + bandH / 2f
                        ),
                        topLeft = Offset(padX, (sweepY - bandH / 2f).coerceAtLeast(0f)),
                        size = Size(w - padX * 2f, bandH)
                    )
                    drawLine(
                        color = CinemaAmber.copy(alpha = 0.95f),
                        start = Offset(padX, sweepY),
                        end = Offset(w - padX, sweepY),
                        strokeWidth = 2.2.dp.toPx()
                    )

                    // Breathing corner viewfinder brackets
                    val l = padX - breath * 0.4f
                    val r = w - padX + breath * 0.4f
                    val t = padY - breath * 0.4f
                    val b = h - padY + breath * 0.4f
                    val bracketColor = CinemaAmber.copy(alpha = 0.9f)
                    drawLine(bracketColor, Offset(l, t), Offset(l + bracketLen, t), strokeW)
                    drawLine(bracketColor, Offset(l, t), Offset(l, t + bracketLen), strokeW)
                    drawLine(bracketColor, Offset(r, t), Offset(r - bracketLen, t), strokeW)
                    drawLine(bracketColor, Offset(r, t), Offset(r, t + bracketLen), strokeW)
                    drawLine(bracketColor, Offset(l, b), Offset(l + bracketLen, b), strokeW)
                    drawLine(bracketColor, Offset(l, b), Offset(l, b - bracketLen), strokeW)
                    drawLine(bracketColor, Offset(r, b), Offset(r - bracketLen, b), strokeW)
                    drawLine(bracketColor, Offset(r, b), Offset(r, b - bracketLen), strokeW)

                    // Expanding radar ring + subtle orbiting points
                    val maxR = minOf(w, h) * 0.28f
                    drawCircle(
                        color = CinemaAmber.copy(alpha = (1f - radarPulse) * 0.55f),
                        radius = maxR * radarPulse,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    val baseR = minOf(w, h) * 0.19f
                    for (i in 0 until 12) {
                        val angle = phase + i * 0.5236f
                        val rp = baseR * (0.85f + 0.2f * sin(phase * 1.6f + i))
                        drawCircle(
                            color = CinemaAmber.copy(alpha = 0.35f + 0.45f * (i % 2)),
                            radius = 2.6.dp.toPx(),
                            center = Offset(cx + cos(angle) * rp, cy + sin(angle) * rp)
                        )
                    }
                }
                AiHintPill(
                    text = "AI đang quét & căn khung...",
                    sourceLabel = null,
                    onDismiss = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                        .rotate(uiRotation)
                )
            }

            AiFramingStage.GUIDING -> {
                val aligned = state.isAligned
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val sx = state.subjectX.coerceIn(0.05f, 0.95f) * size.width
                    val sy = state.subjectY.coerceIn(0.05f, 0.95f) * size.height
                    val tx = state.targetX.coerceIn(0.08f, 0.92f) * size.width
                    val ty = state.targetY.coerceIn(0.08f, 0.92f) * size.height
                    val ringColor = if (aligned) PeakingGreen else CinemaAmber
                    val dist = hypot(tx - sx, ty - sy)

                    // Dashed vector + arrowhead from subject dot to rule-of-thirds target ring
                    if (dist > 14.dp.toPx()) {
                        drawLine(
                            color = ringColor.copy(alpha = 0.85f),
                            start = Offset(sx, sy),
                            end = Offset(tx, ty),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), phase * 12f)
                        )
                        val angle = atan2((ty - sy).toDouble(), (tx - sx).toDouble())
                        val headLen = 10.dp.toPx()
                        val endX = (tx - cos(angle) * 22.dp.toPx()).toFloat()
                        val endY = (ty - sin(angle) * 22.dp.toPx()).toFloat()
                        val arrowPath = Path().apply {
                            moveTo(endX, endY)
                            lineTo(
                                (endX - headLen * cos(angle - 0.5)).toFloat(),
                                (endY - headLen * sin(angle - 0.5)).toFloat()
                            )
                            moveTo(endX, endY)
                            lineTo(
                                (endX - headLen * cos(angle + 0.5)).toFloat(),
                                (endY - headLen * sin(angle + 0.5)).toFloat()
                            )
                        }
                        drawPath(arrowPath, color = ringColor, style = Stroke(width = 2.dp.toPx()))
                    }

                    // Subject dot (current subject centroid)
                    drawCircle(
                        color = Color.White,
                        radius = 6.dp.toPx(),
                        center = Offset(sx, sy)
                    )
                    drawCircle(
                        color = ringColor,
                        radius = 10.dp.toPx(),
                        center = Offset(sx, sy),
                        style = Stroke(width = 1.6.dp.toPx())
                    )

                    // Target Ring (rule-of-thirds destination)
                    drawCircle(
                        color = ringColor,
                        radius = 22.dp.toPx(),
                        center = Offset(tx, ty),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = ringColor.copy(alpha = 0.2f),
                        radius = 16.dp.toPx(),
                        center = Offset(tx, ty)
                    )
                }
                val sourceTag = if (state.advice?.fromOnlineAi == true) "AI Online" else "Offline"
                AiHintPill(
                    text = if (aligned) "Đã khớp bố cục — giữ yên!" else (state.advice?.tip ?: "Căn chủ thể vào vòng mục tiêu"),
                    sourceLabel = sourceTag,
                    accent = if (aligned) PeakingGreen else CinemaAmber,
                    onDismiss = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                        .rotate(uiRotation)
                )
            }

            AiFramingStage.LOCKED_ZOOM -> {
                val rainbowBrush = Brush.sweepGradient(
                    listOf(
                        Color(0xFFFF9F0A),
                        Color(0xFFFF453A),
                        Color(0xFFBF5AF2),
                        Color(0xFF0A84FF),
                        Color(0xFF30D158),
                        Color(0xFFFF9F0A)
                    )
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width * 0.68f
                    val h = size.height * 0.56f
                    drawRoundRect(
                        brush = rainbowBrush,
                        topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 58.dp)
                        .rotate(uiRotation)
                ) {
                    val zoomVal = state.advice?.suggestedZoom ?: 2f
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { if (state.autoZoomApplied) onDismiss() else onContinueZoom() }
                            .testTag("ai_continue_zoom_button"),
                        shape = RoundedCornerShape(999.dp),
                        color = CinemaAmber
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.autoZoomApplied) {
                                    "Đã tự phóng to %.1f×".format(zoomVal)
                                } else {
                                    "Phóng to %.1f×".format(zoomVal)
                                },
                                color = Color.Black,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (state.autoZoomApplied) {
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onResetZoom() }
                                .testTag("ai_reset_zoom_button"),
                            shape = RoundedCornerShape(999.dp),
                            color = GlassSurface,
                            border = androidx.compose.foundation.BorderStroke(0.7.dp, GlassBorder)
                        ) {
                            Text(
                                text = "Về 1×",
                                color = InkPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            AiFramingStage.SUGGESTION -> {
                val advice = state.advice ?: return
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .rotate(uiRotation),
                    shape = RoundedCornerShape(16.dp),
                    color = GlassSurface,
                    border = androidx.compose.foundation.BorderStroke(0.8.dp, CinemaAmber.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = CinemaAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = advice.sceneLabel,
                                    color = InkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (advice.fromOnlineAi) "· AI Online" else "· Offline",
                                    color = CinemaAmber,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Đóng gợi ý",
                                tint = InkSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { onDismiss() }
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = advice.tip,
                            color = InkSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CinemaAmber)
                                    .clickable { onApplySuggestedPreset(advice.recommendedSoocId) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                    .testTag("ai_apply_preset_button")
                            ) {
                                Text(
                                    text = "Áp dụng ${advice.recommendedSoocId.uppercase()}",
                                    color = Color.Black,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (state.previousSoocId != null) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(0.6.dp, GlassBorder, RoundedCornerShape(10.dp))
                                        .clickable { onUndoPreset() }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                        .testTag("ai_undo_preset_button"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.Undo,
                                        contentDescription = "Hoàn tác",
                                        tint = InkPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Hoàn tác", color = InkPrimary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            AiFramingStage.OFF -> Unit
        }
    }
}

@Composable
private fun AiHintPill(
    text: String,
    sourceLabel: String? = null,
    accent: Color = CinemaAmber,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.padding(horizontal = 16.dp),
        shape = RoundedCornerShape(999.dp),
        color = GlassSurface,
        border = androidx.compose.foundation.BorderStroke(0.8.dp, accent.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (sourceLabel != null) "[$sourceLabel] $text" else text,
                color = InkPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Thoát bố cục",
                tint = InkSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onDismiss() }
            )
        }
    }
}
