package com.example.ui.camera.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FocusReticleState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.TelemetryTextStyle
import kotlin.math.roundToInt

/**
 * Dual On-Screen Slider Focus Reticle (GCam Mod China AGC / LMC style):
 * - Right slider: Brightness / EV compensation
 * - Left slider: Shadows Lift (live GLSL shader + capture post-process)
 * - Long press locks AE/AF with lock indicator.
 */
@Composable
fun FocusReticleOverlay(
    focusState: FocusReticleState?,
    onEvDrag: (deltaFraction: Float) -> Unit,
    onShadowDrag: (deltaFraction: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = focusState != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        val state = focusState ?: return@AnimatedVisibility
        val scale = remember(state.timestampMs) { Animatable(1.32f) }

        LaunchedEffect(state.timestampMs) {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val reticleSizeDp = 76.dp
            val sideOffsetDp = 40.dp
            val reticleSizePx = with(density) { reticleSizeDp.toPx() }
            val sideOffsetPx = with(density) { sideOffsetDp.toPx() }

            val offsetX = (state.xFraction * widthPx - reticleSizePx / 2f)
                .roundToInt()
                .coerceIn(
                    (sideOffsetPx + 8).roundToInt(),
                    (widthPx - reticleSizePx - sideOffsetPx - 8).roundToInt().coerceAtLeast((sideOffsetPx + 8).roundToInt())
                )
            val offsetY = (state.yFraction * heightPx - reticleSizePx / 2f)
                .roundToInt()
                .coerceIn(20, (heightPx - reticleSizePx - 20).roundToInt().coerceAtLeast(20))

            val reticleColor = if (state.isLocked) AmberGold else AmberGold.copy(alpha = 0.92f)

            Box(modifier = Modifier.offset { IntOffset(offsetX, offsetY) }) {
                // LEFT Slider: Shadows Lift
                VerticalReticleSlider(
                    valueFraction = state.shadowOffset.coerceIn(-0.5f, 1f),
                    iconTint = Color(0xFFD8DEE9),
                    isShadow = true,
                    onDrag = onShadowDrag,
                    keyToken = state.timestampMs,
                    modifier = Modifier.offset(x = -sideOffsetDp, y = (-8).dp)
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (state.isLocked) {
                        Surface(
                            color = GlassSurface,
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "AE/AF",
                                    style = TelemetryTextStyle.copy(color = AmberGold, fontSize = 9.sp)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.size(reticleSizeDp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val scaled = size.minDimension * scale.value.coerceAtMost(1.35f)
                            val inset = (size.minDimension - scaled) / 2f
                            val l = inset
                            val t = inset
                            val r = inset + scaled
                            val b = inset + scaled
                            val corner = scaled * 0.22f
                            val stroke = (if (state.isLocked) 1.9.dp else 1.4.dp).toPx()

                            drawLine(reticleColor, Offset(l, t), Offset(l + corner, t), stroke, StrokeCap.Round)
                            drawLine(reticleColor, Offset(l, t), Offset(l, t + corner), stroke, StrokeCap.Round)
                            drawLine(reticleColor, Offset(r, t), Offset(r - corner, t), stroke, StrokeCap.Round)
                            drawLine(reticleColor, Offset(r, t), Offset(r, t + corner), stroke, StrokeCap.Round)
                            drawLine(reticleColor, Offset(l, b), Offset(l + corner, b), stroke, StrokeCap.Round)
                            drawLine(reticleColor, Offset(l, b), Offset(l, b - corner), stroke, StrokeCap.Round)
                            drawLine(reticleColor, Offset(r, b), Offset(r - corner, b), stroke, StrokeCap.Round)
                            drawLine(reticleColor, Offset(r, b), Offset(r, b - corner), stroke, StrokeCap.Round)

                            drawCircle(
                                color = reticleColor.copy(alpha = 0.72f),
                                radius = 2.dp.toPx(),
                                center = Offset(size.width / 2f, size.height / 2f)
                            )
                        }

                        if (state.isLocked) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = stringResource(R.string.cd_ae_af_lock),
                                tint = AmberGold,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                                    .size(13.dp)
                            )
                        }
                    }
                }

                // RIGHT Slider: Brightness / EV
                VerticalReticleSlider(
                    valueFraction = state.evOffset.coerceIn(-1f, 1f),
                    iconTint = AmberGold,
                    isShadow = false,
                    onDrag = onEvDrag,
                    keyToken = state.timestampMs,
                    modifier = Modifier.offset(x = reticleSizeDp + 4.dp, y = (-8).dp)
                )
            }
        }
    }
}

@Composable
private fun VerticalReticleSlider(
    valueFraction: Float,
    iconTint: Color,
    isShadow: Boolean,
    onDrag: (Float) -> Unit,
    keyToken: Long,
    modifier: Modifier = Modifier
) {
    val trackHeightDp = 92.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 36.dp, height = trackHeightDp)
            .pointerInput(keyToken, isShadow) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(-dragAmount / 240f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            drawLine(
                color = iconTint.copy(alpha = 0.4f),
                start = Offset(cx, 8.dp.toPx()),
                end = Offset(cx, size.height - 8.dp.toPx()),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        val yOffsetDp = (-valueFraction.coerceIn(-1f, 1f) * 30f).dp
        Icon(
            imageVector = if (isShadow) Icons.Outlined.Contrast else Icons.Outlined.WbSunny,
            contentDescription = if (isShadow) "Shadows" else "Exposure",
            tint = iconTint,
            modifier = Modifier
                .offset(y = yOffsetDp)
                .size(17.dp)
        )
    }
}
