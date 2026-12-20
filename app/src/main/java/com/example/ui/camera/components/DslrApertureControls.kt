package com.example.ui.camera.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BokehShape
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import java.util.Locale

private val APERTURE_STOPS = listOf(1.4f, 1.8f, 2.0f, 2.8f, 4.0f, 5.6f, 8.0f, 11.0f, 16.0f)

/**
 * ReLens-inspired DSLR simulated aperture & bokeh shape control bar shown in Portrait mode.
 */
@Composable
fun DslrApertureControls(
    aperture: Float,
    bokehShape: BokehShape,
    onApertureChange: (Float) -> Unit,
    onBokehShapeChange: (BokehShape) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        shape = RoundedCornerShape(16.dp),
        color = GlassSurface,
        border = androidx.compose.foundation.BorderStroke(0.6.dp, GlassBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, "50mm · f/%.1f", aperture),
                    color = CinemaAmber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BokehShape.entries.forEach { shape ->
                        val active = shape == bokehShape
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    0.6.dp,
                                    if (active) CinemaAmber else GlassBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .background(if (active) CinemaAmber.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable { onBokehShapeChange(shape) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("bokeh_shape_${shape.name.lowercase()}")
                        ) {
                            Text(
                                text = shape.label,
                                color = if (active) CinemaAmber else InkSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            val currentIdx = APERTURE_STOPS.indices.minByOrNull { kotlin.math.abs(APERTURE_STOPS[it] - aperture) } ?: 3
            Slider(
                value = currentIdx.toFloat(),
                onValueChange = { idx ->
                    val stop = APERTURE_STOPS[idx.toInt().coerceIn(0, APERTURE_STOPS.lastIndex)]
                    onApertureChange(stop)
                },
                valueRange = 0f..APERTURE_STOPS.lastIndex.toFloat(),
                steps = APERTURE_STOPS.size - 2,
                colors = SliderDefaults.colors(
                    thumbColor = CinemaAmber,
                    activeTrackColor = CinemaAmber,
                    inactiveTrackColor = InkSecondary.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .testTag("dslr_aperture_slider")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("f/1.4", color = InkSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("f/2.8", color = InkSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("f/5.6", color = InkSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Text("f/16", color = InkSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
