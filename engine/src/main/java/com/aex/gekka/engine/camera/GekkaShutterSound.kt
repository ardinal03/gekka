package com.aex.gekka.engine.camera

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaActionSound
import android.media.SoundPool
import android.os.Build
import androidx.annotation.GuardedBy
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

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
public class GekkaShutterSound(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val soundLock = Any()
    private val audioExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "gekka-shutter-audio").apply { isDaemon = true }
    }
    private val cleanupScheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "gekka-shutter-cleanup").apply { isDaemon = true }
        }

    @GuardedBy("soundLock")
    private var actionSound: MediaActionSound? = null
    @GuardedBy("soundLock")
    private var soundPool: SoundPool? = null
    @GuardedBy("soundLock")
    private var loadedSoundId: Int = 0
    @GuardedBy("soundLock")
    private val activeStreamTracks = mutableSetOf<AudioTrack>()
    @Volatile
    private var isSoundPoolReady: Boolean = false
    private val released = AtomicBoolean(false)
    private val cachedPcm: ShortArray by lazy { GekkaShutterPcmSynthesizer.synthesizePcm16() }

    init {
        audioExecutor.execute { preloadCrispShutterLocked() }
    }

    public fun playShutterClick() {
        if (released.get() || audioExecutor.isShutdown) return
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
        } catch (e: RejectedExecutionException) {
            Timber.d(e, "Audio executor already shut down")
        }
    }

    public fun playVideoStart(): Unit = playVideoCueIfAllowed(MediaActionSound.START_VIDEO_RECORDING)

    public fun playVideoStop(): Unit = playVideoCueIfAllowed(MediaActionSound.STOP_VIDEO_RECORDING)

    public fun release() {
        if (!released.compareAndSet(false, true)) return
        synchronized(soundLock) {
            try {
                actionSound?.release()
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort MediaActionSound release")
            }
            actionSound = null
            try {
                soundPool?.release()
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort SoundPool release")
            }
            soundPool = null
            loadedSoundId = 0
            isSoundPoolReady = false
            activeStreamTracks.forEach { track ->
                try {
                    track.stop()
                } catch (e: IllegalStateException) {
                    Timber.d(e, "Best-effort AudioTrack stop on release")
                }
                try {
                    track.release()
                } catch (e: IllegalStateException) {
                    Timber.d(e, "Best-effort AudioTrack release on release")
                }
            }
            activeStreamTracks.clear()
        }
        audioExecutor.shutdown()
        cleanupScheduler.shutdown()
    }

    private fun preloadCrispShutterLocked() {
        if (released.get()) return
        synchronized(soundLock) {
            if (released.get() || soundPool != null) return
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
                        if (status == 0 && sampleId > 0 && !released.get() && soundPool === pool) {
                            isSoundPoolReady = true
                        }
                    }
                }
                soundPool = pool
                loadedSoundId = pool.load(wavFile.absolutePath, 1)
            } catch (e: IOException) {
                Timber.d(e, "SoundPool WAV cache write failed; fallback streams PCM directly")
            } catch (e: IllegalStateException) {
                Timber.d(e, "SoundPool preload failed; fallback streams PCM directly")
            } catch (e: IllegalArgumentException) {
                Timber.d(e, "SoundPool preload failed; fallback streams PCM directly")
            }
        }
    }

    private fun playCrispOpticalShutter() {
        if (released.get()) return
        val systemVol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_SYSTEM) ?: 1 }.getOrDefault(1)
        val notifVol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) ?: 0 }.getOrDefault(0)
        val mediaVol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0 }.getOrDefault(0)

        val targetRoute = resolveShutterAudioRoute(
            systemVolume = systemVol,
            notificationVolume = notifVol,
            mediaVolume = mediaVol
        )

        when (targetRoute) {
            ShutterAudioRoute.SYSTEM_SONIFICATION -> {
                synchronized(soundLock) {
                    val pool = soundPool
                    if (pool != null && isSoundPoolReady && loadedSoundId != 0) {
                        val streamId = pool.play(loadedSoundId, 0.92f, 0.92f, 1, 0, 1.0f)
                        if (streamId != 0) return
                    }
                }
                // SoundPool still loading on very first instant tap -> stream immediately
                playStreamedPcm(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            }
            ShutterAudioRoute.NOTIFICATION_FALLBACK -> playStreamedPcm(AudioAttributes.USAGE_NOTIFICATION)
            ShutterAudioRoute.MEDIA_FALLBACK -> playStreamedPcm(AudioAttributes.USAGE_MEDIA)
            ShutterAudioRoute.SILENT -> Unit
        }
    }

    private fun playStreamedPcm(usage: Int) {
        if (released.get()) return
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
            if (created.state != AudioTrack.STATE_INITIALIZED || released.get()) {
                try {
                    created.release()
                } catch (e: IllegalStateException) {
                    Timber.d(e, "Best-effort uninitialized AudioTrack release")
                }
                return
            }
            synchronized(soundLock) {
                if (released.get()) {
                    created.release()
                    return
                }
                activeStreamTracks.add(created)
            }
            created.play()
            created.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
            val drainDelayMs = GekkaShutterPcmSynthesizer.DURATION_MS.toLong() + 20L
            var scheduled = false
            synchronized(soundLock) {
                if (!released.get() && !cleanupScheduler.isShutdown) {
                    try {
                        cleanupScheduler.schedule({
                            releaseStreamTrack(created)
                        }, drainDelayMs, TimeUnit.MILLISECONDS)
                        scheduled = true
                    } catch (e: RejectedExecutionException) {
                        Timber.d(e, "Shutter cleanup scheduler shut down; releasing track directly")
                    }
                }
            }
            if (!scheduled) {
                releaseStreamTrack(created)
            }
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort shutter sound playback")
            track?.let { releaseStreamTrack(it) }
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Best-effort shutter sound playback")
            track?.let { releaseStreamTrack(it) }
        }
    }

    private fun releaseStreamTrack(track: AudioTrack) {
        val removed = synchronized(soundLock) {
            activeStreamTracks.remove(track)
        }
        if (!removed) return
        try {
            track.stop()
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort AudioTrack stop")
        }
        try {
            track.release()
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort AudioTrack release")
        }
    }

    private fun playVideoCueIfAllowed(soundType: Int) {
        if (released.get() || audioExecutor.isShutdown) return
        val mandatory = isMandatoryByRegion()
        val mode = runCatching { audioManager?.ringerMode }.getOrNull()
        if (!resolveShouldPlay(userEnabled = true, isRegionMandatory = mandatory, ringerMode = mode)) {
            return
        }
        try {
            audioExecutor.execute { playSystemActionSound(soundType) }
        } catch (e: RejectedExecutionException) {
            Timber.d(e, "Audio executor already shut down")
        }
    }

    private fun playSystemActionSound(soundType: Int) {
        if (released.get()) return
        synchronized(soundLock) {
            try {
                val player = actionSound ?: MediaActionSound().also { created ->
                    created.load(MediaActionSound.SHUTTER_CLICK)
                    created.load(MediaActionSound.START_VIDEO_RECORDING)
                    created.load(MediaActionSound.STOP_VIDEO_RECORDING)
                    actionSound = created
                }
                player.play(soundType)
            } catch (e: IllegalStateException) {
                Timber.d(e, "Best-effort system shutter sound playback")
            }
        }
    }

    public fun isMandatoryByRegion(): Boolean =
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
