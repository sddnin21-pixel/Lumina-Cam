package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface

@Composable
fun HistogramOverlay(
    bins: List<Float>,
    modifier: Modifier = Modifier
) {
    if (bins.isEmpty()) return

    Surface(
        color = GlassSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, GlassBorder),
        modifier = modifier
            .width(104.dp)
            .height(48.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val count = bins.size
                if (count < 2) return@Canvas

                val stepX = w / (count - 1).toFloat()
                val fillPath = Path().apply {
                    moveTo(0f, h)
                    bins.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = h - (value.coerceIn(0f, 1f) * h)
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                val strokePath = Path().apply {
                    bins.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = h - (value.coerceIn(0f, 1f) * h)
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }

                // Subtle reference guide line
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(w / 2f, 0f),
                    end = Offset(w / 2f, h),
                    strokeWidth = 0.7.dp.toPx()
                )

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.45f),
                            AmberGold.copy(alpha = 0.08f)
                        )
                    )
                )
                drawPath(
                    path = strokePath,
                    color = Color.White.copy(alpha = 0.85f),
                    style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
    }
}
