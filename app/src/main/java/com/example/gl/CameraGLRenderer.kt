package com.example.gl

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.model.FilterPresets
import com.example.data.model.LibPatcherParams
import com.example.data.model.LutData3D
import com.example.data.model.SoocParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

data class GlRenderParams(
    val libPatcher: LibPatcherParams = LibPatcherParams(),
    val warmTint: Float = 0f,
    val shadowOffset: Float = 0f,
    val lutIntensity: Float = 1f,
    val filterEnabled: Boolean = false,
    val filterMatrix: FloatArray = FilterPresets.IDENTITY_MAT3,
    val filterOffset: FloatArray = FilterPresets.ZERO_OFFSET,
    val peakingEnabled: Boolean = false,
    val peakingSensitivity: Float = 0.55f,
    val peakingColorRgb: Triple<Float, Float, Float> = Triple(0.19f, 0.82f, 0.35f),
    val zebraEnabled: Boolean = false,
    val zebraThreshold: Float = 0.90f,
    val falseColorEnabled: Boolean = false,
    val anamorphicFactor: Float = 1.0f,
    val soocEnabled: Boolean = true,
    val soocParams: SoocParams = SoocParams(),
    val soocIntensity: Float = 1f
)

class CameraGLRenderer(
    private val onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    private val requestRenderCallback: () -> Unit
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var oesTextureId = 0
    private var lutTextureId = 0
    private var lutSize = 0f
    private var surfaceTexture: SurfaceTexture? = null

    private val frameAvailable = AtomicBoolean(false)
    private val texMatrix = FloatArray(16)
    private var viewportW = 1
    private var viewportH = 1
    @Volatile
    private var bufferW = 0
    @Volatile
    private var bufferH = 0
    @Volatile
    private var bufferRotationDeg = 90
    private var startTimeMs = System.currentTimeMillis()

    @Volatile
    private var renderParams = GlRenderParams()

    @Volatile
    private var pendingLut: LutData3D? = null

    @Volatile
    private var lutNeedsUpdate = false

    @Volatile
    private var lutCleared = false

    // Base uniforms
    private var aPosition = 0
    private var aTexCoord = 0
    private var uTexMatrix = 0
    private var uVertexScale = 0
    private var uCameraTexture = 0
    private var uLutTexture = 0
    private var uLutSize = 0
    private var uLutEnabled = 0
    private var uLutIntensity = 0
    private var uTexelSize = 0
    private var uContrast = 0
    private var uShadowLift = 0
    private var uHighlightRolloff = 0
    private var uSaturation = 0
    private var uSharpness = 0
    private var uVignette = 0
    private var uFilmGrain = 0
    private var uWarmTint = 0
    private var uTime = 0
    private var uPeakingEnabled = 0
    private var uPeakingSensitivity = 0
    private var uPeakingColor = 0
    private var uZebraEnabled = 0
    private var uZebraThreshold = 0
    private var uFalseColorEnabled = -1
    private var uSkinToneWarmth = -1
    private var uSkinToneProtection = -1
    private var uFilterEnabled = -1
    private var uFilterMatrix = -1
    private var uFilterOffset = -1

    // SOOC / HSL uniforms
    private var uSoocEnabled = -1
    private var uSoocExposure = -1
    private var uSoocContrast = -1
    private var uSoocHighlights = -1
    private var uSoocShadows = -1
    private var uSoocWhites = -1
    private var uSoocBlacks = -1
    private var uSoocVibrance = -1
    private var uSoocTemp = -1
    private var uSoocTint = -1
    private var uSoocFade = -1
    private var uSoocMist = -1
    private var uSoocMicroContrast = -1
    private var uSoocNoiseReduction = -1
    private var uHslHue = -1
    private var uHslSat = -1
    private var uHslLum = -1

    private val quadVertices: FloatBuffer = createFloatBuffer(
        floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    )

    private val quadTexCoords: FloatBuffer = createFloatBuffer(
        floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
    )

    fun updateParams(params: GlRenderParams) {
        renderParams = params
        requestRenderCallback()
    }

    fun updateBufferGeometry(width: Int, height: Int, rotationDegrees: Int) {
        if (width > 0 && height > 0) {
            bufferW = width
            bufferH = height
            bufferRotationDeg = rotationDegrees
            requestRenderCallback()
        }
    }

    fun setLutData(lut: LutData3D?) {
        if (lut == null) {
            pendingLut = null
            lutCleared = true
            lutNeedsUpdate = false
        } else {
            pendingLut = lut
            lutCleared = false
            lutNeedsUpdate = true
        }
        requestRenderCallback()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        Matrix.setIdentityM(texMatrix, 0)

        programId = ShaderPrograms.linkProgram(
            ShaderPrograms.VERTEX_SHADER,
            ShaderPrograms.FRAGMENT_SHADER_OES
        )
        if (programId == 0) {
            Log.e("CameraGLRenderer", "Failed to link GLES 2.0 camera shader program")
            com.example.camera.AppCrashLogger.logError("CameraGLRenderer", "Failed to link GLES 2.0 camera shader program")
            return
        }

        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(programId, "aTexCoord")
        uTexMatrix = GLES20.glGetUniformLocation(programId, "uTexMatrix")
        uVertexScale = GLES20.glGetUniformLocation(programId, "uVertexScale")
        uCameraTexture = GLES20.glGetUniformLocation(programId, "uCameraTexture")
        uLutTexture = GLES20.glGetUniformLocation(programId, "uLutTexture")
        uLutSize = GLES20.glGetUniformLocation(programId, "uLutSize")
        uLutEnabled = GLES20.glGetUniformLocation(programId, "uLutEnabled")
        uLutIntensity = GLES20.glGetUniformLocation(programId, "uLutIntensity")
        uTexelSize = GLES20.glGetUniformLocation(programId, "uTexelSize")
        uContrast = GLES20.glGetUniformLocation(programId, "uContrast")
        uShadowLift = GLES20.glGetUniformLocation(programId, "uShadowLift")
        uHighlightRolloff = GLES20.glGetUniformLocation(programId, "uHighlightRolloff")
        uSaturation = GLES20.glGetUniformLocation(programId, "uSaturation")
        uSharpness = GLES20.glGetUniformLocation(programId, "uSharpness")
        uVignette = GLES20.glGetUniformLocation(programId, "uVignette")
        uFilmGrain = GLES20.glGetUniformLocation(programId, "uFilmGrain")
        uWarmTint = GLES20.glGetUniformLocation(programId, "uWarmTint")
        uTime = GLES20.glGetUniformLocation(programId, "uTime")
        uPeakingEnabled = GLES20.glGetUniformLocation(programId, "uPeakingEnabled")
        uPeakingSensitivity = GLES20.glGetUniformLocation(programId, "uPeakingSensitivity")
        uPeakingColor = GLES20.glGetUniformLocation(programId, "uPeakingColor")
        uZebraEnabled = GLES20.glGetUniformLocation(programId, "uZebraEnabled")
        uZebraThreshold = GLES20.glGetUniformLocation(programId, "uZebraThreshold")
        uFalseColorEnabled = GLES20.glGetUniformLocation(programId, "uFalseColorEnabled")
        uSkinToneWarmth = GLES20.glGetUniformLocation(programId, "uSkinToneWarmth")
        uSkinToneProtection = GLES20.glGetUniformLocation(programId, "uSkinToneProtection")
        uFilterEnabled = GLES20.glGetUniformLocation(programId, "uFilterEnabled")
        uFilterMatrix = GLES20.glGetUniformLocation(programId, "uFilterMatrix")
        uFilterOffset = GLES20.glGetUniformLocation(programId, "uFilterOffset")

        uSoocEnabled = GLES20.glGetUniformLocation(programId, "uSoocEnabled")
        uSoocExposure = GLES20.glGetUniformLocation(programId, "uSoocExposure")
        uSoocContrast = GLES20.glGetUniformLocation(programId, "uSoocContrast")
        uSoocHighlights = GLES20.glGetUniformLocation(programId, "uSoocHighlights")
        uSoocShadows = GLES20.glGetUniformLocation(programId, "uSoocShadows")
        uSoocWhites = GLES20.glGetUniformLocation(programId, "uSoocWhites")
        uSoocBlacks = GLES20.glGetUniformLocation(programId, "uSoocBlacks")
        uSoocVibrance = GLES20.glGetUniformLocation(programId, "uSoocVibrance")
        uSoocTemp = GLES20.glGetUniformLocation(programId, "uSoocTemp")
        uSoocTint = GLES20.glGetUniformLocation(programId, "uSoocTint")
        uSoocFade = GLES20.glGetUniformLocation(programId, "uSoocFade")
        uSoocMist = GLES20.glGetUniformLocation(programId, "uSoocMist")
        uSoocMicroContrast = GLES20.glGetUniformLocation(programId, "uSoocMicroContrast")
        uSoocNoiseReduction = GLES20.glGetUniformLocation(programId, "uSoocNoiseReduction")
        uHslHue = GLES20.glGetUniformLocation(programId, "uHslHue[0]")
        uHslSat = GLES20.glGetUniformLocation(programId, "uHslSat[0]")
        uHslLum = GLES20.glGetUniformLocation(programId, "uHslLum[0]")

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        oesTextureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        surfaceTexture = SurfaceTexture(oesTextureId).apply {
            setOnFrameAvailableListener {
                frameAvailable.set(true)
                requestRenderCallback()
            }
        }
        surfaceTexture?.let { texture ->
            Handler(Looper.getMainLooper()).post {
                onSurfaceTextureReady(texture)
            }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (programId == 0 || oesTextureId == 0) return

        if (frameAvailable.compareAndSet(true, false)) {
            runCatching {
                surfaceTexture?.updateTexImage()
                surfaceTexture?.getTransformMatrix(texMatrix)
            }
        }

        if (lutCleared) {
            deleteLutTexture()
            lutCleared = false
        } else if (lutNeedsUpdate) {
            pendingLut?.let { uploadLutTexture(it) }
            lutNeedsUpdate = false
        }

        val p = renderParams
        val lp = p.libPatcher
        val sooc = p.soocParams.scaledBy(p.soocIntensity)
        val elapsedSec = ((System.currentTimeMillis() - startTimeMs) % 100_000L) / 1000f

        GLES20.glUseProgram(programId)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glUniform1i(uCameraTexture, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTextureId)
        GLES20.glUniform1i(uLutTexture, 1)
        GLES20.glUniform1f(uLutSize, lutSize)
        GLES20.glUniform1f(uLutEnabled, if (lutTextureId != 0 && lutSize > 1.5f) 1f else 0f)
        GLES20.glUniform1f(uLutIntensity, p.lutIntensity.coerceIn(0f, 1f))

        GLES20.glUniformMatrix4fv(uTexMatrix, 1, false, texMatrix, 0)
        val (scaleX, scaleY) = computeVertexScale(
            viewportW = viewportW,
            viewportH = viewportH,
            bufferW = bufferW,
            bufferH = bufferH,
            rotationDeg = bufferRotationDeg,
            anamorphicFactor = p.anamorphicFactor
        )
        GLES20.glUniform2f(uVertexScale, scaleX, scaleY)

        GLES20.glUniform2f(uTexelSize, 1f / viewportW.toFloat(), 1f / viewportH.toFloat())
        GLES20.glUniform1f(uContrast, lp.contrast)
        GLES20.glUniform1f(uShadowLift, (lp.shadowLift + p.shadowOffset * 0.45f).coerceIn(0f, 1f))
        GLES20.glUniform1f(uHighlightRolloff, lp.highlightRolloff)
        GLES20.glUniform1f(uSaturation, lp.saturation)
        GLES20.glUniform1f(uSharpness, maxOf(lp.sharpness, sooc.sharpness))
        GLES20.glUniform1f(uVignette, maxOf(lp.vignette, sooc.vignette))
        GLES20.glUniform1f(uFilmGrain, maxOf(lp.filmGrain, sooc.grain))
        GLES20.glUniform1f(uWarmTint, p.warmTint + lp.temperatureBias * 0.6f)
        GLES20.glUniform1f(uTime, elapsedSec)

        if (uSoocEnabled >= 0) {
            GLES20.glUniform1f(uSoocEnabled, if (p.soocEnabled && p.soocIntensity > 0.01f) 1f else 0f)
            GLES20.glUniform1f(uSoocExposure, sooc.exposure)
            GLES20.glUniform1f(uSoocContrast, sooc.contrast)
            GLES20.glUniform1f(uSoocHighlights, sooc.highlights)
            GLES20.glUniform1f(uSoocShadows, sooc.shadows)
            GLES20.glUniform1f(uSoocWhites, sooc.whites)
            GLES20.glUniform1f(uSoocBlacks, sooc.blacks)
            GLES20.glUniform1f(uSoocVibrance, sooc.vibrance + lp.vibrance * 0.5f)
            GLES20.glUniform1f(uSoocTemp, sooc.temperature)
            GLES20.glUniform1f(uSoocTint, sooc.tint + lp.tintBias * 0.6f)
            GLES20.glUniform1f(uSoocFade, sooc.fade)
            GLES20.glUniform1f(uSoocMist, sooc.mist)
            GLES20.glUniform1f(uSoocMicroContrast, sooc.microContrast)
            GLES20.glUniform1f(uSoocNoiseReduction, sooc.noiseReduction)
            if (uHslHue >= 0) GLES20.glUniform1fv(uHslHue, 8, sooc.toFlatHslHueArray(), 0)
            if (uHslSat >= 0) GLES20.glUniform1fv(uHslSat, 8, sooc.toFlatHslSatArray(), 0)
            if (uHslLum >= 0) GLES20.glUniform1fv(uHslLum, 8, sooc.toFlatHslLumArray(), 0)
        }

        GLES20.glUniform1f(uPeakingEnabled, if (p.peakingEnabled) 1f else 0f)
        GLES20.glUniform1f(uPeakingSensitivity, p.peakingSensitivity)
        GLES20.glUniform3f(
            uPeakingColor,
            p.peakingColorRgb.first,
            p.peakingColorRgb.second,
            p.peakingColorRgb.third
        )
        GLES20.glUniform1f(uZebraEnabled, if (p.zebraEnabled) 1f else 0f)
        GLES20.glUniform1f(uZebraThreshold, p.zebraThreshold)
        if (uFalseColorEnabled >= 0) GLES20.glUniform1f(uFalseColorEnabled, if (p.falseColorEnabled) 1f else 0f)
        if (uSkinToneWarmth >= 0) GLES20.glUniform1f(uSkinToneWarmth, lp.skinToneWarmth)
        if (uSkinToneProtection >= 0) GLES20.glUniform1f(uSkinToneProtection, lp.skinToneProtection)
        if (uFilterEnabled >= 0) GLES20.glUniform1f(uFilterEnabled, if (p.filterEnabled) 1f else 0f)
        if (uFilterMatrix >= 0 && p.filterMatrix.size >= 9) GLES20.glUniformMatrix3fv(uFilterMatrix, 1, false, p.filterMatrix, 0)
        if (uFilterOffset >= 0 && p.filterOffset.size >= 3) GLES20.glUniform3fv(uFilterOffset, 1, p.filterOffset, 0)

        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, quadVertices)
        GLES20.glEnableVertexAttribArray(aTexCoord)
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, quadTexCoords)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPosition)
        GLES20.glDisableVertexAttribArray(aTexCoord)
    }

    private fun uploadLutTexture(lut: LutData3D) {
        deleteLutTexture()
        val s = lut.size
        val width = s * s
        val height = s
        val rgba = ByteBuffer.allocateDirect(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val b = x / s
                val r = x % s
                val g = y
                val srcIdx = ((b * s + g) * s + r) * 3
                val rv = (lut.rgbData[srcIdx] * 255f).toInt().coerceIn(0, 255).toByte()
                val gv = (lut.rgbData[srcIdx + 1] * 255f).toInt().coerceIn(0, 255).toByte()
                val bv = (lut.rgbData[srcIdx + 2] * 255f).toInt().coerceIn(0, 255).toByte()
                rgba.put(rv).put(gv).put(bv).put(255.toByte())
            }
        }
        rgba.position(0)

        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        lutTextureId = tex[0]
        lutSize = s.toFloat()

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTextureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rgba
        )
    }

    private fun deleteLutTexture() {
        if (lutTextureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(lutTextureId), 0)
            lutTextureId = 0
            lutSize = 0f
        }
    }

    fun releaseOnGlThread() {
        deleteLutTexture()
        if (oesTextureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
            oesTextureId = 0
        }
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
        runCatching { surfaceTexture?.release() }
        surfaceTexture = null
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    companion object {
        /**
         * Computes proportional (scaleX, scaleY) vertex multipliers so the camera buffer fills
         * the GL viewport without stretching/squishing.
         * - Normal mode (anamorphicFactor <= 1.01f): CENTER_CROP so the frame fills the viewport
         *   at exact 1:1 sensor proportions.
         * - Anamorphic de-squeeze (> 1.01f): FIT_CENTER at the de-squeezed cinema aspect ratio
         *   with clean black bars.
         */
        fun computeVertexScale(
            viewportW: Int,
            viewportH: Int,
            bufferW: Int,
            bufferH: Int,
            rotationDeg: Int,
            anamorphicFactor: Float = 1.0f
        ): Pair<Float, Float> {
            if (viewportW <= 0 || viewportH <= 0 || bufferW <= 0 || bufferH <= 0) {
                val scaleY = if (anamorphicFactor > 1.01f) {
                    (1f / anamorphicFactor).coerceIn(0.45f, 1f)
                } else 1f
                return 1f to scaleY
            }
            val normRot = ((rotationDeg % 360) + 360) % 360
            val isRotated = normRot == 90 || normRot == 270
            val frameW = if (isRotated) bufferH.toFloat() else bufferW.toFloat()
            val frameH = if (isRotated) bufferW.toFloat() else bufferH.toFloat()
            val viewAspect = viewportW.toFloat() / viewportH.toFloat()
            val frameAspect = frameW / frameH

            return if (anamorphicFactor > 1.01f) {
                val effectiveAspect = frameAspect * anamorphicFactor
                if (viewAspect > effectiveAspect) {
                    (effectiveAspect / viewAspect) to 1f
                } else {
                    1f to (viewAspect / effectiveAspect)
                }
            } else {
                when {
                    viewAspect > frameAspect -> 1f to (viewAspect / frameAspect)
                    frameAspect > viewAspect -> (frameAspect / viewAspect) to 1f
                    else -> 1f to 1f
                }
            }
        }
    }
}
