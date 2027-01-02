package com.aex.gekka.engine.camera

import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.util.Range

/**
 * Immutable snapshot of per-camera capabilities parsed from [CameraCharacteristics].
 */
internal data class CameraCharacteristicsSnapshot(
    val sensorActiveArray: Rect? = null,
    val sensorOrientationDegrees: Int = 90,
    val maxAfRegions: Int = 0,
    val maxAeRegions: Int = 0,
    val supportsOis: Boolean = false,
    val supportsVideoStabilization: Boolean = false,
    val supportsPreviewStabilization: Boolean = false,
    val supportsEdgeOff: Boolean = true,
    val supportsContinuousVideoAf: Boolean = false,
    val supportsContinuousPictureAf: Boolean = true,
    val supportsAutoAf: Boolean = true,
    val supportsAeLock: Boolean = true,
    val evRange: IntRange = -2..2,
    val isoRange: IntRange = 50..3200,
    val shutterRange: LongRange = 250_000L..1_000_000_000L,
    val maxFocusDiopters: Float = 10.0f,
    val hasFlashUnit: Boolean = false,
    val faceDetectMode: Int = CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF,
    val fpsRanges: List<Range<Int>> = emptyList()
)

internal object CameraCharacteristicsParser {

    fun parse(chars: CameraCharacteristics?): CameraCharacteristicsSnapshot {
        val oisModes = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        val videoStabModes = chars?.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
        val edgeModes = chars?.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)
        val afModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        val evRaw = chars?.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val isoRaw = chars?.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val shutterRaw = chars?.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val maxFaceCount = chars?.get(CameraCharacteristics.STATISTICS_INFO_MAX_FACE_COUNT) ?: 0
        val faceModes = chars?.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)

        val faceDetectMode = when {
            maxFaceCount <= 0 || faceModes == null -> CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE in faceModes ->
                CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE
            CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL in faceModes ->
                CameraMetadata.STATISTICS_FACE_DETECT_MODE_FULL
            else -> CameraMetadata.STATISTICS_FACE_DETECT_MODE_OFF
        }

        return CameraCharacteristicsSnapshot(
            sensorActiveArray = chars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE),
            sensorOrientationDegrees = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90,
            maxAfRegions = chars?.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0,
            maxAeRegions = chars?.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0,
            supportsOis = oisModes?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true,
            supportsVideoStabilization = videoStabModes?.contains(
                CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON
            ) == true,
            supportsPreviewStabilization = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                videoStabModes?.contains(
                    CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
                ) == true,
            supportsEdgeOff = edgeModes?.contains(CameraCharacteristics.EDGE_MODE_OFF) != false,
            supportsContinuousVideoAf = afModes?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO) == true,
            supportsContinuousPictureAf = afModes == null ||
                afModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE),
            supportsAutoAf = afModes == null || afModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO),
            supportsAeLock = chars?.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) != false,
            evRange = if (evRaw != null) evRaw.lower..evRaw.upper else -2..2,
            isoRange = if (isoRaw != null) isoRaw.lower..isoRaw.upper else 50..3200,
            shutterRange = if (shutterRaw != null) {
                shutterRaw.lower.coerceAtLeast(100_000L)..shutterRaw.upper.coerceAtMost(4_000_000_000L)
            } else {
                250_000L..1_000_000_000L
            },
            maxFocusDiopters = (chars?.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 10.0f)
                .coerceAtLeast(1.0f),
            hasFlashUnit = chars?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
            faceDetectMode = faceDetectMode,
            fpsRanges = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.toList().orEmpty()
        )
    }
}
