package com.aex.gekka.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.Face
import android.hardware.camera2.params.MeteringRectangle
import com.aex.gekka.domain.camera.FaceMeteringTracker
import com.aex.gekka.domain.camera.FaceMeteringUpdate
import com.aex.gekka.domain.camera.SensorRegion
import com.aex.gekka.domain.model.ProOverrides

/**
 * Throttles Camera2 face detection polling and evaluates smoothed face AE/AF metering regions.
 * All methods must be called on the dedicated Camera2 handler thread.
 */
internal class FaceMeteringEvaluator {

    private val faceMeteringTracker = FaceMeteringTracker()
    private var lastFacePollMs: Long = 0L
    var activeFaceMeteringRegion: MeteringRectangle? = null
        private set
    var cachedFaces: Array<Face>? = null
        private set

    fun reset() {
        lastFacePollMs = 0L
        cachedFaces = null
        activeFaceMeteringRegion = null
        faceMeteringTracker.reset()
    }

    fun clearActiveRegion() {
        activeFaceMeteringRegion = null
        faceMeteringTracker.reset()
    }

    fun pollFacesIfDueLocked(
        result: TotalCaptureResult,
        faceDetectMode: Int,
        nowMs: Long
    ): Array<Face>? {
        if (faceDetectMode == CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF) {
            cachedFaces = null
            return null
        }
        if (lastFacePollMs != 0L && nowMs >= lastFacePollMs && (nowMs - lastFacePollMs) < FACE_POLL_INTERVAL_MS) {
            return null
        }
        lastFacePollMs = nowMs
        val reportedMode = result.get(CaptureResult.STATISTICS_FACE_DETECT_MODE)
            ?: CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF
        val faces = if (reportedMode != CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF) {
            result.get(CaptureResult.STATISTICS_FACES)
        } else {
            null
        }
        cachedFaces = faces
        return faces ?: emptyArray()
    }

    /**
     * Returns `true` when the repeating capture request must be updated.
     */
    fun evaluateFaceMeteringLocked(
        rawFaces: Array<Face>,
        nowMs: Long,
        overrides: ProOverrides,
        characteristics: CameraCharacteristicsSnapshot,
        isTapAfActive: Boolean,
        isAeAfLocked: Boolean,
        hasPendingAfRegion: Boolean
    ): Boolean {
        val manualExposureOrFocus = overrides.enabled && (
            overrides.iso != null ||
                overrides.shutterTimeNanos != null ||
                overrides.manualFocusDiopters != null
            )
        if (isTapAfActive || isAeAfLocked || hasPendingAfRegion || manualExposureOrFocus || characteristics.maxAeRegions <= 0) {
            if (activeFaceMeteringRegion != null) {
                clearActiveRegion()
            }
            return false
        }
        val array = characteristics.sensorActiveArray ?: return false
        val sensorRegion = SensorRegion(array.left, array.top, array.right, array.bottom)
        val faces = rawFaces.map { face ->
            val b = face.bounds
            SensorRegion(b.left, b.top, b.right, b.bottom)
        }
        return when (val update = faceMeteringTracker.evaluate(faces, sensorRegion, nowMs)) {
            FaceMeteringUpdate.NoChange -> false
            is FaceMeteringUpdate.ApplyRegion -> {
                val r = update.region
                activeFaceMeteringRegion = MeteringRectangle(
                    Rect(r.left, r.top, r.right, r.bottom),
                    FACE_METERING_WEIGHT
                )
                true
            }
            FaceMeteringUpdate.ClearRegion -> {
                if (activeFaceMeteringRegion != null) {
                    activeFaceMeteringRegion = null
                    true
                } else {
                    false
                }
            }
        }
    }

    private companion object {
        const val FACE_METERING_WEIGHT = 700
        const val FACE_POLL_INTERVAL_MS = 250L
    }
}
