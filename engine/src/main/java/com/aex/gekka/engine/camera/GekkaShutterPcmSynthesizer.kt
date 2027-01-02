package com.aex.gekka.engine.camera

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Deterministic 48 kHz 16-bit mono PCM & WAV synthesizer producing Gekka's clean, crisp
 * mechanical optical-shutter click (zero harsh hiss, zero electronic buzz).
 *
 * Acoustic & hardware reliability design (`v3.6-A`):
 * - `0..24 ms` silent pre-roll: wakes smartphone speaker DAC/amplifier cleanly before the click
 *   transient so short shutters are never swallowed or popped on Android 13–17 audio HALs.
 * - `24..46 ms` primary optical click: ultra-short, naturally damped high-clarity mechanical
 *   transient (`2650 Hz` + `4200 Hz` damped in `1.3 ms` + subtle `310->210 Hz` body + band-limited
 *   air micro-transient).
 * - `46..72 ms` delicate precision settle latch (`1950 Hz` damped in `1.1 ms` at ~32% amplitude).
 * - `72..140 ms` silent tail: guarantees total buffer (`13,440` bytes) exceeds HAL minimum buffer
 *   sizes and prevents tail truncation on Samsung AudioFlinger.
 * - Normalized to a clean, refined `-5.2 dBFS` (`0.55` FS) peak.
 */
internal object GekkaShutterPcmSynthesizer {

    const val SAMPLE_RATE_HZ: Int = 48_000
    const val DURATION_MS: Int = 140
    const val PRE_ROLL_MS: Int = 24
    const val SAMPLE_COUNT: Int = (SAMPLE_RATE_HZ * DURATION_MS) / 1_000
    const val PRE_ROLL_SAMPLES: Int = (SAMPLE_RATE_HZ * PRE_ROLL_MS) / 1_000

    private const val TARGET_PEAK_AMPLITUDE = 0.55
    private const val PRIMARY_START_SEC = PRE_ROLL_MS / 1_000.0
    private const val SETTLE_START_SEC = 0.046
    private const val ACTIVE_END_SEC = 0.078
    private const val FADE_IN_SEC = 0.0005
    private const val FADE_OUT_SEC = 0.0060

    fun synthesizePcm16(): ShortArray {
        val raw = DoubleArray(SAMPLE_COUNT)
        val dt = 1.0 / SAMPLE_RATE_HZ

        var phaseBody1 = 0.0
        var phaseBody2 = 0.0
        var lcgState = 0x4745_4B4B_4133_3601L
        var lpFast = 0.0
        var lpSlow = 0.0
        var maxAbs = 0.0

        for (i in 0 until SAMPLE_COUNT) {
            val t = i * dt
            if (t !in PRIMARY_START_SEC..ACTIVE_END_SEC) {
                raw[i] = 0.0
                continue
            }

            // Deterministic band-pass micro-air transient (fast LP minus slow LP = zero mud, zero hiss)
            lcgState = lcgState * 6364136223846793005L + 1442695040888963407L
            val white = ((lcgState ushr 33).toInt().toDouble() / Int.MAX_VALUE.toDouble()) * 2.0 - 1.0
            lpFast += 0.42 * (white - lpFast)
            lpSlow += 0.08 * (white - lpSlow)
            val bandAir = lpFast - lpSlow

            val t1 = t - PRIMARY_START_SEC
            val freqBody1 = 210.0 + 110.0 * exp(-t1 / 0.0020)
            phaseBody1 += 2.0 * PI * freqBody1 * dt
            val body1 = sin(phaseBody1) * exp(-t1 / 0.0026) * 0.30
            val crisp1 = (
                sin(2.0 * PI * 2_650.0 * t1) * 0.56 +
                    sin(2.0 * PI * 4_200.0 * t1) * 0.28
                ) * exp(-t1 / 0.0013)
            val air1 = bandAir * exp(-t1 / 0.0011) * 0.36

            var sample = body1 + crisp1 + air1

            val t2 = t - SETTLE_START_SEC
            if (t2 >= 0.0) {
                val freqBody2 = 190.0 + 80.0 * exp(-t2 / 0.0024)
                phaseBody2 += 2.0 * PI * freqBody2 * dt
                val body2 = sin(phaseBody2) * exp(-t2 / 0.0030) * 0.14
                val crisp2 = sin(2.0 * PI * 1_950.0 * t2) * exp(-t2 / 0.0011) * 0.22
                val air2 = bandAir * exp(-t2 / 0.0010) * 0.12
                sample += body2 + crisp2 + air2
            }

            if (t1 < FADE_IN_SEC) {
                sample *= 0.5 * (1.0 - cos(PI * (t1 / FADE_IN_SEC)))
            }
            val remaining = ACTIVE_END_SEC - t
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

    /** Wraps 48 kHz mono 16-bit PCM into a standard 44-byte RIFF/WAVE payload for [android.media.SoundPool]. */
    fun encodeWavBytes(pcm16: ShortArray = synthesizePcm16()): ByteArray {
        val dataBytes = pcm16.size * Short.SIZE_BYTES
        val totalBytes = 44 + dataBytes
        val byteRate = SAMPLE_RATE_HZ * Short.SIZE_BYTES
        val buf = ByteBuffer.allocate(totalBytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataBytes)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16) // PCM fmt chunk size
        buf.putShort(1) // AudioFormat = PCM
        buf.putShort(1) // NumChannels = Mono
        buf.putInt(SAMPLE_RATE_HZ)
        buf.putInt(byteRate)
        buf.putShort(Short.SIZE_BYTES.toShort()) // BlockAlign
        buf.putShort(16) // BitsPerSample
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataBytes)
        for (sample in pcm16) {
            buf.putShort(sample)
        }
        return buf.array()
    }
}
