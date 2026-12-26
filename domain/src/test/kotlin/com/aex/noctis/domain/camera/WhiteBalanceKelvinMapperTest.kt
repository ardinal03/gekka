package com.aex.noctis.domain.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiteBalanceKelvinMapperTest {

    @Test
    fun `warmer Kelvin boosts red relative to blue and cooler Kelvin boosts blue relative to red`() {
        val warm = WhiteBalanceKelvinMapper.toRggbGains(2800)
        val neutral = WhiteBalanceKelvinMapper.toRggbGains(5600)
        val cool = WhiteBalanceKelvinMapper.toRggbGains(7800)

        assertEquals(1.0f, neutral.greenEven, 0.001f)
        assertEquals(1.0f, neutral.greenOdd, 0.001f)
        assertTrue(warm.red > warm.blue)
        assertTrue(cool.blue > cool.red)
    }

    @Test
    fun `out-of-range Kelvin inputs clamp safely without NaN`() {
        val low = WhiteBalanceKelvinMapper.toRggbGains(100)
        val high = WhiteBalanceKelvinMapper.toRggbGains(25000)

        assertTrue(low.red.isFinite() && low.blue.isFinite())
        assertTrue(high.red.isFinite() && high.blue.isFinite())
        assertEquals(WhiteBalanceKelvinMapper.toRggbGains(WhiteBalanceKelvinMapper.MIN_KELVIN), low)
        assertEquals(WhiteBalanceKelvinMapper.toRggbGains(WhiteBalanceKelvinMapper.MAX_KELVIN), high)
    }
}
