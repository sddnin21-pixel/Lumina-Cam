package com.example.gl

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.ViewGroup
import com.example.data.model.LutData3D

/**
 * Custom GLSurfaceView hosting CameraGLRenderer for real-time GLSL camera preview processing.
 */
class CameraGLSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private var surfaceTextureReadyListener: ((SurfaceTexture) -> Unit)? = null
    val renderer: CameraGLRenderer?

    init {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        if (!isInEditMode) {
            setEGLContextClientVersion(2)
            setZOrderMediaOverlay(false)
            val glRenderer = CameraGLRenderer(
                onSurfaceTextureReady = { texture ->
                    surfaceTextureReadyListener?.invoke(texture)
                },
                requestRenderCallback = { requestRender() }
            )
            renderer = glRenderer
            setRenderer(glRenderer)
            renderMode = RENDERMODE_WHEN_DIRTY
            preserveEGLContextOnPause = true
        } else {
            renderer = null
        }
    }

    fun setOnSurfaceTextureReadyListener(listener: (SurfaceTexture) -> Unit) {
        surfaceTextureReadyListener = listener
    }

    fun updateRenderParams(params: GlRenderParams) {
        renderer?.updateParams(params)
    }

    fun setLut(lut: LutData3D?) {
        renderer?.setLutData(lut)
    }

    fun updatePreviewBuffer(width: Int, height: Int, rotationDegrees: Int) {
        renderer?.updateBufferGeometry(width, height, rotationDegrees)
    }

    fun releaseResources() {
        val activeRenderer = renderer ?: return
        queueEvent { activeRenderer.releaseOnGlThread() }
    }
}
