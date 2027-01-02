package com.aex.gekka.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.Face
import android.hardware.camera2.params.MeteringRectangle
import android.os.Handler
import android.view.Surface
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.camera.FaceMeteringTracker
import com.aex.gekka.domain.camera.FaceMeteringUpdate
import com.aex.gekka.domain.camera.SensorRegion
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.ProOverrides
import timber.log.Timber
import java.util.concurrent.Executor

/**
 * Coordinates tap-to-focus, AE/AF lock/unlock, EV-drag AE suspension, and face metering
 * on the Camera2 handler thread.
 */
internal class CameraAfMeteringController(
    private val host: Host
) {

    internal interface Host {
        val characteristics: CameraCharacteristicsSnapshot
        val uprightPreviewWidth: Int
        val uprightPreviewHeight: Int
        val activeLens: LensType
        val proOverrides: ProOverrides
        val cameraDevice: CameraDevice?
        val previewSurface: Surface?
        val captureSession: CameraCaptureSession?
        val extensionSession: CameraExtensionSession?
        val activeExtensionKeys: Set<CaptureRequest.Key<*>>?
        val cameraHandler: Handler?
        val cameraExecutor: Executor?
        fun hasManualProOverrides(): Boolean
        fun postIfAlive(block: () -> Unit): Boolean
        fun currentRequestConfig(): RequestConfigSnapshot
        fun updateRepeatingRequestLocked()
    }

    var pendingAfRegion: MeteringRectangle? = null
        private set
    var activeFaceMeteringRegion: MeteringRectangle? = null
        private set
    var isTapAfActive: Boolean = false
        private set

    @Volatile
    var isAeAfLocked: Boolean = false
        private set

    @Volatile
    var isAeLockSuspendedForEvDrag: Boolean = false

    private val faceMeteringTracker = FaceMeteringTracker()
    private var lastFacePollMs: Long = 0L
    var cachedFaces: Array<Face>? = null
        private set

    private val afResetRunnable = Runnable {
        if (!isAeAfLocked && (pendingAfRegion != null || isTapAfActive)) {
            pendingAfRegion = null
            isTapAfActive = false
            faceMeteringTracker.reset()
            cancelAfLockLocked()
            host.updateRepeatingRequestLocked()
        }
    }

    private val aeRelockRunnable = Runnable {
        if (isAeAfLocked && isAeLockSuspendedForEvDrag) {
            isAeLockSuspendedForEvDrag = false
            host.updateRepeatingRequestLocked()
        }
    }

    fun resetOnCharacteristicsChanged() {
        lastFacePollMs = 0L
        cachedFaces = null
        pendingAfRegion = null
        activeFaceMeteringRegion = null
        faceMeteringTracker.reset()
        isTapAfActive = false
        isAeAfLocked = false
        isAeLockSuspendedForEvDrag = false
    }

    fun clearOnSurfaceDetached() {
        isTapAfActive = false
        pendingAfRegion = null
        activeFaceMeteringRegion = null
        faceMeteringTracker.reset()
        cancelPendingAfResetLocked()
    }

    fun clearOnLensChange() {
        pendingAfRegion = null
        activeFaceMeteringRegion = null
        faceMeteringTracker.reset()
        isTapAfActive = false
        isAeAfLocked = false
        isAeLockSuspendedForEvDrag = false
        cancelPendingAfResetLocked()
    }

    fun clearOnProOverridesChanged(overrides: ProOverrides) {
        if (overrides.enabled && (
                overrides.manualFocusDiopters != null ||
                    overrides.iso != null ||
                    overrides.shutterTimeNanos != null
                )
        ) {
            activeFaceMeteringRegion = null
            faceMeteringTracker.reset()
            isAeAfLocked = false
            isAeLockSuspendedForEvDrag = false
            cancelPendingAfResetLocked()
        }
        if (overrides.enabled && overrides.manualFocusDiopters != null) {
            isTapAfActive = false
            pendingAfRegion = null
            cancelPendingAfResetLocked()
        }
    }

    fun resetOnRelease() {
        isTapAfActive = false
        isAeAfLocked = false
        isAeLockSuspendedForEvDrag = false
        pendingAfRegion = null
        activeFaceMeteringRegion = null
        cachedFaces = null
        faceMeteringTracker.reset()
        cancelPendingAfResetLocked()
    }

    fun triggerTapToFocus(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int,
        viewportHeight: Int
    ) {
        host.postIfAlive {
            val chars = host.characteristics
            if (chars.maxAfRegions <= 0) return@postIfAlive
            if (host.proOverrides.enabled && host.proOverrides.manualFocusDiopters != null) return@postIfAlive
            val array = chars.sensorActiveArray ?: return@postIfAlive
            val clampedX = normalizedX.coerceIn(0f, 1f)
            val clampedY = normalizedY.coerceIn(0f, 1f)
            val [mappedX, mappedY] = if (viewportWidth > 0 && viewportHeight > 0) {
                val crop = AspectRatioCropMath.computeCenterCropScale(
                    sourceWidth = host.uprightPreviewWidth,
                    sourceHeight = host.uprightPreviewHeight,
                    targetWidth = viewportWidth,
                    targetHeight = viewportHeight
                )
                (0.5f + (clampedX - 0.5f) * crop.scaleU).coerceIn(0f, 1f) to
                    (0.5f + (clampedY - 0.5f) * crop.scaleV).coerceIn(0f, 1f)
            } else {
                clampedX to clampedY
            }
            pendingAfRegion = CaptureRequestConfigurator.buildMeteringRectangle(
                sensorActiveArray = array,
                normalizedX = mappedX,
                normalizedY = mappedY,
                sensorOrientationDegrees = chars.sensorOrientationDegrees,
                isFrontFacing = host.activeLens == LensType.FRONT
            )
            activeFaceMeteringRegion = null
            faceMeteringTracker.reset()
            isAeAfLocked = false
            isAeLockSuspendedForEvDrag = false
            cancelPendingAfResetLocked()
            val canTriggerAf = host.captureSession != null ||
                (host.extensionSession != null && host.activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true)
            isTapAfActive = canTriggerAf
            host.updateRepeatingRequestLocked()
            if (canTriggerAf) {
                triggerSingleAfLockLocked()
            }
            scheduleAfResetLocked()
        }
    }

    fun canLockAeAf(): Boolean {
        if (!host.characteristics.supportsAeLock) return false
        if (host.hasManualProOverrides()) return false
        if (host.extensionSession != null) {
            val keys = host.activeExtensionKeys ?: return false
            return CaptureRequest.CONTROL_AE_LOCK in keys
        }
        return host.captureSession != null
    }

    fun lockAeAf(
        normalizedX: Float,
        normalizedY: Float,
        viewportWidth: Int,
        viewportHeight: Int
    ) {
        host.postIfAlive {
            if (!canLockAeAf()) return@postIfAlive
            val chars = host.characteristics
            val array = chars.sensorActiveArray ?: return@postIfAlive
            val clampedX = normalizedX.coerceIn(0f, 1f)
            val clampedY = normalizedY.coerceIn(0f, 1f)
            val [mappedX, mappedY] = if (viewportWidth > 0 && viewportHeight > 0) {
                val crop = AspectRatioCropMath.computeCenterCropScale(
                    sourceWidth = host.uprightPreviewWidth,
                    sourceHeight = host.uprightPreviewHeight,
                    targetWidth = viewportWidth,
                    targetHeight = viewportHeight
                )
                (0.5f + (clampedX - 0.5f) * crop.scaleU).coerceIn(0f, 1f) to
                    (0.5f + (clampedY - 0.5f) * crop.scaleV).coerceIn(0f, 1f)
            } else {
                clampedX to clampedY
            }
            pendingAfRegion = CaptureRequestConfigurator.buildMeteringRectangle(
                sensorActiveArray = array,
                normalizedX = mappedX,
                normalizedY = mappedY,
                sensorOrientationDegrees = chars.sensorOrientationDegrees,
                isFrontFacing = host.activeLens == LensType.FRONT
            )
            activeFaceMeteringRegion = null
            faceMeteringTracker.reset()
            cancelPendingAfResetLocked()
            val canTriggerAf = host.captureSession != null ||
                (host.extensionSession != null && host.activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true)
            isTapAfActive = canTriggerAf
            isAeAfLocked = true
            isAeLockSuspendedForEvDrag = false
            host.updateRepeatingRequestLocked()
            if (canTriggerAf) {
                triggerSingleAfLockLocked()
            }
        }
    }

    fun unlockAeAf() {
        host.postIfAlive {
            if (!isAeAfLocked && !isTapAfActive && pendingAfRegion == null) return@postIfAlive
            cancelPendingAfResetLocked()
            isAeAfLocked = false
            isAeLockSuspendedForEvDrag = false
            isTapAfActive = false
            pendingAfRegion = null
            faceMeteringTracker.reset()
            cancelAfLockLocked()
            host.updateRepeatingRequestLocked()
        }
    }

    fun updateAeLockSuspendedForEvDrag(suspended: Boolean) {
        host.postIfAlive {
            if (!isAeAfLocked) return@postIfAlive
            val handler = host.cameraHandler
            handler?.removeCallbacks(aeRelockRunnable)
            if (suspended) {
                if (!isAeLockSuspendedForEvDrag) {
                    isAeLockSuspendedForEvDrag = true
                    host.updateRepeatingRequestLocked()
                }
            } else {
                if (handler != null) {
                    handler.postDelayed(aeRelockRunnable, AE_RELOCK_SETTLE_DELAY_MS)
                } else {
                    isAeLockSuspendedForEvDrag = false
                    host.updateRepeatingRequestLocked()
                }
            }
        }
    }

    fun pollFacesIfDueLocked(
        result: TotalCaptureResult,
        nowMs: Long
    ): Array<Face>? {
        if (host.characteristics.faceDetectMode == CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF) {
            cachedFaces = null
            return null
        }
        if (lastFacePollMs != 0L && nowMs >= lastFacePollMs && (nowMs - lastFacePollMs) < FACE_POLL_INTERVAL_MS) {
            return null
        }
        lastFacePollMs = nowMs
        val reportedMode = result.get(CaptureResult.STATISTICS_FACE_DETECT_MODE)
            ?: CaptureResult.STATISTICS_FACE_DETECT_MODE_OFF
        val faces = if (reportedMode != CaptureResult.STATISTICS_FACE_DETECT_MODE_OFF) {
            result.get(CaptureResult.STATISTICS_FACES)
        } else {
            null
        }
        cachedFaces = faces
        return faces ?: emptyArray()
    }

    fun evaluateFaceMeteringLocked(
        rawFaces: Array<Face>,
        nowMs: Long
    ) {
        val overrides = host.proOverrides
        val manualExposureOrFocus = overrides.enabled && (
            overrides.iso != null ||
                overrides.shutterTimeNanos != null ||
                overrides.manualFocusDiopters != null
            )
        val chars = host.characteristics
        if (isTapAfActive || isAeAfLocked || pendingAfRegion != null || manualExposureOrFocus || chars.maxAeRegions <= 0) {
            if (activeFaceMeteringRegion != null) {
                activeFaceMeteringRegion = null
                faceMeteringTracker.reset()
            }
            return
        }
        val array = chars.sensorActiveArray ?: return
        val sensorRegion = SensorRegion(array.left, array.top, array.right, array.bottom)
        val faces = rawFaces.map { face ->
            val b = face.bounds
            SensorRegion(b.left, b.top, b.right, b.bottom)
        }
        when (val update = faceMeteringTracker.evaluate(faces, sensorRegion, nowMs)) {
            FaceMeteringUpdate.NoChange -> Unit
            is FaceMeteringUpdate.ApplyRegion -> {
                val r = update.region
                activeFaceMeteringRegion = MeteringRectangle(
                    Rect(r.left, r.top, r.right, r.bottom),
                    FACE_METERING_WEIGHT
                )
                host.updateRepeatingRequestLocked()
            }
            FaceMeteringUpdate.ClearRegion -> {
                if (activeFaceMeteringRegion != null) {
                    activeFaceMeteringRegion = null
                    host.updateRepeatingRequestLocked()
                }
            }
        }
    }

    fun cancelPendingAfResetLocked() {
        val handler = host.cameraHandler ?: return
        handler.removeCallbacks(afResetRunnable)
        handler.removeCallbacks(aeRelockRunnable)
    }

    private fun scheduleAfResetLocked() {
        val handler = host.cameraHandler ?: return
        handler.removeCallbacks(afResetRunnable)
        handler.postDelayed(afResetRunnable, AF_LOCK_RESET_DELAY_MS)
    }

    private fun triggerSingleAfLockLocked() {
        val device = host.cameraDevice ?: return
        val prevSurface = host.previewSurface ?: return
        val stdSession = host.captureSession
        val extSession = host.extensionSession
        val localHandler = host.cameraHandler ?: return
        val localExecutor = host.cameraExecutor
        try {
            val afBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, host.currentRequestConfig())
                set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
            }
            if (stdSession != null) {
                stdSession.capture(afBuilder.build(), null, localHandler)
            } else if (extSession != null &&
                localExecutor != null &&
                host.activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true
            ) {
                extSession.capture(afBuilder.build(), localExecutor, object : CameraExtensionSession.ExtensionCaptureCallback() {})
            }
        } catch (e: Exception) {
            Timber.d(e, "Transient AF trigger failure during lens/session switch")
        }
    }

    internal fun cancelAfLockLocked() {
        val device = host.cameraDevice ?: return
        val prevSurface = host.previewSurface ?: return
        val stdSession = host.captureSession
        val extSession = host.extensionSession
        val localHandler = host.cameraHandler ?: return
        val localExecutor = host.cameraExecutor
        try {
            val cancelBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                CaptureRequestConfigurator.applyPreviewParams(this, host.currentRequestConfig())
                set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL)
            }
            if (stdSession != null) {
                stdSession.capture(cancelBuilder.build(), null, localHandler)
            } else if (extSession != null &&
                localExecutor != null &&
                host.activeExtensionKeys?.contains(CaptureRequest.CONTROL_AF_TRIGGER) == true
            ) {
                extSession.capture(
                    cancelBuilder.build(),
                    localExecutor,
                    object : CameraExtensionSession.ExtensionCaptureCallback() {}
                )
            }
        } catch (e: Exception) {
            Timber.d(e, "Best-effort AF unlock")
        }
    }

    private companion object {
        const val AF_LOCK_RESET_DELAY_MS = 4_000L
        const val AE_RELOCK_SETTLE_DELAY_MS = 250L
        const val FACE_METERING_WEIGHT = 700
        const val FACE_POLL_INTERVAL_MS = 250L
    }
}
