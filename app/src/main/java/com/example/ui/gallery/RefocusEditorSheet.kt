package com.example.ui.gallery

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BokehShape
import com.example.data.model.RefocusSidecarMeta
import com.example.gl.OffscreenImageRenderer
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefocusEditorSheet(
    meta: RefocusSidecarMeta,
    onSaveCopy: (Bitmap) -> Unit,
    onOverwrite: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var originalBmp by remember { mutableStateOf<Bitmap?>(null) }
    var maskBmp by remember { mutableStateOf<Bitmap?>(null) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var aperture by remember { mutableFloatStateOf(meta.aperture.coerceIn(1.4f, 16f)) }
    var shape by remember { mutableStateOf(meta.bokehShape) }
    var focusDepth by remember { mutableFloatStateOf(meta.focusDepth) } // 0 = foreground, 1 = background
    var rendering by remember { mutableStateOf(false) }

    LaunchedEffect(meta.originalPath, meta.maskPath) {
        withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            originalBmp = BitmapFactory.decodeFile(meta.originalPath, opts)
            maskBmp = BitmapFactory.decodeFile(meta.maskPath)
            previewBmp = originalBmp
        }
    }

    LaunchedEffect(originalBmp, maskBmp, aperture, shape, focusDepth) {
        val orig = originalBmp ?: return@LaunchedEffect
        val mask = maskBmp ?: return@LaunchedEffect
        rendering = true
        val out = withContext(Dispatchers.Default) {
            OffscreenImageRenderer.render(
                source = orig,
                depthMask = mask,
                aperture = aperture,
                bokehShape = shape,
                focusDepth = focusDepth
            )
        }
        previewBmp = out
        rendering = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonMatte,
        contentColor = InkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Chỉnh nét lại (Refocus)", color = InkPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Chạm ảnh để đảo nét Tiền cảnh ↔ Hậu cảnh", color = InkSecondary, fontSize = 11.sp)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Đóng", tint = InkSecondary)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            focusDepth = if (focusDepth < 0.5f) 1f else 0f
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBmp
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Xem trước xóa phông",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (rendering) {
                    CircularProgressIndicator(color = CinemaAmber)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = if (focusDepth < 0.5f) "Đang nét: Tiền cảnh" else "Đang nét: Hậu cảnh",
                        color = CinemaAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    String.format(Locale.US, "Khẩu độ f/%.1f", aperture),
                    color = CinemaAmber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BokehShape.entries.forEach { s ->
                        val active = s == shape
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(0.7.dp, if (active) CinemaAmber else GlassBorder, RoundedCornerShape(8.dp))
                                .background(if (active) CinemaAmber.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable { shape = s }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                s.label,
                                color = if (active) CinemaAmber else InkSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Slider(
                value = aperture,
                onValueChange = { aperture = it },
                valueRange = 1.4f..16f,
                colors = SliderDefaults.colors(
                    thumbColor = CinemaAmber,
                    activeTrackColor = CinemaAmber,
                    inactiveTrackColor = InkSecondary.copy(alpha = 0.3f)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = androidx.compose.foundation.BorderStroke(0.6.dp, GlassBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            scope.launch {
                                val full = renderFullRes(meta, aperture, shape, focusDepth)
                                if (full != null) onOverwrite(full)
                            }
                        }
                        .testTag("refocus_overwrite_button")
                ) {
                    Text(
                        "Ghi đè",
                        color = InkPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaAmber,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            scope.launch {
                                val full = renderFullRes(meta, aperture, shape, focusDepth)
                                if (full != null) onSaveCopy(full)
                            }
                        }
                        .testTag("refocus_save_copy_button")
                ) {
                    Text(
                        "Lưu bản sao",
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private suspend fun renderFullRes(
    meta: RefocusSidecarMeta,
    aperture: Float,
    shape: BokehShape,
    focusDepth: Float
): Bitmap? = withContext(Dispatchers.IO) {
    val orig = BitmapFactory.decodeFile(meta.originalPath) ?: return@withContext null
    val mask = BitmapFactory.decodeFile(meta.maskPath) ?: return@withContext orig
    val out = OffscreenImageRenderer.render(
        source = orig,
        depthMask = mask,
        aperture = aperture,
        bokehShape = shape,
        focusDepth = focusDepth
    )
    if (out !== orig) orig.recycle()
    mask.recycle()
    out
}
