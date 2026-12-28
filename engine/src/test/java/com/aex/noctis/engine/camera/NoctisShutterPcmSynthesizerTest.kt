package com.aex.noctis.engine.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NoctisShutterPcmSynthesizerTest {

    @Test
    fun `synthesizes deterministic 48ms soft mechanical shutter waveform with safe edges`() {
        val pcmA = NoctisShutterPcmSynthesizer.synthesizePcm16()
        val pcmB = NoctisShutterPcmSynthesizer.synthesizePcm16()

        assertEquals(NoctisShutterPcmSynthesizer.SAMPLE_COUNT, pcmA.size)
        assertEquals(2_304, pcmA.size)
        assertArrayEquals(pcmA, pcmB)

        // Edge samples must fade cleanly to silence (zero pop/click)
        assertEquals(0, pcmA.first().toInt())
        assertTrue(abs(pcmA.last().toInt()) <= 2)

        // Peak must stay controlled & intimate (~0.52 FS, never jarring/clipping)
        val peak = pcmA.maxOf { abs(it.toInt()) }
        assertTrue("Expected audible peak > 10000, got $peak", peak > 10_000)
        assertTrue("Expected intimate peak <= 18000, got $peak", peak <= 18_000)

        // Verify twin-impulse articulation (energy in both opening release and softer settle)
        val firstImpulsePeak = pcmA.slice(0 until 600).maxOf { abs(it.toInt()) }
        val secondImpulsePeak = pcmA.slice(1_080 until 1_680).maxOf { abs(it.toInt()) }
        assertTrue("First impulse should dominate", firstImpulsePeak > secondImpulsePeak)
        assertTrue("Second settle impulse should be audible", secondImpulsePeak > 3_500)
    }

    @Test
    fun `routes photo shutter to bespoke soft PCM unless region legally mandates system sound`() {
        assertFalse(NoctisShutterSound.shouldUseMandatorySystemShutter(isRegionMandatory = false))
        assertTrue(NoctisShutterSound.shouldUseMandatorySystemShutter(isRegionMandatory = true))
    }
}
