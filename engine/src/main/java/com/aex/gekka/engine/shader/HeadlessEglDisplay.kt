package com.aex.gekka.engine.shader

import android.opengl.EGL14
import android.opengl.EGLDisplay
import androidx.annotation.GuardedBy

/**
 * Shared process-wide initializer for [EGL14.EGL_DEFAULT_DISPLAY].
 * Avoids destructive per-call `eglTerminate(EGL_DEFAULT_DISPLAY)` that would invalidate
 * concurrent or subsequent headless EGL users in the same process.
 */
internal object HeadlessEglDisplay {

    private val initLock = Any()

    @GuardedBy("initLock")
    private var initializedDisplay: EGLDisplay? = null

    fun acquireInitializedDisplay(): EGLDisplay = synchronized(initLock) {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) { "EGL display is unavailable." }
        if (initializedDisplay !== display) {
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) {
                "Failed to initialize EGL14 display."
            }
            initializedDisplay = display
        }
        display
    }
}
