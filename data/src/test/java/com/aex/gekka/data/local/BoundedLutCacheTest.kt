package com.aex.gekka.data.local

import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.preset.CubeLutData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BoundedLutCacheTest {

    private fun dummyLut(title: String): CubeLutData = CubeLutData(
        title = title,
        size = 2,
        domainMin = floatArrayOf(0f, 0f, 0f),
        domainMax = floatArrayOf(1f, 1f, 1f),
        rgbData = FloatArray(2 * 2 * 2 * 3)
    )

    @Test
    fun `prioritizes evicting user LUTs before bundled asset LUTs`() {
        val cache = BoundedLutCache(maxEntries = 3)
        val bundled1 = "${Storage.BUNDLED_LUT_PREFIX}a.cube"
        val bundled2 = "${Storage.BUNDLED_LUT_PREFIX}b.cube"
        val user1 = "user_lut_1.cube"
        val user2 = "user_lut_2.cube"

        cache.put(bundled1, dummyLut("B1"))
        cache.put(user1, dummyLut("U1"))
        cache.put(bundled2, dummyLut("B2"))
        assertEquals(3, cache.size())

        // Adding a 4th entry must evict user1 rather than bundled1/bundled2
        cache.put(user2, dummyLut("U2"))
        assertEquals(3, cache.size())
        assertNull(cache.get(user1))
        assertNotNull(cache.get(bundled1))
        assertNotNull(cache.get(bundled2))
        assertNotNull(cache.get(user2))
    }

    @Test
    fun `evicts least-recently-used bundled LUT when all entries are bundled`() {
        val cache = BoundedLutCache(maxEntries = 2)
        val b1 = "${Storage.BUNDLED_LUT_PREFIX}one.cube"
        val b2 = "${Storage.BUNDLED_LUT_PREFIX}two.cube"
        val b3 = "${Storage.BUNDLED_LUT_PREFIX}three.cube"

        cache.put(b1, dummyLut("1"))
        cache.put(b2, dummyLut("2"))
        // Touch b1 so b2 becomes least recently used
        assertNotNull(cache.get(b1))

        cache.put(b3, dummyLut("3"))
        assertEquals(2, cache.size())
        assertNull(cache.get(b2))
        assertNotNull(cache.get(b1))
        assertNotNull(cache.get(b3))
    }

    @Test
    fun `remove deletes entry and shrinks cache`() {
        val cache = BoundedLutCache(maxEntries = 4)
        cache.put("custom.cube", dummyLut("C"))
        assertEquals(1, cache.size())
        assertNotNull(cache.remove("custom.cube"))
        assertNull(cache.get("custom.cube"))
        assertEquals(0, cache.size())
    }
}
