package com.example.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ExifMetadata
import com.example.ui.theme.AmberGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TelemetryTextStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExifDetailSheet(
    fileName: String,
    metadata: ExifMetadata,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 30.dp)
        ) {
            Text(
                text = stringResource(R.string.exif_title),
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = fileName,
                style = TelemetryTextStyle.copy(color = AmberGold, fontSize = 11.5.sp),
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
            )
            HorizontalDivider(color = GlassBorder)
            Spacer(modifier = Modifier.height(10.dp))

            ExifRow(stringResource(R.string.exif_resolution), metadata.resolution)
            ExifRow(stringResource(R.string.exif_size), metadata.fileSize)
            ExifRow(stringResource(R.string.exif_format), metadata.format)
            ExifRow(stringResource(R.string.exif_focal_length), metadata.focalLength)
            ExifRow(stringResource(R.string.exif_aperture), metadata.aperture)
            ExifRow(stringResource(R.string.exif_shutter), metadata.shutterSpeed)
            ExifRow(stringResource(R.string.exif_iso), metadata.iso)
            ExifRow(stringResource(R.string.exif_date), metadata.dateTime)
            ExifRow(stringResource(R.string.exif_device), metadata.device)
            if (metadata.profileOrLut != "—") {
                ExifRow(stringResource(R.string.exif_profile_lut), metadata.profileOrLut)
            }
            if (metadata.slateOrCodec != "—") {
                ExifRow(stringResource(R.string.exif_slate_codec), metadata.slateOrCodec)
            }
        }
    }
}

@Composable
private fun ExifRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
    ) {
        Text(text = label, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(end = 12.dp))
        Text(
            text = value,
            style = TelemetryTextStyle.copy(color = TextPrimary, fontSize = 12.sp)
        )
    }
}
