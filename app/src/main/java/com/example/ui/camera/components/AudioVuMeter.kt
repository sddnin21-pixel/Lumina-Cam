package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VuGreen
import com.example.ui.theme.VuRed
import com.example.ui.theme.VuYellow

/**
 * Dual-channel Blackmagic-style live audio VU meter (-40dB to 0dB) with Peak Hold indicator.
 */
@Composable
fun AudioVuMeter(
    leftDb: Float,
    rightDb: Float,
    peakDb: Float,
    isMicEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = GlassSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.5.dp, GlassBorder),
        modifier = modifier.width(124.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isMicEnabled) "dBFS" else "MUTE",
                    style = TelemetryTextStyle.copy(
                        color = if (isMicEnabled) TextSecondary else VuRed,
                        fontSize = 8.sp
                    )
                )
                Text(
                    text = if (isMicEnabled) "${peakDb.toInt()}dB" else "OFF",
                    style = TelemetryTextStyle.copy(
                        color = if (peakDb > -3f && isMicEnabled) VuRed else TextSecondary,
                        fontSize = 8.sp
                    )
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            MeterBar(levelDb = if (isMicEnabled) leftDb else -40f, peakDb = if (isMicEnabled) peakDb else -40f)
            Spacer(modifier = Modifier.height(3.dp))
            MeterBar(levelDb = if (isMicEnabled) rightDb else -40f, peakDb = if (isMicEnabled) peakDb else -40f)
        }
    }
}

@Composable
private fun MeterBar(levelDb: Float, peakDb: Float) {
    val norm = ((levelDb + 40f) / 40f).coerceIn(0f, 1f)
    val peakNorm = ((peakDb + 40f) / 40f).coerceIn(0f, 1f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
    ) {
        val segments = 20
        val gap = 1.5.dp.toPx()
        val segW = (size.width - gap * (segments - 1)) / segments

        for (i in 0 until segments) {
            val frac = (i + 1) / segments.toFloat()
            val color = when {
                frac <= 0.65f -> VuGreen
                frac <= 0.85f -> VuYellow
                else -> VuRed
            }
            val active = frac <= norm + 0.02f
            drawRect(
                color = if (active) color else Color.White.copy(alpha = 0.12f),
                topLeft = Offset(i * (segW + gap), 0f),
                size = Size(segW, size.height)
            )
        }

        if (peakNorm > 0.05f) {
            val px = (peakNorm * size.width).coerceIn(0f, size.width - 2.dp.toPx())
            drawRect(
                color = Color.White,
                topLeft = Offset(px, 0f),
                size = Size(2.dp.toPx(), size.height)
            )
        }
    }
}
