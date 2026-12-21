package com.example.ui.camera.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.SlateMetadata
import com.example.ui.theme.CarbonMatte
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SlateEditorDialog(
    current: SlateMetadata,
    namingTemplate: String = SlateMetadata.DEFAULT_TEMPLATE,
    onSave: (SlateMetadata, String) -> Unit,
    onDismiss: () -> Unit
) {
    var reel by remember { mutableStateOf(current.reel) }
    var scene by remember { mutableStateOf(current.scene) }
    var take by remember { mutableStateOf(current.take.toString()) }
    var cam by remember { mutableStateOf(current.cameraId) }
    var template by remember { mutableStateOf(namingTemplate) }

    val previewSlate = SlateMetadata(
        reel = reel,
        scene = scene,
        take = take.toIntOrNull()?.coerceIn(1, 999) ?: 1,
        cameraId = cam
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CinemaAmber,
        unfocusedBorderColor = GlassBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = CinemaAmber,
        unfocusedLabelColor = TextSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        titleContentColor = TextPrimary,
        title = { Text(stringResource(R.string.cinema_slate_title), fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = previewSlate.buildVideoFileName(template = template),
                    style = TelemetryTextStyle.copy(color = CinemaAmber, fontSize = 10.sp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = reel,
                        onValueChange = { reel = it.take(6) },
                        label = { Text(stringResource(R.string.cinema_slate_reel), fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scene,
                        onValueChange = { scene = it.take(6) },
                        label = { Text(stringResource(R.string.cinema_slate_scene), fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = take,
                        onValueChange = { take = it.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.cinema_slate_take), fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cam,
                        onValueChange = { cam = it.take(2) },
                        label = { Text(stringResource(R.string.cinema_slate_cam), fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it.take(64) },
                    label = { Text("Mẫu đặt tên ({REEL} {SCENE} {TAKE} {CAM} {DATE})", fontSize = 10.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    SlateMetadata.PRESET_TEMPLATES.forEachIndexed { idx, preset ->
                        val selected = template == preset
                        Surface(
                            color = if (selected) CinemaAmber.copy(alpha = 0.2f) else CarbonMatte,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.6.dp, if (selected) CinemaAmber else GlassBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { template = preset }
                        ) {
                            Text(
                                text = "Mẫu ${idx + 1}",
                                style = TelemetryTextStyle.copy(
                                    color = if (selected) CinemaAmber else TextPrimary,
                                    fontSize = 10.sp
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "TAKE sẽ tự tăng +1 sau mỗi lần hoàn tất quay video.",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(previewSlate, template.ifBlank { SlateMetadata.DEFAULT_TEMPLATE }) },
                colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = PureBlack)
            ) {
                Text(stringResource(R.string.cinema_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}
