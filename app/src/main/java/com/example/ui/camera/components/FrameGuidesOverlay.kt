package com.example.ui.camera.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.FrameGuideOption

/**
 * Viewfinder-only Cinema Frame Guides mask (never baked into captured photos or videos).
 */
@Composable
fun FrameGuidesOverlay(
    guide: FrameGuideOption,
    maskOpacity: Float,
    modifier: Modifier = Modifier
) {
    val targetRatio = guide.ratio ?: return

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val viewRatio = w / h.coerceAtLeast(1f)
        val maskColor = Color.Black.copy(alpha = maskOpacity.coerceIn(0f, 0.95f))

        val boxW: Float
        val boxH: Float
        if (targetRatio > viewRatio) {
            boxW = w
            boxH = w / targetRatio
        } else {
            boxH = h
            boxW = h * targetRatio
        }
        val left = (w - boxW) / 2f
        val top = (h - boxH) / 2f

        // Matte outer bands
        if (top > 0.5f) {
            drawRect(maskColor, Offset.Zero, Size(w, top))
            drawRect(maskColor, Offset(0f, top + boxH), Size(w, h - (top + boxH)))
        }
        if (left > 0.5f) {
            drawRect(maskColor, Offset(0f, top), Size(left, boxH))
            drawRect(maskColor, Offset(left + boxW, top), Size(w - (left + boxW), boxH))
        }

        // Crisp hairline border
        val stroke = 0.9.dp.toPx()
        val lineColor = Color.White.copy(alpha = 0.65f)
        drawLine(lineColor, Offset(left, top), Offset(left + boxW, top), stroke)
        drawLine(lineColor, Offset(left, top + boxH), Offset(left + boxW, top + boxH), stroke)
        drawLine(lineColor, Offset(left, top), Offset(left, top + boxH), stroke)
        drawLine(lineColor, Offset(left + boxW, top), Offset(left + boxW, top + boxH), stroke)
    }
}
