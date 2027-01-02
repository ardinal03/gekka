package com.aex.gekka.engine.camera

import android.os.Handler
import android.os.HandlerThread
import androidx.annotation.AnyThread
import androidx.annotation.GuardedBy
import timber.log.Timber
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * Owns the dedicated single-threaded Camera2 [HandlerThread], [Handler], [Executor],
 * and session ownership token lifecycle so all Camera2 calls serialize safely.
 */
internal class CameraThreadController {

    private val threadLock = Any()

    @GuardedBy("threadLock")
    private var cameraThread: HandlerThread? = null

    @GuardedBy("threadLock")
    private var cameraHandler: Handler? = null

    @GuardedBy("threadLock")
    private var cameraExecutor: Executor? = null

    @GuardedBy("threadLock")
    private var activeSessionOwnerToken: Long = 0L

    @GuardedBy("threadLock")
    private var pendingReleaseLatch: CountDownLatch? = null

    val currentHandler: Handler?
        @AnyThread
        get() = synchronized(threadLock) { cameraHandler }

    val currentExecutor: Executor?
        @AnyThread
        get() = synchronized(threadLock) { cameraExecutor }

    @AnyThread
    fun acquireSessionToken(): Long = synchronized(threadLock) {
        ++activeSessionOwnerToken
    }

    @AnyThread
    fun isCurrentOwner(token: Long): Boolean = synchronized(threadLock) {
        token == activeSessionOwnerToken
    }

    @AnyThread
    fun postToCamera(block: () -> Unit) {
        val inflightRelease = synchronized(threadLock) { pendingReleaseLatch }
        var timedOutLatch: CountDownLatch? = null
        if (inflightRelease != null) {
            try {
                if (!inflightRelease.await(RELEASE_WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                    Timber.w("Timed out waiting for previous CameraThread release; deferring barrier to new thread")
                    timedOutLatch = inflightRelease
                }
            } catch (e: InterruptedException) {
                Timber.d(e, "Interrupted while waiting for previous CameraThread release")
                Thread.currentThread().interrupt()
            }
        }
        val handler = synchronized(threadLock) {
            if (cameraThread == null || cameraHandler == null) {
                val thread = HandlerThread(CAMERA_THREAD_NAME).apply { start() }
                val h = Handler(thread.looper)
                cameraThread = thread
                cameraHandler = h
                cameraExecutor = Executor { runnable -> h.post(runnable) }
                val barrier = timedOutLatch
                if (barrier != null) {
                    h.post {
                        try {
                            barrier.await(EXTENDED_RELEASE_WAIT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        } catch (e: InterruptedException) {
                            Timber.d(e, "Interrupted while waiting on release barrier")
                            Thread.currentThread().interrupt()
                        }
                    }
                }
            }
            cameraHandler
        }
        handler?.post(block)
    }

    @AnyThread
    fun postIfAlive(block: () -> Unit): Boolean {
        val handler = synchronized(threadLock) { cameraHandler } ?: return false
        return handler.post(block)
    }

    @AnyThread
    fun releaseAsync(onCameraThreadRelease: () -> Unit) {
        val oldThread: HandlerThread?
        val oldHandler: Handler?
        val latch: CountDownLatch?
        synchronized(threadLock) {
            oldThread = cameraThread
            oldHandler = cameraHandler
            cameraThread = null
            cameraHandler = null
            cameraExecutor = null
            latch = if (oldHandler != null) {
                CountDownLatch(1).also { pendingReleaseLatch = it }
            } else {
                null
            }
        }
        if (oldHandler != null && latch != null) {
            val posted = oldHandler.post {
                try {
                    onCameraThreadRelease()
                } finally {
                    synchronized(threadLock) {
                        if (pendingReleaseLatch === latch) {
                            pendingReleaseLatch = null
                        }
                    }
                    latch.countDown()
                }
            }
            if (!posted) {
                synchronized(threadLock) {
                    if (pendingReleaseLatch === latch) {
                        pendingReleaseLatch = null
                    }
                }
                latch.countDown()
            }
        }
        oldThread?.quitSafely()
    }

    private companion object {
        const val CAMERA_THREAD_NAME = "GekkaCameraThread"
        const val RELEASE_WAIT_TIMEOUT_MS = 500L
        const val EXTENDED_RELEASE_WAIT_TIMEOUT_MS = 3_000L
    }
}
