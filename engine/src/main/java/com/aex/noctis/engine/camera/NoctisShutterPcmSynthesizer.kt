package com.aex.noctis.engine.camera

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Deterministic 48 kHz 16-bit mono PCM synthesizer producing Noctis's signature soft mechanical
 * rangefinder / leaf-shutter click (~48 ms).
 *
 * Acoustic design (intimate Leica M / leaf-shutter character — zero harsh high-frequency hiss):
 * - Impulse 1 (`0..14 ms`): warm machined-body damped thump (`210 -> 115 Hz`) + crisp low-glare
 *   mechanical tick (`1450 Hz` + gentle `2350 Hz` overtone) + heavily smoothed micro-brush.
 * - Air gap (`14..22.5 ms`): subtle mechanical curtain travel separation.
 * - Impulse 2 (`22.5..48 ms`): quieter, warmer curtain settle (`165 -> 95 Hz` + `1120 Hz`).
 * - Normalized to an intimate `-5.7 dBFS` peak (`0.52` FS) with raised-cosine edge fades so
 *   repeated captures never pop, clip, or startle in quiet rooms.
 */
object NoctisShutterPcmSynthesizer {

    const val SAMPLE_RATE_HZ: Int = 48_000
    const val DURATION_MS: Int = 48
    const val SAMPLE_COUNT: Int = (SAMPLE_RATE_HZ * DURATION_MS) / 1_000

    private const val TARGET_PEAK_AMPLITUDE = 0.85
    private const val SECOND_IMPULSE_START_SEC = 0.0225
    private const val FADE_IN_SEC = 0.0006
    private const val FADE_OUT_SEC = 0.0040

    fun synthesizePcm16(): ShortArray {
        val raw = DoubleArray(SAMPLE_COUNT)
        val dt = 1.0 / SAMPLE_RATE_HZ
        val durationSec = DURATION_MS / 1_000.0

        var phaseBody1 = 0.0
        var phaseBody2 = 0.0
        var lcgState = 0x5EED_CAFE_1234_5678L
        var lpNoise1 = 0.0
        var lpNoise2 = 0.0
        var maxAbs = 0.0

        for (i in 0 until SAMPLE_COUNT) {
            val t = i * dt

            // Deterministic 2-pole low-pass filtered micro-noise (warm mechanical texture, zero harsh fizz)
            lcgState = lcgState * 6364136223846793005L + 1442695040888963407L
            val white = ((lcgState ushr 33).toInt().toDouble() / Int.MAX_VALUE.toDouble()) * 2.0 - 1.0
            lpNoise1 += 0.16 * (white - lpNoise1)
            lpNoise2 += 0.16 * (lpNoise1 - lpNoise2)

            // Impulse 1: curtain/leaf release (`0..~14 ms`) tuned for smartphone micro-speakers
            val freqBody1 = 220.0 + 180.0 * exp(-t / 0.0030)
            phaseBody1 += 2.0 * PI * freqBody1 * dt
            val body1 = sin(phaseBody1) * exp(-t / 0.0042) * 0.62
            val click1 = (
                sin(2.0 * PI * 1280.0 * t) * 0.42 +
                    sin(2.0 * PI * 2150.0 * t) * 0.18
                ) * exp(-t / 0.0018)
            val brush1 = lpNoise2 * exp(-t / 0.0024) * 0.16

            var sample = body1 + click1 + brush1

            // Impulse 2: softer, warmer curtain settle (`22.5..48 ms`)
            val t2 = t - SECOND_IMPULSE_START_SEC
            if (t2 >= 0.0) {
                val freqBody2 = 180.0 + 130.0 * exp(-t2 / 0.0036)
                phaseBody2 += 2.0 * PI * freqBody2 * dt
                val body2 = sin(phaseBody2) * exp(-t2 / 0.0052) * 0.40
                val click2 = sin(2.0 * PI * 980.0 * t2) * exp(-t2 / 0.0020) * 0.20
                val brush2 = lpNoise2 * exp(-t2 / 0.0026) * 0.08
                sample += body2 + click2 + brush2
            }

            // Raised-cosine fade-in & fade-out for zero DC/edge pop
            if (t < FADE_IN_SEC) {
                sample *= 0.5 * (1.0 - cos(PI * (t / FADE_IN_SEC)))
            }
            val remaining = durationSec - t
            if (remaining < FADE_OUT_SEC) {
                val frac = (remaining / FADE_OUT_SEC).coerceIn(0.0, 1.0)
                sample *= 0.5 * (1.0 - cos(PI * frac))
            }

            raw[i] = sample
            val absVal = kotlin.math.abs(sample)
            if (absVal > maxAbs) maxAbs = absVal
        }

        val scale = if (maxAbs > 1e-9) (TARGET_PEAK_AMPLITUDE * Short.MAX_VALUE) / maxAbs else 0.0
        return ShortArray(SAMPLE_COUNT) { idx ->
            (raw[idx] * scale).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}
