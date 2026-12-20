package com.example.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.data.model.FilterPreset
import com.example.data.model.FilterPresets
import com.example.data.model.LibPatcherParams
import com.example.data.model.LutData3D
import com.example.data.model.WatermarkStyle
import com.example.data.repository.MediaStoreRepository
import com.example.gl.OffscreenImageRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class ProcessedCaptureResult(
    val uri: Uri?,
    val displayName: String,
    val error: String? = null
)

/**
 * Full capture post-processor:
 * 1. Multi-frame HDR+/Night stacking via MultiFrameProcessor.
 * 2. Front-camera mirror & aspect crop.
 * 3. Film ColorMatrix preset + Offscreen OpenGL ES 3D LUT & Lib Patcher rendering
 *    (strictly WITHOUT Focus Peaking, Zebra Stripes, or Frame Guides).
 * 4. Optional Leica / Xiaomi Ultra white or matte-black EXIF watermark footer.
 */
object ImagePostProcessor {

    suspend fun processAndSave(
        context: Context,
        frames: List<ByteArray>,
        filterPreset: FilterPreset,
        filterIntensity: Float,
        libPatcher: LibPatcherParams,
        warmTint: Float,
        shadowOffset: Float,
        lut: LutData3D?,
        lutIntensity: Float,
        mirrorHorizontally: Boolean,
        enableWatermark: Boolean,
        watermarkStyle: WatermarkStyle,
        customDeviceLabel: String,
        profileName: String,
        targetAspectRatio: Float?
    ): ProcessedCaptureResult = withContext(Dispatchers.IO) {
        if (frames.isEmpty()) {
            return@withContext ProcessedCaptureResult(null, "", "Không có dữ liệu ảnh")
        }

        var workingBitmap: Bitmap? = null
        var outputBitmap: Bitmap? = null

        try {
            val sourceExif = runCatching { ExifInterface(ByteArrayInputStream(frames.first())) }.getOrNull()

            // 1. Stack 1 / 3 / 5 frames safely
            val stacked = MultiFrameProcessor.stackJpegFrames(
                frames = frames,
                shadowLift = libPatcher.shadowLift,
                highlightRolloff = libPatcher.highlightRolloff
            ) ?: return@withContext ProcessedCaptureResult(null, "", "Không thể giải mã ảnh vừa chụp")
            workingBitmap = stacked

            // 2. Mirror selfie if enabled
            if (mirrorHorizontally) {
                val mirrorMatrix = Matrix().apply { postScale(-1f, 1f) }
                val mirrored = Bitmap.createBitmap(
                    workingBitmap, 0, 0, workingBitmap.width, workingBitmap.height, mirrorMatrix, true
                )
                if (mirrored !== workingBitmap) workingBitmap.recycle()
                workingBitmap = mirrored
            }

            // 3. Center-crop 1:1 if requested
            if (targetAspectRatio != null && targetAspectRatio == 1f) {
                val side = minOf(workingBitmap.width, workingBitmap.height)
                val x = (workingBitmap.width - side) / 2
                val y = (workingBitmap.height - side) / 2
                val cropped = Bitmap.createBitmap(workingBitmap, x, y, side, side)
                if (cropped !== workingBitmap) workingBitmap.recycle()
                workingBitmap = cropped
            }

            // 4. Optional Film ColorMatrix filter
            val needsColorFilter = filterPreset.id != "original" && filterIntensity > 0.01f
            if (needsColorFilter) {
                val filtered = Bitmap.createBitmap(workingBitmap.width, workingBitmap.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(filtered)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    val values = FilterPresets.buildInterpolatedMatrix(filterPreset, filterIntensity)
                    colorFilter = ColorMatrixColorFilter(ColorMatrix(values))
                }
                canvas.drawBitmap(workingBitmap, 0f, 0f, paint)
                workingBitmap.recycle()
                workingBitmap = filtered
            }

            // 5. Headless OpenGL ES shader grade (3D LUT + Tone Curve + Sharpness + Vignette + Grain)
            val glGraded = OffscreenImageRenderer.render(
                source = workingBitmap,
                libPatcher = libPatcher,
                warmTint = warmTint,
                shadowOffset = shadowOffset,
                lut = lut,
                lutIntensity = lutIntensity
            )
            if (glGraded !== workingBitmap) {
                workingBitmap.recycle()
                workingBitmap = glGraded
            }

            // 6. Optional Leica / Xiaomi Ultra Watermark Frame
            outputBitmap = if (enableWatermark) {
                drawLeicaWatermarkFrame(
                    src = workingBitmap,
                    exif = sourceExif,
                    style = watermarkStyle,
                    customDeviceLabel = customDeviceLabel,
                    profileTag = profileName
                )
            } else {
                workingBitmap
            }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val displayName = "LUMINA_$timestamp.jpg"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.WIDTH, outputBitmap.width)
                put(MediaStore.Images.Media.HEIGHT, outputBitmap.height)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, MediaStoreRepository.ALBUM_PICTURES)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                } else {
                    val dir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES
                    ).resolve("LuminaCam")
                    dir.mkdirs()
                    put(MediaStore.Images.Media.DATA, dir.resolve(displayName).absolutePath)
                }
            }

            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: return@withContext ProcessedCaptureResult(null, displayName, "Không thể tạo tệp MediaStore")

            context.contentResolver.openOutputStream(uri)?.use { stream ->
                outputBitmap.compress(Bitmap.CompressFormat.JPEG, 96, stream)
            } ?: return@withContext ProcessedCaptureResult(null, displayName, "Không thể ghi dữ liệu ảnh")

            val noteTag = buildString {
                append("Profile: ")
                append(profileName)
                if (lut != null) {
                    append(" | LUT: ")
                    append(lut.name)
                }
                if (frames.size > 1) {
                    append(" | HDR+ ")
                    append(frames.size)
                    append("f")
                }
            }
            copyExifAttributes(context, uri, sourceExif, outputBitmap.width, outputBitmap.height, noteTag)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, doneValues, null, null)
            }

            ProcessedCaptureResult(uri = uri, displayName = displayName)
        } catch (e: Exception) {
            ProcessedCaptureResult(null, "", e.localizedMessage ?: "Lỗi xử lý ảnh")
        } finally {
            runCatching {
                if (outputBitmap != null && outputBitmap !== workingBitmap && !outputBitmap.isRecycled) {
                    outputBitmap.recycle()
                }
                if (workingBitmap != null && !workingBitmap.isRecycled) {
                    workingBitmap.recycle()
                }
            }
        }
    }

    private fun drawLeicaWatermarkFrame(
        src: Bitmap,
        exif: ExifInterface?,
        style: WatermarkStyle,
        customDeviceLabel: String,
        profileTag: String
    ): Bitmap {
        val isDark = style == WatermarkStyle.MATTE_BLACK
        val bgColor = if (isDark) Color.parseColor("#121214") else Color.WHITE
        val titleColor = if (isDark) Color.parseColor("#F7F7F8") else Color.parseColor("#111113")
        val subColor = if (isDark) Color.parseColor("#9A9AA3") else Color.parseColor("#6E6E77")
        val dividerColor = if (isDark) Color.parseColor("#2A2A30") else Color.parseColor("#E3E3E8")

        val w = src.width
        val h = src.height
        val sidePad = (w * 0.026f).roundToInt().coerceAtLeast(18)
        val topPad = sidePad
        val bottomPad = max((h * 0.115f).roundToInt(), 120)

        val framed = Bitmap.createBitmap(
            w + sidePad * 2,
            h + topPad + bottomPad,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(framed)
        canvas.drawColor(bgColor)
        canvas.drawBitmap(src, sidePad.toFloat(), topPad.toFloat(), null)

        val textCenterY = topPad + h + bottomPad * 0.44f
        val leftX = sidePad.toFloat() + w * 0.01f
        val rightX = sidePad.toFloat() + w * 0.99f

        val model = customDeviceLabel.trim().ifBlank {
            (exif?.getAttribute(ExifInterface.TAG_MODEL) ?: Build.MODEL).trim()
        }
        val make = (exif?.getAttribute(ExifInterface.TAG_MAKE) ?: Build.MANUFACTURER)
            .uppercase(Locale.US)
        val focal = exif?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN)
        val fNum = exif?.getAttributeDouble(ExifInterface.TAG_F_NUMBER, Double.NaN)
        val exposure = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, Double.NaN)
        val iso = exif?.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
        val dateStr = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?.replaceFirst(":", ".")?.replaceFirst(":", ".")
            ?: SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.US).format(Date())

        val statsParts = buildList {
            if (focal != null && !focal.isNaN() && focal > 0) {
                add(String.format(Locale.US, "%.0fmm", focal))
            }
            if (fNum != null && !fNum.isNaN() && fNum > 0) {
                add(String.format(Locale.US, "f/%.1f", fNum))
            }
            if (exposure != null && !exposure.isNaN() && exposure > 0) {
                val s = if (exposure >= 0.5) String.format(Locale.US, "%.1fs", exposure)
                else "1/${(1.0 / exposure).toInt().coerceAtLeast(1)}s"
                add(s)
            }
            if (!iso.isNullOrBlank()) add("ISO $iso")
        }
        val statsLine = statsParts.joinToString("  ").ifBlank { "LUMINA OPTICS" }

        val titleSize = (w * 0.029f).coerceIn(24f, 92f)
        val subSize = (w * 0.0185f).coerceIn(16f, 56f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = titleColor
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subColor
            textSize = subSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val rightTitlePaint = Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT }
        val rightSubPaint = Paint(subPaint).apply { textAlign = Paint.Align.RIGHT }

        // Minimalist Leica-inspired red signature dot next to device title
        val dotRadius = titleSize * 0.24f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E02020") }
        canvas.drawCircle(leftX + dotRadius, textCenterY - dotRadius * 1.15f, dotRadius, dotPaint)
        canvas.drawText(model, leftX + dotRadius * 3.1f, textCenterY, titlePaint)
        canvas.drawText(
            "$make · $profileTag",
            leftX + dotRadius * 3.1f,
            textCenterY + subSize * 1.48f,
            subPaint
        )

        // Subtle vertical divider before EXIF stats
        val divX = rightX - max(rightTitlePaint.measureText(statsLine), rightSubPaint.measureText(dateStr)) - sidePad * 0.8f
        if (divX > leftX + w * 0.35f) {
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dividerColor
                strokeWidth = (w * 0.002f).coerceAtLeast(2f)
            }
            canvas.drawLine(divX, textCenterY - titleSize * 0.72f, divX, textCenterY + subSize * 1.45f, divPaint)
        }

        canvas.drawText(statsLine, rightX, textCenterY, rightTitlePaint)
        canvas.drawText(dateStr, rightX, textCenterY + subSize * 1.48f, rightSubPaint)

        return framed
    }

    private fun copyExifAttributes(
        context: Context,
        destUri: Uri,
        sourceExif: ExifInterface?,
        width: Int,
        height: Int,
        userComment: String
    ) {
        runCatching {
            context.contentResolver.openFileDescriptor(destUri, "rw")?.use { pfd ->
                val destExif = ExifInterface(pfd.fileDescriptor)
                if (sourceExif != null) {
                    val tags = listOf(
                        ExifInterface.TAG_MAKE,
                        ExifInterface.TAG_MODEL,
                        ExifInterface.TAG_F_NUMBER,
                        ExifInterface.TAG_FOCAL_LENGTH,
                        ExifInterface.TAG_EXPOSURE_TIME,
                        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                        ExifInterface.TAG_DATETIME_ORIGINAL,
                        ExifInterface.TAG_WHITE_BALANCE
                    )
                    tags.forEach { tag ->
                        val v = sourceExif.getAttribute(tag)
                        if (v != null) destExif.setAttribute(tag, v)
                    }
                }
                destExif.setAttribute(ExifInterface.TAG_USER_COMMENT, userComment)
                destExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                destExif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
                destExif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
                destExif.saveAttributes()
            }
        }
    }
}
