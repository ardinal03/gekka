package com.aex.gekka.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import android.os.Build
import android.util.Range
import com.aex.gekka.domain.camera.WhiteBalanceKelvinMapper
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.ProOverrides

internal data class RequestConfigSnapshot(
    val zoomRatio: Float,
    val exposureOffset: Int,
    val supportsOis: Boolean,
    val supportsVideoStabilization: Boolean = false,
    val supportsPreviewStabilization: Boolean = false,
    val isVideoMode: Boolean = false,
    val videoStabilizationEnabled: Boolean = true,
    val hasFlashUnit: Boolean = false,
    val supportsEdgeOff: Boolean,
    val supportsContinuousVideoAf: Boolean = true,
    val supportsContinuousPictureAf: Boolean = true,
    val supportsAutoAf: Boolean = true,
    val tapAfLockActive: Boolean = false,
    val aeLockEnabled: Boolean = false,
    val reduceEdgeSharpening: Boolean,
    val maxAfRegions: Int,
    val maxAeRegions: Int,
    val isoRange: IntRange,
    val shutterRangeNanos: LongRange,
    val maxFocusDiopters: Float,
    val fallbackManualIso: Int = CaptureRequestConfigurator.FALLBACK_MANUAL_ISO,
    val fallbackManualShutterNanos: Long = CaptureRequestConfigurator.FALLBACK_MANUAL_SHUTTER_NANOS,
    val flashMode: FlashMode,
    val proOverrides: ProOverrides,
    val afRegion: MeteringRectangle?,
    val faceMeteringRegion: MeteringRectangle? = null,
    val jpegOrientationDegrees: Int,
    val supportedFaceDetectMode: Int = CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF,
    val targetFpsRange: Range<Int>? = null,
    val supportedKeys: Set<CaptureRequest.Key<*>>? = null
)

/**
 * Configures Camera2 [CaptureRequest.Builder] for standard & Extension preview, AF metering,
 * and upright still JPEG captures while respecting active camera & Extension key bounds.
 */
internal object CaptureRequestConfigurator {

    private const val STILL_JPEG_QUALITY: Byte = 96
    const val FALLBACK_MANUAL_ISO = 200
    const val FALLBACK_MANUAL_SHUTTER_NANOS = 16_666_666L

    fun applyPreviewParams(builder: CaptureRequest.Builder, config: RequestConfigSnapshot) {
        val allowed = config.supportedKeys
        fun <T> setIfSupported(key: CaptureRequest.Key<T>, value: T) {
            if (allowed == null || key in allowed) {
                builder.set(key, value)
            }
        }

        setIfSupported(CaptureRequest.CONTROL_ZOOM_RATIO, config.zoomRatio)
        // Prefer CONTINUOUS_VIDEO for smooth hysteresis-damped 60fps PDAF without indoor focus
        // hunting, but switch temporarily to CONTROL_AF_MODE_AUTO during Tap-to-Focus so
        // CONTROL_AF_TRIGGER_START performs a genuine ACTIVE_SCAN instead of locking the old focus.
        val afMode = when {
            config.tapAfLockActive && config.supportsAutoAf -> CaptureRequest.CONTROL_AF_MODE_AUTO
            config.supportsContinuousVideoAf -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            config.supportsContinuousPictureAf -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            else -> CaptureRequest.CONTROL_AF_MODE_OFF
        }
        setIfSupported(CaptureRequest.CONTROL_AF_MODE, afMode)
        setIfSupported(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, config.exposureOffset)

        // Video Stabilization (S25U fused OIS+EIS PREVIEW_STABILIZATION on API 33+, fallback MODE_ON).
        // Per Camera2 HAL contract, disable discrete LENS_OPTICAL_STABILIZATION while video
        // stabilization is active so HAL fuses OIS+EIS cleanly without double-compensation warble.
        val allowVideoStab = config.isVideoMode && config.videoStabilizationEnabled && allowed == null
        val videoStabActive = if (
            allowVideoStab &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            config.supportsPreviewStabilization
        ) {
            setIfSupported(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
            )
            true
        } else if (allowVideoStab && config.supportsVideoStabilization) {
            setIfSupported(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
            )
            true
        } else {
            if (config.supportsVideoStabilization || config.supportsPreviewStabilization) {
                setIfSupported(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                )
            }
            false
        }

        if (config.supportsOis) {
            setIfSupported(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                if (videoStabActive) {
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
                } else {
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                }
            )
        }
        if (config.reduceEdgeSharpening && config.supportsEdgeOff) {
            setIfSupported(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
        }

        if (config.isVideoMode) {
            setIfSupported(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            val torchMode = if (config.flashMode == FlashMode.ON && config.hasFlashUnit) {
                CaptureRequest.FLASH_MODE_TORCH
            } else {
                CaptureRequest.FLASH_MODE_OFF
            }
            setIfSupported(CaptureRequest.FLASH_MODE, torchMode)
        } else {
            val effectiveFlash = if (config.hasFlashUnit) config.flashMode else FlashMode.OFF
            when (effectiveFlash) {
                FlashMode.OFF -> {
                    setIfSupported(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    setIfSupported(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }
                FlashMode.AUTO -> {
                    setIfSupported(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH)
                }
                FlashMode.ON -> {
                    setIfSupported(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                }
            }
        }

        val manualFocusActive = config.proOverrides.enabled && config.proOverrides.manualFocusDiopters != null
        val manualExposureActive = config.proOverrides.enabled && allowed == null &&
            (config.proOverrides.iso != null || config.proOverrides.shutterTimeNanos != null)
        val manualWbKelvin = if (config.proOverrides.enabled) config.proOverrides.whiteBalanceKelvin else null

        if (!manualExposureActive) {
            config.targetFpsRange?.let { fpsRange ->
                setIfSupported(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
            }
            setIfSupported(CaptureRequest.CONTROL_AE_LOCK, config.aeLockEnabled)
        }

        if (!manualFocusActive) {
            val tapRegion = config.afRegion
            val faceRegion = if (tapRegion == null && !manualExposureActive) {
                config.faceMeteringRegion
            } else {
                null
            }
            val activeRegion = tapRegion ?: faceRegion
            if (activeRegion != null) {
                if (config.maxAfRegions > 0) {
                    setIfSupported(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(activeRegion))
                }
                if (config.maxAeRegions > 0 && !manualExposureActive) {
                    setIfSupported(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(activeRegion))
                }
            }
        }

        if (manualWbKelvin != null) {
            val gains = WhiteBalanceKelvinMapper.toRggbGains(manualWbKelvin)
            setIfSupported(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
            setIfSupported(
                CaptureRequest.COLOR_CORRECTION_MODE,
                CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
            )
            setIfSupported(
                CaptureRequest.COLOR_CORRECTION_GAINS,
                RggbChannelVector(gains.red, gains.greenEven, gains.greenOdd, gains.blue)
            )
        } else {
            setIfSupported(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
            setIfSupported(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_FAST)
        }

        if (config.proOverrides.enabled && allowed == null) {
            val iso = config.proOverrides.iso
            val shutter = config.proOverrides.shutterTimeNanos
            if (iso != null || shutter != null) {
                val safeIso = (iso ?: config.fallbackManualIso).coerceIn(config.isoRange.first, config.isoRange.last)
                val safeShutter = (shutter ?: config.fallbackManualShutterNanos)
                    .coerceIn(config.shutterRangeNanos.first, config.shutterRangeNanos.last)
                setIfSupported(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                setIfSupported(CaptureRequest.SENSOR_SENSITIVITY, safeIso)
                setIfSupported(CaptureRequest.SENSOR_EXPOSURE_TIME, safeShutter)
            }
            config.proOverrides.manualFocusDiopters?.takeIf { it.isFinite() }?.let { focus ->
                val safeFocus = focus.coerceIn(0f, config.maxFocusDiopters)
                setIfSupported(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                setIfSupported(CaptureRequest.LENS_FOCUS_DISTANCE, safeFocus)
            }
        }

        if (config.supportedFaceDetectMode != CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF) {
            setIfSupported(
                CaptureRequest.STATISTICS_FACE_DETECT_MODE,
                config.supportedFaceDetectMode
            )
        }
    }

    fun applyStillCaptureParams(builder: CaptureRequest.Builder, config: RequestConfigSnapshot) {
        // Clear preview FPS floor on still JPEG captures so dark-room shutter speed is never restricted
        applyPreviewParams(builder, config.copy(targetFpsRange = null))
        val manualExposureActive = config.proOverrides.enabled && config.supportedKeys == null &&
            (config.proOverrides.iso != null || config.proOverrides.shutterTimeNanos != null)
        if (manualExposureActive && config.hasFlashUnit && !config.isVideoMode && config.flashMode == FlashMode.ON) {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_SINGLE)
        }
        builder.set(CaptureRequest.JPEG_ORIENTATION, config.jpegOrientationDegrees)
        builder.set(CaptureRequest.JPEG_QUALITY, STILL_JPEG_QUALITY)
    }

    /**
     * Maps portrait screen coordinates `(normalizedX, normalizedY)` into landscape Camera2 sensor
     * coordinates accounting for `sensorOrientationDegrees` (90° back / 270° + X-mirror front).
     */
    fun buildMeteringRectangle(
        sensorActiveArray: Rect,
        normalizedX: Float,
        normalizedY: Float,
        sensorOrientationDegrees: Int,
        isFrontFacing: Boolean
    ): MeteringRectangle {
        if (sensorActiveArray.width() < 2 || sensorActiveArray.height() < 2) {
            return MeteringRectangle(0, 0, 0, 0, 0)
        }
        val sx = normalizedX.coerceIn(0f, 1f).let { if (isFrontFacing) 1f - it else it }
        val sy = normalizedY.coerceIn(0f, 1f)
        val [sensorNormX, sensorNormY] = when (((sensorOrientationDegrees % 360) + 360) % 360) {
            90 -> sy to (1f - sx)
            180 -> (1f - sx) to (1f - sy)
            270 -> (1f - sy) to sx
            else -> sx to sy
        }

        val cx = (sensorNormX * sensorActiveArray.width()).toInt()
        val cy = (sensorNormY * sensorActiveArray.height()).toInt()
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
