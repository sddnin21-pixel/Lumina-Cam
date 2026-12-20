package com.example.data.repository

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import com.example.data.model.ExifMetadata
import com.example.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    suspend fun loadGalleryItems(): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        items.addAll(queryImages())
        items.addAll(queryVideos())
        items.sortedByDescending { it.dateAddedSec }
    }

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
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
        }.toTypedArray()

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        } else {
            "${MediaStore.Images.Media.DATA} LIKE ?"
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
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    result.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "IMG_$id.jpg",
                            mimeType = cursor.getString(mimeCol) ?: "image/jpeg",
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            isVideo = false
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
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        } else {
            "${MediaStore.Video.Media.DATA} LIKE ?"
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
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    result.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "VID_$id.mp4",
                            mimeType = cursor.getString(mimeCol) ?: "video/mp4",
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            durationMs = cursor.getLong(durCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            isVideo = true
                        )
                    )
                }
            }
        }
        return result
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
                    null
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
            return@withContext ExifMetadata(
                resolution = resStr,
                fileSize = sizeStr,
                format = formatStr,
                dateTime = fallbackDate,
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                slateOrCodec = "$slatePart · H.264/MP4"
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
                    format = formatStr,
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
                    slateOrCodec = "JPEG 96%"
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
