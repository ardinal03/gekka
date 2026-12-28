package com.aex.noctis.domain.model

enum class ThermalLevel {
    NORMAL,
    MODERATE,
    SEVERE
}

/**
 * Safe-drain viewfinder power & thermal throttling policy:
 * - `drawEveryNthFrame`: skips GPU draw/swap on non-selected VSync frames while ALWAYS
 *   continuing to drain `SurfaceTexture.updateTexImage()` so Camera2 Extensions never deadlock.
 * - `disablePreviewGlow` / `pauseHeavyPreviewFx`: lightens live preview only; still capture
 *   always bakes the full preset grade & Optical FX.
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
        isIdle: Boolean,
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
                drawEveryNthFrame = 3,
                disablePreviewGlow = true,
                pauseHeavyPreviewFx = true,
                showThermalHint = true
            )
            ThermalLevel.MODERATE -> ViewfinderPowerPolicy(
                drawEveryNthFrame = if (isIdle) 4 else 2,
                disablePreviewGlow = true,
                pauseHeavyPreviewFx = false,
                showThermalHint = false
            )
            ThermalLevel.NORMAL -> ViewfinderPowerPolicy(
                drawEveryNthFrame = if (isIdle) 4 else 1,
                disablePreviewGlow = false,
                pauseHeavyPreviewFx = false,
                showThermalHint = false
            )
        }
    }
}
