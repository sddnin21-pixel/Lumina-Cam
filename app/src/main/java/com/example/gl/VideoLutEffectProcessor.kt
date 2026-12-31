package com.example.gl

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import com.example.data.model.FilterPresets
import com.example.data.model.LibPatcherParams
import com.example.data.model.LutData3D
import com.example.data.model.SoocParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor

data class VideoGradeParams(
    val libPatcher: LibPatcherParams = LibPatcherParams(),
    val warmTint: Float = 0f,
    val lut: LutData3D? = null,
    val lutIntensity: Float = 1f,
    val filterEnabled: Boolean = false,
    val filterMatrix: FloatArray = FilterPresets.IDENTITY_MAT3,
    val filterOffset: FloatArray = FilterPresets.ZERO_OFFSET,
    val soocParams: SoocParams = SoocParams(),
    val soocIntensity: Float = 1f,
    val applyColorGrade: Boolean = true,
    val cropTargetRatio: Float? = null,
    val cropBufferRotationDeg: Int = 90
)

/**
 * CameraX CameraEffect (VIDEO_CAPTURE target ONLY) backed by a dedicated EGL14/GLES2.0
 * SurfaceProcessor so recorded video clips receive the active 3D LUT + Lib Patcher + SOOC grade
 * without double-grading the live CameraGLSurfaceView preview or baking peaking/zebra/false-color.
 */
class VideoLutEffectProcessor : SurfaceProcessor {

    private val glThread = HandlerThread("LuminaVideoLutGL").apply { start() }
    private val glHandler = Handler(glThread.looper)
    val glExecutor: Executor = Executor { command -> glHandler.post(command) }

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var dummySurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var programId = 0
    private var oesTexId = 0
    private var lutTexId = 0
    private var lutSize = 0f
    private var activeLutId: String? = null

    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null
    private var outputSurface: SurfaceOutput? = null
    private var outputEglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var outW = 1
    private var outH = 1
    private val texMatrix = FloatArray(16)
    private var released = false

    @Volatile
    private var params = VideoGradeParams()

    private val quadVerts: FloatBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder())
        .asFloatBuffer().apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

    private val quadUvs: FloatBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder())
        .asFloatBuffer().apply {
            put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
            position(0)
        }

    fun updateGradeParams(next: VideoGradeParams) {
        params = next
    }

    fun createCameraEffect(onError: (Throwable) -> Unit): CameraEffect =
        object : CameraEffect(
            CameraEffect.VIDEO_CAPTURE,
            glExecutor,
            this,
            { error ->
                Log.e(TAG, "CameraEffect error: ${error.message}", error)
                onError(error)
            }
        ) {}

    override fun onInputSurface(request: SurfaceRequest) {
        if (released) {
            request.willNotProvideSurface()
            return
        }
        try {
            ensureGlInitialized()
            val tex = inputSurfaceTexture ?: run {
                request.willNotProvideSurface()
                return
            }
            val size = request.resolution
            tex.setDefaultBufferSize(size.width, size.height)
            inputSurface?.release()
            val surf = Surface(tex)
            inputSurface = surf
            tex.setOnFrameAvailableListener({
                if (!released) renderFrameIfReady()
            }, glHandler)
            request.provideSurface(surf, glExecutor) {
                tex.setOnFrameAvailableListener(null)
                surf.release()
                if (inputSurface === surf) inputSurface = null
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onInputSurface failed", t)
            request.willNotProvideSurface()
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (released) {
            surfaceOutput.close()
            return
        }
        try {
            ensureGlInitialized()
            destroyOutputSurface()
            val surface = surfaceOutput.getSurface(glExecutor) {
                glHandler.post {
                    destroyOutputSurface()
                    surfaceOutput.close()
                }
            }
            val cfg = eglConfig ?: run {
                surfaceOutput.close()
                return
            }
            outputEglSurface = EGL14.eglCreateWindowSurface(
                eglDisplay, cfg, surface, intArrayOf(EGL14.EGL_NONE), 0
            )
            if (outputEglSurface == EGL14.EGL_NO_SURFACE) {
                surfaceOutput.close()
                return
            }
            outputSurface = surfaceOutput
            outW = surfaceOutput.size.width.coerceAtLeast(1)
            outH = surfaceOutput.size.height.coerceAtLeast(1)
        } catch (t: Throwable) {
            Log.e(TAG, "onOutputSurface failed", t)
            surfaceOutput.close()
        }
    }

    private fun renderFrameIfReady() {
        val tex = inputSurfaceTexture ?: return
        val outSurf = outputEglSurface
        if (outSurf == EGL14.EGL_NO_SURFACE || programId == 0) return

        try {
            EGL14.eglMakeCurrent(eglDisplay, outSurf, outSurf, eglContext)
            tex.updateTexImage()
            tex.getTransformMatrix(texMatrix)
            val tsNs = tex.timestamp

            val p = params
            val doGrade = p.applyColorGrade
            syncLutTexture(if (doGrade) p.lut else null)

            GLES20.glViewport(0, 0, outW, outH)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            val scissorRect = computeMatteScissorRect(
                outW = outW,
                outH = outH,
                bufferRotationDeg = p.cropBufferRotationDeg,
                targetDisplayRatio = p.cropTargetRatio
            )
            if (scissorRect != null) {
                GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
                GLES20.glScissor(scissorRect[0], scissorRect[1], scissorRect[2], scissorRect[3])
            } else {
                GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
            }

            GLES20.glUseProgram(programId)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(programId, "uCameraTexture"), 0)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(programId, "uLutTexture"), 1)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uLutSize"), lutSize)
            GLES20.glUniform1f(
                GLES20.glGetUniformLocation(programId, "uLutEnabled"),
                if (doGrade && lutTexId != 0 && lutSize > 1.5f) 1f else 0f
            )
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uLutIntensity"), if (doGrade) p.lutIntensity.coerceIn(0f, 1f) else 0f)

            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(programId, "uTexMatrix"), 1, false, texMatrix, 0)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(programId, "uVertexScale"), 1f, 1f)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(programId, "uTexelSize"), 1f / outW.toFloat(), 1f / outH.toFloat())

            val lp = if (doGrade) p.libPatcher else LibPatcherParams()
            val sooc = if (doGrade) p.soocParams.scaledBy(p.soocIntensity) else SoocParams()
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uContrast"), lp.contrast)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uShadowLift"), lp.shadowLift)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uHighlightRolloff"), lp.highlightRolloff)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSaturation"), lp.saturation)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSharpness"), if (doGrade) maxOf(lp.sharpness, sooc.sharpness) else 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uVignette"), if (doGrade) maxOf(lp.vignette, sooc.vignette) else 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uFilmGrain"), if (doGrade) maxOf(lp.filmGrain, sooc.grain) else 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uWarmTint"), if (doGrade) p.warmTint + lp.temperatureBias * 0.6f else 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uTime"), (tsNs / 1_000_000_000f) % 100f)

            val swLoc = GLES20.glGetUniformLocation(programId, "uSkinToneWarmth")
            if (swLoc >= 0) GLES20.glUniform1f(swLoc, if (doGrade) lp.skinToneWarmth else 0f)
            val spLoc = GLES20.glGetUniformLocation(programId, "uSkinToneProtection")
            if (spLoc >= 0) GLES20.glUniform1f(spLoc, if (doGrade) lp.skinToneProtection else 0f)
            val feLoc = GLES20.glGetUniformLocation(programId, "uFilterEnabled")
            if (feLoc >= 0) GLES20.glUniform1f(feLoc, if (doGrade && p.filterEnabled) 1f else 0f)
            val fmLoc = GLES20.glGetUniformLocation(programId, "uFilterMatrix")
            if (fmLoc >= 0 && p.filterMatrix.size >= 9) GLES20.glUniformMatrix3fv(fmLoc, 1, false, p.filterMatrix, 0)
            val foLoc = GLES20.glGetUniformLocation(programId, "uFilterOffset")
            if (foLoc >= 0 && p.filterOffset.size >= 3) GLES20.glUniform3fv(foLoc, 1, p.filterOffset, 0)

            // Never bake monitoring assists into recorded clips.
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uPeakingEnabled"), 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uZebraEnabled"), 0f)
            val fcLoc = GLES20.glGetUniformLocation(programId, "uFalseColorEnabled")
            if (fcLoc >= 0) GLES20.glUniform1f(fcLoc, 0f)

            val soocLoc = GLES20.glGetUniformLocation(programId, "uSoocEnabled")
            if (soocLoc >= 0) {
                GLES20.glUniform1f(soocLoc, if (doGrade && p.soocIntensity > 0.01f) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocExposure"), sooc.exposure)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocContrast"), sooc.contrast)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocHighlights"), sooc.highlights)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocShadows"), sooc.shadows)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocWhites"), sooc.whites)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocBlacks"), sooc.blacks)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocVibrance"), if (doGrade) sooc.vibrance + lp.vibrance * 0.5f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocTemp"), sooc.temperature)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocTint"), if (doGrade) sooc.tint + lp.tintBias * 0.6f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocFade"), sooc.fade)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocMist"), sooc.mist)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocMicroContrast"), sooc.microContrast)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uSoocNoiseReduction"), sooc.noiseReduction)
                val hueLoc = GLES20.glGetUniformLocation(programId, "uHslHue[0]")
                val satLoc = GLES20.glGetUniformLocation(programId, "uHslSat[0]")
                val lumLoc = GLES20.glGetUniformLocation(programId, "uHslLum[0]")
                if (hueLoc >= 0) GLES20.glUniform1fv(hueLoc, 8, sooc.toFlatHslHueArray(), 0)
                if (satLoc >= 0) GLES20.glUniform1fv(satLoc, 8, sooc.toFlatHslSatArray(), 0)
                if (lumLoc >= 0) GLES20.glUniform1fv(lumLoc, 8, sooc.toFlatHslLumArray(), 0)
            }

            val posLoc = GLES20.glGetAttribLocation(programId, "aPosition")
            val uvLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
            if (posLoc >= 0 && uvLoc >= 0) {
                GLES20.glEnableVertexAttribArray(posLoc)
                GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, quadVerts)
                GLES20.glEnableVertexAttribArray(uvLoc)
                GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvs)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glDisableVertexAttribArray(posLoc)
                GLES20.glDisableVertexAttribArray(uvLoc)
            }

            if (scissorRect != null) {
                GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
            }

            EGLExt.eglPresentationTimeANDROID(eglDisplay, outSurf, tsNs)
            EGL14.eglSwapBuffers(eglDisplay, outSurf)
        } catch (t: Throwable) {
            Log.e(TAG, "renderFrameIfReady error", t)
        }
    }

    private fun ensureGlInitialized() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && programId != 0) return
        Matrix.setIdentityM(texMatrix, 0)
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "eglInitialize failed" }

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numCfg = IntArray(1)
        check(EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numCfg, 0) && numCfg[0] > 0) {
            "No recordable EGLConfig"
        }
        eglConfig = configs[0]
        eglContext = EGL14.eglCreateContext(
            eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
        )
        dummySurface = EGL14.eglCreatePbufferSurface(
            eglDisplay, eglConfig,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
        )
        EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)

        programId = ShaderPrograms.linkProgram(
            ShaderPrograms.VERTEX_SHADER,
            ShaderPrograms.FRAGMENT_SHADER_OES
        )
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        oesTexId = tex[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        inputSurfaceTexture = SurfaceTexture(oesTexId)
    }

    private fun syncLutTexture(lut: LutData3D?) {
        val nextId = lut?.id
        if (nextId == activeLutId) return
        if (lutTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(lutTexId), 0)
            lutTexId = 0
            lutSize = 0f
        }
        activeLutId = nextId
        if (lut == null) return
        val s = lut.size
        val w = s * s
        val h = s
        val rgba = ByteBuffer.allocateDirect(w * h * 4)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val b = x / s
                val r = x % s
                val g = y
                val srcIdx = ((b * s + g) * s + r) * 3
                rgba.put((lut.rgbData[srcIdx] * 255f).toInt().coerceIn(0, 255).toByte())
                rgba.put((lut.rgbData[srcIdx + 1] * 255f).toInt().coerceIn(0, 255).toByte())
                rgba.put((lut.rgbData[srcIdx + 2] * 255f).toInt().coerceIn(0, 255).toByte())
                rgba.put(255.toByte())
            }
        }
        rgba.position(0)
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        lutTexId = tex[0]
        lutSize = s.toFloat()
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rgba)
    }

    private fun destroyOutputSurface() {
        if (outputEglSurface != EGL14.EGL_NO_SURFACE && eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglDestroySurface(eglDisplay, outputEglSurface)
            outputEglSurface = EGL14.EGL_NO_SURFACE
        }
        outputSurface = null
    }

    fun release() {
        if (released) return
        released = true
        glHandler.post {
            destroyOutputSurface()
            inputSurface?.release()
            inputSurface = null
            inputSurfaceTexture?.release()
            inputSurfaceTexture = null
            if (lutTexId != 0) GLES20.glDeleteTextures(1, intArrayOf(lutTexId), 0)
            if (oesTexId != 0) GLES20.glDeleteTextures(1, intArrayOf(oesTexId), 0)
            if (programId != 0) GLES20.glDeleteProgram(programId)
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (dummySurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, dummySurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
                eglDisplay = EGL14.EGL_NO_DISPLAY
            }
            glThread.quitSafely()
        }
    }

    companion object {
        private const val TAG = "VideoLutEffect"
        private const val EGL_RECORDABLE_ANDROID = 0x3142

        /**
         * Computes a centered OpenGL scissor rect [x, y, w, h] in encoder buffer space
         * so non-native aspect ratios (e.g., 1:1, 4:5, 2.39:1, or 16:9 held portrait)
         * receive crisp #000000 cinema matte bars matching the live viewfinder.
         */
        fun computeMatteScissorRect(
            outW: Int,
            outH: Int,
            bufferRotationDeg: Int,
            targetDisplayRatio: Float?
        ): IntArray? {
            if (targetDisplayRatio == null || targetDisplayRatio <= 0.05f || outW <= 1 || outH <= 1) {
                return null
            }
            val normRot = ((bufferRotationDeg % 360) + 360) % 360
            val isRotated = normRot == 90 || normRot == 270
            val dispW = (if (isRotated) outH else outW).toFloat()
            val dispH = (if (isRotated) outW else outH).toFloat()
            val dispAspect = dispW / dispH
            if (kotlin.math.abs(dispAspect - targetDisplayRatio) <= 0.03f) {
                return null
            }
            val visDispW: Float
            val visDispH: Float
            if (dispAspect > targetDisplayRatio) {
                visDispW = dispH * targetDisplayRatio
                visDispH = dispH
            } else {
                visDispW = dispW
                visDispH = dispW / targetDisplayRatio
            }
            val bufW = (if (isRotated) visDispH else visDispW).toInt().coerceIn(2, outW)
            val bufH = (if (isRotated) visDispW else visDispH).toInt().coerceIn(2, outH)
            val x = ((outW - bufW) / 2).coerceAtLeast(0)
            val y = ((outH - bufH) / 2).coerceAtLeast(0)
            return intArrayOf(x, y, bufW, bufH)
        }
    }
}
