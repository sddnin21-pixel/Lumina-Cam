package com.example.ui.camera.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.model.RackFocusState
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

/**
 * Blackmagic-style Rack Focus A ↔ B pull bar.
 * Long-press A or B to mark current focus distance; tap to smoothly pull focus over 1s/2s/3s.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RackFocusControls(
    state: RackFocusState,
    enabled: Boolean,
    onMarkA: () -> Unit,
    onMarkB: () -> Unit,
    onPullToA: () -> Unit,
    onPullToB: () -> Unit,
    onCycleDuration: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = GlassSurface,
        border = androidx.compose.foundation.BorderStroke(0.6.dp, GlassBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "RACK",
                color = if (enabled) InkSecondary else InkSecondary.copy(alpha = 0.45f),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp
            )
            // Point A
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .border(
                        0.7.dp,
                        if (state.pointA != null) CinemaAmber else GlassBorder,
                        RoundedCornerShape(999.dp)
                    )
                    .background(
                        if (state.activeTarget == "A") CinemaAmber else Color.Transparent
                    )
                    .combinedClickable(
                        enabled = enabled,
                        onClick = { if (state.pointA != null) onPullToA() else onMarkA() },
                        onLongClick = onMarkA
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("rack_focus_a")
            ) {
                Text(
                    text = if (state.pointA != null) "A ●" else "A",
                    color = when {
                        state.activeTarget == "A" -> Color.Black
                        state.pointA != null -> CinemaAmber
                        else -> InkPrimary
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text("↔", color = InkSecondary, fontSize = 10.sp)
            // Point B
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .border(
                        0.7.dp,
                        if (state.pointB != null) CinemaAmber else GlassBorder,
                        RoundedCornerShape(999.dp)
                    )
                    .background(
                        if (state.activeTarget == "B") CinemaAmber else Color.Transparent
                    )
                    .combinedClickable(
                        enabled = enabled,
                        onClick = { if (state.pointB != null) onPullToB() else onMarkB() },
                        onLongClick = onMarkB
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("rack_focus_b")
            ) {
                Text(
                    text = if (state.pointB != null) "B ●" else "B",
                    color = when {
                        state.activeTarget == "B" -> Color.Black
                        state.pointB != null -> CinemaAmber
                        else -> InkPrimary
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.width(1.dp))
            // Duration toggle
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable(enabled = enabled) { onCycleDuration() }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
                    .testTag("rack_focus_duration")
            ) {
                Text(
                    text = "${state.durationSec}s",
                    color = InkPrimary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
