package com.example.ui.camera.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Flagship Leica/Xiaomi/Vivo-inspired rotary focal-length zoom dial.
 * - Collapsed: sleek focal-length pills (16mm / 23mm / 48mm / 75mm / 120mm) supporting tap to
 *   smooth-zoom, continuous horizontal swipe to expand & scrub the curved wheel, and long-press toggle.
 * - Expanded: curved arc ruler wheel with dense radial tick marks, focal callouts,
 *   logarithmic drag sensitivity, and tactile CLOCK_TICK haptics per detent.
 */
@Composable
fun RotaryZoomControl(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    presets: List<Float>,
    expanded: Boolean,
    hapticEnabled: Boolean,
    iconRotationDeg: Float,
    onSelectPreset: (Float) -> Unit,
    onZoomChange: (Float) -> Unit,
    onToggleExpanded: () -> Unit,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val safeMin = minZoom.coerceAtLeast(0.1f)
    val safeMax = maxZoom.coerceAtLeast(safeMin + 0.2f)
    val clampedZoom = zoomRatio.coerceIn(safeMin, safeMax)
    val eqMm = (clampedZoom * 23f).roundToInt()

    val latestMin by rememberUpdatedState(safeMin)
    val latestMax by rememberUpdatedState(safeMax)
    val latestZoom by rememberUpdatedState(clampedZoom)
    val latestExpanded by rememberUpdatedState(expanded)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    val latestOnToggleExpanded by rememberUpdatedState(onToggleExpanded)
    var pillDragFrac by remember { mutableFloatStateOf(0f) }
    var lastPillTickBucket by remember { mutableIntStateOf(0) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            RotaryArcZoomWheel(
                zoomRatio = clampedZoom,
                minZoom = safeMin,
                maxZoom = safeMax,
                presets = presets,
                hapticEnabled = hapticEnabled,
                onZoomChange = onZoomChange,
                onClose = onToggleExpanded,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (leadingContent != null || trailingContent != null) 10.dp else 0.dp, vertical = 1.dp)
        ) {
            leadingContent?.invoke()

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                // Focal-length preset pill row (stays mounted while expanded and uses requireUnconsumed=false
                // so horizontal drags starting directly on any preset pill smoothly expand & scrub the wheel)
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.6.dp, if (expanded) CinemaAmber.copy(alpha = 0.7f) else GlassBorder),
                    modifier = Modifier
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                    change.consume()
                                    val logMin = ln(latestMin.toDouble())
                                    val logMax = ln(latestMax.toDouble())
                                    val startFrac = ((ln(latestZoom.toDouble()) - logMin) / (logMax - logMin))
                                        .toFloat()
                                        .coerceIn(0f, 1f)
                                    val sensitivity = (size.width.toFloat() * 1.1f).coerceAtLeast(240f)
                                    pillDragFrac = (startFrac - over / sensitivity).coerceIn(0f, 1f)
                                    lastPillTickBucket = (pillDragFrac * 40f).roundToInt()
                                    if (!latestExpanded) latestOnToggleExpanded()
                                    val nextZoom = exp(logMin + pillDragFrac * (logMax - logMin)).toFloat()
                                    latestOnZoomChange(nextZoom.coerceIn(latestMin, latestMax))
                                }
                                if (drag != null) {
                                    horizontalDrag(drag.id) { change ->
                                        val dx = change.positionChange().x
                                        change.consume()
                                        val logMin = ln(latestMin.toDouble())
                                        val logMax = ln(latestMax.toDouble())
                                        val sensitivity = (size.width.toFloat() * 1.1f).coerceAtLeast(240f)
                                        pillDragFrac = (pillDragFrac - dx / sensitivity).coerceIn(0f, 1f)
                                        val bucket = (pillDragFrac * 40f).roundToInt()
                                        if (bucket != lastPillTickBucket && latestHaptic) {
                                            lastPillTickBucket = bucket
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                        val nextZoom = exp(logMin + pillDragFrac * (logMax - logMin)).toFloat()
                                        latestOnZoomChange(nextZoom.coerceIn(latestMin, latestMax))
                                    }
                                }
                            }
                        }
                        .testTag("rotary_zoom_pill_bar")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        presets.forEach { preset ->
                            val isActive = abs(clampedZoom - preset) < 0.22f
                            val label = if (isActive && abs(clampedZoom - preset) > 0.08f) {
                                "${eqMm}mm"
                            } else {
                                mapZoomToFocalMm(preset)
                            }
                            val scale by animateFloatAsState(
                                targetValue = if (isActive) 1.04f else 0.96f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "zoom_pill_scale"
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(34.dp)
                                    .widthIn(min = 42.dp)
                                    .clip(CircleShape)
                                    .background(if (isActive) AmberGold.copy(alpha = 0.24f) else Color.Transparent)
                                    .pointerInput(preset, isActive) {
                                        detectTapGestures(
                                            onTap = {
                                                if (isActive) {
                                                    latestOnToggleExpanded()
                                                } else {
                                                    onSelectPreset(preset)
                                                }
                                            },
                                            onLongPress = { latestOnToggleExpanded() }
                                        )
                                    }
                                    .padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = TelemetryTextStyle.copy(
                                        fontSize = (10f * scale).sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isActive) AmberGold else TextPrimary
                                    ),
                                    modifier = Modifier.rotate(iconRotationDeg)
                                )
                            }
                        }
                    }
                }
            }

            trailingContent?.invoke()
        }
    }
}

@Composable
private fun RotaryArcZoomWheel(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    presets: List<Float>,
    hapticEnabled: Boolean,
    onZoomChange: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val logMin = remember(minZoom) { ln(minZoom.toDouble()) }
    val logMax = remember(maxZoom) { ln(maxZoom.toDouble()) }
    val currentFrac = ((ln(zoomRatio.toDouble()) - logMin) / (logMax - logMin)).toFloat().coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(currentFrac) }
    var lastTickBucket by remember { mutableIntStateOf((currentFrac * 40f).roundToInt()) }

    val latestLogMin by rememberUpdatedState(logMin)
    val latestLogMax by rememberUpdatedState(logMax)
    val latestMin by rememberUpdatedState(minZoom)
    val latestMax by rememberUpdatedState(maxZoom)
    val latestCurrentFrac by rememberUpdatedState(currentFrac)
    val latestHaptic by rememberUpdatedState(hapticEnabled)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)

    val displayFrac = if (isDragging) dragFrac else currentFrac
    val displayZoom = if (isDragging) {
        exp(logMin + dragFrac * (logMax - logMin)).toFloat().coerceIn(minZoom, maxZoom)
    } else zoomRatio

    val eqMm = (displayZoom * 23f).roundToInt()
    val zoomLabel = String.format(Locale.US, "%.1f×", displayZoom)

    Surface(
        color = GlassSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(0.6.dp, GlassBorder),
        modifier = modifier.testTag("rotary_zoom_arc_wheel")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = "${eqMm}mm",
                    style = TelemetryTextStyle.copy(
                        color = CinemaAmber,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = zoomLabel,
                    style = TelemetryTextStyle.copy(
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = "THU GỌN",
                    style = TelemetryTextStyle.copy(
                        color = TextSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { onClose() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Curved Leica/Xiaomi rotary arc scale with continuous, jitter-free drag
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                isDragging = true
                                dragFrac = latestCurrentFrac
                                lastTickBucket = (dragFrac * 40f).roundToInt()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val sensitivity = (size.width.toFloat() * 0.9f).coerceAtLeast(240f)
                                dragFrac = (dragFrac - dragAmount / sensitivity).coerceIn(0f, 1f)
                                val bucket = (dragFrac * 40f).roundToInt()
                                if (bucket != lastTickBucket && latestHaptic) {
                                    lastTickBucket = bucket
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                val ratio = exp(latestLogMin + dragFrac * (latestLogMax - latestLogMin)).toFloat()
                                latestOnZoomChange(ratio.coerceIn(latestMin, latestMax))
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val radius = w * 1.45f
                    val centerX = w / 2f
                    val centerY = h * 0.28f + radius

                    // Subtle arc rim
                    val arcPath = Path().apply {
                        val steps = 40
                        for (i in 0..steps) {
                            val angleDeg = -90f + ((i / steps.toFloat()) - 0.5f) * 34f
                            val rad = Math.toRadians(angleDeg.toDouble())
                            val px = centerX + (cos(rad) * radius).toFloat()
                            val py = centerY + (sin(rad) * radius).toFloat()
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                    }
                    drawPath(
                        path = arcPath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent)
                        ),
                        style = Stroke(width = 1.6f)
                    )

                    // Dense rotating radial ticks centered around displayFrac
                    val totalTicks = 48
                    val visibleHalfSpan = 0.5f
                    for (i in 0..totalTicks) {
                        val tickFrac = i.toFloat() / totalTicks
                        val rel = tickFrac - displayFrac
                        if (abs(rel) > visibleHalfSpan) continue
                        val angleDeg = -90f + (rel / visibleHalfSpan) * 16f
                        val rad = Math.toRadians(angleDeg.toDouble())
                        val alpha = (1f - abs(rel) / visibleHalfSpan).coerceIn(0f, 1f)
                        val isMajor = i % 8 == 0
                        val isMid = i % 4 == 0
                        val outerR = radius - 3f
                        val innerR = when {
                            isMajor -> radius - 22.dp.toPx()
                            isMid -> radius - 14.dp.toPx()
                            else -> radius - 8.dp.toPx()
                        }
                        val x1 = centerX + (cos(rad) * outerR).toFloat()
                        val y1 = centerY + (sin(rad) * outerR).toFloat()
                        val x2 = centerX + (cos(rad) * innerR).toFloat()
                        val y2 = centerY + (sin(rad) * innerR).toFloat()
                        drawLine(
                            color = (if (isMajor) CinemaAmber else TextPrimary).copy(alpha = alpha * if (isMajor) 0.95f else 0.55f),
                            start = Offset(x1, y1),
                            end = Offset(x2, y2),
                            strokeWidth = if (isMajor) 2.8f else 1.6f,
                            cap = StrokeCap.Round
                        )
                    }

                    // Highlighted preset anchor dots on the arc
                    presets.forEach { preset ->
                        val pFrac = ((ln(preset.coerceIn(minZoom, maxZoom).toDouble()) - logMin) / (logMax - logMin)).toFloat()
                        val rel = pFrac - displayFrac
                        if (abs(rel) <= visibleHalfSpan) {
                            val angleDeg = -90f + (rel / visibleHalfSpan) * 16f
                            val rad = Math.toRadians(angleDeg.toDouble())
                            val dotR = radius - 27.dp.toPx()
                            val px = centerX + (cos(rad) * dotR).toFloat()
                            val py = centerY + (sin(rad) * dotR).toFloat()
                            drawCircle(
                                color = AmberGold,
                                radius = 4f,
                                center = Offset(px, py)
                            )
                        }
                    }

                    // Fixed amber center indicator needle
                    drawLine(
                        color = CinemaAmber,
                        start = Offset(centerX, 2.dp.toPx()),
                        end = Offset(centerX, 28.dp.toPx()),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = CinemaAmber,
                        radius = 4.5f,
                        center = Offset(centerX, 30.dp.toPx())
                    )
                }
            }
        }
    }
}

fun mapZoomToFocalMm(zoom: Float): String = when {
    zoom < 0.8f -> "16mm"
    zoom < 1.5f -> "23mm"
    zoom < 2.6f -> "48mm"
    zoom < 4.2f -> "75mm"
    else -> "120mm"
}
