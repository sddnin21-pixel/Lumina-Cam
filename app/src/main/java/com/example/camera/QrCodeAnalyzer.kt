package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.AnamorphicFactor
import com.example.data.model.AspectRatioOption
import com.example.data.model.QrDetectionState
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Lightweight shared ImageAnalysis analyzer:
 * - Caches the latest YUV_420_888 frame bytes for zero-shutter AI Framing & live GUIDING tracking.
 * - Runs ML Kit Barcode Scanning (QR_CODE only) throttled to ~5 fps when active and unpaused.
 * - Always closes ImageProxy safely in all paths to avoid stalling the camera pipeline.
 */
class QrAndFrameAnalyzer(
    context: Context,
    private val isQrEnabled: () -> Boolean,
    private val isPaused: () -> Boolean,
    private val isFrontCamera: () -> Boolean,
    private val aspectRatioProvider: () -> AspectRatioOption,
    private val anamorphicProvider: () -> AnamorphicFactor,
    private val onQrDetected: (QrDetectionState?) -> Unit
) : ImageAnalysis.Analyzer {

    private val appContext = context.applicationContext

    data class CachedYuvFrame(
        val nv21: ByteArray,
        val width: Int,
        val height: Int,
        val rotationDegrees: Int,
        val isFrontCamera: Boolean,
        val timestampMs: Long
    )

    @Volatile
    private var scannerInstance: BarcodeScanner? = null
    private val isClosed = AtomicBoolean(false)
    private val moduleReady = AtomicBoolean(false)
    private val moduleInstallAttempted = AtomicBoolean(false)
    private val moduleRetryAfterMs = AtomicLong(0L)

    private val isBusyScanning = AtomicBoolean(false)
    private val latestFrame = AtomicReference<CachedYuvFrame?>(null)
    private var lastQrScanMs = 0L
    private var lastFrameCacheMs = 0L

    private fun getOrCreateScanner(): BarcodeScanner {
        scannerInstance?.let { return it }
        synchronized(this) {
            scannerInstance?.let { return it }
            val options = BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
            return BarcodeScanning.getClient(options).also { scannerInstance = it }
        }
    }

    private fun ensureBarcodeModuleReady(now: Long): Boolean {
        if (moduleReady.get()) return true
        if (now < moduleRetryAfterMs.get()) return false
        if (!moduleInstallAttempted.compareAndSet(false, true)) return false

        moduleRetryAfterMs.set(now + MODULE_RETRY_BACKOFF_MS)
        runCatching {
            val client = getOrCreateScanner()
            val moduleInstall = ModuleInstall.getClient(appContext)
            moduleInstall.areModulesAvailable(client)
                .addOnSuccessListener { response ->
                    if (isClosed.get()) return@addOnSuccessListener
                    if (response.areModulesAvailable()) {
                        moduleReady.set(true)
                        moduleRetryAfterMs.set(0L)
                    } else {
                        val request = ModuleInstallRequest.newBuilder()
                            .addApi(client)
                            .build()
                        moduleInstall.installModules(request)
                            .addOnSuccessListener { installResp ->
                                if (!isClosed.get() && installResp.areModulesAlreadyInstalled()) {
                                    moduleReady.set(true)
                                    moduleRetryAfterMs.set(0L)
                                } else {
                                    moduleRetryAfterMs.set(System.currentTimeMillis() + MODULE_RETRY_BACKOFF_MS)
                                    moduleInstallAttempted.set(false)
                                }
                            }
                            .addOnFailureListener {
                                moduleRetryAfterMs.set(System.currentTimeMillis() + MODULE_RETRY_BACKOFF_MS)
                                moduleInstallAttempted.set(false)
                            }
                    }
                }
                .addOnFailureListener {
                    // Fallback: allow a throttled process() attempt later on environments without ModuleInstall.
                    moduleRetryAfterMs.set(System.currentTimeMillis() + MODULE_RETRY_BACKOFF_MS)
                    moduleInstallAttempted.set(false)
                }
        }.onFailure {
            moduleRetryAfterMs.set(System.currentTimeMillis() + MODULE_RETRY_BACKOFF_MS)
            moduleInstallAttempted.set(false)
        }
        return false
    }

    /**
     * Converts the most recent cached YUV frame into a properly rotated Bitmap (max ~640px).
     * Returns null if no recent frame (<= 1.5s old) is available.
     */
    fun getLatestBitmap(maxDim: Int = 640): Bitmap? {
        val frame = latestFrame.get() ?: return null
        if (System.currentTimeMillis() - frame.timestampMs > 1500L) return null
        return runCatching {
            val yuv = YuvImage(frame.nv21, ImageFormat.NV21, frame.width, frame.height, null)
            val jpegOut = ByteArrayOutputStream()
            yuv.compressToJpeg(Rect(0, 0, frame.width, frame.height), 80, jpegOut)
            val bytes = jpegOut.toByteArray()
            val sample = computeSampleSize(frame.width, frame.height, maxDim)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            rotateAndMirrorBitmap(decoded, frame.rotationDegrees, frame.isFrontCamera)
        }.getOrNull()
    }

    @androidx.camera.core.ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()

        // Cache latest frame at ~4 fps for zero-shutter AI Framing & live GUIDING updates
        if (now - lastFrameCacheMs >= 240L) {
            lastFrameCacheMs = now
            runCatching { imageProxyToNv21(imageProxy) }.getOrNull()?.let { nv21 ->
                latestFrame.set(
                    CachedYuvFrame(
                        nv21 = nv21,
                        width = imageProxy.width,
                        height = imageProxy.height,
                        rotationDegrees = imageProxy.imageInfo.rotationDegrees,
                        isFrontCamera = isFrontCamera(),
                        timestampMs = now
                    )
                )
            }
        }

        if (!isQrEnabled() || isPaused() || isClosed.get()) {
            imageProxy.close()
            return
        }

        if (!ensureBarcodeModuleReady(now)) {
            imageProxy.close()
            return
        }

        // Throttle QR scanning to ~5 fps
        if (now - lastQrScanMs < 200L || !isBusyScanning.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            isBusyScanning.set(false)
            imageProxy.close()
            return
        }

        lastQrScanMs = now
        val rotation = imageProxy.imageInfo.rotationDegrees
        val imgW = imageProxy.width
        val imgH = imageProxy.height
        try {
            val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
            getOrCreateScanner().process(inputImage)
                .addOnSuccessListener { barcodes ->
                    val qr = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                    if (qr == null) {
                        onQrDetected(null)
                    } else {
                        val parsed = QrCodeActionHandler.parseQrContent(qr.rawValue.orEmpty())
                        val mappedRect = QrCodeActionHandler.mapSensorRectToViewfinder(
                            box = qr.boundingBox,
                            imageWidth = imgW,
                            imageHeight = imgH,
                            rotationDegrees = rotation,
                            isFrontCamera = isFrontCamera(),
                            aspectRatio = aspectRatioProvider(),
                            anamorphicFactor = anamorphicProvider()
                        )
                        onQrDetected(
                            parsed.copy(
                                normCenterX = mappedRect?.centerX?.coerceIn(0.08f, 0.92f),
                                normCenterY = mappedRect?.centerY?.coerceIn(0.12f, 0.88f),
                                normLeft = mappedRect?.left,
                                normTop = mappedRect?.top,
                                normRight = mappedRect?.right,
                                normBottom = mappedRect?.bottom,
                                boxWidthFraction = mappedRect?.widthFraction ?: 0f,
                                timestampMs = System.currentTimeMillis()
                            )
                        )
                    }
                }
                .addOnFailureListener { error ->
                    val isModuleDownloading = error is MlKitException &&
                        (error.errorCode == MlKitException.UNAVAILABLE ||
                            error.message?.contains("barcode module", ignoreCase = true) == true)
                    if (isModuleDownloading) {
                        moduleReady.set(false)
                        moduleRetryAfterMs.set(System.currentTimeMillis() + MODULE_RETRY_BACKOFF_MS)
                        moduleInstallAttempted.set(false)
                    }
                }
                .addOnCompleteListener {
                    isBusyScanning.set(false)
                    imageProxy.close()
                }
        } catch (t: Throwable) {
            AppCrashLogger.logError("QrAndFrameAnalyzer", "ML Kit analyze failed", t)
            isBusyScanning.set(false)
            runCatching { imageProxy.close() }
        }
    }

    fun close() {
        isClosed.set(true)
        latestFrame.set(null)
        scannerInstance?.let { runCatching { it.close() } }
        scannerInstance = null
    }

    companion object {
        private const val MODULE_RETRY_BACKOFF_MS = 15_000L
        fun rotateAndMirrorBitmap(src: Bitmap, rotationDegrees: Int, mirror: Boolean): Bitmap {
            if (rotationDegrees == 0 && !mirror) return src
            val matrix = Matrix().apply {
                if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
                if (mirror) postScale(-1f, 1f)
            }
            val transformed = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            if (transformed !== src && !src.isRecycled) src.recycle()
            return transformed
        }

        private fun computeSampleSize(width: Int, height: Int, maxDim: Int): Int {
            var sample = 1
            while (width / sample > maxDim * 1.4f || height / sample > maxDim * 1.4f) {
                sample *= 2
            }
            return sample
        }

        private fun imageProxyToNv21(image: ImageProxy): ByteArray? {
            if (image.planes.size < 3) return null
            val width = image.width
            val height = image.height
            val yPlane = image.planes[0]
            val uPlane = image.planes[1]
            val vPlane = image.planes[2]

            val ySize = width * height
            val out = ByteArray(ySize + (ySize / 2))

            val yBuf = yPlane.buffer
            val yRowStride = yPlane.rowStride
            val yPixelStride = yPlane.pixelStride
            var pos = 0
            for (row in 0 until height) {
                val rowStart = row * yRowStride
                for (col in 0 until width) {
                    out[pos++] = yBuf.get(rowStart + col * yPixelStride)
                }
            }

            val vBuf = vPlane.buffer
            val uBuf = uPlane.buffer
            val chromaRowStride = vPlane.rowStride
            val chromaPixelStride = vPlane.pixelStride
            val uRowStride = uPlane.rowStride
            val uPixelStride = uPlane.pixelStride
            val halfH = height / 2
            val halfW = width / 2
            for (row in 0 until halfH) {
                for (col in 0 until halfW) {
                    out[pos++] = vBuf.get(row * chromaRowStride + col * chromaPixelStride)
                    out[pos++] = uBuf.get(row * uRowStride + col * uPixelStride)
                }
            }
            return out
        }
    }
}
