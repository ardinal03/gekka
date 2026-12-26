package com.aex.noctis.domain.device

import com.aex.noctis.domain.model.DeviceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceTierClassifierTest {

    @Test
    fun `classifies Galaxy S25 Ultra as Hero Tier`() {
        val identity = DeviceTierClassifier.classify("samsung", "SM-S938B")
        assertEquals(DeviceTier.HERO_S25_ULTRA, identity.tier)
        assertEquals("Galaxy S25 Ultra", identity.marketingName)
        assertTrue(identity.applySamsungOverSharpenMitigation)
        assertFalse(identity.isStandardFallback)
        assertTrue(identity.statusBadgeId.contains("Galaxy S25 Ultra"))
    }

    @Test
    fun `classifies Galaxy S24 Ultra and Z Fold6 as Verified Galaxy Flagship`() {
        val s24u = DeviceTierClassifier.classify("SAMSUNG", "sm-s928u")
        assertEquals(DeviceTier.VERIFIED_GALAXY_FLAGSHIP, s24u.tier)
        assertEquals("Galaxy S24 Ultra", s24u.marketingName)
        assertTrue(s24u.applySamsungOverSharpenMitigation)

        val fold6 = DeviceTierClassifier.classify("samsung", "SM-F956B")
        assertEquals(DeviceTier.VERIFIED_GALAXY_FLAGSHIP, fold6.tier)
        assertEquals("Galaxy Z Fold6", fold6.marketingName)

        val flip5 = DeviceTierClassifier.classify("samsung", "SM-F731N")
        assertEquals(DeviceTier.VERIFIED_GALAXY_FLAGSHIP, flip5.tier)
        assertEquals("Galaxy Z Flip5", flip5.marketingName)
    }

    @Test
    fun `classifies non-flagship Samsung and other Android brands as Standard Fallback`() {
        val galaxyA = DeviceTierClassifier.classify("samsung", "SM-A556E")
        assertEquals(DeviceTier.STANDARD_ANDROID, galaxyA.tier)
        assertTrue(galaxyA.isStandardFallback)
        assertTrue(galaxyA.applySamsungOverSharpenMitigation)

        val pixel = DeviceTierClassifier.classify("Google", "Pixel 9 Pro")
        assertEquals(DeviceTier.STANDARD_ANDROID, pixel.tier)
        assertTrue(pixel.isStandardFallback)
        assertFalse(pixel.applySamsungOverSharpenMitigation)
        assertEquals("Google Pixel 9 Pro", pixel.marketingName)
    }
}
