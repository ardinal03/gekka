package com.aex.gekka.engine.shader

import android.os.SystemClock
import android.view.Surface
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData
import timber.log.Timber
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages [GekkaViewfinderSurface] host lifecycle transitions, pending LUT/recording flushes,
 * and bounded blocking GL-thread handshakes.
 */
internal class ViewfinderSurfaceLifecycleHelper(
    private val renderer: ViewfinderGlRenderer,
    private val queueEvent: (Runnable) -> Unit,
    private val requestRender: () -> Unit,
    private val resumeGl: () -> Unit,
    private val pauseGl: () -> Unit,
    private val setKeepScreenOn: (Boolean) -> Unit,
    private val onNotifySurfaceDestroyed: (Boolean) -> Unit
) {

    @Volatile
    var lastUploadedLut: CubeLutData? = null
        private set

    @Volatile
    private var hasUploadedInitialLut: Boolean = false

    @Volatile
    private var pendingLutUpload: Boolean = false

    @Volatile
    var isGlThreadPaused: Boolean = false
        private set

    @Volatile
    var hasActiveRecordingSurface: Boolean = false

    @Volatile
    private var pendingRecordingDetach: Boolean = false

    @Volatile
    var isResumeWarmupActive: Boolean = false

    @Volatile
    private var isHostPausedState: Boolean = false

    @Volatile
    private var resumeWarmupStartedMs: Long = 0L

    private val freshFramesSinceResume = AtomicInteger(0)

    fun isWarmupHolding(): Boolean {
        if (!isResumeWarmupActive) return false
        val started = resumeWarmupStartedMs
        if (!isHostPausedState &&
            started > 0L &&
            SystemClock.elapsedRealtime() - started >= RESUME_WARMUP_MAX_MS
        ) {
            isResumeWarmupActive = false
            return false
        }
        return true
    }

    fun onWarmupFrameArrived() {
        if (!isHostPausedState) {
            val count = freshFramesSinceResume.incrementAndGet()
            if (count >= RESUME_WARMUP_FRAMES) {
                isResumeWarmupActive = false
            }
        }
    }

    fun consumePendingRecordingDetach(): Boolean {
        if (!pendingRecordingDetach) return false
        pendingRecordingDetach = false
        return true
    }

    fun flushPendingLutUpload(apply: (CubeLutData?) -> Unit) {
        if (!pendingLutUpload) return
        pendingLutUpload = false
        apply(lastUploadedLut)
    }

    fun updateGradeAndLut(grade: ResolvedShaderGrade, lutData: CubeLutData?) {
        val lutChanged = !hasUploadedInitialLut || lutData !== lastUploadedLut || pendingLutUpload
        val gradeChanged = renderer.activeGrade != grade
        if (!lutChanged && !gradeChanged) return

        if (lutChanged) {
            lastUploadedLut = lutData
            hasUploadedInitialLut = true
        }
        if (isGlThreadPaused) {
            renderer.activeGrade = grade
            if (lutChanged) {
                pendingLutUpload = true
            }
            return
        }
        if (lutChanged) {
            pendingLutUpload = false
            queueEvent(
                Runnable {
                    renderer.activeGrade = grade
                    renderer.applyLutOnGlThread(lutData)
                    if (!isResumeWarmupActive) {
                        requestRender()
                    }
                }
            )
        } else {
            renderer.activeGrade = grade
            if (!isResumeWarmupActive) {
                requestRender()
            }
        }
    }

    fun updateLut(lutData: CubeLutData?) {
        if (hasUploadedInitialLut && lutData === lastUploadedLut && !pendingLutUpload) return
        lastUploadedLut = lutData
        hasUploadedInitialLut = true
        if (isGlThreadPaused) {
            pendingLutUpload = true
            return
        }
        pendingLutUpload = false
        queueEvent(
            Runnable {
                renderer.applyLutOnGlThread(lutData)
                if (!isResumeWarmupActive) {
                    requestRender()
                }
            }
        )
    }

    fun attachRecordingSurfaceBlocking(
        surface: Surface,
        width: Int,
        height: Int,
        orientationHint: Int
    ): Boolean {
        if (isGlThreadPaused) return false
        pendingRecordingDetach = false
        val latch = CountDownLatch(1)
        val attached = AtomicBoolean(false)
        val cancelled = AtomicBoolean(false)
        queueEvent(
            Runnable {
                try {
                    if (cancelled.get()) return@Runnable
                    val ok = renderer.attachRecordingOnGlThread(surface, width, height, orientationHint)
                    if (cancelled.get()) {
                        if (ok) {
                            renderer.detachRecordingOnGlThread()
                        }
                        return@Runnable
                    }
                    attached.set(ok)
                    hasActiveRecordingSurface = ok
                } finally {
                    latch.countDown()
                }
            }
        )
        val completed = try {
            latch.await(ATTACH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Timber.d(e, "Interrupted while attaching recording surface")
            Thread.currentThread().interrupt()
            false
        }
        if (!completed) {
            cancelled.set(true)
            hasActiveRecordingSurface = false
            pendingRecordingDetach = true
            if (!isGlThreadPaused) {
                queueEvent(
                    Runnable {
                        if (pendingRecordingDetach) {
                            pendingRecordingDetach = false
                            renderer.detachRecordingOnGlThread()
                        }
                    }
                )
            }
            return false
        }
        return attached.get()
    }

    fun detachRecordingSurfaceBlocking() {
        if (!hasActiveRecordingSurface && !pendingRecordingDetach) return
        hasActiveRecordingSurface = false
        if (isGlThreadPaused) {
            pendingRecordingDetach = true
            return
        }
        pendingRecordingDetach = false
        val latch = CountDownLatch(1)
        queueEvent(
            Runnable {
                try {
                    renderer.detachRecordingOnGlThread()
                } finally {
                    latch.countDown()
                }
            }
        )
        try {
            latch.await(DETACH_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Timber.d(e, "Interrupted while detaching recording surface")
            Thread.currentThread().interrupt()
        }
    }

    fun setRecordingPausedBlocking(paused: Boolean) {
        if (!paused || isGlThreadPaused) {
            renderer.setRecordingPaused(paused)
            return
        }
        val latch = CountDownLatch(1)
        queueEvent(
            Runnable {
                try {
                    renderer.setRecordingPaused(true)
                } finally {
                    latch.countDown()
                }
            }
        )
        try {
            latch.await(PAUSE_FENCE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Timber.d(e, "Interrupted while waiting for GL recording pause fence")
            Thread.currentThread().interrupt()
        }
    }

    fun onHostStart() {
        if (isGlThreadPaused) {
            isGlThreadPaused = false
            resumeGl()
        }
        flushPendingGlUpdatesIfResumed()
    }

    fun onHostResume() {
        setKeepScreenOn(true)
        isHostPausedState = false
        resumeWarmupStartedMs = SystemClock.elapsedRealtime()
        freshFramesSinceResume.set(0)
        if (isGlThreadPaused) {
            isGlThreadPaused = false
            resumeGl()
        }
        flushPendingGlUpdatesIfResumed()
        queueEvent(Runnable { renderer.reattachIfReady() })
        requestRender()
    }

    fun onHostPause() {
        if (!isHostPausedState) {
            isHostPausedState = true
            isResumeWarmupActive = true
            freshFramesSinceResume.set(0)
            captureFreezeFrameBlocking()
        }
        renderer.markSurfaceDetached()
        renderer.cancelPendingSnapshots()
        setKeepScreenOn(false)
        detachRecordingSurfaceBlocking()
        onNotifySurfaceDestroyed(false)
    }

    fun onHostStop() {
        if (!isHostPausedState) {
            isHostPausedState = true
            isResumeWarmupActive = true
            freshFramesSinceResume.set(0)
            captureFreezeFrameBlocking()
        }
        renderer.markSurfaceDetached()
        renderer.cancelPendingSnapshots()
        setKeepScreenOn(false)
        detachRecordingSurfaceBlocking()
        onNotifySurfaceDestroyed(false)
        if (!isGlThreadPaused) {
            isGlThreadPaused = true
            pauseGl()
        }
    }

    fun onDetachedFromWindow() {
        setKeepScreenOn(false)
        detachRecordingSurfaceBlocking()
        onNotifySurfaceDestroyed(true)
        if (!isGlThreadPaused) {
            val latch = CountDownLatch(1)
            queueEvent(
                Runnable {
                    try {
                        renderer.releaseOnGlThread()
                    } finally {
                        latch.countDown()
                    }
                }
            )
            val released = try {
                latch.await(RELEASE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                Timber.d(e, "Interrupted while releasing GL surface")
                Thread.currentThread().interrupt()
                false
            }
            if (!released) {
                renderer.releaseSurfaceTextureIfPaused()
            }
        } else {
            renderer.releaseSurfaceTextureIfPaused()
        }
        isGlThreadPaused = true
    }

    private fun flushPendingGlUpdatesIfResumed() {
        if (isGlThreadPaused) return
        if (!pendingRecordingDetach && !pendingLutUpload) return
        queueEvent(
            Runnable {
                if (pendingRecordingDetach) {
                    pendingRecordingDetach = false
                    renderer.detachRecordingOnGlThread()
                }
                if (pendingLutUpload) {
                    pendingLutUpload = false
                    renderer.applyLutOnGlThread(lastUploadedLut)
                    if (!isResumeWarmupActive) {
                        requestRender()
                    }
                }
            }
        )
    }

    private fun captureFreezeFrameBlocking() {
        if (isGlThreadPaused) return
        val latch = CountDownLatch(1)
        queueEvent(
            Runnable {
                try {
                    renderer.captureFreezeFrameOnGlThread()
                } finally {
                    latch.countDown()
                }
            }
        )
        try {
            latch.await(FREEZE_CAPTURE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Timber.d(e, "Interrupted while capturing viewfinder freeze frame")
            Thread.currentThread().interrupt()
        }
    }

    private companion object {
        const val ATTACH_TIMEOUT_MS = 600L
        const val DETACH_TIMEOUT_MS = 400L
        const val PAUSE_FENCE_TIMEOUT_MS = 150L
        const val RELEASE_TIMEOUT_MS = 200L
        const val FREEZE_CAPTURE_TIMEOUT_MS = 80L
        const val RESUME_WARMUP_FRAMES = 3
        const val RESUME_WARMUP_MAX_MS = 1_500L
    }
}
