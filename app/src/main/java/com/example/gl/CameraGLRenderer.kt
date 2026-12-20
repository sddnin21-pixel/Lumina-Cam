package com.example.gl

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import com.example.data.model.LibPatcherParams
import com.example.data.model.LutData3D
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

data class GlRenderParams(
    val libPatcher: LibPatcherParams = LibPatcherParams(),
    val warmTint: Float = 0f,
    val shadowOffset: Float = 0f, // from dual FocusReticle slider (-1..1)
    val lutIntensity: Float = 1f,
    val peakingEnabled: Boolean = false,
    val peakingSensitivity: Float = 0.55f,
    val peakingColorRgb: Triple<Float, Float, Float> = Triple(0.19f, 0.82f, 0.35f),
    val zebraEnabled: Boolean = false,
    val zebraThreshold: Float = 0.90f,
    val anamorphicFactor: Float = 1.0f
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
    private var startTimeMs = System.currentTimeMillis()

    @Volatile
    private var renderParams = GlRenderParams()

    @Volatile
    private var pendingLut: LutData3D? = null

    @Volatile
    private var lutNeedsUpdate = false

    @Volatile
    private var lutCleared = false

    // Uniform/Attribute handles
    private var aPosition = 0
    private var aTexCoord = 0
    private var uTexMatrix = 0
    private var uAnamorphicScaleY = 0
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

    private val quadVertices: FloatBuffer = createFloatBuffer(
        floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )
    )

    private val quadTexCoords: FloatBuffer = createFloatBuffer(
        floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )
    )

    fun updateParams(params: GlRenderParams) {
        renderParams = params
        requestRenderCallback()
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
        if (programId == 0) return

        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(programId, "aTexCoord")
        uTexMatrix = GLES20.glGetUniformLocation(programId, "uTexMatrix")
        uAnamorphicScaleY = GLES20.glGetUniformLocation(programId, "uAnamorphicScaleY")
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
        // Anamorphic de-squeeze compresses vertical axis so wide cinema lenses display naturally.
        val scaleY = if (p.anamorphicFactor > 1.01f) (1f / p.anamorphicFactor).coerceIn(0.45f, 1f) else 1f
        GLES20.glUniform1f(uAnamorphicScaleY, scaleY)

        GLES20.glUniform2f(uTexelSize, 1f / viewportW.toFloat(), 1f / viewportH.toFloat())
        GLES20.glUniform1f(uContrast, lp.contrast)
        GLES20.glUniform1f(uShadowLift, (lp.shadowLift + p.shadowOffset * 0.45f).coerceIn(0f, 1f))
        GLES20.glUniform1f(uHighlightRolloff, lp.highlightRolloff)
        GLES20.glUniform1f(uSaturation, lp.saturation)
        GLES20.glUniform1f(uSharpness, lp.sharpness)
        GLES20.glUniform1f(uVignette, lp.vignette)
        GLES20.glUniform1f(uFilmGrain, lp.filmGrain)
        GLES20.glUniform1f(uWarmTint, p.warmTint)
        GLES20.glUniform1f(uTime, elapsedSec)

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
        var srcIdx = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val b = x / s
                val r = x % s
                val g = y
                srcIdx = ((b * s + g) * s + r) * 3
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
}
