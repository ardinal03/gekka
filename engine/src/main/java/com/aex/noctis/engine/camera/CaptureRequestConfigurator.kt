package com.aex.noctis.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import com.aex.noctis.domain.camera.WhiteBalanceKelvinMapper
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.ProOverrides

internal data class RequestConfigSnapshot(
    val zoomRatio: Float,
    val exposureOffset: Int,
    val supportsOis: Boolean,
    val reduceEdgeSharpening: Boolean,
    val flashMode: FlashMode,
    val proOverrides: ProOverrides,
    val afRegion: MeteringRectangle?,
    val jpegOrientationDegrees: Int
)

/**
 * Configures Camera2 [CaptureRequest.Builder] for preview, AF trigger, and upright still JPEG captures.
 */
internal object CaptureRequestConfigurator {

    private const val STILL_JPEG_QUALITY: Byte = 96
    private const val FALLBACK_MANUAL_ISO = 200
    private const val FALLBACK_MANUAL_SHUTTER_NANOS = 16_666_666L

    fun applyPreviewParams(builder: CaptureRequest.Builder, config: RequestConfigSnapshot) {
        builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, config.zoomRatio)
        builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, config.exposureOffset)

        if (config.supportsOis) {
            builder.set(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
        }
        if (config.reduceEdgeSharpening) {
            builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
        }

        when (config.flashMode) {
            FlashMode.OFF -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
            }
            FlashMode.AUTO -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
            }
            FlashMode.ON -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
            }
        }

        val manualFocusActive = config.proOverrides.enabled && config.proOverrides.manualFocusDiopters != null
        val manualWbKelvin = if (config.proOverrides.enabled) config.proOverrides.whiteBalanceKelvin else null

        if (!manualFocusActive) {
            config.afRegion?.let { region ->
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(region))
                builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(region))
            }
        }

        if (manualWbKelvin != null) {
            val gains = WhiteBalanceKelvinMapper.toRggbGains(manualWbKelvin)
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            builder.set(
                CaptureRequest.COLOR_CORRECTION_MODE,
                CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
            )
            builder.set(
                CaptureRequest.COLOR_CORRECTION_GAINS,
                RggbChannelVector(gains.red, gains.greenEven, gains.greenOdd, gains.blue)
            )
        } else {
            // Explicitly restore Auto White Balance when returning from manual Kelvin to AUTO
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_FAST)
        }

        if (config.proOverrides.enabled) {
            val iso = config.proOverrides.iso
            val shutter = config.proOverrides.shutterTimeNanos
            if (iso != null || shutter != null) {
                // Samsung Camera2 HAL requires both ISO & Shutter when AE is disabled to avoid frozen exposure
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso ?: FALLBACK_MANUAL_ISO)
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, shutter ?: FALLBACK_MANUAL_SHUTTER_NANOS)
            }
            config.proOverrides.manualFocusDiopters?.let { focus ->
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, focus)
            }
        }

        builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE)
    }

    fun applyStillCaptureParams(builder: CaptureRequest.Builder, config: RequestConfigSnapshot) {
        applyPreviewParams(builder, config)
        builder.set(CaptureRequest.JPEG_ORIENTATION, config.jpegOrientationDegrees)
        builder.set(CaptureRequest.JPEG_QUALITY, STILL_JPEG_QUALITY)
    }

    fun buildMeteringRectangle(sensorActiveArray: Rect, normalizedX: Float, normalizedY: Float): MeteringRectangle {
        val cx = (normalizedX.coerceIn(0f, 1f) * sensorActiveArray.width()).toInt()
        val cy = (normalizedY.coerceIn(0f, 1f) * sensorActiveArray.height()).toInt()
        val half = (minOf(sensorActiveArray.width(), sensorActiveArray.height()) * 0.08f).toInt().coerceAtLeast(64)
        val rect = Rect(
            (cx - half).coerceIn(0, sensorActiveArray.width() - 1),
            (cy - half).coerceIn(0, sensorActiveArray.height() - 1),
            (cx + half).coerceIn(1, sensorActiveArray.width()),
            (cy + half).coerceIn(1, sensorActiveArray.height())
        )
        return MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX - 1)
    }
}
