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
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.exifinterface.media.ExifInterface
import com.example.ai.DepthMaskGenerator
import com.example.data.model.BokehShape
import com.example.data.model.CropOption
import com.example.data.model.FilterPreset
import com.example.data.model.FilterPresets
import com.example.data.model.LibPatcherParams
import com.example.data.model.LutData3D
import com.example.data.model.SoocParams
import com.example.data.model.WatermarkFrameMode
import com.example.data.model.WatermarkStyle
import com.example.data.repository.MediaStoreRepository
import com.example.gl.OffscreenImageRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class ProcessedCaptureResult(
    val uri: Uri?,
    val displayName: String,
    val error: String? = null,
    val tempJpegFile: File? = null,
    val width: Int = 0,
    val height: Int = 0
)

/**
 * Full capture & gallery-export post-processor:
 * 1. Multi-frame HDR+/Night stacking via MultiFrameProcessor.
 * 2. Front-camera mirror & aspect crop (incl. SOOC crop ratios).
 * 3. Optional DSLR Depth Mask generation (ML Kit Subject Segmentation w/ fallback) + sidecar save.
 * 4. Film ColorMatrix + Offscreen OpenGL ES (3D LUT + Lib Patcher + SOOC/HSL + Optical Bokeh),
 *    strictly WITHOUT Focus Peaking, Zebra Stripes, or Frame Guides.
 * 5. Optional Leica / Xiaomi Ultra / "Shot by Lumina" gallery frame watermark.
 */
object ImagePostProcessor {

    suspend fun processAndSave(
        context: Context,
        mediaStoreRepository: MediaStoreRepository,
        frames: List<ByteArray>,
        filterPreset: FilterPreset,
        filterIntensity: Float,
        libPatcher: LibPatcherParams,
        warmTint: Float,
        shadowOffset: Float,
        lut: LutData3D?,
        lutIntensity: Float,
        soocParams: SoocParams,
        soocIntensity: Float,
        mirrorHorizontally: Boolean,
        enableWatermark: Boolean,
        watermarkStyle: WatermarkStyle,
        watermarkFrameMode: WatermarkFrameMode,
        customDeviceLabel: String,
        profileName: String,
        targetAspectRatio: Float?,
        applyPortraitBokeh: Boolean = false,
        simulatedAperture: Float = 2.8f,
        bokehShape: BokehShape = BokehShape.CIRCULAR,
        portraitFocusX: Float = 0.5f,
        portraitFocusY: Float = 0.45f,
        saveToTempFileOnly: Boolean = false
    ): ProcessedCaptureResult = withContext(Dispatchers.IO) {
        if (frames.isEmpty()) {
            return@withContext ProcessedCaptureResult(null, "", "Không có dữ liệu ảnh")
        }

        var workingBitmap: Bitmap? = null
        var originalForRefocus: Bitmap? = null
        var depthMask: Bitmap? = null
        var outputBitmap: Bitmap? = null

        try {
            val sourceExif = runCatching { ExifInterface(ByteArrayInputStream(frames.first())) }.getOrNull()
            val effectiveFrameModeEarly = when {
                watermarkFrameMode != WatermarkFrameMode.OFF -> watermarkFrameMode
                enableWatermark && watermarkStyle == WatermarkStyle.MATTE_BLACK -> WatermarkFrameMode.MATTE_BLACK
                enableWatermark -> WatermarkFrameMode.WHITE
                else -> WatermarkFrameMode.OFF
            }
            val needsColorFilterEarly = filterPreset.id != "original" && filterIntensity > 0.01f
            val needsLutEarly = lut != null && lutIntensity > 0.005f
            val needsSoocGradeEarly = soocIntensity > 0.01f && !soocParams.isColorNeutral
            val needsLibGradeEarly = !libPatcher.isNeutral ||
                kotlin.math.abs(warmTint) > 0.01f || kotlin.math.abs(shadowOffset) > 0.01f

            // Fast lossless passthrough for high-res single-frame shots (preserves true 12MP/50MP/108MP)
            if (frames.size == 1 && !mirrorHorizontally && !applyPortraitBokeh &&
                effectiveFrameModeEarly == WatermarkFrameMode.OFF &&
                !needsColorFilterEarly && !needsLutEarly && !needsSoocGradeEarly && !needsLibGradeEarly &&
                soocParams.crop == CropOption.ORIGINAL
            ) {
                val rawBytes = frames.first()
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                val orientation = sourceExif?.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                ) ?: ExifInterface.ORIENTATION_NORMAL
                val rotated = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                    orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                    orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                    orientation == ExifInterface.ORIENTATION_TRANSVERSE
                val rawW = if (rotated) bounds.outHeight else bounds.outWidth
                val rawH = if (rotated) bounds.outWidth else bounds.outHeight
                val curRatio = if (rawH > 0) rawW.toFloat() / rawH.toFloat() else 0f
                val effTargetRatio = targetAspectRatio?.let { r ->
                    if (rawW > rawH && r < 1f) 1f / r else r
                }
                val ratioMatches = effTargetRatio == null || kotlin.math.abs(curRatio - effTargetRatio) <= 0.04f
                if (rawW > 0 && rawH > 0 && ratioMatches) {
                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
                    val displayName = "LUMINA_$timestamp.jpg"
                    if (saveToTempFileOnly) {
                        val tempFile = File(context.cacheDir, "motion_still_$timestamp.jpg")
                        tempFile.writeBytes(rawBytes)
                        return@withContext ProcessedCaptureResult(
                            uri = null,
                            displayName = MotionPhotoMuxer.ensureMotionPhotoFileName(displayName),
                            tempJpegFile = tempFile,
                            width = rawW,
                            height = rawH
                        )
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.WIDTH, rawW)
                        put(MediaStore.Images.Media.HEIGHT, rawH)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, MediaStoreRepository.ALBUM_PICTURES)
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        } else {
                            @Suppress("DEPRECATION")
                            val dir = Environment.getExternalStoragePublicDirectory(
                                Environment.DIRECTORY_PICTURES
                            ).resolve("LuminaCam")
                            dir.mkdirs()
                            @Suppress("DEPRECATION")
                            put(MediaStore.Images.Media.DATA, dir.resolve(displayName).absolutePath)
                        }
                    }
                    val uri = context.contentResolver.insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        values
                    ) ?: return@withContext ProcessedCaptureResult(null, displayName, "Không thể tạo tệp MediaStore")
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(rawBytes)
                    } ?: return@withContext ProcessedCaptureResult(null, displayName, "Không thể ghi dữ liệu ảnh")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.contentResolver.update(
                            uri,
                            ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                            null,
                            null
                        )
                    }
                    return@withContext ProcessedCaptureResult(uri, displayName, width = rawW, height = rawH)
                }
            }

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

            // 3. Crop ratio (SOOC crop overrides viewfinder ratio; handle portrait & landscape orientation)
            val effectiveTargetRatio = targetAspectRatio?.let { r ->
                if (workingBitmap.width > workingBitmap.height && r < 1f) 1f / r else r
            }
            val currentRatio = workingBitmap.width.toFloat() / workingBitmap.height.toFloat().coerceAtLeast(1f)
            val cropRatio = when {
                soocParams.crop != CropOption.ORIGINAL -> soocParams.crop.ratio
                effectiveTargetRatio != null && kotlin.math.abs(currentRatio - effectiveTargetRatio) > 0.02f ->
                    effectiveTargetRatio
                else -> null
            }
            if (cropRatio != null) {
                val cropped = cropToRatio(workingBitmap, cropRatio)
                if (cropped !== workingBitmap) workingBitmap.recycle()
                workingBitmap = cropped
            }

            // 4. Optional Film ColorMatrix filter
            val needsColorFilter = filterPreset.id != "original" && filterIntensity > 0.01f
            if (needsColorFilter) {
                val filtered = createBitmap(workingBitmap.width, workingBitmap.height)
                val canvas = Canvas(filtered)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    val values = FilterPresets.buildInterpolatedMatrix(filterPreset, filterIntensity)
                    colorFilter = ColorMatrixColorFilter(ColorMatrix(values))
                }
                canvas.drawBitmap(workingBitmap, 0f, 0f, paint)
                workingBitmap.recycle()
                workingBitmap = filtered
            }

            // 5. Optional DSLR Depth Mask generation (in Portrait mode)
            if (applyPortraitBokeh) {
                originalForRefocus = workingBitmap.copy(Bitmap.Config.ARGB_8888, false)
                depthMask = DepthMaskGenerator.generateMask(
                    context = context,
                    source = workingBitmap,
                    focusX = portraitFocusX,
                    focusY = portraitFocusY
                )
            }

            // 6. Headless OpenGL ES shader grade (3D LUT + Lib Patcher + SOOC/8ch HSL + Optical Bokeh)
            val glGraded = OffscreenImageRenderer.render(
                source = workingBitmap,
                libPatcher = libPatcher,
                warmTint = warmTint,
                shadowOffset = shadowOffset,
                lut = lut,
                lutIntensity = lutIntensity,
                soocParams = soocParams,
                soocIntensity = soocIntensity,
                depthMask = depthMask,
                aperture = if (applyPortraitBokeh) simulatedAperture else 16f,
                bokehShape = bokehShape,
                focusDepth = 0f
            )
            if (glGraded !== workingBitmap) {
                workingBitmap.recycle()
                workingBitmap = glGraded
            }

            // 7. Optional Watermark Frame
            val effectiveFrameMode = when {
                watermarkFrameMode != WatermarkFrameMode.OFF -> watermarkFrameMode
                enableWatermark && watermarkStyle == WatermarkStyle.MATTE_BLACK -> WatermarkFrameMode.MATTE_BLACK
                enableWatermark -> WatermarkFrameMode.WHITE
                else -> WatermarkFrameMode.OFF
            }
            outputBitmap = if (effectiveFrameMode != WatermarkFrameMode.OFF) {
                drawFrame(
                    src = workingBitmap,
                    exif = sourceExif,
                    mode = effectiveFrameMode,
                    customDeviceLabel = customDeviceLabel,
                    profileTag = profileName,
                    simulatedAperture = if (applyPortraitBokeh) simulatedAperture else null
                )
            } else {
                workingBitmap
            }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val displayName = "LUMINA_$timestamp.jpg"

            val noteTag = buildString {
                append("Profile: ")
                append(profileName)
                if (lut != null) {
                    append(" | LUT: ")
                    append(lut.name)
                }
                if (applyPortraitBokeh) {
                    append(String.format(Locale.US, " | f/%.1f", simulatedAperture))
                }
                if (frames.size > 1) {
                    append(" | HDR+ ")
                    append(frames.size)
                    append("f")
                }
            }

            if (saveToTempFileOnly) {
                val tempFile = File(context.cacheDir, "motion_still_$timestamp.jpg")
                tempFile.outputStream().use { stream ->
                    outputBitmap.compress(Bitmap.CompressFormat.JPEG, 96, stream)
                }
                copyExifAttributesToFile(tempFile, sourceExif, outputBitmap.width, outputBitmap.height, noteTag)
                return@withContext ProcessedCaptureResult(
                    uri = null,
                    displayName = MotionPhotoMuxer.ensureMotionPhotoFileName(displayName),
                    tempJpegFile = tempFile,
                    width = outputBitmap.width,
                    height = outputBitmap.height
                )
            }

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.WIDTH, outputBitmap.width)
                put(MediaStore.Images.Media.HEIGHT, outputBitmap.height)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, MediaStoreRepository.ALBUM_PICTURES)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES
                    ).resolve("LuminaCam")
                    dir.mkdirs()
                    @Suppress("DEPRECATION")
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

            copyExifAttributes(context, uri, sourceExif, outputBitmap.width, outputBitmap.height, noteTag)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null
                )
            }

            // Save Refocus sidecar so user can tap-to-refocus later inside Gallery
            if (applyPortraitBokeh && originalForRefocus != null && depthMask != null) {
                mediaStoreRepository.saveRefocusSidecar(
                    displayName = displayName,
                    original = originalForRefocus,
                    mask = depthMask,
                    aperture = simulatedAperture,
                    bokehShape = bokehShape,
                    focusX = portraitFocusX,
                    focusY = portraitFocusY,
                    focusDepth = 0f
                )
            }

            ProcessedCaptureResult(
                uri = uri,
                displayName = displayName,
                width = outputBitmap.width,
                height = outputBitmap.height
            )
        } catch (oom: OutOfMemoryError) {
            AppCrashLogger.logError("ImagePostProcessor", "OutOfMemoryError during photo processing", oom)
            ProcessedCaptureResult(null, "", "Không đủ bộ nhớ để xử lý ảnh độ phân giải cao")
        } catch (e: Exception) {
            AppCrashLogger.logError("ImagePostProcessor", "Photo processing failed", e)
            ProcessedCaptureResult(null, "", e.localizedMessage ?: "Lỗi xử lý ảnh")
        } finally {
            runCatching {
                if (outputBitmap != null && outputBitmap !== workingBitmap && !outputBitmap.isRecycled) {
                    outputBitmap.recycle()
                }
                if (workingBitmap != null && !workingBitmap.isRecycled) {
                    workingBitmap.recycle()
                }
                if (originalForRefocus != null && !originalForRefocus.isRecycled) {
                    originalForRefocus.recycle()
                }
                if (depthMask != null && !depthMask.isRecycled) {
                    depthMask.recycle()
                }
            }
        }
    }

    fun cropToRatio(src: Bitmap, ratio: Float): Bitmap {
        val w = src.width
        val h = src.height
        val current = w.toFloat() / h.toFloat()
        return if (current > ratio) {
            val newW = (h * ratio).roundToInt().coerceIn(1, w)
            val x = (w - newW) / 2
            Bitmap.createBitmap(src, x, 0, newW, h)
        } else {
            val newH = (w / ratio).roundToInt().coerceIn(1, h)
            val y = (h - newH) / 2
            Bitmap.createBitmap(src, 0, y, w, newH)
        }
    }

    fun drawFrame(
        src: Bitmap,
        exif: ExifInterface?,
        mode: WatermarkFrameMode,
        customDeviceLabel: String,
        profileTag: String,
        simulatedAperture: Float? = null
    ): Bitmap {
        if (mode == WatermarkFrameMode.OFF) return src
        val isDark = mode == WatermarkFrameMode.MATTE_BLACK
        val isShotByLumina = mode == WatermarkFrameMode.SHOT_BY_LUMINA
        val isQusin = mode == WatermarkFrameMode.QUSIN
        val bgColor = when {
            isQusin -> "#0D0D11".toColorInt()
            isDark -> "#121214".toColorInt()
            else -> Color.WHITE
        }
        val titleColor = when {
            isQusin -> "#F5DFB0".toColorInt()
            isDark -> "#F7F7F8".toColorInt()
            else -> "#111113".toColorInt()
        }
        val subColor = when {
            isQusin -> "#ABA69B".toColorInt()
            isDark -> "#9A9AA3".toColorInt()
            else -> "#6E6E77".toColorInt()
        }
        val dividerColor = when {
            isQusin -> "#D9B36C".toColorInt()
            isDark -> "#2A2A30".toColorInt()
            else -> "#E3E3E8".toColorInt()
        }

        val w = src.width
        val h = src.height
        val sidePad = when {
            isQusin -> (w * 0.038f).roundToInt().coerceAtLeast(24)
            isShotByLumina -> (w * 0.04f).roundToInt().coerceAtLeast(24)
            else -> (w * 0.026f).roundToInt().coerceAtLeast(18)
        }
        val topPad = sidePad
        val bottomPad = when {
            isQusin -> max((h * 0.145f).roundToInt(), 152)
            isShotByLumina -> max((h * 0.13f).roundToInt(), 132)
            else -> max((h * 0.115f).roundToInt(), 120)
        }

        val framed = createBitmap(w + sidePad * 2, h + topPad + bottomPad)
        val canvas = Canvas(framed)
        canvas.drawColor(bgColor)
        canvas.drawBitmap(src, sidePad.toFloat(), topPad.toFloat(), null)

        val textCenterY = topPad + h + bottomPad * (if (isShotByLumina) 0.48f else 0.44f)
        val leftX = sidePad.toFloat() + w * 0.01f
        val rightX = sidePad.toFloat() + w * 0.99f

        val model = customDeviceLabel.trim().ifBlank {
            (exif?.getAttribute(ExifInterface.TAG_MODEL) ?: Build.MODEL).trim()
        }
        val make = (exif?.getAttribute(ExifInterface.TAG_MAKE) ?: Build.MANUFACTURER).uppercase(Locale.US)
        val focal = exif?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN)
        val fNum = simulatedAperture?.toDouble() ?: exif?.getAttributeDouble(ExifInterface.TAG_F_NUMBER, Double.NaN)
        val exposure = exif?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, Double.NaN)
        val iso = exif?.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
        val dateStr = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?.replaceFirst(":", ".")?.replaceFirst(":", ".")
            ?: SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.US).format(Date())

        val statsParts = buildList {
            if (focal != null && !focal.isNaN() && focal > 0) add(String.format(Locale.US, "%.0fmm", focal))
            if (fNum != null && !fNum.isNaN() && fNum > 0) add(String.format(Locale.US, "f/%.1f", fNum))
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

        if (isQusin) {
            // Hairline champagne-gold frame border around the photo
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dividerColor
                style = Paint.Style.STROKE
                strokeWidth = (w * 0.0022f).coerceAtLeast(2f)
                alpha = 185
            }
            val inset = (borderPaint.strokeWidth / 2f)
            canvas.drawRect(
                sidePad.toFloat() - inset,
                topPad.toFloat() - inset,
                (sidePad + w).toFloat() + inset,
                (topPad + h).toFloat() + inset,
                borderPaint
            )

            val centerX = framed.width / 2f
            val brandSize = (w * 0.036f).coerceIn(30f, 108f)
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = titleColor
                textSize = brandSize
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.08f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val brandY = topPad + h + bottomPad * 0.43f
            val brandLabel = "Qusin 💫"
            val halfBrandW = brandPaint.measureText(brandLabel) / 2f
            val lineGap = (w * 0.025f).coerceAtLeast(14f)
            val lineLen = (w * 0.08f).coerceAtLeast(36f)
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dividerColor
                strokeWidth = (w * 0.002f).coerceAtLeast(2f)
                alpha = 190
            }
            val midY = brandY - brandSize * 0.30f
            canvas.drawLine(centerX - halfBrandW - lineGap - lineLen, midY, centerX - halfBrandW - lineGap, midY, accentPaint)
            canvas.drawLine(centerX + halfBrandW + lineGap, midY, centerX + halfBrandW + lineGap + lineLen, midY, accentPaint)
            canvas.drawText(brandLabel, centerX, brandY, brandPaint)

            val centerSub = Paint(subPaint).apply {
                textAlign = Paint.Align.CENTER
                textSize = (w * 0.0175f).coerceIn(15f, 52f)
            }
            canvas.drawText("$model  ·  $statsLine", centerX, brandY + brandSize * 0.72f, centerSub)
            val metaLine = Paint(centerSub).apply {
                color = "#868178".toColorInt()
                textSize = (w * 0.015f).coerceIn(13f, 44f)
            }
            canvas.drawText("$profileTag  ·  $dateStr", centerX, brandY + brandSize * 1.32f, metaLine)
        } else if (isShotByLumina) {
            val centerPaint = Paint(titlePaint).apply { textAlign = Paint.Align.CENTER }
            val centerSub = Paint(subPaint).apply { textAlign = Paint.Align.CENTER }
            canvas.drawText("Shot by Lumina  ·  $model", framed.width / 2f, textCenterY, centerPaint)
            canvas.drawText("$statsLine  ·  $profileTag", framed.width / 2f, textCenterY + subSize * 1.5f, centerSub)
        } else {
            val rightTitlePaint = Paint(titlePaint).apply { textAlign = Paint.Align.RIGHT }
            val rightSubPaint = Paint(subPaint).apply { textAlign = Paint.Align.RIGHT }
            val dotRadius = titleSize * 0.24f
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = "#E02020".toColorInt() }
            canvas.drawCircle(leftX + dotRadius, textCenterY - dotRadius * 1.15f, dotRadius, dotPaint)
            canvas.drawText(model, leftX + dotRadius * 3.1f, textCenterY, titlePaint)
            canvas.drawText("$make · $profileTag", leftX + dotRadius * 3.1f, textCenterY + subSize * 1.48f, subPaint)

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
        }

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

    private fun copyExifAttributesToFile(
        destFile: File,
        sourceExif: ExifInterface?,
        width: Int,
        height: Int,
        userComment: String
    ) {
        runCatching {
            val destExif = ExifInterface(destFile.absolutePath)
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
