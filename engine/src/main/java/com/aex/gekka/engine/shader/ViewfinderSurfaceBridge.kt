package com.aex.gekka.engine.shader

import android.content.Context
import android.graphics.SurfaceTexture
import androidx.annotation.GuardedBy
import com.aex.gekka.engine.camera.CameraEngine
import com.aex.gekka.engine.video.LiveLutVideoRecorder
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates the active [GekkaViewfinderSurface], [CameraEngine] preview surface lifecycle,
 * and [LiveLutVideoRecorder] GL surface hooks across Activity pause/resume transitions.
 */
@Singleton
class ViewfinderSurfaceBridge @Inject constructor(
    private val cameraEngine: CameraEngine,
    private val videoRecorder: LiveLutVideoRecorder
) {
    private val surfaceLock = Any()

    @GuardedBy("surfaceLock")
    private var activeViewfinderRef: WeakReference<GekkaViewfinderSurface>? = null

    @GuardedBy("surfaceLock")
    private var activeSurfaceTexture: SurfaceTexture? = null

    @GuardedBy("surfaceLock")
    private var isHostActive: Boolean = false

    fun createViewfinderSurface(context: Context): GekkaViewfinderSurface =
        GekkaViewfinderSurface(context).apply {
            val surfaceRef = this
            synchronized(surfaceLock) {
                activeViewfinderRef = WeakReference(surfaceRef)
                isHostActive = true
            }
            setSurfaceCallbacks(
                onReady = { surfaceTexture, width, height ->
                    val shouldBind = synchronized(surfaceLock) {
                        if (activeViewfinderRef?.get() !== surfaceRef) {
                            false
                        } else {
                            activeSurfaceTexture = surfaceTexture
                            isHostActive = true
                            true
                        }
                    }
                    if (!shouldBind) return@setSurfaceCallbacks
                    videoRecorder.bindGlSurfaceHooks(
                        onAttachBlocking = { surface, w, h, orient ->
                            attachRecordingSurfaceBlocking(surface, w, h, orient)
                        },
                        onDetachBlocking = { detachRecordingSurfaceBlocking() },
                        onPauseChanged = { paused -> setRecordingPaused(paused) }
                    )
                    val stillActive = synchronized(surfaceLock) {
                        activeViewfinderRef?.get() === surfaceRef &&
                            activeSurfaceTexture === surfaceTexture &&
                            isHostActive
                    }
                    if (!stillActive) return@setSurfaceCallbacks
                    cameraEngine.setPreviewBufferListener { uprightW, uprightH, isFront ->
                        updateCameraBufferSize(uprightW, uprightH, isFront)
                    }
                    cameraEngine.setSessionActiveListener {
                        nudgeFrameDrain()
                    }
                    cameraEngine.attachPreviewSurface(surfaceTexture, width, height)
                },
                onDestroyed = { permanent ->
                    val expectedTexture: SurfaceTexture?
                    val isStillActive = synchronized(surfaceLock) {
                        val current = activeViewfinderRef?.get()
                        val active = current === surfaceRef || current == null
                        expectedTexture = if (current === surfaceRef) activeSurfaceTexture else null
                        if (active) {
                            isHostActive = false
                            activeSurfaceTexture = null
                            if (permanent) {
                                activeViewfinderRef = null
                            }
                        }
                        active
                    }
                    // Release Camera2 on both pause & permanent detach; keep activeViewfinder ownership
                    // across temporary ON_PAUSE so ON_RESUME immediately re-opens Camera2.
                    if (isStillActive) {
                        videoRecorder.unbindGlSurfaceHooks()
                        cameraEngine.setPreviewBufferListener(null)
                        cameraEngine.detachPreviewSurface(expectedTexture)
                    }
                }
            )
            videoRecorder.bindGlSurfaceHooks(
                onAttachBlocking = { surface, w, h, orient ->
                    attachRecordingSurfaceBlocking(surface, w, h, orient)
                },
                onDetachBlocking = { detachRecordingSurfaceBlocking() },
                onPauseChanged = { paused -> setRecordingPaused(paused) }
            )
        }
}
