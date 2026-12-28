package com.aex.noctis.engine.camera

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaActionSound
import android.os.Build

/**
 * Lightweight ringer-aware & region-compliant shutter / video audio cue controller.
 * - Photo shutter uses Noctis's bespoke soft mechanical leaf-shutter PCM (~48 ms) via a static
 *   low-latency [AudioTrack] (`USAGE_ASSISTANCE_SONIFICATION`) so captures feel tactile and quiet
 *   instead of the harsh stock system camera click.
 * - Video start/stop keeps Android's refined [MediaActionSound] chimes.
 * - Regions with mandatory shutter audio (`MediaActionSound.mustPlayShutterSound()` on API 33+)
 *   automatically fall back to the legally required system [MediaActionSound.SHUTTER_CLICK].
 * - Stays silent in Vibrate / Silent mode in non-mandatory regions.
 */
class NoctisShutterSound(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val soundLock = Any()
    private var actionSound: MediaActionSound? = null
    private var softPhotoTrack: AudioTrack? = null
    private var hasPlayedSoftPhotoTrack: Boolean = false

    fun playShutterClick() {
        val mandatory = isMandatoryByRegion()
        val mode = runCatching { audioManager?.ringerMode }.getOrNull()
        if (!resolveShouldPlay(userEnabled = true, isRegionMandatory = mandatory, ringerMode = mode)) {
            return
        }
        if (shouldUseMandatorySystemShutter(isRegionMandatory = mandatory)) {
            playSystemActionSound(MediaActionSound.SHUTTER_CLICK)
        } else {
            playSoftMechanicalShutter()
        }
    }

    fun playVideoStart() = playVideoCueIfAllowed(MediaActionSound.START_VIDEO_RECORDING)

    fun playVideoStop() = playVideoCueIfAllowed(MediaActionSound.STOP_VIDEO_RECORDING)

    fun release() {
        synchronized(soundLock) {
            try {
                actionSound?.release()
            } catch (_: Exception) {
                // Best-effort MediaActionSound teardown
            }
            actionSound = null
            releaseSoftPhotoTrackLocked()
        }
    }

    private fun playSoftMechanicalShutter() {
        synchronized(soundLock) {
            try {
                val track = ensureSoftPhotoTrackLocked() ?: return
                if (hasPlayedSoftPhotoTrack) {
                    if (track.playState != AudioTrack.PLAYSTATE_STOPPED) {
                        track.stop()
                    }
                    track.reloadStaticData()
                }
                track.play()
                hasPlayedSoftPhotoTrack = true
            } catch (_: Exception) {
                releaseSoftPhotoTrackLocked()
            }
        }
    }

    private fun ensureSoftPhotoTrackLocked(): AudioTrack? {
        val existing = softPhotoTrack
        if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
            return existing
        }
        releaseSoftPhotoTrackLocked()
        val pcm = NoctisShutterPcmSynthesizer.synthesizePcm16()
        val bufferBytes = pcm.size * Short.SIZE_BYTES
        // Route through USAGE_MEDIA (STREAM_MUSIC, without requesting audio focus) so the soft
        // shutter remains audible even when One UI System/Touch sounds are muted (streamVolume=0),
        // while still honoring Vibrate/Silent ringer mode via resolveShouldPlay().
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(NoctisShutterPcmSynthesizer.SAMPLE_RATE_HZ)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val created = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(bufferBytes)
            .build()
        // MODE_STATIC starts in STATE_NO_STATIC_DATA until write() populates the buffer.
        if (created.state == AudioTrack.STATE_UNINITIALIZED) {
            created.release()
            return null
        }
        val written = created.write(pcm, 0, pcm.size)
        if (written <= 0 || created.state != AudioTrack.STATE_INITIALIZED) {
            created.release()
            return null
        }
        softPhotoTrack = created
        hasPlayedSoftPhotoTrack = false
        return created
    }

    private fun releaseSoftPhotoTrackLocked() {
        val track = softPhotoTrack ?: return
        softPhotoTrack = null
        hasPlayedSoftPhotoTrack = false
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.stop()
            }
            track.release()
        } catch (_: Exception) {
            // Best-effort AudioTrack teardown
        }
    }

    private fun playVideoCueIfAllowed(soundType: Int) {
        val mandatory = isMandatoryByRegion()
        val mode = runCatching { audioManager?.ringerMode }.getOrNull()
        if (!resolveShouldPlay(userEnabled = true, isRegionMandatory = mandatory, ringerMode = mode)) {
            return
        }
        playSystemActionSound(soundType)
    }

    private fun playSystemActionSound(soundType: Int) {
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

    internal companion object {
        fun resolveShouldPlay(
            userEnabled: Boolean,
            isRegionMandatory: Boolean,
            ringerMode: Int?
        ): Boolean = isRegionMandatory || (userEnabled && ringerMode == AudioManager.RINGER_MODE_NORMAL)

        fun shouldUseMandatorySystemShutter(isRegionMandatory: Boolean): Boolean = isRegionMandatory
    }
}
