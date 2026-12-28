package com.aex.noctis.engine.camera

import android.content.Context
import android.media.AudioManager
import android.media.MediaActionSound
import android.os.Build

/**
 * Lightweight ringer-aware & region-compliant [MediaActionSound] controller.
 * - Plays system shutter / video cues when ringer mode is `RINGER_MODE_NORMAL` OR when the
 *   device/region enforces mandatory shutter audio (`MediaActionSound.mustPlayShutterSound()` on API 33+).
 * - Stays silent in Vibrate / Silent mode in non-mandatory regions.
 * - Lazily re-initializes if used again after [release].
 */
class NoctisShutterSound(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val soundLock = Any()
    private var actionSound: MediaActionSound? = null

    fun playShutterClick() = playIfAllowed(MediaActionSound.SHUTTER_CLICK)

    fun playVideoStart() = playIfAllowed(MediaActionSound.START_VIDEO_RECORDING)

    fun playVideoStop() = playIfAllowed(MediaActionSound.STOP_VIDEO_RECORDING)

    fun release() {
        synchronized(soundLock) {
            try {
                actionSound?.release()
            } catch (_: Exception) {
                // Best-effort MediaActionSound teardown
            }
            actionSound = null
        }
    }

    private fun playIfAllowed(soundType: Int) {
        if (!shouldPlay()) return
        synchronized(soundLock) {
            try {
                val player = actionSound ?: MediaActionSound().also { created ->
                    created.load(MediaActionSound.SHUTTER_CLICK)
                    created.load(MediaActionSound.START_VIDEO_RECORDING)
                    created.load(MediaActionSound.STOP_VIDEO_RECORDING)
                    actionSound = created
                }
                player.play(soundType)
            } catch (_: Exception) {
                // Best-effort shutter sound playback
            }
        }
    }

    fun isMandatoryByRegion(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            runCatching { MediaActionSound.mustPlayShutterSound() }.getOrDefault(false)

    private fun shouldPlay(): Boolean {
        val mode = runCatching { audioManager?.ringerMode }.getOrNull()
        return resolveShouldPlay(
            userEnabled = true,
            isRegionMandatory = isMandatoryByRegion(),
            ringerMode = mode
        )
    }

    internal companion object {
        fun resolveShouldPlay(
            userEnabled: Boolean,
            isRegionMandatory: Boolean,
            ringerMode: Int?
        ): Boolean = isRegionMandatory || (userEnabled && ringerMode == AudioManager.RINGER_MODE_NORMAL)
    }
}
