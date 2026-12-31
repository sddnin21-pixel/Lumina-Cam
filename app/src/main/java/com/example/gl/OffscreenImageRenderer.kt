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
import com.example.data.model.BokehShape
import com.example.data.model.LibPatcherParams
import com.example.data.model.LutData3D
import com.example.data.model.SoocParams
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Headless EGL14 offscreen renderer applying the exact GLSL LUT + Tone Curve + Lib Patcher
 * + SOOC/8-channel HSL + optional DSLR Optical Bokeh depth mask onto captured/edited photos,
 * strictly WITHOUT Focus Peaking, Zebra Stripes, or Frame Guides.
 */
object OffscreenImageRenderer {

    fun render(
        source: Bitmap,
        libPatcher: LibPatcherParams = LibPatcherParams(),
        warmTint: Float = 0f,
        shadowOffset: Float = 0f,
        lut: LutData3D? = null,
        lutIntensity: Float = 1f,
        soocParams: SoocParams = SoocParams(),
        soocIntensity: Float = 1f,
        depthMask: Bitmap? = null,
        aperture: Float = 16f,
        bokehShape: BokehShape = BokehShape.CIRCULAR,
        focusDepth: Float = 0f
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
        var maskTex = 0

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

            val maxTexBuf = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTexBuf, 0)
            val maxTexSize = maxTexBuf[0].coerceAtLeast(2048)
            val renderSource = if (maxOf(w, h) > maxTexSize) {
                val ratio = maxTexSize.toFloat() / maxOf(w, h).toFloat()
                val sw = (w * ratio).toInt().coerceAtLeast(1)
                val sh = (h * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, sw, sh, true)
            } else source
            val rw = renderSource.width
            val rh = renderSource.height
            if (rw != w || rh != h) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                EGL14.eglDestroySurface(display, surface)
                val resizedAttribs = intArrayOf(
                    EGL14.EGL_WIDTH, rw,
                    EGL14.EGL_HEIGHT, rh,
                    EGL14.EGL_NONE
                )
                surface = EGL14.eglCreatePbufferSurface(display, cfg, resizedAttribs, 0)
                if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, context)) {
                    if (renderSource !== source) renderSource.recycle()
                    return source
                }
            }

            program = ShaderPrograms.linkProgram(
                ShaderPrograms.VERTEX_SHADER,
                ShaderPrograms.FRAGMENT_SHADER_2D
            )
            if (program == 0) {
                if (renderSource !== source) renderSource.recycle()
                return source
            }

            GLES20.glViewport(0, 0, rw, rh)
            GLES20.glUseProgram(program)

            srcTex = uploadBitmap2D(renderSource)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uCameraTexture"), 0)

            val hasLut = lut != null && lutIntensity > 0.005f
            if (hasLut) {
                lutTex = uploadLut2D(lut)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uLutTexture"), 1)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutSize"), lut.size.toFloat())
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutEnabled"), 1f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutIntensity"), lutIntensity.coerceIn(0f, 1f))
            } else {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uLutTexture"), 1)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutEnabled"), 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutSize"), 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLutIntensity"), 0f)
            }

            // Optional depth mask for DSLR bokeh
            val bokehRadius = apertureToBlurRadius(aperture, maxOf(w, h))
            val useBokeh = depthMask != null && bokehRadius >= 0.4f
            if (useBokeh) {
                maskTex = uploadBitmap2D(depthMask)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uDepthMask"), 2)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBokehEnabled"), 1f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBokehRadius"), bokehRadius)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBokehShape"), bokehShape.ordinal.toFloat())
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFocusDepth"), focusDepth.coerceIn(0f, 1f))
            } else {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uDepthMask"), 2)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBokehEnabled"), 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBokehRadius"), 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uBokehShape"), 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFocusDepth"), 0f)
            }

            val sooc = soocParams.scaledBy(soocIntensity)
            val idMat = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTexMatrix"), 1, false, idMat, 0)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uVertexScale"), 1f, 1f)
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uTexelSize"), 1f / rw.toFloat(), 1f / rh.toFloat())
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uContrast"), libPatcher.contrast)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uShadowLift"), (libPatcher.shadowLift + shadowOffset * 0.45f).coerceIn(0f, 1f))
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uHighlightRolloff"), libPatcher.highlightRolloff)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSaturation"), libPatcher.saturation)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSharpness"), maxOf(libPatcher.sharpness, sooc.sharpness))
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uVignette"), maxOf(libPatcher.vignette, sooc.vignette))
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uFilmGrain"), maxOf(libPatcher.filmGrain, sooc.grain))
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uWarmTint"), warmTint + libPatcher.temperatureBias * 0.6f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uTime"), 1.37f)

            // SOOC & 8-ch HSL
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocEnabled"), if (soocIntensity > 0.01f) 1f else 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocExposure"), sooc.exposure)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocContrast"), sooc.contrast)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocHighlights"), sooc.highlights)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocShadows"), sooc.shadows)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocWhites"), sooc.whites)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocBlacks"), sooc.blacks)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocVibrance"), sooc.vibrance + libPatcher.vibrance * 0.5f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocTemp"), sooc.temperature)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocTint"), sooc.tint + libPatcher.tintBias * 0.6f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocFade"), sooc.fade)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocMist"), sooc.mist)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocMicroContrast"), sooc.microContrast)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSoocNoiseReduction"), sooc.noiseReduction)
            val hueLoc = GLES20.glGetUniformLocation(program, "uHslHue[0]")
            val satLoc = GLES20.glGetUniformLocation(program, "uHslSat[0]")
            val lumLoc = GLES20.glGetUniformLocation(program, "uHslLum[0]")
            if (hueLoc >= 0) GLES20.glUniform1fv(hueLoc, 8, sooc.toFlatHslHueArray(), 0)
            if (satLoc >= 0) GLES20.glUniform1fv(satLoc, 8, sooc.toFlatHslSatArray(), 0)
            if (lumLoc >= 0) GLES20.glUniform1fv(lumLoc, 8, sooc.toFlatHslLumArray(), 0)

            // Assist overlays explicitly disabled in offscreen capture output.
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uPeakingEnabled"), 0f)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uZebraEnabled"), 0f)
            val fcLoc = GLES20.glGetUniformLocation(program, "uFalseColorEnabled")
            if (fcLoc >= 0) GLES20.glUniform1f(fcLoc, 0f)
            val swLoc = GLES20.glGetUniformLocation(program, "uSkinToneWarmth")
            if (swLoc >= 0) GLES20.glUniform1f(swLoc, libPatcher.skinToneWarmth)
            val spLoc = GLES20.glGetUniformLocation(program, "uSkinToneProtection")
            if (spLoc >= 0) GLES20.glUniform1f(spLoc, libPatcher.skinToneProtection)
            val feLoc = GLES20.glGetUniformLocation(program, "uFilterEnabled")
            if (feLoc >= 0) GLES20.glUniform1f(feLoc, 0f)
            val fmLoc = GLES20.glGetUniformLocation(program, "uFilterMatrix")
            if (fmLoc >= 0) GLES20.glUniformMatrix3fv(fmLoc, 1, false, com.example.data.model.FilterPresets.IDENTITY_MAT3, 0)
            val foLoc = GLES20.glGetUniformLocation(program, "uFilterOffset")
            if (foLoc >= 0) GLES20.glUniform3fv(foLoc, 1, com.example.data.model.FilterPresets.ZERO_OFFSET, 0)

            val verts = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
                position(0)
            }
            val uvs = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                // Keep direct UVs because glReadPixels returns rows bottom-to-top, matching Bitmap upright.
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

            val pixelBuf = ByteBuffer.allocateDirect(rw * rh * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, rw, rh, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf)
            pixelBuf.rewind()

            val result = createBitmap(rw, rh).apply { copyPixelsFromBuffer(pixelBuf) }
            if (renderSource !== source) renderSource.recycle()
            result
        } catch (_: Exception) {
            source
        } catch (_: OutOfMemoryError) {
            source
        } finally {
            if (maskTex != 0) GLES20.glDeleteTextures(1, intArrayOf(maskTex), 0)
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

    private fun apertureToBlurRadius(aperture: Float, maxDim: Int): Float {
        if (aperture >= 14f) return 0f
        val scale = (maxDim / 1200f).coerceIn(0.6f, 2.2f)
        // f/1.4 -> ~13px @ 1200px, f/2.8 -> ~6.5px, f/5.6 -> ~2.6px
        val inv = (1.4f / aperture.coerceIn(1.4f, 16f))
        return (inv * 14f * scale).coerceIn(0f, 24f)
    }

    private fun uploadBitmap2D(bitmap: Bitmap): Int {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return tex[0]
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
