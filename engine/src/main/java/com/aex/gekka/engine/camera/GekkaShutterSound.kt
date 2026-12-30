package com.aex.gekka.engine.camera

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaActionSound
import android.media.SoundPool
import android.os.Build
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Reliable, ringer-aware & region-compliant shutter / video audio cue controller (`v3.6-A`).
 *
 * - Photo shutter uses Gekka's clean crisp optical-click WAV/PCM (`140 ms` with `24 ms` speaker-wake
 *   pre-roll) preloaded into [SoundPool] (`USAGE_ASSISTANCE_SONIFICATION`, matching system camera
 *   feedback) on a dedicated single-thread audio executor so captures never block the UI thread and
 *   rapid shots never drop or crackle.
 * - If the user muted Samsung's System/Touch volume while Ringer is Normal and explicitly turned ON
 *   `Suara Kamera`, automatically falls back to a non-blocking `AudioTrack(MODE_STREAM)` routed to
 *   `USAGE_NOTIFICATION` (or `USAGE_MEDIA`) with guaranteed `>= minBufferSize` sizing.
 * - Video start/stop keeps Android's clean [MediaActionSound] chimes.
 * - Regions with mandatory shutter audio (`MediaActionSound.mustPlayShutterSound()` on API 33+)
 *   always use the legally required [MediaActionSound.SHUTTER_CLICK].
 */
class GekkaShutterSound(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val soundLock = Any()
    private val audioExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "gekka-shutter-audio").apply { isDaemon = true }
    }

    private var actionSound: MediaActionSound? = null
    private var soundPool: SoundPool? = null
    private var loadedSoundId: Int = 0
    @Volatile
    private var isSoundPoolReady: Boolean = false
    @Volatile
    private var released: Boolean = false
    private val cachedPcm: ShortArray by lazy { GekkaShutterPcmSynthesizer.synthesizePcm16() }

    init {
        audioExecutor.execute { preloadCrispShutterLocked() }
    }

    fun playShutterClick() {
        if (released || audioExecutor.isShutdown) return
        val mandatory = isMandatoryByRegion()
        val mode = runCatching { audioManager?.ringerMode }.getOrNull()
        if (!resolveShouldPlay(userEnabled = true, isRegionMandatory = mandatory, ringerMode = mode)) {
            return
        }
        val task: () -> Unit = if (shouldUseMandatorySystemShutter(isRegionMandatory = mandatory)) {
            { playSystemActionSound(MediaActionSound.SHUTTER_CLICK) }
        } else {
            { playCrispOpticalShutter() }
        }
        try {
            audioExecutor.execute(task)
        } catch (_: Exception) {
            // Executor already shut down
        }
    }

    fun playVideoStart() = playVideoCueIfAllowed(MediaActionSound.START_VIDEO_RECORDING)

    fun playVideoStop() = playVideoCueIfAllowed(MediaActionSound.STOP_VIDEO_RECORDING)

    fun release() {
        released = true
        synchronized(soundLock) {
            try {
                actionSound?.release()
            } catch (_: Exception) {
                // Best-effort teardown
            }
            actionSound = null
            try {
                soundPool?.release()
            } catch (_: Exception) {
                // Best-effort teardown
            }
            soundPool = null
            loadedSoundId = 0
            isSoundPoolReady = false
        }
        audioExecutor.shutdown()
    }

    private fun preloadCrispShutterLocked() {
        if (released) return
        synchronized(soundLock) {
            if (released || soundPool != null) return
            try {
                val wavFile = File(appContext.cacheDir, SHUTTER_WAV_CACHE_FILE)
                val wavBytes = GekkaShutterPcmSynthesizer.encodeWavBytes(cachedPcm)
                if (!wavFile.exists() || wavFile.length() != wavBytes.size.toLong()) {
                    wavFile.writeBytes(wavBytes)
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(2)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    synchronized(soundLock) {
                        if (status == 0 && sampleId > 0 && !released && soundPool === pool) {
                            isSoundPoolReady = true
                        }
                    }
                }
                soundPool = pool
                loadedSoundId = pool.load(wavFile.absolutePath, 1)
            } catch (_: Exception) {
                // Best-effort SoundPool preload; fallback streams PCM directly
            }
        }
    }

    private fun playCrispOpticalShutter() {
        if (released) return
        val systemVol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_SYSTEM) ?: 1 }.getOrDefault(1)
        val notifVol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) ?: 0 }.getOrDefault(0)
        val mediaVol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0 }.getOrDefault(0)

        val targetRoute = resolveShutterAudioRoute(
            systemVolume = systemVol,
            notificationVolume = notifVol,
            mediaVolume = mediaVol
        )

        if (targetRoute == ShutterAudioRoute.SYSTEM_SONIFICATION) {
            synchronized(soundLock) {
                val pool = soundPool
                if (pool != null && isSoundPoolReady && loadedSoundId != 0) {
                    val streamId = pool.play(loadedSoundId, 0.92f, 0.92f, 1, 0, 1.0f)
                    if (streamId != 0) return
                }
            }
            // SoundPool still loading on very first instant tap -> stream immediately
            playStreamedPcm(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            return
        }

        when (targetRoute) {
            ShutterAudioRoute.NOTIFICATION_FALLBACK -> playStreamedPcm(AudioAttributes.USAGE_NOTIFICATION)
            ShutterAudioRoute.MEDIA_FALLBACK -> playStreamedPcm(AudioAttributes.USAGE_MEDIA)
            ShutterAudioRoute.SILENT -> Unit
            ShutterAudioRoute.SYSTEM_SONIFICATION -> Unit
        }
    }

    private fun playStreamedPcm(usage: Int) {
        if (released) return
        var track: AudioTrack? = null
        try {
            val pcm = cachedPcm
            val pcmBytes = pcm.size * Short.SIZE_BYTES
            val minBuf = AudioTrack.getMinBufferSize(
                GekkaShutterPcmSynthesizer.SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(pcmBytes)
            val bufferBytes = maxOf(pcmBytes, minBuf)
            val attrs = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(GekkaShutterPcmSynthesizer.SAMPLE_RATE_HZ)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val created = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferBytes)
                .build()
            track = created
            if (created.state != AudioTrack.STATE_INITIALIZED) return
            created.play()
            created.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
            // Brief drain wait so the short 140ms PCM plays cleanly before release
            Thread.sleep(GekkaShutterPcmSynthesizer.DURATION_MS.toLong() + 20L)
            created.stop()
        } catch (_: Exception) {
            // Best-effort shutter sound playback
        } finally {
            try {
                track?.release()
            } catch (_: Exception) {
                // Best-effort AudioTrack release
            }
        }
    }

    private fun playVideoCueIfAllowed(soundType: Int) {
        if (released || audioExecutor.isShutdown) return
        val mandatory = isMandatoryByRegion()
        val mode = runCatching { audioManager?.ringerMode }.getOrNull()
        if (!resolveShouldPlay(userEnabled = true, isRegionMandatory = mandatory, ringerMode = mode)) {
            return
        }
        try {
            audioExecutor.execute { playSystemActionSound(soundType) }
        } catch (_: Exception) {
            // Executor already shut down
        }
    }

    private fun playSystemActionSound(soundType: Int) {
        if (released) return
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

    internal enum class ShutterAudioRoute {
        SYSTEM_SONIFICATION,
        NOTIFICATION_FALLBACK,
        MEDIA_FALLBACK,
        SILENT
    }

    internal companion object {
        private const val SHUTTER_WAV_CACHE_FILE = "gekka_shutter_click_v36.wav"

        fun resolveShouldPlay(
            userEnabled: Boolean,
            isRegionMandatory: Boolean,
            ringerMode: Int?
        ): Boolean = isRegionMandatory || (userEnabled && ringerMode == AudioManager.RINGER_MODE_NORMAL)

        fun shouldUseMandatorySystemShutter(isRegionMandatory: Boolean): Boolean = isRegionMandatory

        fun resolveShutterAudioRoute(
            systemVolume: Int,
            notificationVolume: Int,
            mediaVolume: Int
        ): ShutterAudioRoute = when {
            systemVolume > 0 -> ShutterAudioRoute.SYSTEM_SONIFICATION
            notificationVolume > 0 -> ShutterAudioRoute.NOTIFICATION_FALLBACK
            mediaVolume > 0 -> ShutterAudioRoute.MEDIA_FALLBACK
            else -> ShutterAudioRoute.SILENT
        }
    }
}
