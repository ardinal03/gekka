package com.aex.noctis.domain.model

enum class ThermalLevel {
    NORMAL,
    MODERATE,
    SEVERE
}

/**
 * Viewfinder thermal relief policy:
 * - Never throttles viewfinder FPS (`drawEveryNthFrame = 1` always so the viewfinder stays
 *   smooth and responsive at full native camera frame rate).
 * - `disablePreviewGlow` / `pauseHeavyPreviewFx`: lightens live preview shaders only when the
 *   device is genuinely warm (`MODERATE` / `SEVERE`); still capture and video recording always
 *   bake the full preset grade & Optical FX.
 */
data class ViewfinderPowerPolicy(
    val drawEveryNthFrame: Int = 1,
    val disablePreviewGlow: Boolean = false,
    val pauseHeavyPreviewFx: Boolean = false,
    val showThermalHint: Boolean = false
) {
    companion object {
        val FULL_POWER = ViewfinderPowerPolicy()
    }
}

object ThermalPolicyResolver {

    const val IDLE_TIMEOUT_MS: Long = 10_000L

    fun resolve(
        thermalLevel: ThermalLevel,
        @Suppress("UNUSED_PARAMETER") isIdle: Boolean,
        isRecordingVideo: Boolean
    ): ViewfinderPowerPolicy {
        if (isRecordingVideo) {
            return ViewfinderPowerPolicy(
                drawEveryNthFrame = 1,
                disablePreviewGlow = thermalLevel != ThermalLevel.NORMAL,
                pauseHeavyPreviewFx = false,
                showThermalHint = thermalLevel == ThermalLevel.SEVERE
            )
        }
        return when (thermalLevel) {
            ThermalLevel.SEVERE -> ViewfinderPowerPolicy(
                drawEveryNthFrame = 1,
                disablePreviewGlow = true,
                pauseHeavyPreviewFx = true,
                showThermalHint = true
            )
            ThermalLevel.MODERATE -> ViewfinderPowerPolicy(
                drawEveryNthFrame = 1,
                disablePreviewGlow = true,
                pauseHeavyPreviewFx = false,
                showThermalHint = false
            )
            ThermalLevel.NORMAL -> ViewfinderPowerPolicy.FULL_POWER
        }
    }
}
