package com.example.ui.camera.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SoocPreset
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

/**
 * Custom Canvas 35mm film canister icon styled like Doka / analog film cartridges.
 */
@Composable
fun FilmCanisterIcon(
    bodyColor: Color,
    labelColor: Color = Color(0xFF111113),
    shortCode: String,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(width = size * 0.86f, height = size)
            .semantics { contentDescription = "Cuộn phim $shortCode" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            // Top metal spool knob
            drawRoundRect(
                color = Color(0xFFB5B5BE),
                topLeft = Offset(w * 0.30f, 0f),
                size = Size(w * 0.40f, h * 0.12f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            // Top cap
            drawRoundRect(
                color = Color(0xFF1D1D21),
                topLeft = Offset(w * 0.06f, h * 0.09f),
                size = Size(w * 0.88f, h * 0.12f),
                cornerRadius = CornerRadius(5f, 5f)
            )
            // Film tongue peeking on left
            drawRoundRect(
                color = Color(0xFF2B2520),
                topLeft = Offset(0f, h * 0.30f),
                size = Size(w * 0.14f, h * 0.42f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            // Main canister body
            drawRoundRect(
                color = bodyColor,
                topLeft = Offset(w * 0.10f, h * 0.20f),
                size = Size(w * 0.82f, h * 0.68f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            // Side stripe accent
            drawRect(
                color = Color.Black.copy(alpha = 0.18f),
                topLeft = Offset(w * 0.78f, h * 0.20f),
                size = Size(w * 0.14f, h * 0.68f)
            )
            // Bottom cap
            drawRoundRect(
                color = Color(0xFF1D1D21),
                topLeft = Offset(w * 0.06f, h * 0.86f),
                size = Size(w * 0.88f, h * 0.12f),
                cornerRadius = CornerRadius(5f, 5f)
            )
        }
        Text(
            text = shortCode.take(3),
            color = labelColor,
            fontSize = (size.value * 0.22f).sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = size * 0.08f)
        )
    }
}

/**
 * Compact horizontal film-roll strip shown right above the shutter deck when tapped.
 */
@Composable
fun QuickFilmCanisterStrip(
    presets: List<SoocPreset>,
    activeId: String,
    onSelect: (SoocPreset) -> Unit,
    onOpenSoocEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = RoundedCornerShape(18.dp),
        color = GlassSurface,
        border = androidx.compose.foundation.BorderStroke(0.6.dp, GlassBorder)
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "CUỘN PHIM SOOC",
                    color = InkSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )
                Text(
                    text = "Tinh chỉnh 7 tab ›",
                    color = CinemaAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenSoocEditor() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("open_sooc_from_strip")
                )
            }
            Spacer(Modifier.height(4.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
            ) {
                items(presets, key = { it.id }) { preset ->
                    val selected = preset.id == activeId
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) CinemaAmber else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .background(if (selected) CinemaAmber.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onSelect(preset) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .width(56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        FilmCanisterIcon(
                            bodyColor = preset.canisterColor,
                            labelColor = preset.canisterLabelColor,
                            shortCode = preset.shortCode,
                            size = 38.dp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = preset.shortCode,
                            color = if (selected) CinemaAmber else InkPrimary,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
