package com.example.ui.camera.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.TelemetryTextStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Mechanical watch-style scrollable RulerDial for smooth Zoom, EV, ISO, Shutter, and MF adjustment.
 * Triggers subtle haptic feedback as each tick crosses the center Amber Gold needle.
 */
@Composable
fun RulerDial(
    label: String,
    valueText: String,
    fraction: Float, // 0f..1f
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    tickCount: Int = 40,
    majorTickEvery: Int = 5
) {
    val haptic = LocalHapticFeedback.current
    var dragAccum by remember { mutableFloatStateOf(0f) }
    var lastTickIndex by remember(tickCount) {
        mutableIntStateOf((fraction * tickCount).roundToInt())
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
    ) {
        Text(
            text = "$label  $valueText",
            style = TelemetryTextStyle.copy(
                color = AmberGold,
                fontSize = 12.sp
            )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .pointerInput(fraction) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = fraction },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val delta = -dragAmount / (size.width * 1.15f)
                            val updated = (dragAccum + delta).coerceIn(0f, 1f)
                            dragAccum = updated
                            val newTick = (updated * tickCount).roundToInt()
                            if (newTick != lastTickIndex) {
                                lastTickIndex = newTick
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onFractionChange(updated)
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(44.dp)) {
                val centerX = size.width / 2f
                val bottomY = size.height - 6.dp.toPx()
                val spacing = 12.dp.toPx()
                val currentPos = fraction.coerceIn(0f, 1f) * tickCount

                for (i in 0..tickCount) {
                    val x = centerX + (i - currentPos) * spacing
                    if (x < 0f || x > size.width) continue

                    val distFromCenter = abs(x - centerX) / (size.width / 2f)
                    val alpha = (1f - distFromCenter * 0.95f).coerceIn(0.08f, 0.85f)
                    val isMajor = i % majorTickEvery == 0
                    val tickHeight = if (isMajor) 20.dp.toPx() else 11.dp.toPx()

                    drawLine(
                        color = Color.White.copy(alpha = alpha),
                        start = Offset(x, bottomY - tickHeight),
                        end = Offset(x, bottomY),
                        strokeWidth = (if (isMajor) 1.5.dp else 1.dp).toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Fixed center Amber Gold indicator needle
                drawLine(
                    color = AmberGold,
                    start = Offset(centerX, 2.dp.toPx()),
                    end = Offset(centerX, bottomY + 3.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
