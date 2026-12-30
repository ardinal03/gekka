package com.aex.gekka.engine.camera

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GekkaShutterPcmSynthesizerTest {

    @Test
    fun `synthesizes deterministic 140ms crisp optical shutter with silent pre-roll and tail`() {
        val pcmA = GekkaShutterPcmSynthesizer.synthesizePcm16()
        val pcmB = GekkaShutterPcmSynthesizer.synthesizePcm16()

        assertEquals(GekkaShutterPcmSynthesizer.SAMPLE_COUNT, pcmA.size)
        assertEquals(6_720, pcmA.size)
        assertArrayEquals(pcmA, pcmB)

        // Pre-roll (0..24ms) & final tail must be silent so speaker DAC wakes without pops
        assertTrue(pcmA.slice(0 until GekkaShutterPcmSynthesizer.PRE_ROLL_SAMPLES).all { it.toInt() == 0 })
        assertTrue(pcmA.takeLast(1_000).all { it.toInt() == 0 })

        // Refined peak (~0.55 FS -> ~18022): crisp & clear, never harsh or clipping
        val peak = pcmA.maxOf { abs(it.toInt()) }
        assertTrue("Expected crisp audible peak > 14000, got $peak", peak > 14_000)
        assertTrue("Expected refined non-harsh peak <= 20000, got $peak", peak <= 20_000)

        // Primary optical transient (24..46ms) dominates delicate settle latch (46..72ms)
        val firstPeak = pcmA.slice(1_152 until 2_208).maxOf { abs(it.toInt()) }
        val secondPeak = pcmA.slice(2_208 until 3_456).maxOf { abs(it.toInt()) }
        assertTrue("Primary click should dominate settle click", firstPeak > secondPeak)
        assertTrue("Settle latch should be subtly audible", secondPeak > 2_000)
    }

    @Test
    fun `encodes valid RIFF WAVE header matching PCM payload length`() {
        val pcm = GekkaShutterPcmSynthesizer.synthesizePcm16()
        val wav = GekkaShutterPcmSynthesizer.encodeWavBytes(pcm)
        assertEquals(44 + pcm.size * 2, wav.size)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals("data", String(wav.copyOfRange(36, 40), Charsets.US_ASCII))
    }

    @Test
    fun `routes photo shutter to crisp optical PCM unless region legally mandates system sound`() {
        assertFalse(GekkaShutterSound.shouldUseMandatorySystemShutter(isRegionMandatory = false))
        assertTrue(GekkaShutterSound.shouldUseMandatorySystemShutter(isRegionMandatory = true))
    }
}
