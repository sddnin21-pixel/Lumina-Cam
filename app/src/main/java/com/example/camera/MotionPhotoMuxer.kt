package com.example.camera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.repository.MediaStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * Muxes and reads Android Motion Photo Format 1.0 containers (JPEG + XMP APP1 + appended MP4).
 *
 * Structure:
 *  - Standard JPEG starting with SOI (0xFF 0xD8), preserving existing APP0 (JFIF) and APP1 (EXIF)
 *  - XMP APP1 segment (0xFF 0xE1 + uint16 length + "http://ns.adobe.com/xap/1.0/\0" + UTF-8 XML)
 *    containing Google Motion Photo 1.0 Container Directory and legacy MicroVideo tags
 *  - Remainder of the JPEG up to EOI (0xFF 0xD9)
 *  - Raw MP4 bytes appended directly after EOI with zero trailing bytes
 */
object MotionPhotoMuxer {

    private const val XMP_NAMESPACE_HEADER = "http://ns.adobe.com/xap/1.0/\u0000"
    private const val MAX_XMP_SCAN_BYTES = 256 * 1024
    private const val COPY_BUFFER_SIZE = 8 * 1024

    // Official Container Directory regex (case-insensitive) for Item:Length
    private val CONTAINER_MOTION_PHOTO_ITEM_REGEX = Regex(
        """<Container:Item[^>]*Item:Semantic="MotionPhoto"[^>]*Item:Length="(\d+)"|<Container:Item[^>]*Item:Length="(\d+)"[^>]*Item:Semantic="MotionPhoto"""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    // Legacy MicroVideo v1 offset attribute fallback
    private val MICRO_VIDEO_OFFSET_REGEX = Regex(
        """MicroVideoOffset="(\d+)"""",
        RegexOption.IGNORE_CASE
    )

    // Attribute form used inside rdf:li/Container:Item elements or standalone XMP tags
    private val ITEM_LENGTH_REGEX = Regex("""Item:Length="(\d+)"""", RegexOption.IGNORE_CASE)
    private val MOTION_PHOTO_FLAG_REGEX = Regex(
        """(?:GCamera|Camera):MotionPhoto="1"""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Builds the Motion Photo 1.0 XMP XML payload for a JPEG container with an appended MP4.
     *
     * Uses the official `http://ns.google.com/photos/1.0/camera/` namespace URI with the `GCamera:`
     * prefix for broad compatibility across modern Motion Photo 1.0 readers (Google Photos, Android
     * Gallery) as well as older MicroVideo v1 parsers.
     */
    fun buildMotionPhotoXmp(
        videoLengthBytes: Long,
        presentationTimestampUs: Long = 0L
    ): String {
        require(videoLengthBytes > 0L) { "videoLengthBytes must be positive" }
        val ts = presentationTimestampUs.coerceAtLeast(0L)
        return """
            <x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Adobe XMP Core 5.1.0-jc003">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about=""
                    xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
                    xmlns:Container="http://ns.google.com/photos/1.0/container/"
                    xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
                    GCamera:MotionPhoto="1"
                    GCamera:MotionPhotoVersion="1"
                    GCamera:MotionPhotoPresentationTimestampUs="$ts"
                    GCamera:MicroVideo="1"
                    GCamera:MicroVideoVersion="1"
                    GCamera:MicroVideoOffset="$videoLengthBytes"
                    GCamera:MicroVideoPresentationTimestampUs="$ts">
                  <Container:Directory>
                    <rdf:Seq>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                            Item:Mime="image/jpeg"
                            Item:Semantic="Primary"
                            Item:Length="0"
                            Item:Padding="0"/>
                      </rdf:li>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                            Item:Mime="video/mp4"
                            Item:Semantic="MotionPhoto"
                            Item:Length="$videoLengthBytes"
                            Item:Padding="0"/>
                      </rdf:li>
                    </rdf:Seq>
                  </Container:Directory>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
    }

    /**
     * Wraps raw XMP XML text into a JPEG APP1 segment (`FF E1` + big-endian length + header + XML).
     */
    fun buildJpegXmpApp1Segment(xmpXml: String): ByteArray {
        val headerBytes = XMP_NAMESPACE_HEADER.toByteArray(StandardCharsets.ISO_8859_1)
        val xmlBytes = xmpXml.toByteArray(StandardCharsets.UTF_8)
        val payloadLength = headerBytes.size + xmlBytes.size
        val segmentLengthField = payloadLength + 2
        require(segmentLengthField <= 0xFFFF) { "XMP APP1 segment exceeds 65535 bytes ($segmentLengthField)" }

        val out = ByteArrayOutputStream(2 + 2 + payloadLength)
        out.write(0xFF)
        out.write(0xE1)
        out.write((segmentLengthField ushr 8) and 0xFF)
        out.write(segmentLengthField and 0xFF)
        out.write(headerBytes)
        out.write(xmlBytes)
        return out.toByteArray()
    }

    /**
     * Finds the byte index in [jpegBytes] where a new XMP APP1 segment should be inserted:
     * immediately after SOI (`FF D8`) and any leading APP0 (`FF E0`) / non-XMP APP1 (`FF E1`)
     * segments, so JFIF and EXIF stay in standard order.
     */
    fun findXmpInsertionOffset(jpegBytes: ByteArray): Int {
        if (jpegBytes.size < 2 ||
            (jpegBytes[0].toInt() and 0xFF) != 0xFF ||
            (jpegBytes[1].toInt() and 0xFF) != 0xD8
        ) {
            throw IllegalArgumentException("Input is not a valid JPEG (missing SOI marker)")
        }

        var pos = 2
        while (pos + 3 < jpegBytes.size) {
            val markerPrefix = jpegBytes[pos].toInt() and 0xFF
            val marker = jpegBytes[pos + 1].toInt() and 0xFF
            if (markerPrefix != 0xFF) break
            // Stop at SOS (Start Of Scan) or EOI
            if (marker == 0xDA || marker == 0xD9) break
            val segLen = ((jpegBytes[pos + 2].toInt() and 0xFF) shl 8) or
                (jpegBytes[pos + 3].toInt() and 0xFF)
            if (segLen < 2 || pos + 2 + segLen > jpegBytes.size) break
            if (marker == 0xE0 || marker == 0xE1) {
                pos += 2 + segLen
            } else {
                break
            }
        }
        return pos
    }

    /**
     * Muxes a JPEG image file and an MP4 video file into a single Motion Photo output stream.
     * Note: Any EXIF updates on [jpegFile] MUST be completed before calling this method.
     */
    fun muxStreams(
        jpegBytes: ByteArray,
        videoFile: File,
        output: OutputStream,
        presentationTimestampUs: Long = 0L
    ) {
        val videoLength = videoFile.length()
        require(videoLength > 0L) { "Motion video file is empty: ${videoFile.absolutePath}" }

        val insertAt = findXmpInsertionOffset(jpegBytes)
        val xmpSegment = buildJpegXmpApp1Segment(
            buildMotionPhotoXmp(
                videoLengthBytes = videoLength,
                presentationTimestampUs = presentationTimestampUs
            )
        )

        output.write(jpegBytes, 0, insertAt)
        output.write(xmpSegment)
        output.write(jpegBytes, insertAt, jpegBytes.size - insertAt)

        FileInputStream(videoFile).use { videoIn ->
            copyStream(videoIn, output)
        }
        output.flush()
    }

    /**
     * Saves a muxed Motion Photo (`*_MP.jpg`) directly into `MediaStore` under `Pictures/LuminaCam`.
     */
    suspend fun muxToMediaStore(
        context: Context,
        stillJpegFile: File,
        videoFile: File,
        displayName: String,
        width: Int,
        height: Int,
        presentationTimestampUs: Long = 0L
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = ensureMotionPhotoFileName(displayName)
            val jpegBytes = stillJpegFile.readBytes()
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (width > 0) put(MediaStore.Images.Media.WIDTH, width)
                if (height > 0) put(MediaStore.Images.Media.HEIGHT, height)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, MediaStoreRepository.ALBUM_PICTURES)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES
                    ).resolve("LuminaCam").apply { mkdirs() }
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
                ?: error("Không tạo được tệp Motion Photo trong MediaStore")
            try {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    muxStreams(
                        jpegBytes = jpegBytes,
                        videoFile = videoFile,
                        output = out,
                        presentationTimestampUs = presentationTimestampUs
                    )
                } ?: error("Không mở được luồng ghi Motion Photo")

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
     * Ensures the filename complies with Android Motion Photo 1.0 convention (`*MP.jpg`).
     */
    fun ensureMotionPhotoFileName(baseName: String): String {
        val withoutExt = baseName.substringBeforeLast('.')
        val stem = if (withoutExt.endsWith("MP", ignoreCase = true)) {
            withoutExt
        } else {
            "${withoutExt}_MP"
        }
        return "$stem.jpg"
    }

    /**
     * Parses the embedded MP4 byte length from a JPEG file header's XMP metadata.
     * Returns `0L` if the file is not a valid Motion Photo.
     */
    fun parseEmbeddedVideoLength(headerBytes: ByteArray): Long {
        val xmp = extractXmpString(headerBytes) ?: return 0L
        if (!MOTION_PHOTO_FLAG_REGEX.containsMatchIn(xmp) &&
            !xmp.contains("MicroVideo=\"1\"", ignoreCase = true)
        ) {
            return 0L
        }

        val itemMatch = CONTAINER_MOTION_PHOTO_ITEM_REGEX.find(xmp)
        val itemLen = itemMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toLongOrNull()
        if (itemLen != null && itemLen > 0L) return itemLen

        val legacyLen = MICRO_VIDEO_OFFSET_REGEX.find(xmp)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (legacyLen != null && legacyLen > 0L) return legacyLen

        // Last resort: check any MotionPhoto Container:Item block
        val motionIdx = xmp.indexOf("MotionPhoto", ignoreCase = true)
        if (motionIdx >= 0) {
            val window = xmp.substring(motionIdx, (motionIdx + 240).coerceAtMost(xmp.length))
            val fallbackLen = ITEM_LENGTH_REGEX.find(window)?.groupValues?.getOrNull(1)?.toLongOrNull()
            if (fallbackLen != null && fallbackLen > 0L) return fallbackLen
        }
        return 0L
    }

    /**
     * Checks whether a MediaStore image URI contains a valid Motion Photo 1.0 embedded MP4.
     */
    fun readEmbeddedVideoLength(context: Context, uri: Uri, knownFileSize: Long = 0L): Long {
        return runCatching {
            val header = readHeaderBytes(context, uri) ?: return@runCatching 0L
            val videoLen = parseEmbeddedVideoLength(header)
            if (videoLen <= 0L) return@runCatching 0L
            if (knownFileSize > 0L && videoLen >= knownFileSize) return@runCatching 0L
            videoLen
        }.getOrDefault(0L)
    }

    /**
     * Extracts the embedded MP4 from a Motion Photo [file] into [destFile].
     */
    fun extractVideoFromFile(file: File, destFile: File): Boolean {
        val totalLen = file.length()
        if (totalLen <= 0L) return false
        val headerLen = totalLen.coerceAtMost(MAX_XMP_SCAN_BYTES.toLong()).toInt()
        val header = ByteArray(headerLen)
        RandomAccessFile(file, "r").use { raf ->
            raf.readFully(header)
            val videoLen = parseEmbeddedVideoLength(header)
            if (videoLen <= 0L || videoLen >= totalLen) return false
            raf.seek(totalLen - videoLen)
            destFile.outputStream().use { out ->
                val buf = ByteArray(COPY_BUFFER_SIZE)
                var remaining = videoLen
                while (remaining > 0L) {
                    val toRead = remaining.coerceAtMost(buf.size.toLong()).toInt()
                    val read = raf.read(buf, 0, toRead)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    remaining -= read
                }
                out.flush()
            }
            return destFile.length() == videoLen
        }
    }

    /**
     * Extracts the embedded MP4 from a MediaStore Motion Photo [uri] into [destFile].
     */
    suspend fun extractVideoToCache(
        context: Context,
        uri: Uri,
        knownFileSize: Long,
        destFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val header = readHeaderBytes(context, uri) ?: return@runCatching false
            val videoLen = parseEmbeddedVideoLength(header)
            if (videoLen <= 0L) return@runCatching false

            val totalSize = if (knownFileSize > 0L) {
                knownFileSize
            } else {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }
            if (totalSize <= videoLen) return@runCatching false

            val startOffset = totalSize - videoLen
            context.contentResolver.openInputStream(uri)?.use { input ->
                skipFully(input, startOffset)
                destFile.outputStream().use { out ->
                    copyExact(input, out, videoLen)
                }
            } ?: return@runCatching false

            destFile.length() == videoLen
        }.getOrDefault(false)
    }

    private fun extractXmpString(bytes: ByteArray): String? {
        if (bytes.size < 4 ||
            (bytes[0].toInt() and 0xFF) != 0xFF ||
            (bytes[1].toInt() and 0xFF) != 0xD8
        ) {
            return null
        }

        val headerMarker = XMP_NAMESPACE_HEADER.toByteArray(StandardCharsets.ISO_8859_1)
        var pos = 2
        while (pos + 3 < bytes.size) {
            val prefix = bytes[pos].toInt() and 0xFF
            val marker = bytes[pos + 1].toInt() and 0xFF
            if (prefix != 0xFF) break
            if (marker == 0xDA || marker == 0xD9) break
            val segLen = ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            if (segLen < 2) break
            val payloadStart = pos + 4
            val payloadLen = segLen - 2
            if (payloadStart + payloadLen > bytes.size) break
            if (marker == 0xE1 && payloadLen > headerMarker.size) {
                var match = true
                for (i in headerMarker.indices) {
                    if (bytes[payloadStart + i] != headerMarker[i]) {
                        match = false
                        break
                    }
                }
                if (match) {
                    return String(
                        bytes,
                        payloadStart + headerMarker.size,
                        payloadLen - headerMarker.size,
                        StandardCharsets.UTF_8
                    )
                }
            }
            pos = payloadStart + payloadLen
        }
        return null
    }

    private fun readHeaderBytes(context: Context, uri: Uri): ByteArray? {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(COPY_BUFFER_SIZE)
            var total = 0
            while (total < MAX_XMP_SCAN_BYTES) {
                val read = input.read(buf, 0, minOf(buf.size, MAX_XMP_SCAN_BYTES - total))
                if (read <= 0) break
                out.write(buf, 0, read)
                total += read
            }
            out.toByteArray()
        }
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(COPY_BUFFER_SIZE)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(discard, 0, remaining.coerceAtMost(discard.size.toLong()).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
    }

    private fun copyExact(input: InputStream, output: OutputStream, length: Long) {
        val buf = ByteArray(COPY_BUFFER_SIZE)
        var remaining = length
        while (remaining > 0L) {
            val toRead = remaining.coerceAtMost(buf.size.toLong()).toInt()
            val read = input.read(buf, 0, toRead)
            if (read <= 0) break
            output.write(buf, 0, read)
            remaining -= read
        }
        output.flush()
    }

    private fun copyStream(input: InputStream, output: OutputStream) {
        val buf = ByteArray(COPY_BUFFER_SIZE)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            output.write(buf, 0, read)
        }
    }
}
