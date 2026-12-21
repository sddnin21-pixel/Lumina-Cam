package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.TelemetryTextStyle

/**
 * Compact Blackmagic-style luma Waveform monitor overlay.
 * Expects flattened column-major density values (32 columns x 16 luma rows) in [0f..1f].
 */
@Composable
fun WaveformOverlay(
    waveformData: List<Float>,
    modifier: Modifier = Modifier
) {
    val cols = 32
    val rows = 16
    Surface(
        color = GlassSurface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.5.dp, GlassBorder),
        modifier = modifier
            .width(126.dp)
            .height(68.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Text(
                text = "WAVEFORM",
                style = TelemetryTextStyle.copy(
                    color = CinemaAmber,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 2.dp)
            ) {
                val w = size.width
                val h = size.height
                // IRE guide lines (0%, 50%, 100%)
                listOf(0f, 0.5f, 1f).forEach { lvl ->
                    val y = h * (1f - lvl)
                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 0.7f
                    )
                }
                if (waveformData.size >= cols * rows) {
                    val cellW = w / cols
                    val cellH = h / rows
                    for (c in 0 until cols) {
                        for (r in 0 until rows) {
                            val v = waveformData[c * rows + r].coerceIn(0f, 1f)
                            if (v < 0.04f) continue
                            val x = c * cellW + cellW / 2f
                            val y = h - (r + 0.5f) * cellH
                            val col = when {
                                r >= rows - 1 -> Color(0xFFFF453A) // highlight clip
                                r == 0 -> Color(0xFF5E5CE6) // black floor
                                else -> Color(0xFF34C759)
                            }
                            drawCircle(
                                color = col.copy(alpha = (0.28f + v * 0.72f).coerceIn(0f, 1f)),
                                radius = (cellW * 0.58f).coerceIn(1.2f, 3.2f),
                                center = Offset(x, y)
                            )
                        }
                    }
                }
            }
        }
    }
}
