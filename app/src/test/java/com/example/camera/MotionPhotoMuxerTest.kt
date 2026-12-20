package com.example.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class MotionPhotoMuxerTest {

    /**
     * Minimal valid JPEG container with SOI, APP0 (JFIF), APP1 (EXIF), SOS, entropy byte, and EOI.
     */
    private fun buildSampleJpeg(): ByteArray {
        val out = ByteArrayOutputStream()
        // SOI
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
        // APP0 (JFIF) length = 2 + 6 = 8
        out.write(byteArrayOf(0xFF.toByte(), 0xE0.toByte(), 0x00, 0x08))
        out.write("JFIF\u0000\u0001".toByteArray(Charsets.ISO_8859_1))
        // APP1 (EXIF) length = 2 + 6 = 8
        out.write(byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0x00, 0x08))
        out.write("Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1))
        // SOS (Start of Scan)
        out.write(byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0x00, 0x04, 0x01, 0x02))
        // Dummy image payload
        out.write(byteArrayOf(0x11, 0x22, 0x33, 0x44))
        // EOI
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return out.toByteArray()
    }

    @Test
    fun ensureMotionPhotoFileName_appendsMpSuffix() {
        assertEquals("LUMINA_20261220_MP.jpg", MotionPhotoMuxer.ensureMotionPhotoFileName("LUMINA_20261220.jpg"))
        assertEquals("LUMINA_20261220_MP.jpg", MotionPhotoMuxer.ensureMotionPhotoFileName("LUMINA_20261220_MP.jpg"))
    }

    @Test
    fun findXmpInsertionOffset_preservesApp0AndExifApp1() {
        val jpeg = buildSampleJpeg()
        // SOI (2) + APP0 (2 + 8 = 10) + APP1 EXIF (2 + 8 = 10) = 22
        assertEquals(22, MotionPhotoMuxer.findXmpInsertionOffset(jpeg))
    }

    @Test
    fun plainJpeg_returnsZeroEmbeddedVideoLength() {
        val jpeg = buildSampleJpeg()
        assertEquals(0L, MotionPhotoMuxer.parseEmbeddedVideoLength(jpeg))
    }

    @Test
    fun muxAndExtract_roundTripsVideoBytesExactly() {
        val jpeg = buildSampleJpeg()
        val fakeMp4Payload = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
            0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08
        )

        val tempDir = kotlin.io.path.createTempDirectory("motion_test").toFile()
        try {
            val mp4File = File(tempDir, "clip.mp4").apply { writeBytes(fakeMp4Payload) }
            val muxedFile = File(tempDir, "LUMINA_TEST_MP.jpg")
            val extractedFile = File(tempDir, "extracted.mp4")

            muxedFile.outputStream().use { out ->
                MotionPhotoMuxer.muxStreams(
                    jpegBytes = jpeg,
                    videoFile = mp4File,
                    output = out,
                    presentationTimestampUs = 0L
                )
            }

            val muxedBytes = muxedFile.readBytes()
            // Still starts with SOI
            assertEquals(0xFF, muxedBytes[0].toInt() and 0xFF)
            assertEquals(0xD8, muxedBytes[1].toInt() and 0xFF)

            // Embedded length parsed from XMP matches exact MP4 byte length
            assertEquals(fakeMp4Payload.size.toLong(), MotionPhotoMuxer.parseEmbeddedVideoLength(muxedBytes))

            // Extraction produces identical bytes
            assertTrue(MotionPhotoMuxer.extractVideoFromFile(muxedFile, extractedFile))
            assertArrayEquals(fakeMp4Payload, extractedFile.readBytes())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun findXmpInsertionOffset_rejectsNonJpeg() {
        MotionPhotoMuxer.findXmpInsertionOffset(byteArrayOf(0x00, 0x01, 0x02, 0x03))
    }
}
