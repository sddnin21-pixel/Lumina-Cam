package com.example.camera

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import com.example.data.model.AnamorphicFactor
import com.example.data.model.AspectRatioOption
import com.example.data.model.QrContentType
import com.example.data.model.QrDetectionState
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Pure QR payload parser, viewfinder coordinate mapper, and safe Intent launcher.
 * Never uses resolveActivity() (Android 11+ package visibility) and never auto-opens links.
 */
object QrCodeActionHandler {

    fun parseQrContent(raw: String): QrDetectionState {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()

        return when {
            lower.startsWith("http://") || lower.startsWith("https://") -> {
                val host = runCatching { URI(trimmed).host?.removePrefix("www.") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: trimmed.take(28)
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.URL,
                    displayTitle = host.take(30),
                    displaySubtitle = "Liên kết web",
                    actionLabel = "Mở liên kết"
                )
            }

            trimmed.startsWith("WIFI:", ignoreCase = true) -> {
                val fields = parseWifiFields(trimmed.substring(5))
                val ssid = fields["S"]?.takeIf { it.isNotBlank() } ?: "Mạng Wi-Fi"
                val pass = fields["P"]?.takeIf { it.isNotEmpty() }
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.WIFI,
                    displayTitle = ssid.take(28),
                    displaySubtitle = if (pass != null) "Wi-Fi có mật khẩu" else "Wi-Fi mở",
                    actionLabel = if (pass != null) "Sao chép mật khẩu" else "Cài đặt Wi-Fi",
                    wifiPassword = pass
                )
            }

            lower.startsWith("tel:") -> {
                val phone = trimmed.substring(4).trim()
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.PHONE,
                    displayTitle = phone.take(24),
                    displaySubtitle = "Số điện thoại",
                    actionLabel = "Gọi điện"
                )
            }

            lower.startsWith("smsto:") || lower.startsWith("sms:") -> {
                val number = trimmed.substringAfter(':').substringBefore(':')
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.SMS,
                    displayTitle = number.ifBlank { "Tin nhắn SMS" }.take(24),
                    displaySubtitle = "Tin nhắn SMS",
                    actionLabel = "Nhắn tin"
                )
            }

            lower.startsWith("mailto:") || trimmed.startsWith("MATMSG:", ignoreCase = true) -> {
                val addr = if (lower.startsWith("mailto:")) {
                    trimmed.substring(7).substringBefore('?')
                } else {
                    trimmed.substringAfter("TO:", "").substringBefore(';')
                }.ifBlank { "Email" }
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.EMAIL,
                    displayTitle = addr.take(28),
                    displaySubtitle = "Địa chỉ email",
                    actionLabel = "Gửi email"
                )
            }

            lower.startsWith("geo:") -> {
                val coords = trimmed.substring(4).substringBefore('?')
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.GEO,
                    displayTitle = coords.ifBlank { "Vị trí bản đồ" }.take(26),
                    displaySubtitle = "Tọa độ địa lý",
                    actionLabel = "Mở bản đồ"
                )
            }

            trimmed.startsWith("BEGIN:VCARD", ignoreCase = true) ||
                trimmed.startsWith("MECARD:", ignoreCase = true) -> {
                val name = extractContactName(trimmed)
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.CONTACT,
                    displayTitle = name.take(28),
                    displaySubtitle = "Danh bạ",
                    actionLabel = "Lưu danh bạ"
                )
            }

            trimmed.startsWith("BEGIN:VEVENT", ignoreCase = true) -> {
                val summary = trimmed.lineSequence()
                    .firstOrNull { it.startsWith("SUMMARY:", ignoreCase = true) }
                    ?.substringAfter(':')?.trim().orEmpty()
                    .ifBlank { "Sự kiện lịch" }
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.CALENDAR,
                    displayTitle = summary.take(28),
                    displaySubtitle = "Sự kiện lịch",
                    actionLabel = "Thêm lịch"
                )
            }

            else -> {
                val preview = trimmed.replace('\n', ' ').take(32)
                QrDetectionState(
                    rawValue = trimmed,
                    contentType = QrContentType.TEXT,
                    displayTitle = if (trimmed.length > 32) "$preview…" else preview,
                    displaySubtitle = "Văn bản",
                    actionLabel = "Sao chép"
                )
            }
        }
    }

    /**
     * Maps a QR boundingBox center from sensor ImageProxy coordinates into normalized
     * viewfinder coordinates `[0f..1f]`, accounting for rotationDegrees, aspect ratio crop,
     * front-camera mirroring, and Anamorphic de-squeeze. Returns null if dimensions are invalid.
     */
    fun mapSensorCenterToViewfinder(
        box: Rect?,
        imageWidth: Int,
        imageHeight: Int,
        rotationDegrees: Int,
        isFrontCamera: Boolean,
        aspectRatio: AspectRatioOption,
        anamorphicFactor: AnamorphicFactor
    ): Pair<Float, Float>? {
        if (box == null || imageWidth <= 0 || imageHeight <= 0) return null
        val isRotated = rotationDegrees == 90 || rotationDegrees == 270
        val rotW = if (isRotated) imageHeight.toFloat() else imageWidth.toFloat()
        val rotH = if (isRotated) imageWidth.toFloat() else imageHeight.toFloat()
        if (rotW <= 0f || rotH <= 0f) return null

        val rawCx = box.exactCenterX().coerceIn(0f, imageWidth.toFloat()) / imageWidth.toFloat()
        val rawCy = box.exactCenterY().coerceIn(0f, imageHeight.toFloat()) / imageHeight.toFloat()

        var (nx, ny) = when (rotationDegrees) {
            90 -> (1f - rawCy) to rawCx
            180 -> (1f - rawCx) to (1f - rawCy)
            270 -> rawCy to (1f - rawCx)
            else -> rawCx to rawCy
        }

        if (isFrontCamera) {
            nx = 1f - nx
        }

        // Adjust for center-crop aspect ratio inside the viewfinder
        val viewRatio = aspectRatio.ratioValue
        if (viewRatio != null && viewRatio > 0f) {
            val imgRatio = rotW / rotH
            if (imgRatio > viewRatio) {
                val visibleFrac = (viewRatio / imgRatio).coerceIn(0.1f, 1f)
                val cropStart = (1f - visibleFrac) / 2f
                nx = (nx - cropStart) / visibleFrac
            } else if (viewRatio > imgRatio) {
                val visibleFrac = (imgRatio / viewRatio).coerceIn(0.1f, 1f)
                val cropStart = (1f - visibleFrac) / 2f
                ny = (ny - cropStart) / visibleFrac
            }
        }

        // Adjust vertical scale for Anamorphic de-squeeze preview
        val anamorphic = anamorphicFactor.factor
        if (anamorphic > 1.01f) {
            ny = 0.5f + (ny - 0.5f) / anamorphic
        }

        if (nx !in -0.1f..1.1f || ny !in -0.1f..1.1f) return null
        return nx.coerceIn(0.08f, 0.92f) to ny.coerceIn(0.12f, 0.88f)
    }

    /**
     * Executes the user-initiated action for a detected QR code.
     * Returns a short Vietnamese feedback message for status banner display.
     */
    fun performPrimaryAction(context: Context, qr: QrDetectionState): String {
        return when (qr.contentType) {
            QrContentType.URL -> {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(qr.rawValue)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchSafely(context, intent, "Không tìm thấy trình duyệt để mở liên kết")
            }

            QrContentType.WIFI -> {
                val pw = qr.wifiPassword
                val msg = if (!pw.isNullOrEmpty()) {
                    copyToClipboard(context, "Mật khẩu Wi-Fi", pw)
                    "Đã sao chép mật khẩu Wi-Fi"
                } else {
                    "Đang mở cài đặt Wi-Fi"
                }
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                msg
            }

            QrContentType.PHONE -> {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse(qr.rawValue)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchSafely(context, intent, "Không tìm thấy ứng dụng điện thoại")
            }

            QrContentType.SMS -> {
                val normalized = qr.rawValue.replaceFirst(Regex("^SMSTO:", RegexOption.IGNORE_CASE), "smsto:")
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(normalized)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchSafely(context, intent, "Không tìm thấy ứng dụng tin nhắn")
            }

            QrContentType.EMAIL -> {
                val mailUri = if (qr.rawValue.startsWith("mailto:", ignoreCase = true)) {
                    Uri.parse(qr.rawValue)
                } else {
                    Uri.parse("mailto:${qr.displayTitle}")
                }
                val intent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchSafely(context, intent, "Không tìm thấy ứng dụng email")
            }

            QrContentType.GEO -> {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(qr.rawValue)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchSafely(context, intent, "Không tìm thấy ứng dụng bản đồ")
            }

            QrContentType.CONTACT -> {
                val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                    type = ContactsContract.RawContacts.CONTENT_TYPE
                    putExtra(ContactsContract.Intents.Insert.NAME, qr.displayTitle)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val result = launchSafely(context, intent, "Đã sao chép thông tin danh bạ")
                if (result.startsWith("Đã sao chép")) {
                    copyToClipboard(context, "Danh bạ QR", qr.rawValue)
                }
                result
            }

            QrContentType.CALENDAR -> {
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, qr.displayTitle)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchSafely(context, intent, "Không tìm thấy ứng dụng Lịch")
            }

            QrContentType.TEXT -> {
                copyToClipboard(context, "Mã QR", qr.rawValue)
                "Đã sao chép nội dung mã QR"
            }
        }
    }

    fun openWifiSettings(context: Context): String {
        return launchSafely(
            context,
            Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "Không mở được Cài đặt Wi-Fi"
        )
    }

    private fun launchSafely(context: Context, intent: Intent, fallbackMsg: String): String {
        return try {
            context.startActivity(intent)
            ""
        } catch (_: ActivityNotFoundException) {
            fallbackMsg
        } catch (_: Exception) {
            fallbackMsg
        }
    }

    private fun copyToClipboard(context: Context, label: String, text: String) {
        val mgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        mgr.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun parseWifiFields(payload: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in payload) {
            when {
                escaped -> {
                    current.append(ch)
                    escaped = false
                }
                ch == '\\' -> escaped = true
                ch == ';' -> {
                    if (current.isNotEmpty()) {
                        tokens.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        for (token in tokens) {
            val idx = token.indexOf(':')
            if (idx > 0) {
                map[token.substring(0, idx).uppercase()] = token.substring(idx + 1)
            }
        }
        return map
    }

    private fun extractContactName(raw: String): String {
        if (raw.startsWith("MECARD:", ignoreCase = true)) {
            return raw.substringAfter("N:", "").substringBefore(';').replace(',', ' ').trim()
                .ifBlank { "Danh bạ QR" }
        }
        val fn = raw.lineSequence()
            .firstOrNull { it.startsWith("FN:", ignoreCase = true) }
            ?.substringAfter(':')?.trim()
        if (!fn.isNullOrBlank()) return fn
        val n = raw.lineSequence()
            .firstOrNull { it.startsWith("N:", ignoreCase = true) }
            ?.substringAfter(':')?.replace(';', ' ')?.trim()
        return n?.takeIf { it.isNotBlank() }?.let {
            runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrDefault(it)
        } ?: "Danh bạ QR"
    }
}
