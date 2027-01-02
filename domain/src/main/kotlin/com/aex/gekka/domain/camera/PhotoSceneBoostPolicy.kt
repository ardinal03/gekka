package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.GekkaConstants.SmartHint as HintConfig
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PhotoSceneBoost
import com.aex.gekka.domain.model.SceneMetrics

/**
 * Pure policy resolving beginner-friendly S25U Camera2 Extension boosts (`Standar / Malam / Potret`)
 * and warm front-camera Selfie Screen Flash triggering.
 */
object PhotoSceneBoostPolicy {

    /**
     * Returns the hardware-supported boosts available for the active lens & capture state.
     * Automatically collapses to `[STANDARD]` when recording/in Video mode, Flash is ON/AUTO,
     * or manual Mode Pro overrides are active (matching Camera2 Extension bypass rules).
     */
    fun availableBoosts(
        supportedExtensions: Set<ExtensionMode>,
        captureMode: CaptureMode,
        flashMode: FlashMode,
        hasManualProOverrides: Boolean,
        activeLens: LensType = LensType.WIDE,
        supportsRawSensor: Boolean = false
    ): List<PhotoSceneBoost> {
        if (captureMode != CaptureMode.PHOTO ||
            flashMode != FlashMode.OFF ||
            activeLens == LensType.FRONT
        ) {
            return listOf(PhotoSceneBoost.STANDARD)
        }
        return buildList {
            add(PhotoSceneBoost.STANDARD)
            if (supportsRawSensor) {
                add(PhotoSceneBoost.ORGANIC)
            }
            if (!hasManualProOverrides) {
                if (ExtensionMode.NIGHT in supportedExtensions) {
                    add(PhotoSceneBoost.NIGHT)
                }
                if (ExtensionMode.BOKEH in supportedExtensions) {
                    add(PhotoSceneBoost.PORTRAIT)
                }
            }
        }
    }

    fun resolveEffectiveBoost(
        requested: PhotoSceneBoost,
        available: List<PhotoSceneBoost>
    ): PhotoSceneBoost = if (requested in available) requested else PhotoSceneBoost.STANDARD

    fun nextBoost(
        current: PhotoSceneBoost,
        available: List<PhotoSceneBoost>
    ): PhotoSceneBoost {
        if (available.size <= 1) return PhotoSceneBoost.STANDARD
        val index = available.indexOf(current)
        return available[(index + 1) % available.size]
    }

    /**
     * Determines whether warm full-screen Selfie Screen Flash should illuminate a front-camera
     * photo capture: always on `FlashMode.ON`, and automatically on `FlashMode.AUTO` in dark scenes.
     */
    fun shouldTriggerSelfieScreenFlash(
        activeLens: LensType,
        captureMode: CaptureMode,
        flashMode: FlashMode,
        metrics: SceneMetrics
    ): Boolean {
        return activeLens == LensType.FRONT &&
            captureMode == CaptureMode.PHOTO &&
            when (flashMode) {
                FlashMode.ON -> true
                FlashMode.AUTO ->
                    metrics.iso >= HintConfig.SELFIE_FLASH_AUTO_ISO ||
                        metrics.aeBrightness < HintConfig.SELFIE_FLASH_AUTO_BRIGHTNESS
                FlashMode.OFF -> false
            }
    }
}
