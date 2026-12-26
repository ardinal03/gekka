package com.aex.noctis.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.SceneMetrics

/**
 * Throttled (`<= 2 Hz`) extractor turning Camera2 [TotalCaptureResult] into pure `:domain` [SceneMetrics].
 */
internal class SceneMetricsExtractor(private val throttleMs: Long = 500L) {

    private var lastEmitMs: Long = 0L

    fun extractIfDue(
        result: TotalCaptureResult,
        sensorActiveArray: Rect?,
        activeLens: LensType,
        nowMs: Long = System.currentTimeMillis()
    ): SceneMetrics? {
        if (nowMs - lastEmitMs < throttleMs) return null
        lastEmitMs = nowMs

        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 100
        val focusDiopters = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0.5f
        val zoom = result.get(CaptureResult.CONTROL_ZOOM_RATIO) ?: activeLens.nominalZoom
        val faces = result.get(CaptureResult.STATISTICS_FACES)
        val sensorArea = sensorActiveArray?.let {
            (it.width().toFloat() * it.height().toFloat()).coerceAtLeast(1f)
        } ?: 1f
        val largestFaceRatio = faces?.maxOfOrNull { face ->
            val bounds = face.bounds
            ((bounds.width().toFloat() * bounds.height().toFloat()) / sensorArea).coerceIn(0f, 1f)
        } ?: 0f

        val estBrightness = (1f - ((iso - 50f) / 3200f)).coerceIn(0.05f, 1.0f)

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
