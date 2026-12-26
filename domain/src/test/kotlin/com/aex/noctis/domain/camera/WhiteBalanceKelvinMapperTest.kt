package com.aex.noctis.domain.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiteBalanceKelvinMapperTest {

    @Test
    fun `low Kelvin boosts blue compensation and high Kelvin boosts red compensation`() {
        val tungsten = WhiteBalanceKelvinMapper.toRggbGains(2800)
        val neutral = WhiteBalanceKelvinMapper.toRggbGains(6500)
        val shade = WhiteBalanceKelvinMapper.toRggbGains(7800)

        assertEquals(1.0f, neutral.greenEven, 0.001f)
        assertEquals(1.0f, neutral.greenOdd, 0.001f)
        // Standard physical camera WB compensation:
        // 2800K (tungsten) neutralizes orange light -> blue gain > red gain
        assertTrue(tungsten.blue > tungsten.red)
        // 7800K (shade) neutralizes blue light -> red gain > blue gain
        assertTrue(shade.red > shade.blue)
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
