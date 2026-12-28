package com.aex.gekka.engine.camera

import android.media.AudioManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GekkaShutterSoundPolicyTest {

    @Test
    fun `silences sound when user disables shutter sound in non-mandatory region`() {
        assertFalse(
            GekkaShutterSound.resolveShouldPlay(
                userEnabled = false,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_NORMAL
            )
        )
    }

    @Test
    fun `plays sound when user enables shutter sound and ringer is normal`() {
        assertTrue(
            GekkaShutterSound.resolveShouldPlay(
                userEnabled = true,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_NORMAL
            )
        )
    }

    @Test
    fun `silences sound in vibrate or silent mode when region is not mandatory`() {
        assertFalse(
            GekkaShutterSound.resolveShouldPlay(
                userEnabled = true,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_VIBRATE
            )
        )
        assertFalse(
            GekkaShutterSound.resolveShouldPlay(
                userEnabled = true,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_SILENT
            )
        )
    }

    @Test
    fun `always plays sound when region enforces mandatory shutter audio`() {
        assertTrue(
            GekkaShutterSound.resolveShouldPlay(
                userEnabled = false,
                isRegionMandatory = true,
                ringerMode = AudioManager.RINGER_MODE_SILENT
            )
        )
    }
}
