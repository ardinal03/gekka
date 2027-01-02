package com.aex.gekka.engine.video

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.view.Surface
import timber.log.Timber

/**
 * Manages a secondary EGL14 window surface backed by a [android.media.MediaRecorder] input [Surface].
 * Tries ES3 recordable config first and falls back cleanly to ES2 recordable config for broad driver support.
 */
internal class EglRecordingSurface(
    private val inputSurface: Surface,
    val width: Int,
    val height: Int
) {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    fun initOnGlThread(): Boolean {
        if (!inputSurface.isValid) return false
        val display = EGL14.eglGetCurrentDisplay()
        val context = EGL14.eglGetCurrentContext()
        if (display == EGL14.EGL_NO_DISPLAY || context == EGL14.EGL_NO_CONTEXT) return false

        // Try exact matching context config first (prevents EGL_BAD_MATCH), then fall back to recordable configs.
        val candidateConfigs = listOfNotNull(
            chooseMatchingContextConfig(display, context),
            chooseRecordableConfig(display, EGLExt.EGL_OPENGL_ES3_BIT_KHR),
            chooseRecordableConfig(display, EGL14.EGL_OPENGL_ES2_BIT)
        )
        val prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)
        val prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ)
        val attribs = intArrayOf(EGL14.EGL_NONE)
        for (config in candidateConfigs) {
            val surface = runCatching {
                EGL14.eglCreateWindowSurface(display, config, inputSurface, attribs, 0)
            }.getOrDefault(EGL14.EGL_NO_SURFACE)
            if (surface == EGL14.EGL_NO_SURFACE) {
                Timber.w("EglRecordingSurface eglCreateWindowSurface failed (err=0x%x)", EGL14.eglGetError())
                continue
            }
            var makeCurrentErr = EGL14.EGL_SUCCESS
            val madeCurrent = try {
                val ok = EGL14.eglMakeCurrent(display, surface, surface, context)
                if (!ok) {
                    makeCurrentErr = EGL14.eglGetError()
                }
                ok
            } finally {
                EGL14.eglMakeCurrent(display, prevDraw, prevRead, context)
            }
            if (madeCurrent) {
                eglDisplay = display
                eglSurface = surface
                return true
            }
            Timber.w("EglRecordingSurface eglMakeCurrent failed (err=0x%x)", makeCurrentErr)
            EGL14.eglDestroySurface(display, surface)
        }
        return false
    }

    fun renderFrameOnGlThread(presentationTimeNs: Long, drawBlock: () -> Unit) {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) return
        val prevContext = EGL14.eglGetCurrentContext()
        val prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)
        val prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ)

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, prevContext)) {
            Timber.w("EglRecordingSurface render eglMakeCurrent failed (err=0x%x)", EGL14.eglGetError())
            return
        }
        try {
            drawBlock()
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, presentationTimeNs)
            if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                Timber.w("EglRecordingSurface eglSwapBuffers failed (err=0x%x)", EGL14.eglGetError())
            }
        } finally {
            EGL14.eglMakeCurrent(eglDisplay, prevDraw, prevRead, prevContext)
        }
    }

    fun releaseOnGlThread() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
        }
        eglSurface = EGL14.EGL_NO_SURFACE
        eglDisplay = EGL14.EGL_NO_DISPLAY
    }

    private fun chooseMatchingContextConfig(display: EGLDisplay, context: android.opengl.EGLContext): EGLConfig? {
        val configId = IntArray(1)
        if (!EGL14.eglQueryContext(display, context, EGL14.EGL_CONFIG_ID, configId, 0) || configId[0] <= 0) {
            return null
        }
        val attribs = intArrayOf(
            EGL14.EGL_CONFIG_ID, configId[0],
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val ok = EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0)
        return if (ok && numConfigs[0] > 0) configs[0] else null
    }

    private fun chooseRecordableConfig(display: EGLDisplay, renderableType: Int): EGLConfig? {
        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, renderableType,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val ok = EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0)
        return if (ok && numConfigs[0] > 0) configs[0] else null
    }

    companion object {
        private const val EGL_RECORDABLE_ANDROID = 0x3142
    }
}
