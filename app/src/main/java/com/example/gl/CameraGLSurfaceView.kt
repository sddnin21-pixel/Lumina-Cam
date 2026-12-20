package com.example.gl

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import com.example.data.model.LutData3D

/**
 * Custom GLSurfaceView hosting CameraGLRenderer for real-time GLSL camera preview processing.
 */
class CameraGLSurfaceView(
    context: Context,
    onSurfaceTextureReady: (SurfaceTexture) -> Unit
) : GLSurfaceView(context) {

    val renderer: CameraGLRenderer

    init {
        setEGLContextClientVersion(2)
        renderer = CameraGLRenderer(
            onSurfaceTextureReady = onSurfaceTextureReady,
            requestRenderCallback = { requestRender() }
        )
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
        preserveEGLContextOnPause = true
    }

    fun updateRenderParams(params: GlRenderParams) {
        renderer.updateParams(params)
    }

    fun setLut(lut: LutData3D?) {
        renderer.setLutData(lut)
    }

    fun releaseResources() {
        queueEvent { renderer.releaseOnGlThread() }
    }
}
