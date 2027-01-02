package com.aex.gekka.engine.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraExtensionSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.Build
import android.os.SystemClock
import com.aex.gekka.domain.model.SceneMetrics

/**
 * Handles standard and Extension Camera2 preview capture callbacks, extracting throttled
 * [SceneMetrics] and dispatching face metering updates.
 */
internal class CameraPreviewCallback(
    private val settings: CameraSettingsStore,
    private val afMeteringController: CameraAfMeteringController,
    private val captureCoordinator: CameraCaptureCoordinator,
    private val metricsExtractor: SceneMetricsExtractor,
    private val getCharacteristicsSnapshot: () -> CameraCharacteristicsSnapshot,
    private val onSceneMetrics: (SceneMetrics) -> Unit
) {

    val standardCallback: CameraCaptureSession.CaptureCallback =
        object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureProgressed(
                session: CameraCaptureSession,
                request: CaptureRequest,
                partialResult: CaptureResult
            ) {
                captureCoordinator.processAePrecaptureResult(partialResult, isTotalResult = false)
            }

            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult
            ) {
                captureCoordinator.processAePrecaptureResult(result, isTotalResult = true)
                val overrides = settings.proOverrides
                if (!overrides.enabled || (overrides.iso == null && overrides.shutterTimeNanos == null)) {
                    result.get(CaptureResult.SENSOR_SENSITIVITY)?.takeIf { it > 0 }?.let {
                        settings.lastMeteredIso = it
                    }
                    result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.takeIf { it > 0L }?.let {
                        settings.lastMeteredExposureNanos = it
                    }
                }
                processTotalResult(result)
            }
        }

    fun createExtensionCallback(): CameraExtensionSession.ExtensionCaptureCallback =
        object : CameraExtensionSession.ExtensionCaptureCallback() {
            override fun onCaptureResultAvailable(
                session: CameraExtensionSession,
                request: CaptureRequest,
                result: TotalCaptureResult
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    processTotalResult(result)
                }
            }
        }

    private fun processTotalResult(result: TotalCaptureResult) {
        val nowMs = SystemClock.elapsedRealtime()
        val polledFaces = afMeteringController.pollFacesIfDueLocked(result, nowMs)
        metricsExtractor.extractIfDue(
            result = result,
            sensorActiveArray = getCharacteristicsSnapshot().sensorActiveArray,
            activeLens = settings.activeLens,
            nowMs = nowMs,
            preExtractedFaces = afMeteringController.cachedFaces,
            hasPreExtractedFaces = true
        )?.let(onSceneMetrics)
        if (polledFaces != null) {
            afMeteringController.evaluateFaceMeteringLocked(polledFaces, nowMs)
        }
    }
}
