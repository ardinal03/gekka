package com.aex.noctis.domain.camera

import com.aex.noctis.domain.model.ExtensionMode
import kotlin.math.roundToInt

/**
 * Pure domain policy computing the automatic natural `-0.3 EV` daylight baseline exposure steps
 * from the active camera's `CONTROL_AE_COMPENSATION_STEP`.
 * - Applied automatically in standard/daylight modes (`AUTO`, `HDR`, `BOKEH`) to preserve highlight
 *   roll-off and avoid flat over-bright smartphone metering.
 * - Skipped on `NIGHT` Extension (ADR-019) to avoid double-underexposing low-light frames.
 */
object ExposureBiasPolicy {

    const val DEFAULT_DAYLIGHT_TARGET_EV: Float = -0.3f

    fun computeDefaultEvSteps(
        extensionMode: ExtensionMode,
        presetEvOffset: Int,
        stepEv: Float,
        evRange: IntRange
    ): Int {
        if (evRange.first > evRange.last) return 0
        if (presetEvOffset != 0) {
            return presetEvOffset.coerceIn(evRange)
        }
        if (extensionMode == ExtensionMode.NIGHT) {
            return 0.coerceIn(evRange)
        }
        val safeStep = if (stepEv.isFinite() && stepEv > 0.01f) stepEv else 0.1f
        val computed = (DEFAULT_DAYLIGHT_TARGET_EV / safeStep).roundToInt()
        return computed.coerceIn(evRange)
    }
}
