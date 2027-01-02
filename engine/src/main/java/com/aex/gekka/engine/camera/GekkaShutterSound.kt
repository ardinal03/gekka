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
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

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
@Singleton
class GekkaShutterSound @Inject constructor(
    @ApplicationContext context: Context
) {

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

    private class TrackHandle(
        val track: AudioTrack,
        val lock: Any = Any(),
        @Volatile var released: Boolean = false
    )

    @GuardedBy("soundLock")
    private var actionSound: MediaActionSound? = null
    @GuardedBy("soundLock")
    private var soundPool: SoundPool? = null
    @GuardedBy("soundLock")
    private var loadedSoundId: Int = 0
    @GuardedBy("soundLock")
    private val activeStreamTracks = mutableSetOf<TrackHandle>()
    @Volatile
    private var isSoundPoolReady: Boolean = false
    private val released = AtomicBoolean(false)
    private val cachedPcm: ShortArray by lazy { GekkaShutterPcmSynthesizer.synthesizePcm16() }

    init {
        audioExecutor.execute { preloadCrispShutterLocked() }
    }

    fun playShutterClick() {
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

    fun playVideoStart(): Unit = playVideoCueIfAllowed(MediaActionSound.START_VIDEO_RECORDING)

    fun playVideoStop(): Unit = playVideoCueIfAllowed(MediaActionSound.STOP_VIDEO_RECORDING)

    fun warmUp() {
        if (released.get() || audioExecutor.isShutdown) return
        try {
            audioExecutor.execute { preloadCrispShutterLocked() }
        } catch (e: RejectedExecutionException) {
            Timber.d(e, "Audio executor already shut down during warmUp")
        }
    }

    /**
     * Releases transient audio handles (e.g. on process background `ON_STOP`) without marking this
     * singleton permanently released so returning to foreground can re-warm audio cleanly.
     */
    fun releaseAudioResources() {
        val handlesToRelease: List<TrackHandle>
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
            handlesToRelease = activeStreamTracks.toList()
            activeStreamTracks.clear()
        }
        handlesToRelease.forEach { safeReleaseHandle(it) }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        releaseAudioResources()
        audioExecutor.shutdown()
        cleanupScheduler.shutdownNow()
    }

    private fun preloadCrispShutterLocked() {
        if (released.get()) return
        val wavFile = try {
            val file = File(appContext.cacheDir, SHUTTER_WAV_CACHE_FILE)
            val wavBytes = GekkaShutterPcmSynthesizer.encodeWavBytes(cachedPcm)
            if (!file.exists() || file.length() != wavBytes.size.toLong()) {
                file.writeBytes(wavBytes)
            }
            file
        } catch (e: IOException) {
            Timber.d(e, "SoundPool WAV cache write failed; fallback streams PCM directly")
            return
        }
        if (released.get()) return
        synchronized(soundLock) {
            if (released.get() || soundPool != null) return
            try {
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
        var handle: TrackHandle? = null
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
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufferBytes)
                .build()
            if (created.state != AudioTrack.STATE_INITIALIZED || released.get()) {
                safeReleaseTrack(created)
                return
            }
            val createdHandle = TrackHandle(created)
            handle = createdHandle
            synchronized(soundLock) {
                if (released.get()) {
                    safeReleaseTrack(created)
                    return
                }
                activeStreamTracks.add(createdHandle)
            }
            synchronized(createdHandle.lock) {
                if (createdHandle.released || released.get()) {
                    releaseStreamTrack(createdHandle)
                    return
                }
                created.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
                created.play()
            }
            val drainDelayMs = GekkaShutterPcmSynthesizer.DURATION_MS.toLong() + 20L
            var scheduled = false
            synchronized(soundLock) {
                if (!released.get() && !cleanupScheduler.isShutdown) {
                    try {
                        cleanupScheduler.schedule({
                            releaseStreamTrack(createdHandle)
                        }, drainDelayMs, TimeUnit.MILLISECONDS)
                        scheduled = true
                    } catch (e: RejectedExecutionException) {
                        Timber.d(e, "Shutter cleanup scheduler shut down; releasing track directly")
                    }
                }
            }
            if (!scheduled) {
                releaseStreamTrack(createdHandle)
            }
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort shutter sound playback")
            handle?.let { releaseStreamTrack(it) }
        } catch (e: IllegalArgumentException) {
            Timber.d(e, "Best-effort shutter sound playback")
            handle?.let { releaseStreamTrack(it) }
        } catch (e: UnsupportedOperationException) {
            Timber.d(e, "AudioTrack unsupported for shutter sound playback")
            handle?.let { releaseStreamTrack(it) }
        }
    }

    private fun releaseStreamTrack(handle: TrackHandle) {
        val removed = synchronized(soundLock) {
            activeStreamTracks.remove(handle)
        }
        if (!removed) return
        safeReleaseHandle(handle)
    }

    private fun safeReleaseHandle(handle: TrackHandle) {
        synchronized(handle.lock) {
            if (handle.released) return
            handle.released = true
            safeReleaseTrack(handle.track)
        }
    }

    private fun safeReleaseTrack(track: AudioTrack) {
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
