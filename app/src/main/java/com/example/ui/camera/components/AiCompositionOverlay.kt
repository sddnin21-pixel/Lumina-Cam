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

/**
 * Live-only Doka-style AI Framing overlay rendered strictly above the viewfinder
 * (never baked into saved captures). Covers all 4 stages:
 * 1. ANALYZING — subtle particle sweep
 * 2. GUIDING — dashed guide line + Target Ring + star reticle
 * 3. LOCKED_ZOOM — rainbow rounded zoom-lock frame + "Tiếp tục phóng to"
 * 4. SUGGESTION — bottom banner with suggested SOOC preset + Undo
 */
@Composable
fun AiCompositionOverlay(
    state: AiFramingState,
    deviceRotationDeg: Int = 0,
    onContinueZoom: () -> Unit,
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
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = minOf(size.width, size.height) * 0.24f
                    for (i in 0 until 20) {
                        val angle = phase + i * 0.314f
                        val r = baseR * (0.72f + 0.35f * sin(phase * 1.5f + i))
                        val px = cx + cos(angle) * r
                        val py = cy + sin(angle) * r
                        drawCircle(
                            color = CinemaAmber.copy(alpha = 0.28f + 0.45f * (i % 3) / 2f),
                            radius = 3.dp.toPx(),
                            center = Offset(px, py)
                        )
                    }
                }
                AiHintPill(
                    text = "AI đang đọc bố cục...",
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
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp)
                        .rotate(uiRotation)
                        .clickable { onContinueZoom() }
                        .testTag("ai_continue_zoom_button"),
                    shape = RoundedCornerShape(999.dp),
                    color = CinemaAmber
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        val zoomVal = state.advice?.suggestedZoom ?: 2f
                        Text(
                            text = "Tiếp tục phóng to %.1f×".format(zoomVal),
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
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
