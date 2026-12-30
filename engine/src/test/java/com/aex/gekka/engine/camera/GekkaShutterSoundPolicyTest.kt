package com.aex.gekka.engine.camera

import android.media.AudioManager
import org.junit.Assert.assertEquals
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

    @Test
    fun `prefers system sonification and falls back cleanly when touch sounds are muted`() {
        assertEquals(
            GekkaShutterSound.ShutterAudioRoute.SYSTEM_SONIFICATION,
            GekkaShutterSound.resolveShutterAudioRoute(systemVolume = 5, notificationVolume = 5, mediaVolume = 0)
        )
        assertEquals(
            GekkaShutterSound.ShutterAudioRoute.NOTIFICATION_FALLBACK,
            GekkaShutterSound.resolveShutterAudioRoute(systemVolume = 0, notificationVolume = 6, mediaVolume = 0)
        )
        assertEquals(
            GekkaShutterSound.ShutterAudioRoute.MEDIA_FALLBACK,
            GekkaShutterSound.resolveShutterAudioRoute(systemVolume = 0, notificationVolume = 0, mediaVolume = 8)
        )
        assertEquals(
            GekkaShutterSound.ShutterAudioRoute.SILENT,
            GekkaShutterSound.resolveShutterAudioRoute(systemVolume = 0, notificationVolume = 0, mediaVolume = 0)
        )
    }
}
