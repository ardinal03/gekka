package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.ThermalLevel

/**
 * Pure domain policy governing Gekka's `RAW Organik` capture eligibility, silent JPEG fallback,
 * and ISO/thermal-adaptive burst frame counts.
 */
object OrganicRawPolicy {

    const val MAX_DIGITAL_ZOOM_FACTOR = 2.0f
    const val ISO_BRIGHT_MAX = 250
    const val ISO_INDOOR_MAX = 800

    /**
     * Computes the digital zoom multiplier relative to the active physical lens's optical base.
     */
    fun effectiveDigitalZoom(activeLens: LensType, currentZoomRatio: Float): Float {
        if (!currentZoomRatio.isFinite() || currentZoomRatio <= 0f) return 1.0f
        val baseOpticalZoom = when (activeLens) {
            LensType.ULTRAWIDE -> 0.6f
            LensType.WIDE, LensType.STREET_1_5X -> 1.0f
            LensType.TELE_3X -> 3.0f
            LensType.PERISCOPE_5X, LensType.ZOOM_10X -> 5.0f
            LensType.FRONT -> 1.0f
        }
        return (currentZoomRatio / baseOpticalZoom).coerceAtLeast(1.0f)
    }

    /**
     * Returns true only when `RAW Organik` should run instead of standard JPEG capture.
     * Silently falls back to JPEG on front camera, active Flash, digital zoom > 2.0x, or SEVERE thermal.
     */
    fun shouldUseOrganicRaw(
        boost: PhotoSceneBoost,
        activeLens: LensType,
        flashMode: FlashMode,
        currentZoomRatio: Float,
        thermalLevel: ThermalLevel,
        supportsRawSensor: Boolean
    ): Boolean {
        if (boost != PhotoSceneBoost.ORGANIC || !supportsRawSensor) return false
        if (activeLens == LensType.FRONT) return false
        if (flashMode != FlashMode.OFF) return false
        if (thermalLevel == ThermalLevel.SEVERE) return false
        if (!currentZoomRatio.isFinite() || currentZoomRatio <= 0f) return false
        return effectiveDigitalZoom(activeLens, currentZoomRatio) <= MAX_DIGITAL_ZOOM_FACTOR + 0.01f
    }

    /**
     * Resolves adaptive RAW burst frame count:
     * - Bright (`ISO <= 250`): 1 frame (instant, zero ghosting)
     * - Indoor (`251..800`): 3 frames
     * - Low-light (`ISO > 800`): 5 frames
     * - `MODERATE` thermal caps at 3 frames; `SEVERE` or low-RAM caps at 1 frame.
     */
    fun resolveBurstFrameCount(
        iso: Int,
        thermalLevel: ThermalLevel,
        isLowMemory: Boolean = false
    ): Int {
        if (isLowMemory || thermalLevel == ThermalLevel.SEVERE) return 1
        val base = when {
            iso <= ISO_BRIGHT_MAX -> 1
            iso <= ISO_INDOOR_MAX -> 3
            else -> 5
        }
        return if (thermalLevel == ThermalLevel.MODERATE) {
            base.coerceAtMost(3)
        } else {
            base
        }
    }
}
