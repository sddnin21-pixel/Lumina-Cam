package com.example.ui.camera.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.QrContentType
import com.example.data.model.QrDetectionState
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Samsung/flagship-style QR overlay inside the viewfinder:
 * - Animated lock-on corner brackets + sweeping laser scan line when a QR code is detected.
 * - Subtle pulsing viewfinder reticle sweep while scanning (only when [showIdleReticle] is true).
 * - Floating action pill clamped inside bounds and rotated by -deviceRotationDeg.
 * - Optional quick zoom-reset button if QR auto-zoom triggered.
 */
@Composable
fun QrDetectionOverlay(
    qr: QrDetectionState?,
    deviceRotationDeg: Int,
    autoZoomApplied: Boolean = false,
    showIdleReticle: Boolean = false,
    onActionClick: (QrDetectionState) -> Unit,
    onWifiSettingsClick: () -> Unit,
    onResetAutoZoom: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var chipSize by remember { mutableStateOf(IntSize.Zero) }
    val chipRotation by animateFloatAsState(
        targetValue = -deviceRotationDeg.toFloat(),
        animationSpec = tween(260),
        label = "qr_chip_rot"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerW = with(density) { maxWidth.toPx() }
        val containerH = with(density) { maxHeight.toPx() }

        if (qr == null) return@BoxWithConstraints

        val typeIcon = when (qr.contentType) {
            QrContentType.URL -> Icons.Outlined.Link
            QrContentType.WIFI -> Icons.Outlined.Wifi
            QrContentType.PHONE -> Icons.Outlined.Phone
            QrContentType.SMS -> Icons.Outlined.Sms
            QrContentType.EMAIL -> Icons.Outlined.Email
            QrContentType.GEO -> Icons.Outlined.LocationOn
            QrContentType.CONTACT -> Icons.Outlined.PersonAdd
            QrContentType.CALENDAR -> Icons.Outlined.CalendarToday
            QrContentType.TEXT -> Icons.Outlined.QrCode2
        }

        val padPx = with(density) { 12.dp.toPx() }
        val targetX = if (qr.normCenterX != null) {
            qr.normCenterX * containerW - chipSize.width / 2f
        } else {
            (containerW - chipSize.width) / 2f
        }
        val anchorBottom = qr.normBottom?.let { it * containerH } ?: qr.normCenterY?.let { it * containerH }
        val targetY = if (anchorBottom != null) {
            anchorBottom + with(density) { 18.dp.toPx() }
        } else {
            containerH - chipSize.height - with(density) { 18.dp.toPx() }
        }

        val maxX = (containerW - chipSize.width - padPx).coerceAtLeast(padPx)
        val maxY = (containerH - chipSize.height - padPx).coerceAtLeast(padPx)
        val clampedX = targetX.coerceIn(padPx, maxX).roundToInt()
        val clampedY = targetY.coerceIn(padPx, maxY).roundToInt()

        Surface(
            color = GlassSurface.copy(alpha = 0.94f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(0.9.dp, CinemaAmber.copy(alpha = 0.85f)),
            modifier = Modifier
                .offset { IntOffset(clampedX, clampedY) }
                .rotate(chipRotation)
                .widthIn(max = 310.dp)
                .onSizeChanged { chipSize = it }
                .testTag("qr_detection_chip")
        ) {
            Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = qr.displaySubtitle,
                        tint = CinemaAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = qr.displayTitle,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = qr.displaySubtitle,
                            color = TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                    Surface(
                        color = CinemaAmber,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .clickable { onActionClick(qr) }
                            .testTag("qr_action_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            if (qr.contentType == QrContentType.TEXT || qr.wifiPassword != null) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = qr.actionLabel,
                                color = Color.Black,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Đóng gợi ý QR",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if ((qr.contentType == QrContentType.WIFI && !qr.wifiPassword.isNullOrEmpty()) || autoZoomApplied) {
                    Row(
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (qr.contentType == QrContentType.WIFI && !qr.wifiPassword.isNullOrEmpty()) {
                            Surface(
                                color = Color.Transparent,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(0.6.dp, GlassBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 36.dp)
                                    .clickable { onWifiSettingsClick() }
                                    .testTag("qr_wifi_settings_button")
                            ) {
                                Text(
                                    text = "Mở cài đặt Wi-Fi",
                                    color = TextPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (autoZoomApplied) {
                            Surface(
                                color = Color.Transparent,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(0.6.dp, CinemaAmber.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 36.dp)
                                    .clickable { onResetAutoZoom() }
                                    .testTag("qr_reset_zoom_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ZoomOut,
                                        contentDescription = "Đặt lại zoom",
                                        tint = CinemaAmber,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Thu về 1×",
                                        color = CinemaAmber,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
