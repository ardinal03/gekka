package com.aex.noctis.engine.camera

import android.media.AudioManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoctisShutterSoundPolicyTest {

    @Test
    fun `silences sound when user disables shutter sound in non-mandatory region`() {
        assertFalse(
            NoctisShutterSound.resolveShouldPlay(
                userEnabled = false,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_NORMAL
            )
        )
    }

    @Test
    fun `plays sound when user enables shutter sound and ringer is normal`() {
        assertTrue(
            NoctisShutterSound.resolveShouldPlay(
                userEnabled = true,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_NORMAL
            )
        )
    }

    @Test
    fun `silences sound in vibrate or silent mode when region is not mandatory`() {
        assertFalse(
            NoctisShutterSound.resolveShouldPlay(
                userEnabled = true,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_VIBRATE
            )
        )
        assertFalse(
            NoctisShutterSound.resolveShouldPlay(
                userEnabled = true,
                isRegionMandatory = false,
                ringerMode = AudioManager.RINGER_MODE_SILENT
            )
        )
    }

    @Test
    fun `always plays sound when region enforces mandatory shutter audio`() {
        assertTrue(
            NoctisShutterSound.resolveShouldPlay(
                userEnabled = false,
                isRegionMandatory = true,
                ringerMode = AudioManager.RINGER_MODE_SILENT
            )
        )
    }
}
