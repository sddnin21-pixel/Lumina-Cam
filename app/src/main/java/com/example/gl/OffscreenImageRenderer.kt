package com.example.gl

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import androidx.core.graphics.createBitmap
import com.example.data.model.LibPatcherParams
import com.example.data.model.LutData3D
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Headless EGL14 offscreen renderer applying the exact GLSL LUT + Tone Curve + Lib Patcher look
 * onto captured photos WITHOUT Focus Peaking, Zebra Stripes, or Frame Guides.
 * Safely falls back to returning the input bitmap if EGL is unavailable on the device.
 */
object OffscreenImageRenderer {

    fun render(
        source: Bitmap,
        libPatcher: LibPatcherParams,
        warmTint: Float,
        shadowOffset: Float,
        lut: LutData3D?,
        lutIntensity: Float
    ): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source

        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        var program = 0
        var srcTex = 0
        var lutTex = 0

        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return source
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return source

            val attribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfig = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfig, 0) || numConfig[0] == 0) {
                return source
            }
            val cfg = configs[0] ?: return source

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (context == EGL14.EGL_NO_CONTEXT) return source

            val surfAttribs = intArrayOf(
                EGL14.EGL_WIDTH, w,
                EGL14.EGL_HEIGHT, h,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, cfg, surfAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE) return source
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return source

            program = ShaderPrograms.linkProgram(
                ShaderPrograms.VERTEX_SHADER,
                ShaderPrograms.FRAGMENT_SHADER_2D
            )
            if (program == 0) return source

            GLES20.glViewport(0, 0, w, h)
            GLES20.glUseProgram(program)

            // Upload source bitmap
            val srcTexArr = IntArray(1)
            GLES20.glGenTextures(1, srcTexArr, 0)
            srcTex = srcTexArr[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, source, 0)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uCameraTexture"), 0)

            // Optional 3D LUT texture
            val hasLut = lut != null && lutIntensity > 0.005f
            if (hasLut && lut != null) {
                lutTex = uploadLut2D(lut)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uLutTexture"), 1)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutSize"), lut.size.toFloat())
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutEnabled"), 1f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutIntensity"), lutIntensity.coerceIn(0f, 1f))
            } else {
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutEnabled"), 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutSize"), 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutIntensity"), 0f)
            }

            val idMat = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTexMatrix"), 1, false, idMat, 0)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uAnamorphicScaleY"), 1f)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uTexelSize"), 1f / w.toFloat(), 1f / h.toFloat())
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uContrast"), libPatcher.contrast)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uShadowLift"), (libPatcher.shadowLift + shadowOffset * 0.45f).coerceIn(0f, 1f))
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHighlightRolloff"), libPatcher.highlightRolloff)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSaturation"), libPatcher.saturation)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSharpness"), libPatcher.sharpness)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uVignette"), libPatcher.vignette)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFilmGrain"), libPatcher.filmGrain)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uWarmTint"), warmTint)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uTime"), 1.37f)
            // Assist overlays explicitly disabled in offscreen capture output.
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uPeakingEnabled"), 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uZebraEnabled"), 0f)

            val verts = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
                position(0)
            }
            val uvs = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                // Note: glReadPixels reads bottom-to-top in OpenGL, so direct UVs keep output upright.
                put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
                position(0)
            }

            val posLoc = GLES20.glGetAttribLocation(program, "aPosition")
            val uvLoc = GLES20.glGetAttribLocation(program, "aTexCoord")
            GLES20.glEnableVertexAttribArray(posLoc)
            GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, verts)
            GLES20.glEnableVertexAttribArray(uvLoc)
            GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 0, uvs)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            GLES20.glDisableVertexAttribArray(posLoc)
            GLES20.glDisableVertexAttribArray(uvLoc)

            val pixelBuf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf)
            pixelBuf.rewind()

            val result = createBitmap(w, h)
            result.copyPixelsFromBuffer(pixelBuf)
            result
        } catch (_: Exception) {
            source
        } catch (_: OutOfMemoryError) {
            source
        } finally {
            if (lutTex != 0) GLES20.glDeleteTextures(1, intArrayOf(lutTex), 0)
            if (srcTex != 0) GLES20.glDeleteTextures(1, intArrayOf(srcTex), 0)
            if (program != 0) GLES20.glDeleteProgram(program)
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }

    private fun uploadLut2D(lut: LutData3D): Int {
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
                rgba.put((lut.rgbData[srcIdx] * 255f).toInt().coerceIn(0, 255).toByte())
                rgba.put((lut.rgbData[srcIdx + 1] * 255f).toInt().coerceIn(0, 255).toByte())
                rgba.put((lut.rgbData[srcIdx + 2] * 255f).toInt().coerceIn(0, 255).toByte())
                rgba.put(255.toByte())
            }
        }
        rgba.position(0)
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rgba
        )
        return tex[0]
    }
}
