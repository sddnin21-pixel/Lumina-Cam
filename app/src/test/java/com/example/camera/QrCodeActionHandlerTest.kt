package com.example.camera

import android.graphics.Rect
import com.example.data.model.AnamorphicFactor
import com.example.data.model.AspectRatioOption
import com.example.data.model.QrContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QrCodeActionHandlerTest {

    @Test
    fun parseUrl_extractsHostAndAction() {
        val qr = QrCodeActionHandler.parseQrContent("https://www.example.com/menu?id=1")
        assertEquals(QrContentType.URL, qr.contentType)
        assertEquals("example.com", qr.displayTitle)
        assertEquals("Mở liên kết", qr.actionLabel)
    }

    @Test
    fun parseWifi_handlesEscapedCharacters() {
        val qr = QrCodeActionHandler.parseQrContent("""WIFI:T:WPA;S:Cafe\;VN;P:pass\:123\\ok;;""")
        assertEquals(QrContentType.WIFI, qr.contentType)
        assertEquals("Cafe;VN", qr.displayTitle)
        assertEquals("pass:123\\ok", qr.wifiPassword)
        assertEquals("Sao chép mật khẩu", qr.actionLabel)
    }

    @Test
    fun parseContactCalendarAndSchemes() {
        assertEquals(QrContentType.PHONE, QrCodeActionHandler.parseQrContent("tel:+84901234567").contentType)
        assertEquals(QrContentType.SMS, QrCodeActionHandler.parseQrContent("SMSTO:0901234567:Hello").contentType)
        assertEquals(QrContentType.EMAIL, QrCodeActionHandler.parseQrContent("mailto:test@example.com").contentType)
        assertEquals(QrContentType.GEO, QrCodeActionHandler.parseQrContent("geo:10.77,106.70").contentType)
        assertEquals(
            QrContentType.CONTACT,
            QrCodeActionHandler.parseQrContent("BEGIN:VCARD\nFN:Nguyen Van A\nEND:VCARD").contentType
        )
        assertEquals(
            QrContentType.CALENDAR,
            QrCodeActionHandler.parseQrContent("BEGIN:VEVENT\nSUMMARY:Hop nhom\nEND:VEVENT").contentType
        )
        val textQr = QrCodeActionHandler.parseQrContent("Xin chao Lumina")
        assertEquals(QrContentType.TEXT, textQr.contentType)
        assertEquals("Sao chép", textQr.actionLabel)
    }

    @Test
    fun mapSensorCenterToViewfinder_rotates90AndHandlesInvalidBounds() {
        assertNull(
            QrCodeActionHandler.mapSensorCenterToViewfinder(
                box = null,
                imageWidth = 640,
                imageHeight = 480,
                rotationDegrees = 90,
                isFrontCamera = false,
                aspectRatio = AspectRatioOption.RATIO_4_3,
                anamorphicFactor = AnamorphicFactor.X1_0
            )
        )

        // Box at sensor top-right (x=480..640, y=0..120) rotated 90 deg CW -> near bottom-right
        val mapped = QrCodeActionHandler.mapSensorCenterToViewfinder(
            box = Rect(480, 0, 640, 120),
            imageWidth = 640,
            imageHeight = 480,
            rotationDegrees = 90,
            isFrontCamera = false,
            aspectRatio = AspectRatioOption.RATIO_4_3,
            anamorphicFactor = AnamorphicFactor.X1_0
        )
        assertNotNull(mapped)
        val (nx, ny) = mapped!!
        // rawCx = 560/640 = 0.875, rawCy = 60/480 = 0.125 -> rot90: nx = 1 - 0.125 = 0.875, ny = 0.875
        assertEquals(0.875f, nx, 0.02f)
        assertEquals(0.875f, ny, 0.02f)
    }

    @Test
    fun mapSensorRectToViewfinder_returnsNormalizedBoundsAndWidth() {
        val rect = QrCodeActionHandler.mapSensorRectToViewfinder(
            box = Rect(160, 120, 480, 360),
            imageWidth = 640,
            imageHeight = 480,
            rotationDegrees = 90,
            isFrontCamera = false,
            aspectRatio = AspectRatioOption.RATIO_4_3,
            anamorphicFactor = AnamorphicFactor.X1_0
        )
        assertNotNull(rect)
        assertEquals(0.5f, rect!!.centerX, 0.02f)
        assertEquals(0.5f, rect.centerY, 0.02f)
        assertEquals(0.5f, rect.widthFraction, 0.02f)
    }

    @Test
    fun computeQrAutoZoomTarget_zoomsOnlyWhenSmallAndWithinBounds() {
        // Already large enough -> null
        assertNull(
            QrCodeActionHandler.computeQrAutoZoomTarget(
                boxWidthFraction = 0.35f,
                currentZoom = 1f,
                minZoom = 1f,
                maxZoom = 8f
            )
        )
        // Small QR -> gently zoom in, clamped to maxAutoZoom (3.2x)
        val zoomed = QrCodeActionHandler.computeQrAutoZoomTarget(
            boxWidthFraction = 0.14f,
            currentZoom = 1f,
            minZoom = 0.6f,
            maxZoom = 10f
        )
        assertNotNull(zoomed)
        assertEquals(2.43f, zoomed!!, 0.15f)
        // Already at cap -> null
        assertNull(
            QrCodeActionHandler.computeQrAutoZoomTarget(
                boxWidthFraction = 0.10f,
                currentZoom = 3.2f,
                minZoom = 1f,
                maxZoom = 10f
            )
        )
    }
}
