package com.aex.gekka.engine.camera

import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import com.aex.gekka.domain.camera.LensSelectionPolicy
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.ExtensionMode
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableSet
import timber.log.Timber

/**
 * Runtime Camera2 capability prober (zero hardcoded Samsung physical camera IDs).
 * Discovers zoom ratio range, physical focal lengths, optical stabilization, ISO/EV bounds,
 * and supported Camera2 Extensions dynamically across S25 Ultra, Galaxy Flagships, & Standard Android.
 */
internal class CameraCapabilityProber(private val cameraManager: CameraManager) {

    fun probe(deviceIdentity: DeviceIdentity): DeviceCameraCapabilities = runCatching {
        val cameraIds = cameraManager.cameraIdList
        var backId: String? = null
        var bestBackScore = -1f
        var frontId: String? = null

        for (id in cameraIds) {
            val chars = runCatching { cameraManager.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                val isLogicalMulti = caps?.contains(
                    CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA
                ) == true
                val zr = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                val zoomSpan = if (zr != null) (zr.upper - zr.lower).coerceAtLeast(0f) else 0f
                val score = (if (isLogicalMulti) 1000f else 0f) + zoomSpan
                if (score > bestBackScore) {
                    bestBackScore = score
                    backId = id
                }
            } else if (facing == CameraCharacteristics.LENS_FACING_FRONT && frontId == null) {
                frontId = id
            }
        }

        if (backId == null) {
            return DeviceCameraCapabilities(
                backCameraId = null,
                frontCameraId = frontId,
                hasFrontCamera = frontId != null
            )
        }

        val backChars = cameraManager.getCameraCharacteristics(backId)
        val zoomRange = backChars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
        val minZoom = zoomRange?.lower ?: 1.0f
        val maxZoom = zoomRange?.upper ?: 1.0f

        val focalLengths = buildList {
            backChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.forEach { add(it) }
            backChars.physicalCameraIds.forEach { physicalId ->
                try {
                    cameraManager.getCameraCharacteristics(physicalId)
                        .get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                        ?.forEach { add(it) }
                } catch (e: CameraAccessException) {
                    Timber.d(e, "Physical camera characteristics query restricted for %s", physicalId)
                } catch (e: IllegalArgumentException) {
                    Timber.d(e, "Physical camera characteristics query restricted for %s", physicalId)
                }
            }
        }.distinct()

        val backLenses = LensSelectionPolicy.discoverBackLenses(
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            physicalFocalLengthsMm = focalLengths,
            tier = deviceIdentity.tier
        )

        val extensions = probeExtensions(backId)
        val hasBackFlash = backChars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

        val oisModes = backChars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        val supportsOis = oisModes?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        val videoStabModes = backChars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
        val supportsVideoStab = videoStabModes?.contains(
            CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_ON
        ) == true
        val supportsPreviewStab = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            videoStabModes?.contains(
                CameraCharacteristics.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
            ) == true

        val caps = backChars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val hasRawCap = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        val rawSizes = backChars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.RAW_SENSOR)
        val supportsRawSensor = hasRawCap && !rawSizes.isNullOrEmpty()

        val isoRangeRaw = backChars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val isoRange = if (isoRangeRaw != null) isoRangeRaw.lower..isoRangeRaw.upper else 50..3200

        val shutterRaw = backChars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val shutterRange = if (shutterRaw != null) {
            shutterRaw.lower.coerceAtLeast(100_000L)..shutterRaw.upper.coerceAtMost(4_000_000_000L)
        } else {
            250_000L..1_000_000_000L
        }

        val maxFocusDiopters = (backChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 10.0f)
            .coerceAtLeast(1.0f)

        val evRangeRaw = backChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val evRange = if (evRangeRaw != null) evRangeRaw.lower..evRangeRaw.upper else -2..2

        val evStepRaw = backChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)
        val evStepEv = evStepRaw?.toFloat()?.takeIf { it.isFinite() && it > 0.01f } ?: 0.1f

        DeviceCameraCapabilities(
            backCameraId = backId,
            frontCameraId = frontId,
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            availableBackLenses = backLenses,
            hasFrontCamera = frontId != null,
            hasBackFlashUnit = hasBackFlash,
            supportedExtensions = extensions,
            supportsOpticalStabilization = supportsOis,
            supportsVideoStabilization = supportsVideoStab,
            supportsPreviewStabilization = supportsPreviewStab,
            supportsRawSensor = supportsRawSensor,
            isoRange = isoRange,
            shutterRangeNanos = shutterRange,
            maxFocusDiopters = maxFocusDiopters,
            exposureCompRange = evRange,
            exposureCompStepEv = evStepEv
        )
    }.getOrElse { err ->
        Timber.w(err, "CameraCapabilityProber failed; returning empty capabilities")
        DeviceCameraCapabilities(backCameraId = null, frontCameraId = null)
    }

    private fun probeExtensions(cameraId: String): ImmutableSet<ExtensionMode> {
        val supported = mutableSetOf(ExtensionMode.AUTO)
        try {
            val extChars = cameraManager.getCameraExtensionCharacteristics(cameraId)
            val raw = extChars.supportedExtensions
            if (CameraExtensionCharacteristics.EXTENSION_NIGHT in raw) supported += ExtensionMode.NIGHT
            if (CameraExtensionCharacteristics.EXTENSION_BOKEH in raw) supported += ExtensionMode.BOKEH
            if (CameraExtensionCharacteristics.EXTENSION_HDR in raw) supported += ExtensionMode.HDR
        } catch (e: CameraAccessException) {
            Timber.d(e, "Camera2 Extensions unavailable for %s, falling back to AUTO", cameraId)
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Camera2 Extensions unavailable for %s, falling back to AUTO", cameraId)
        }
        return supported.toImmutableSet()
    }
}
