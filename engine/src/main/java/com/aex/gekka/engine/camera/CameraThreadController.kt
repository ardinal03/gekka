package com.aex.gekka.engine.camera

import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.Executor

/**
 * Owns the dedicated single-threaded Camera2 [HandlerThread], [Handler], [Executor],
 * and session ownership token lifecycle so all Camera2 calls serialize safely.
 */
internal class CameraThreadController {

    private val threadLock = Any()
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var cameraExecutor: Executor? = null
    private var activeSessionOwnerToken: Long = 0L
    private var threadEpoch: Long = 0L

    val currentHandler: Handler?
        get() = synchronized(threadLock) { cameraHandler }

    val currentExecutor: Executor?
        get() = synchronized(threadLock) { cameraExecutor }

    fun acquireSessionToken(): Long = synchronized(threadLock) {
        ++activeSessionOwnerToken
    }

    fun isCurrentOwner(token: Long): Boolean = synchronized(threadLock) {
        token == activeSessionOwnerToken
    }

    fun postToCamera(block: () -> Unit) {
        val handler = synchronized(threadLock) {
            if (cameraThread == null || cameraHandler == null) {
                ++threadEpoch
                val thread = HandlerThread(CAMERA_THREAD_NAME).apply { start() }
                val h = Handler(thread.looper)
                cameraThread = thread
                cameraHandler = h
                cameraExecutor = Executor { runnable -> h.post(runnable) }
            }
            cameraHandler
        }
        handler?.post(block)
    }

    fun postIfAlive(block: () -> Unit): Boolean {
        val handler = synchronized(threadLock) { cameraHandler } ?: return false
        return handler.post(block)
    }

    fun releaseAsync(onCameraThreadRelease: () -> Unit) {
        val oldThread: HandlerThread?
        val oldHandler: Handler?
        val releaseEpoch: Long
        synchronized(threadLock) {
            releaseEpoch = ++threadEpoch
            oldThread = cameraThread
            oldHandler = cameraHandler
            cameraThread = null
            cameraHandler = null
            cameraExecutor = null
        }
        oldHandler?.post {
            val stillCurrentEpoch = synchronized(threadLock) { threadEpoch == releaseEpoch }
            if (!stillCurrentEpoch) return@post
            onCameraThreadRelease()
        }
        oldThread?.quitSafely()
    }

    private companion object {
        const val CAMERA_THREAD_NAME = "GekkaCameraThread"
    }
}
