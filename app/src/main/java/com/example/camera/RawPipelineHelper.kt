package com.example.camera

import android.app.ActivityManager
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop

data class RawSensorSupport(
    val supportsRaw: Boolean,
    val rawBitDepthBadge: String,
    val supportsEdgeOff: Boolean,
    val supportsNoiseOff: Boolean,
    val supportsHiRes: Boolean,
    val isLowRamDevice: Boolean
)

/**
 * Queries Camera2 hardware characteristics to determine true Bayer RAW (RAW_SENSOR),
 * optical edge/NR bypass, and safe Hi-Res capture eligibility.
 */
object RawPipelineHelper {

    private const val TAG = "RawPipelineHelper"

    fun inspect(context: Context, chars: CameraCharacteristics): RawSensorSupport {
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val hasRawCap = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val rawSizes = streamMap?.getOutputSizes(ImageFormat.RAW_SENSOR).orEmpty()
        val supportsRaw = hasRawCap && rawSizes.isNotEmpty()

        val edgeModes = chars.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES) ?: IntArray(0)
        val nrModes = chars.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES) ?: IntArray(0)
        val supportsEdgeOff = edgeModes.contains(CaptureRequest.EDGE_MODE_OFF)
        val supportsNoiseOff = nrModes.contains(CaptureRequest.NOISE_REDUCTION_MODE_OFF)

        val whiteLevel = chars.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL) ?: 0
        val badge = when {
            !supportsRaw -> "YUV CLEAN"
            whiteLevel >= 16383 -> "RAW 14b"
            whiteLevel >= 4095 -> "RAW 12b"
            else -> "RAW 10b"
        }

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val maxMemMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        val supportsHiRes = !isLowRam && maxMemMb >= 192L &&
            (streamMap?.getOutputSizes(ImageFormat.JPEG)?.any { it.width * it.height >= 12_000_000 } ?: false)

        return RawSensorSupport(
            supportsRaw = supportsRaw,
            rawBitDepthBadge = badge,
            supportsEdgeOff = supportsEdgeOff,
            supportsNoiseOff = supportsNoiseOff,
            supportsHiRes = supportsHiRes,
            isLowRamDevice = isLowRam
        )
    }

    /**
     * Applies optical Mirrorless-style Camera2 bypass flags when supported so
     * sharpening/NR stays clean rather than oversharpened mobile HDR halos.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun applyMirrorlessOptions(
        extender: Camera2Interop.Extender<*>,
        enabled: Boolean,
        support: RawSensorSupport?
    ) {
        if (!enabled || support == null) return
        runCatching {
            if (support.supportsEdgeOff) {
                extender.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_OFF
                )
            }
            if (support.supportsNoiseOff) {
                extender.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL
                )
            }
        }.onFailure {
            Log.w(TAG, "Device rejected mirrorless Camera2Interop options", it)
        }
    }
}
