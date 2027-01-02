package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/**
 * Executes still JPEG captures with optional flash AE precapture convergence.
 */
internal class StillJpegCaptureRunner(
    private val host: CameraCaptureCoordinator.CaptureHost,
    private val aePrecaptureTracker: AePrecaptureTracker,
    private val onPendingJpegChanged: (CompletableDeferred<ByteArray?>?) -> Unit,
    private val onPendingAePrecaptureChanged: (CompletableDeferred<Unit>?) -> Unit,
    private val getPendingAePrecapture: () -> CompletableDeferred<Unit>?,
    private val processAePrecaptureResult: (CaptureResult, Boolean) -> Unit
) {

    suspend fun capture(): ByteArray? {
        var ranPrecapture = false
        val deferred = CompletableDeferred<ByteArray?>()
        return try {
            ranPrecapture = runAePrecaptureIfNeeded()
            onPendingJpegChanged(deferred)

            val posted = host.postIfAlive {
                val device = host.cameraDevice
                val reader = host.imageReader
                val readerSurface = reader?.surface
                val localHandler = host.cameraHandler
                val localExecutor = host.cameraExecutor
                if (device == null || readerSurface == null || !host.isSurfaceAttached || localHandler == null || localExecutor == null) {
                    deferred.complete(null)
                    return@postIfAlive
                }

                try {
                    while (true) {
                        val stale = reader.acquireNextImage() ?: break
                        stale.close()
                    }
                } catch (e: IllegalStateException) {
                    Timber.d(e, "Best-effort stale frame drain")
                }

                runCatching {
                    val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                        addTarget(readerSurface)
                        CaptureRequestConfigurator.applyStillCaptureParams(this, host.currentRequestConfig())
                    }
                    val extSession = host.extensionSession
                    val stdSession = host.captureSession
                    when {
                        extSession != null -> extSession.capture(
                            builder.build(),
                            localExecutor,
                            object : CameraExtensionSession.ExtensionCaptureCallback() {
                                override fun onCaptureFailed(session: CameraExtensionSession, request: CaptureRequest) {
                                    deferred.complete(null)
                                }

                                override fun onCaptureSequenceAborted(session: CameraExtensionSession, sequenceId: Int) {
                                    deferred.complete(null)
                                }
                            }
                        )
                        stdSession != null -> stdSession.capture(
                            builder.build(),
                            object : CameraCaptureSession.CaptureCallback() {
                                override fun onCaptureFailed(
                                    session: CameraCaptureSession,
                                    request: CaptureRequest,
                                    failure: CaptureFailure
                                ) {
                                    deferred.complete(null)
                                }

                                override fun onCaptureSequenceAborted(session: CameraCaptureSession, sequenceId: Int) {
                                    deferred.complete(null)
                                }
                            },
                            localHandler
                        )
                        else -> deferred.complete(null)
                    }
                }.onFailure { deferred.complete(null) }
            }
            if (!posted) {
                deferred.complete(null)
            }

            val timeoutMs = if (host.activeExtension == ExtensionMode.NIGHT) {
                NIGHT_CAPTURE_TIMEOUT_MS
            } else {
                CAPTURE_TIMEOUT_MS
            }
            withTimeoutOrNull(timeoutMs.milliseconds) { deferred.await() }
        } finally {
            onPendingJpegChanged(null)
            if (ranPrecapture || host.isAeLockSuspendedForEvDrag) {
                host.postIfAlive {
                    if (host.isAeLockSuspendedForEvDrag) {
                        host.isAeLockSuspendedForEvDrag = false
                        if (host.isAeAfLocked) {
                            host.updateRepeatingRequestLocked()
                        }
                    }
                    if (ranPrecapture) {
                        cancelAePrecaptureLocked()
                    }
                }
            }
        }
    }

    private suspend fun runAePrecaptureIfNeeded(): Boolean {
        val precapture = CompletableDeferred<Unit>()
        val triggered = AtomicBoolean(false)
        val posted = host.postIfAlive {
            val device = host.cameraDevice
            val prevSurface = host.previewSurface
            val stdSession = host.captureSession
            val localHandler = host.cameraHandler
            val overrides = host.proOverrides
            val manualExposure = overrides.enabled &&
                (overrides.iso != null || overrides.shutterTimeNanos != null)
            val needsPrecapture = stdSession != null &&
                host.extensionSession == null &&
                device != null &&
                prevSurface != null &&
                localHandler != null &&
                host.isSurfaceAttached &&
                host.activeHasFlashUnit &&
                !manualExposure &&
                (host.flashMode == FlashMode.ON || host.flashMode == FlashMode.AUTO)

            if (!needsPrecapture) {
                precapture.complete(Unit)
                return@postIfAlive
            }

            triggered.set(true)
            aePrecaptureTracker.reset()
            onPendingAePrecaptureChanged(precapture)
            if (host.isAeAfLocked && !host.isAeLockSuspendedForEvDrag) {
                host.isAeLockSuspendedForEvDrag = true
                host.updateRepeatingRequestLocked()
            }
            runCatching {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(prevSurface)
                    CaptureRequestConfigurator.applyPreviewParams(
                        this,
                        host.currentRequestConfig().copy(aeLockEnabled = false)
                    )
                    set(
                        CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                        CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_START
                    )
                }
                stdSession.capture(
                    builder.build(),
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureStarted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            timestamp: Long,
                            frameNumber: Long
                        ) {
                            if (getPendingAePrecapture() === precapture) {
                                aePrecaptureTracker.onTriggerStarted(frameNumber)
                            }
                        }

                        override fun onCaptureProgressed(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            partialResult: CaptureResult
                        ) {
                            processAePrecaptureResult(partialResult, false)
                        }

                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            processAePrecaptureResult(result, true)
                        }

                        override fun onCaptureFailed(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            failure: CaptureFailure
                        ) {
                            if (getPendingAePrecapture() === precapture) {
                                onPendingAePrecaptureChanged(null)
                            }
                            precapture.complete(Unit)
                        }

                        override fun onCaptureSequenceAborted(
                            session: CameraCaptureSession,
                            sequenceId: Int
                        ) {
                            if (getPendingAePrecapture() === precapture) {
                                onPendingAePrecaptureChanged(null)
                            }
                            precapture.complete(Unit)
                        }
                    },
                    localHandler
                )
            }.onFailure {
                onPendingAePrecaptureChanged(null)
                precapture.complete(Unit)
            }
        }
        if (!posted) return false
        try {
            withTimeoutOrNull(AE_PRECAPTURE_TIMEOUT_MS.milliseconds) { precapture.await() }
        } finally {
            if (getPendingAePrecapture() === precapture) {
                onPendingAePrecaptureChanged(null)
            }
            host.postIfAlive {
                aePrecaptureTracker.reset()
            }
        }
        return triggered.get()
    }

    private fun cancelAePrecaptureLocked() {
        val device = host.cameraDevice ?: return
        val prevSurface = host.previewSurface ?: return
        val stdSession = host.captureSession ?: return
        val localHandler = host.cameraHandler ?: return
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, host.currentRequestConfig())
                set(
                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,
                    CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_CANCEL
                )
            }
            stdSession.capture(builder.build(), null, localHandler)
        } catch (e: CameraAccessException) {
            Timber.d(e, "Best-effort AE precapture reset")
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort AE precapture reset")
        }
    }

    private companion object {
        const val CAPTURE_TIMEOUT_MS = 8_000L
        const val NIGHT_CAPTURE_TIMEOUT_MS = 15_000L
        const val AE_PRECAPTURE_TIMEOUT_MS = 2_500L
    }
}
