package com.example.ui.camera.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.example.data.model.GridMode
import com.example.ui.theme.GridLineColor

@Composable
fun GridOverlay(
    gridMode: GridMode,
    modifier: Modifier = Modifier
) {
    if (gridMode == GridMode.OFF) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val stroke = 0.7.dp.toPx()
        val w = size.width
        val h = size.height

        when (gridMode) {
            GridMode.OFF -> Unit
            GridMode.THIRDS -> {
                for (i in 1..2) {
                    val x = w * (i / 3f)
                    val y = h * (i / 3f)
                    drawLine(GridLineColor, Offset(x, 0f), Offset(x, h), strokeWidth = stroke)
                    drawLine(GridLineColor, Offset(0f, y), Offset(w, y), strokeWidth = stroke)
                }
            }
            GridMode.GOLDEN -> {
                val phi = 0.382f
                val phiInv = 1f - phi
                drawLine(GridLineColor, Offset(w * phi, 0f), Offset(w * phi, h), strokeWidth = stroke)
                drawLine(GridLineColor, Offset(w * phiInv, 0f), Offset(w * phiInv, h), strokeWidth = stroke)
                drawLine(GridLineColor, Offset(0f, h * phi), Offset(w, h * phi), strokeWidth = stroke)
                drawLine(GridLineColor, Offset(0f, h * phiInv), Offset(w, h * phiInv), strokeWidth = stroke)
            }
            GridMode.DIAGONAL -> {
                drawLine(GridLineColor, Offset(0f, 0f), Offset(w, h), strokeWidth = stroke)
                drawLine(GridLineColor, Offset(w, 0f), Offset(0f, h), strokeWidth = stroke)
            }
        }
    }
}
