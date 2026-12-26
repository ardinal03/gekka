package com.aex.noctis.domain.camera

import kotlin.math.ln
import kotlin.math.pow

data class RggbGains(
    val red: Float,
    val greenEven: Float,
    val greenOdd: Float,
    val blue: Float
)

/**
 * Pure Tanner-curve Kelvin (`2500K..8000K`) to normalized RGGB white-balance gain mapper.
 * Zero Android dependency; consumed by `:engine` `CaptureRequestConfigurator` when Pro WB is active.
 */
object WhiteBalanceKelvinMapper {

    const val MIN_KELVIN = 2500
    const val MAX_KELVIN = 8000

    fun toRggbGains(kelvin: Int): RggbGains {
        val temp = kelvin.coerceIn(MIN_KELVIN, MAX_KELVIN) / 100.0

        val r = if (temp <= 66.0) {
            255.0
        } else {
            (329.698727446 * (temp - 60.0).pow(-0.1332047592)).coerceIn(0.0, 255.0)
        }

        val g = if (temp <= 66.0) {
            (99.4708025861 * ln(temp) - 161.1195681661).coerceIn(0.0, 255.0)
        } else {
            (288.1221695283 * (temp - 60.0).pow(-0.0755148492)).coerceIn(0.0, 255.0)
        }

        val b = when {
            temp >= 66.0 -> 255.0
            temp <= 19.0 -> 0.0
            else -> (138.5177312231 * ln(temp - 10.0) - 305.0447927307).coerceIn(0.0, 255.0)
        }

        // Linearize Tanner sRGB illuminant color (gamma ~2.2) and compute INVERSE camera
        // compensation gains normalized around green = 1.0:
        // - Low Kelvin (2800K tungsten) -> higher blue gain to neutralize orange light (cooler)
        // - High Kelvin (7800K shade)   -> higher red gain to neutralize blue light (warmer)
        val linR = (r / 255.0).coerceAtLeast(0.05).pow(2.2)
        val linG = (g / 255.0).coerceAtLeast(0.05).pow(2.2)
        val linB = (b / 255.0).coerceAtLeast(0.05).pow(2.2)

        val redGain = (linG / linR).toFloat().coerceIn(0.6f, 2.8f)
        val blueGain = (linG / linB).toFloat().coerceIn(0.6f, 2.8f)

        return RggbGains(
            red = redGain,
            greenEven = 1.0f,
            greenOdd = 1.0f,
            blue = blueGain
        )
    }
}
