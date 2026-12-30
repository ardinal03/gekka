package com.aex.gekka.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.Face
import android.os.SystemClock
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.SceneMetrics

/**
 * Throttled (`<= 2 Hz`, monotonic clock) extractor turning Camera2 [TotalCaptureResult]
 * into pure `:domain` [SceneMetrics] (incorporating both ISO and exposure time).
 */
internal class SceneMetricsExtractor(private val throttleMs: Long = 500L) {

    private var lastEmitMs: Long = 0L

    fun extractIfDue(
        result: TotalCaptureResult,
        sensorActiveArray: Rect?,
        activeLens: LensType,
        nowMs: Long = SystemClock.elapsedRealtime(),
        preExtractedFaces: Array<Face>? = null,
        hasPreExtractedFaces: Boolean = false
    ): SceneMetrics? {
        if (lastEmitMs != 0L && nowMs >= lastEmitMs && (nowMs - lastEmitMs) < throttleMs) return null
        lastEmitMs = nowMs

        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100
        val exposureNanos = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 16_666_666L
        val focusDiopters = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0.5f
        val zoom = result.get(CaptureResult.CONTROL_ZOOM_RATIO) ?: activeLens.nominalZoom
        val faces = if (hasPreExtractedFaces) {
            preExtractedFaces
        } else if (
            (result.get(CaptureResult.STATISTICS_FACE_DETECT_MODE) ?: CaptureResult.STATISTICS_FACE_DETECT_MODE_OFF) !=
            CaptureResult.STATISTICS_FACE_DETECT_MODE_OFF
        ) {
            result.get(CaptureResult.STATISTICS_FACES)
        } else {
            null
        }
        val sensorArea = sensorActiveArray?.let {
            (it.width().toFloat() * it.height().toFloat()).coerceAtLeast(1f)
        } ?: 1f
        val largestFaceRatio = faces?.maxOfOrNull { face ->
            val bounds = face.bounds
            ((bounds.width().toFloat() * bounds.height().toFloat()) / sensorArea).coerceIn(0f, 1f)
        } ?: 0f

        // Incorporate both ISO gain and exposure duration (long exposures at moderate ISO indicate low light)
        val isoPenalty = ((iso - 50f) / 3200f).coerceIn(0f, 1f)
        val shutterPenalty = if (exposureNanos > 33_333_333L) {
            ((exposureNanos - 33_333_333L) / 100_000_000f).coerceIn(0f, 0.55f)
        } else {
            0f
        }
        val estBrightness = (1f - isoPenalty - shutterPenalty).coerceIn(0.05f, 1.0f)

        return SceneMetrics(
            iso = iso,
            aeBrightness = estBrightness,
            faceCount = faces?.size ?: 0,
            largestFaceAreaRatio = largestFaceRatio,
            focusDistanceDiopters = focusDiopters,
            currentZoomRatio = zoom,
            activeLens = activeLens
        )
    }
}
