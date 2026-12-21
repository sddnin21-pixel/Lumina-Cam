package com.example.camera

import android.content.Context
import android.content.Intent
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local rolling crash & error logger stored under app-private filesDir/logs/.
 * Never logs API keys or user media payloads. Exportable via ACTION_SEND chooser.
 */
object AppCrashLogger {
    private const val LOG_DIR = "logs"
    private const val LOG_FILE = "lumina_errors.log"
    private const val MAX_LOG_BYTES = 256 * 1024L

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var installed = false

    fun install(context: Context) {
        appContext = context.applicationContext
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                logError("CRASH/${thread.name}", throwable.message ?: throwable.javaClass.simpleName, throwable)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun logError(tag: String, message: String, throwable: Throwable? = null) {
        val ctx = appContext ?: return
        runCatching {
            val dir = File(ctx.filesDir, LOG_DIR).apply { mkdirs() }
            val file = File(dir, LOG_FILE)
            if (file.exists() && file.length() > MAX_LOG_BYTES) {
                val tail = file.readText().takeLast((MAX_LOG_BYTES / 2).toInt())
                file.writeText("--- truncated ---\n$tail")
            }
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
            val sb = StringBuilder()
            sb.append("[$ts] [$tag] $message\n")
            if (throwable != null) {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                sb.append(sw.toString().take(3500)).append('\n')
            }
            file.appendText(sb.toString())
        }
    }

    fun readLogs(context: Context): String = runCatching {
        val file = File(File(context.filesDir, LOG_DIR), LOG_FILE)
        if (!file.exists()) "Chưa có log lỗi nào được ghi." else file.readText().ifBlank { "Chưa có log lỗi nào được ghi." }
    }.getOrDefault("Không thể đọc log.")

    fun getLogSizeBytes(context: Context): Long = runCatching {
        val file = File(File(context.filesDir, LOG_DIR), LOG_FILE)
        if (file.exists()) file.length() else 0L
    }.getOrDefault(0L)

    fun clearLogs(context: Context) {
        runCatching {
            File(File(context.filesDir, LOG_DIR), LOG_FILE).delete()
        }
    }

    fun buildShareIntent(context: Context): Intent {
        val header = "Lumina Cam Diagnostic Log\nDevice: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})\n\n"
        val body = readLogs(context).takeLast(60_000)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Lumina Cam Error Log")
            putExtra(Intent.EXTRA_TEXT, header + body)
        }
    }
}
