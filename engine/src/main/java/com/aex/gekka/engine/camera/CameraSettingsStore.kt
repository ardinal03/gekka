package com.aex.gekka.engine.camera

import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import com.aex.gekka.domain.camera.AspectRatioCropMath
import com.aex.gekka.domain.camera.LensSelectionPolicy
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.ProOverrides

/**
 * Holds Camera2 configuration state and builds immutable [RequestConfigSnapshot]s for preview,
 * still capture, and Extension session filtering.
 */
internal class CameraSettingsStore {

    @Volatile
    var activeLens: LensType = LensType.WIDE

    @Volatile
    var customZoomRatio: Float? = null

    @Volatile
    var requestedExtension: ExtensionMode = ExtensionMode.AUTO

    @Volatile
    var activeExtension: ExtensionMode = ExtensionMode.AUTO

    @Volatile
    var exposureOffset: Int = 0

    @Volatile
    var reduceEdgeSharpening: Boolean = true

    @Volatile
    var flashMode: FlashMode = FlashMode.OFF

    @Volatile
    var proOverrides: ProOverrides = ProOverrides()

    @Volatile
    var deviceRotationDegrees: Int = 0

    @Volatile
    var targetVideoFps: Int? = null

    @Volatile
    var isVideoMode: Boolean = false

    @Volatile
    var videoStabilizationEnabled: Boolean = true

    @Volatile
    var organicRawEnabled: Boolean = false

    @Volatile
    var failedExtension: ExtensionMode? = null

    @Volatile
    var lastMeteredIso: Int = CaptureRequestConfigurator.FALLBACK_MANUAL_ISO

    @Volatile
    var lastMeteredExposureNanos: Long = CaptureRequestConfigurator.FALLBACK_MANUAL_SHUTTER_NANOS

    fun hasManualProOverrides(overrides: ProOverrides = proOverrides): Boolean =
        overrides.enabled && (
            overrides.iso != null ||
                overrides.shutterTimeNanos != null ||
                overrides.manualFocusDiopters != null ||
                overrides.whiteBalanceKelvin != null
            )

    fun effectiveSessionExtension(): ExtensionMode {
        if (activeLens == LensType.FRONT ||
            flashMode != FlashMode.OFF ||
            hasManualProOverrides() ||
            (organicRawEnabled && !isVideoMode)
        ) {
            return ExtensionMode.AUTO
        }
        val requested = requestedExtension
        return if (requested != ExtensionMode.AUTO && requested == failedExtension) {
            ExtensionMode.AUTO
        } else {
            requested
        }
    }

    fun buildRequestConfig(
        capabilities: DeviceCameraCapabilities,
        chars: CameraCharacteristicsSnapshot,
        isTapAfActive: Boolean,
        isAeAfLocked: Boolean,
        isAeLockSuspendedForEvDrag: Boolean,
        pendingAfRegion: MeteringRectangle?,
        activeFaceMeteringRegion: MeteringRectangle?,
        supportedKeys: Set<CaptureRequest.Key<*>>?
    ): RequestConfigSnapshot {
        val resolvedZoom = if (activeLens == LensType.FRONT) {
            1.0f
        } else {
            customZoomRatio ?: LensSelectionPolicy.resolveZoomRatio(activeLens, capabilities)
        }
        return RequestConfigSnapshot(
            zoomRatio = resolvedZoom,
            exposureOffset = exposureOffset.coerceIn(chars.evRange.first, chars.evRange.last),
            supportsOis = chars.supportsOis,
            supportsVideoStabilization = chars.supportsVideoStabilization,
            supportsPreviewStabilization = chars.supportsPreviewStabilization,
            isVideoMode = isVideoMode,
            videoStabilizationEnabled = videoStabilizationEnabled,
            hasFlashUnit = chars.hasFlashUnit,
            supportsEdgeOff = chars.supportsEdgeOff,
            supportsContinuousVideoAf = chars.supportsContinuousVideoAf,
            supportsContinuousPictureAf = chars.supportsContinuousPictureAf,
            supportsAutoAf = chars.supportsAutoAf,
            tapAfLockActive = isTapAfActive,
            aeLockEnabled = isAeAfLocked && !isAeLockSuspendedForEvDrag && chars.supportsAeLock,
            reduceEdgeSharpening = reduceEdgeSharpening,
            maxAfRegions = chars.maxAfRegions,
            maxAeRegions = chars.maxAeRegions,
            isoRange = chars.isoRange,
            shutterRangeNanos = chars.shutterRange,
            maxFocusDiopters = chars.maxFocusDiopters,
            fallbackManualIso = lastMeteredIso,
            fallbackManualShutterNanos = lastMeteredExposureNanos,
            flashMode = flashMode,
            proOverrides = proOverrides,
            afRegion = if (chars.maxAfRegions > 0) pendingAfRegion else null,
            faceMeteringRegion = if (chars.maxAeRegions > 0) activeFaceMeteringRegion else null,
            jpegOrientationDegrees = AspectRatioCropMath.computeJpegOrientation(
                sensorOrientationDegrees = chars.sensorOrientationDegrees,
                deviceRotationDegrees = deviceRotationDegrees,
                isFrontFacing = activeLens == LensType.FRONT
            ),
            supportedFaceDetectMode = chars.faceDetectMode,
            targetFpsRange = FpsRangeSelector.select(chars.fpsRanges, targetVideoFps),
            supportedKeys = supportedKeys
        )
    }

    fun filterForExtensionSession(raw: RequestConfigSnapshot): RequestConfigSnapshot {
        val allowed = raw.supportedKeys ?: return raw
        return raw.copy(
            zoomRatio = if (CaptureRequest.CONTROL_ZOOM_RATIO in allowed) raw.zoomRatio else 1.0f,
            exposureOffset = if (CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION in allowed) raw.exposureOffset else 0,
            reduceEdgeSharpening = CaptureRequest.EDGE_MODE in allowed && raw.reduceEdgeSharpening,
            flashMode = if (CaptureRequest.CONTROL_AE_MODE in allowed) raw.flashMode else FlashMode.OFF,
            proOverrides = if (CaptureRequest.COLOR_CORRECTION_GAINS in allowed) {
                raw.proOverrides.copy(iso = null, shutterTimeNanos = null, manualFocusDiopters = null)
            } else {
                ProOverrides()
            },
            afRegion = if (CaptureRequest.CONTROL_AF_REGIONS in allowed) raw.afRegion else null,
            faceMeteringRegion = if (CaptureRequest.CONTROL_AE_REGIONS in allowed) raw.faceMeteringRegion else null,
            targetFpsRange = if (CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE in allowed) raw.targetFpsRange else null
        )
    }

    fun resetOnRelease() {
        isVideoMode = false
        organicRawEnabled = false
        activeLens = LensType.WIDE
        customZoomRatio = null
        requestedExtension = ExtensionMode.AUTO
        activeExtension = ExtensionMode.AUTO
        failedExtension = null
        exposureOffset = 0
        flashMode = FlashMode.OFF
        proOverrides = ProOverrides()
        targetVideoFps = null
        lastMeteredIso = CaptureRequestConfigurator.FALLBACK_MANUAL_ISO
        lastMeteredExposureNanos = CaptureRequestConfigurator.FALLBACK_MANUAL_SHUTTER_NANOS
    }
}
