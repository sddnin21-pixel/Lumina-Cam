package com.example.ui.camera.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGold

@Composable
fun HorizonLevelOverlay(
    rollAngleDeg: Float,
    isAligned: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor by animateColorAsState(
        targetValue = if (isAligned) AmberGold else Color.White.copy(alpha = 0.55f),
        animationSpec = tween(140),
        label = "horizon_color"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val stroke = (if (isAligned) 1.8.dp else 1.1.dp).toPx()
        val refGap = 34.dp.toPx()
        val refLen = 18.dp.toPx()

        // Fixed outer reference ticks.
        drawLine(
            color = Color.White.copy(alpha = 0.4f),
            start = Offset(cx - refGap - refLen, cy),
            end = Offset(cx - refGap, cy),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.4f),
            start = Offset(cx + refGap, cy),
            end = Offset(cx + refGap + refLen, cy),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Rotating center horizon bar.
        val rad = Math.toRadians(rollAngleDeg.toDouble())
        val halfSpan = 28.dp.toPx()
        val dx = (kotlin.math.cos(rad) * halfSpan).toFloat()
        val dy = (kotlin.math.sin(rad) * halfSpan).toFloat()

        drawLine(
            color = lineColor,
            start = Offset(cx - dx, cy - dy),
            end = Offset(cx + dx, cy + dy),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )

        if (isAligned) {
            drawCircle(
                color = AmberGold,
                radius = 2.5.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}
