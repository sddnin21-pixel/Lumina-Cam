package com.example.data.repository

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import com.example.camera.MotionPhotoMuxer
import com.example.data.model.BokehShape
import com.example.data.model.ExifMetadata
import com.example.data.model.MediaItem
import com.example.data.model.RefocusSidecarMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class DeleteResult {
    data object Deleted : DeleteResult()
    data class NeedsConfirmation(val intentSender: IntentSender) : DeleteResult()
    data class Error(val message: String) : DeleteResult()
}

class MediaStoreRepository(private val context: Context) {

    companion object {
        const val ALBUM_PICTURES = "Pictures/LuminaCam"
        const val ALBUM_MOVIES = "Movies/LuminaCam"
    }

    private val refocusCacheDir: File
        get() = File(context.filesDir, "refocus_cache").apply { mkdirs() }

    suspend fun loadGalleryItems(): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        items.addAll(queryImages())
        items.addAll(queryVideos())
        deduplicateGalleryItems(items)
    }

    internal fun deduplicateGalleryItems(items: List<MediaItem>): List<MediaItem> =
        items
            .filter { it.sizeBytes > 0L }
            .distinctBy { it.uri }
            .distinctBy { Triple(it.isVideo, it.displayName.lowercase(Locale.US), it.sizeBytes) }
            .sortedByDescending { maxOf(it.dateAddedSec, it.dateModifiedSec) }

    private fun queryImages(): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.MIME_TYPE)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
        }.toTypedArray()

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Images.Media.IS_PENDING} = 0 AND ${MediaStore.Images.Media.SIZE} > 0"
        } else {
            "${MediaStore.Images.Media.DATA} LIKE ? AND ${MediaStore.Images.Media.SIZE} > 0"
        }
        val selectionArgs = arrayOf("%LuminaCam%")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol) ?: "IMG_$id.jpg"
                    val uri = ContentUris.withAppendedId(collection, id)
                    val sizeBytes = cursor.getLong(sizeCol)
                    if (sizeBytes <= 0L) continue
                    val isMotion = displayName.endsWith("MP.jpg", ignoreCase = true) &&
                        MotionPhotoMuxer.readEmbeddedVideoLength(context, uri, sizeBytes) > 0L
                    result.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = displayName,
                            mimeType = cursor.getString(mimeCol) ?: "image/jpeg",
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = sizeBytes,
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            isVideo = false,
                            hasRefocusData = hasRefocusSidecar(displayName),
                            isMotionPhoto = isMotion,
                            dateModifiedSec = cursor.getLong(modCol)
                        )
                    )
                }
            }
        }
        return result
    }

    private fun queryVideos(): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0 AND ${MediaStore.Video.Media.SIZE} > 0"
        } else {
            "${MediaStore.Video.Media.DATA} LIKE ? AND ${MediaStore.Video.Media.SIZE} > 0"
        }
        val selectionArgs = arrayOf("%LuminaCam%")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val sizeBytes = cursor.getLong(sizeCol)
                    if (sizeBytes <= 0L) continue
                    val uri = ContentUris.withAppendedId(collection, id)
                    result.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "VID_$id.mp4",
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = sizeBytes,
                            durationMs = cursor.getLong(durCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            isVideo = true,
                            dateModifiedSec = cursor.getLong(modCol)
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun importImageToGallery(sourceUri: Uri): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val displayName = "LUMINA_IMP_$timestamp.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM_PICTURES)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "LuminaCam"
                    ).apply { mkdirs() }
                    @Suppress("DEPRECATION")
                    put(MediaStore.Images.Media.DATA, File(dir, displayName).absolutePath)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val destUri = context.contentResolver.insert(collection, values)
                ?: error("Không tạo được bản ghi thư viện")
            try {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    context.contentResolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output)
                    } ?: error("Không mở được luồng ghi")
                } ?: error("Không mở được ảnh nguồn")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    }
                    context.contentResolver.update(destUri, done, null, null)
                }
                destUri
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(destUri, null, null) }
                throw e
            }
        }
    }

    suspend fun saveEditedBitmap(
        bitmap: Bitmap,
        displayNamePrefix: String = "LUMINA_EDIT",
        note: String = ""
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val displayName = "${displayNamePrefix}_$timestamp.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM_PICTURES)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "LuminaCam"
                    ).apply { mkdirs() }
                    @Suppress("DEPRECATION")
                    put(MediaStore.Images.Media.DATA, File(dir, displayName).absolutePath)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val destUri = context.contentResolver.insert(collection, values)
                ?: error("Không lưu được ảnh chỉnh sửa")
            try {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                } ?: error("Không mở được luồng ghi")
                if (note.isNotBlank()) {
                    runCatching {
                        context.contentResolver.openFileDescriptor(destUri, "rw")?.use { pfd ->
                            val exif = ExifInterface(pfd.fileDescriptor)
                            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, note)
                            exif.saveAttributes()
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.update(
                        destUri,
                        ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                        null,
                        null
                    )
                }
                destUri
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(destUri, null, null) }
                throw e
            }
        }
    }

    suspend fun overwriteBitmap(targetUri: Uri, bitmap: Bitmap): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } ?: error("Không ghi đè được ảnh")
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
                }
                context.contentResolver.update(targetUri, values, null, null)
            }
            Unit
        }
    }

    suspend fun loadBitmapFromUri(uri: Uri, maxDim: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }

    // ---- Refocus Sidecar (DSLR Bokeh depth metadata) ----

    private fun sidecarKey(displayName: String): String =
        displayName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)

    fun hasRefocusSidecar(displayName: String): Boolean {
        val meta = File(refocusCacheDir, "${sidecarKey(displayName)}.json")
        return meta.exists()
    }

    suspend fun saveRefocusSidecar(
        displayName: String,
        original: Bitmap,
        mask: Bitmap,
        aperture: Float,
        bokehShape: BokehShape,
        focusX: Float,
        focusY: Float,
        focusDepth: Float = 0f
    ): Result<RefocusSidecarMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val key = sidecarKey(displayName)
            val origFile = File(refocusCacheDir, "${key}_orig.jpg")
            val maskFile = File(refocusCacheDir, "${key}_mask.png")
            val metaFile = File(refocusCacheDir, "$key.json")

            origFile.outputStream().use { original.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            maskFile.outputStream().use { mask.compress(Bitmap.CompressFormat.PNG, 100, it) }

            val meta = RefocusSidecarMeta(
                originalPath = origFile.absolutePath,
                maskPath = maskFile.absolutePath,
                aperture = aperture,
                bokehShape = bokehShape,
                focusX = focusX,
                focusY = focusY,
                focusDepth = focusDepth
            )
            val json = JSONObject().apply {
                put("originalPath", meta.originalPath)
                put("maskPath", meta.maskPath)
                put("aperture", meta.aperture.toDouble())
                put("bokehShape", meta.bokehShape.name)
                put("focusX", meta.focusX.toDouble())
                put("focusY", meta.focusY.toDouble())
                put("focusDepth", meta.focusDepth.toDouble())
            }
            metaFile.writeText(json.toString(2), Charsets.UTF_8)
            meta
        }
    }

    suspend fun loadRefocusSidecar(displayName: String): RefocusSidecarMeta? = withContext(Dispatchers.IO) {
        val metaFile = File(refocusCacheDir, "${sidecarKey(displayName)}.json")
        if (!metaFile.exists()) return@withContext null
        runCatching {
            val obj = JSONObject(metaFile.readText(Charsets.UTF_8))
            RefocusSidecarMeta(
                originalPath = obj.getString("originalPath"),
                maskPath = obj.getString("maskPath"),
                aperture = obj.optDouble("aperture", 2.8).toFloat(),
                bokehShape = runCatching { BokehShape.valueOf(obj.optString("bokehShape")) }
                    .getOrDefault(BokehShape.CIRCULAR),
                focusX = obj.optDouble("focusX", 0.5).toFloat(),
                focusY = obj.optDouble("focusY", 0.45).toFloat(),
                focusDepth = obj.optDouble("focusDepth", 0.0).toFloat()
            )
        }.getOrNull()
    }

    suspend fun loadThumbnail(item: MediaItem, sizePx: Int = 256): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(item.uri, Size(sizePx, sizePx), null)
                } else if (item.isVideo) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, item.uri)
                        retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        retriever.release()
                    }
                } else {
                    loadBitmapFromUri(item.uri, sizePx)
                }
            }.getOrNull()
        }

    suspend fun readExifMetadata(item: MediaItem): ExifMetadata = withContext(Dispatchers.IO) {
        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        val fallbackDate = dateFormat.format(Date(item.dateAddedSec * 1000L))
        val sizeStr = formatFileSize(item.sizeBytes)
        val resStr = if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else "—"
        val formatStr = item.mimeType.substringAfter('/').uppercase(Locale.US)

        if (item.isVideo) {
            val slatePart = item.displayName.substringBeforeLast('.')
                .takeIf { it.contains("_S") && it.contains("_T") } ?: "—"
            val isLive = item.displayName.startsWith("LUMINA_LIVE")
            return@withContext ExifMetadata(
                resolution = resStr,
                fileSize = sizeStr,
                format = if (isLive) "LIVE MP4" else formatStr,
                dateTime = fallbackDate,
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                slateOrCodec = if (isLive) "Live Photo 3s · MP4" else "$slatePart · MP4"
            )
        }

        runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, item.width)
                val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, item.height)
                val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN)
                val fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, Double.NaN)
                val exposure = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, Double.NaN)
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                val dt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: fallbackDate
                val make = exif.getAttribute(ExifInterface.TAG_MAKE) ?: Build.MANUFACTURER
                val model = exif.getAttribute(ExifInterface.TAG_MODEL) ?: Build.MODEL
                val comment = exif.getAttribute(ExifInterface.TAG_USER_COMMENT)

                ExifMetadata(
                    resolution = if (w > 0 && h > 0) "$w × $h" else resStr,
                    fileSize = sizeStr,
                    format = if (item.isMotionPhoto) "MOTION JPG" else formatStr,
                    focalLength = if (!focal.isNaN() && focal > 0) {
                        String.format(Locale.US, "%.1f mm", focal)
                    } else "—",
                    aperture = if (!fNumber.isNaN() && fNumber > 0) {
                        String.format(Locale.US, "f/%.1f", fNumber)
                    } else "—",
                    shutterSpeed = if (!exposure.isNaN() && exposure > 0) {
                        formatExposureTime(exposure)
                    } else "—",
                    iso = if (!iso.isNullOrBlank()) "ISO $iso" else "—",
                    dateTime = dt,
                    device = "$make $model".trim(),
                    profileOrLut = comment?.takeIf { it.isNotBlank() } ?: "—",
                    slateOrCodec = if (item.isMotionPhoto) "Motion Photo 1.0 (MP4 nhúng)" else "JPEG 96%"
                )
            }
        }.getOrNull() ?: ExifMetadata(
            resolution = resStr,
            fileSize = sizeStr,
            format = formatStr,
            dateTime = fallbackDate,
            device = "${Build.MANUFACTURER} ${Build.MODEL}"
        )
    }

    fun deleteItem(item: MediaItem): DeleteResult {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pi: PendingIntent =
                    MediaStore.createDeleteRequest(context.contentResolver, listOf(item.uri))
                DeleteResult.NeedsConfirmation(pi.intentSender)
            } else {
                val rows = context.contentResolver.delete(item.uri, null, null)
                if (rows > 0) DeleteResult.Deleted else DeleteResult.Error("Không thể xóa tệp")
            }
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                DeleteResult.NeedsConfirmation(e.userAction.actionIntent.intentSender)
            } else {
                DeleteResult.Error(e.localizedMessage ?: "Lỗi quyền xóa tệp")
            }
        } catch (e: Exception) {
            DeleteResult.Error(e.localizedMessage ?: "Không thể xóa tệp")
        }
    }

    fun buildShareIntent(item: MediaItem): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, item.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildOpenVideoIntent(item: MediaItem): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Extracts a Motion Photo's embedded MP4 into app cache for smooth inline playback.
     */
    suspend fun extractMotionPhotoToCache(item: MediaItem): File? = withContext(Dispatchers.IO) {
        if (!item.isMotionPhoto) return@withContext null
        val cacheDir = File(context.cacheDir, "motion_preview").apply { mkdirs() }
        val target = File(cacheDir, "preview_${item.id}.mp4")
        if (target.exists() && target.length() > 0L) return@withContext target
        val ok = MotionPhotoMuxer.extractVideoToCache(
            context = context,
            uri = item.uri,
            knownFileSize = item.sizeBytes,
            destFile = target
        )
        if (ok) target else {
            runCatching { target.delete() }
            null
        }
    }

    /**
     * Saves a still JPEG temp file to `Pictures/LuminaCam` as a fallback when Motion Photo video fails.
     */
    suspend fun saveJpegFileToPictures(jpegFile: File, displayName: String): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = displayName.replace(Regex("_?MP(?=\\.jpg$)", RegexOption.IGNORE_CASE), "")
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, ALBUM_PICTURES)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "LuminaCam"
                    ).apply { mkdirs() }
                    @Suppress("DEPRECATION")
                    put(MediaStore.Images.Media.DATA, File(dir, safeName).absolutePath)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val destUri = context.contentResolver.insert(collection, values)
                ?: error("Không tạo được ảnh tĩnh dự phòng")
            try {
                jpegFile.inputStream().use { input ->
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        input.copyTo(out)
                    } ?: error("Không mở được luồng ghi ảnh")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.update(
                        destUri,
                        ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                        null,
                        null
                    )
                }
                destUri
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(destUri, null, null) }
                throw e
            }
        }
    }

    /**
     * Exports a Motion Photo's embedded MP4 into `Movies/LuminaCam` for platforms like TikTok
     * that do not natively parse Android XMP Motion Photo containers.
     */
    suspend fun exportMotionPhotoVideo(item: MediaItem): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val cachedVideo = extractMotionPhotoToCache(item)
                ?: error("Không tìm thấy luồng video trong ảnh Motion Photo")
            val baseName = item.displayName.substringBeforeLast('.')
            val exportName = "${baseName}_EXPORT.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, exportName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, ALBUM_MOVIES)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                        "LuminaCam"
                    ).apply { mkdirs() }
                    @Suppress("DEPRECATION")
                    put(MediaStore.Video.Media.DATA, File(dir, exportName).absolutePath)
                }
            }
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            // Return existing exported MP4 if already created to prevent duplicates
            val existingUri = runCatching {
                context.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.SIZE),
                    "${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.SIZE} > 0",
                    arrayOf(exportName),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        ContentUris.withAppendedId(collection, cursor.getLong(0))
                    } else null
                }
            }.getOrNull()
            if (existingUri != null) return@runCatching existingUri

            val destUri = context.contentResolver.insert(collection, values)
                ?: error("Không tạo được tệp MP4 xuất ra")
            try {
                cachedVideo.inputStream().use { input ->
                    context.contentResolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output)
                    } ?: error("Không mở được luồng ghi MP4")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.update(
                        destUri,
                        ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                        null,
                        null
                    )
                }
                destUri
            } catch (e: Exception) {
                runCatching { context.contentResolver.delete(destUri, null, null) }
                throw e
            }
        }
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb)
        }
    }

    private fun formatExposureTime(seconds: Double): String {
        return if (seconds >= 0.5) {
            String.format(Locale.US, "%.1fs", seconds)
        } else {
            val denom = (1.0 / seconds).toInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }
}
