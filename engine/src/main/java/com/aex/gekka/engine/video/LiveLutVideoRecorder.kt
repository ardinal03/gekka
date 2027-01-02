package com.aex.gekka.engine.video

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor
import android.view.Surface
import androidx.core.net.toUri
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.repository.VideoRecorderGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Thread-safe Android 12+ (`minSdk 31`) MediaRecorder controller wired to [com.aex.gekka.engine.shader.GekkaViewfinderSurface]'s
 * GPU shader pipeline for real-time live-LUT MP4 recording into scoped `DCIM/Gekka/`.
 * - Verifies synchronous EGL surface attach before starting encoding.
 * - Falls back to truncated silent recording if microphone is busy.
 * - Synchronously detaches the GL recording surface before stopping MediaRecorder.
 */
public class LiveLutVideoRecorder(
    context: Context
) : VideoRecorderGateway {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val recorderLock = Any()
    private val hookLock = Any()
    private val executorLock = Any()
    private var abortExecutor: ExecutorService? = null

    @Volatile
    private var surfaceAttachBlockingCallback: ((Surface, Int, Int, Int) -> Boolean)? = null
    @Volatile
    private var surfaceDetachBlockingCallback: (() -> Unit)? = null
    @Volatile
    private var surfacePauseCallback: ((Boolean) -> Unit)? = null

    @Volatile
    private var mediaRecorder: MediaRecorder? = null
    private var isPaused: Boolean = false
    private var activeInputSurface: Surface? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var activeUri: MediaUri? = null
    private var pendingAsyncStopResult: Pair<MediaUri?, Boolean>? = null
    private var activeAudioFocusRequest: AudioFocusRequest? = null
    private val cachedSupportedQualities: List<VideoQualityOption> by lazy {
        VideoEncoderSelector.supportedQualityOptions()
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            val activeRecorder = mediaRecorder ?: return@OnAudioFocusChangeListener
            abortActiveRecorderAsync(
                expectedRecorder = activeRecorder,
                stateToEmit = VideoRecordingState.Interrupted("Audio focus interrupted"),
                attemptCleanStop = true
            )
        }
    }

    private val _recordingState = MutableStateFlow<VideoRecordingState>(VideoRecordingState.Idle)
    override val recordingState: StateFlow<VideoRecordingState> = _recordingState.asStateFlow()

    override fun supportedVideoQualities(): List<VideoQualityOption> = cachedSupportedQualities

    internal fun bindGlSurfaceHooks(
        onAttachBlocking: (Surface, Int, Int, Int) -> Boolean,
        onDetachBlocking: () -> Unit,
        onPauseChanged: (Boolean) -> Unit = {}
    ) {
        synchronized(hookLock) {
            surfaceAttachBlockingCallback = onAttachBlocking
            surfaceDetachBlockingCallback = onDetachBlocking
            surfacePauseCallback = onPauseChanged
        }
    }

    internal fun unbindGlSurfaceHooks() {
        synchronized(hookLock) {
            surfaceAttachBlockingCallback = null
            surfaceDetachBlockingCallback = null
            surfacePauseCallback = null
        }
    }

    override fun startRecording(outputUri: MediaUri, config: VideoRecordingConfig): Boolean =
        synchronized(recorderLock) {
            if (mediaRecorder != null) return false
            val attach = synchronized(hookLock) { surfaceAttachBlockingCallback } ?: return false

            var lastError: String? = null
            if (startRecorderAttemptLocked(outputUri, config, withAudio = config.withAudio, attach = attach) {
                    lastError = it
                }
            ) {
                return true
            }
            // If microphone is held by another app (e.g., call/VOIP), gracefully retry silent video.
            if (config.withAudio &&
                startRecorderAttemptLocked(outputUri, config, withAudio = false, attach = attach) {
                    lastError = it
                }
            ) {
                return true
            }
            _recordingState.value = VideoRecordingState.Error(lastError ?: "Failed to start video recorder.")
            false
        }

    // Android MediaRecorder JNI throws raw RuntimeException (e.g., busy mic); catch & clean up.
    @Suppress("TooGenericExceptionCaught")
    private fun startRecorderAttemptLocked(
        outputUri: MediaUri,
        config: VideoRecordingConfig,
        withAudio: Boolean,
        attach: (Surface, Int, Int, Int) -> Boolean,
        onErrorMsg: (String) -> Unit
    ): Boolean {
        val pfd = try {
            appContext.contentResolver.openFileDescriptor(outputUri.value.toUri(), "rwt")
                ?: run {
                    onErrorMsg("Failed to open video output file descriptor.")
                    return false
                }
        } catch (err: IOException) {
            Timber.w(err, "Failed to open video output file descriptor")
            onErrorMsg(err.message ?: "Failed to open video output file descriptor.")
            return false
        } catch (err: SecurityException) {
            Timber.w(err, "Permission denied opening video output file descriptor")
            onErrorMsg(err.message ?: "Permission denied opening video output file descriptor.")
            return false
        } catch (err: IllegalArgumentException) {
            Timber.w(err, "Invalid video output URI")
            onErrorMsg(err.message ?: "Invalid video output URI.")
            return false
        }

        val profile = VideoEncoderSelector.selectProfile(config)
        val videoW = profile.width
        val videoH = profile.height
        val bitrate = computeBitrate(videoW, videoH, profile.fps)

        val recorder = MediaRecorder(appContext)
        var inputSurface: Surface? = null
        return try {
            if (withAudio) {
                requestRecordingAudioFocusLocked()
            }
            recorder.setOnErrorListener { mr, what, extra ->
                abortActiveRecorderAsync(
                    expectedRecorder = mr,
                    stateToEmit = VideoRecordingState.Error("Encoder error ($what/$extra)"),
                    attemptCleanStop = false
                )
            }
            recorder.setOnInfoListener { mr, what, extra ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED
                ) {
                    abortActiveRecorderAsync(
                        expectedRecorder = mr,
                        stateToEmit = VideoRecordingState.Interrupted("Recording limit reached ($what/$extra)"),
                        attemptCleanStop = true
                    )
                }
            }
            if (withAudio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(pfd.fileDescriptor)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(videoW, videoH)
            recorder.setVideoFrameRate(profile.fps)
            recorder.setVideoEncodingBitRate(bitrate)
            recorder.setOrientationHint(profile.orientationHint)
            if (withAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(AUDIO_SAMPLE_RATE)
                recorder.setAudioEncodingBitRate(AUDIO_BITRATE)
            }
            recorder.prepare()

            val createdSurface = recorder.surface
            inputSurface = createdSurface
            if (!attach(createdSurface, videoW, videoH, profile.orientationHint)) {
                error("Failed to attach EGL recording surface on GL thread.")
            }
            recorder.start()

            mediaRecorder = recorder
            isPaused = false
            activeInputSurface = createdSurface
            activePfd = pfd
            activeUri = outputUri
            pendingAsyncStopResult = null
            synchronized(hookLock) { surfacePauseCallback }?.invoke(false)
            _recordingState.value = VideoRecordingState.Recording(
                outputUri = outputUri,
                elapsedSeconds = 0,
                isPaused = false,
                hasAudioTrack = withAudio
            )
            true
        } catch (err: IOException) {
            Timber.w(err, "Failed to start MediaRecorder")
            cleanupStartFailure(recorder, inputSurface, pfd)
            onErrorMsg(err.message ?: "Failed to start video recorder.")
            false
        } catch (err: SecurityException) {
            Timber.w(err, "Failed to start MediaRecorder")
            cleanupStartFailure(recorder, inputSurface, pfd)
            onErrorMsg(err.message ?: "Failed to start video recorder.")
            false
        } catch (err: RuntimeException) {
            Timber.w(err, "Failed to start MediaRecorder")
            cleanupStartFailure(recorder, inputSurface, pfd)
            onErrorMsg(err.message ?: "Failed to start video recorder.")
            false
        }
    }

    private fun cleanupStartFailure(
        recorder: MediaRecorder,
        inputSurface: Surface?,
        pfd: ParcelFileDescriptor
    ) {
        synchronized(hookLock) { surfaceDetachBlockingCallback }?.invoke()
        abandonRecordingAudioFocusLocked()
        safeCleanup { recorder.reset() }
        safeCleanup { recorder.release() }
        safeCleanup { inputSurface?.release() }
        safeCleanup { pfd.close() }
    }

    @Suppress("TooGenericExceptionCaught")
    override fun pauseRecording(): Boolean = synchronized(recorderLock) {
        val recorder = mediaRecorder ?: return false
        val uri = activeUri ?: return false
        if (isPaused) return true
        // Gate GL frame submission BEFORE MediaRecorder.pause() so paused frames are never queued
        synchronized(hookLock) { surfacePauseCallback }?.invoke(true)
        val ok = try {
            recorder.pause()
            true
        } catch (e: RuntimeException) {
            Timber.w(e, "Failed to pause MediaRecorder")
            synchronized(hookLock) { surfacePauseCallback }?.invoke(false)
            false
        }
        if (ok) {
            isPaused = true
            val currentState = _recordingState.value as? VideoRecordingState.Recording
            val currentElapsed = currentState?.elapsedSeconds ?: 0
            val currentHasAudio = currentState?.hasAudioTrack ?: true
            _recordingState.value = VideoRecordingState.Recording(
                outputUri = uri,
                elapsedSeconds = currentElapsed,
                isPaused = true,
                hasAudioTrack = currentHasAudio
            )
        }
        ok
    }

    @Suppress("TooGenericExceptionCaught")
    override fun resumeRecording(): Boolean = synchronized(recorderLock) {
        val recorder = mediaRecorder ?: return false
        val uri = activeUri ?: return false
        if (!isPaused) return true
        val ok = try {
            recorder.resume()
            true
        } catch (e: RuntimeException) {
            Timber.w(e, "Failed to resume MediaRecorder")
            false
        }
        if (ok) {
            isPaused = false
            synchronized(hookLock) { surfacePauseCallback }?.invoke(false)
            val currentState = _recordingState.value as? VideoRecordingState.Recording
            val currentElapsed = currentState?.elapsedSeconds ?: 0
            val currentHasAudio = currentState?.hasAudioTrack ?: true
            _recordingState.value = VideoRecordingState.Recording(
                outputUri = uri,
                elapsedSeconds = currentElapsed,
                isPaused = false,
                hasAudioTrack = currentHasAudio
            )
        }
        ok
    }

    override fun stopRecording(): Pair<MediaUri?, Boolean> = synchronized(recorderLock) {
        val recorder = mediaRecorder
        if (recorder == null) {
            val pending = pendingAsyncStopResult
            pendingAsyncStopResult = null
            isPaused = false
            synchronized(hookLock) { surfacePauseCallback }?.invoke(false)
            _recordingState.value = VideoRecordingState.Idle
            return pending ?: (null to false)
        }
        val uri = activeUri
        val inputSurface = activeInputSurface
        mediaRecorder = null
        isPaused = false
        activeInputSurface = null
        activeUri = null
        pendingAsyncStopResult = null
        // Synchronously detach GL EGLSurface BEFORE unpausing/stopping MediaRecorder so GL thread
        // never swaps a frame into a paused or dead MediaRecorder surface.
        synchronized(hookLock) { surfaceDetachBlockingCallback }?.invoke()
        synchronized(hookLock) { surfacePauseCallback }?.invoke(false)
        val stoppedCleanly = runCatching {
            recorder.stop()
            true
        }.getOrDefault(false)

        abandonRecordingAudioFocusLocked()
        safeCleanup { recorder.reset() }
        safeCleanup { recorder.release() }
        safeCleanup { inputSurface?.release() }
        safeCleanup { activePfd?.close() }
        activePfd = null
        _recordingState.value = VideoRecordingState.Idle
        uri to stoppedCleanly
    }

    private fun abortActiveRecorderAsync(
        expectedRecorder: MediaRecorder,
        stateToEmit: VideoRecordingState,
        attemptCleanStop: Boolean
    ) {
        val executor = getOrCreateAbortExecutor()
        try {
            executor.execute {
                synchronized(recorderLock) {
                    if (mediaRecorder !== expectedRecorder) return@synchronized
                    val uri = activeUri
                    val inputSurface = activeInputSurface
                    mediaRecorder = null
                    isPaused = false
                    activeInputSurface = null
                    activeUri = null
                    synchronized(hookLock) { surfaceDetachBlockingCallback }?.invoke()
                    synchronized(hookLock) { surfacePauseCallback }?.invoke(false)
                    val stoppedCleanly = if (attemptCleanStop) {
                        runCatching {
                            expectedRecorder.stop()
                            true
                        }.getOrDefault(false)
                    } else {
                        false
                    }
                    abandonRecordingAudioFocusLocked()
                    safeCleanup { expectedRecorder.reset() }
                    safeCleanup { expectedRecorder.release() }
                    safeCleanup { inputSurface?.release() }
                    safeCleanup { activePfd?.close() }
                    activePfd = null
                    pendingAsyncStopResult = uri to stoppedCleanly
                    _recordingState.value = stateToEmit
                }
            }
        } catch (e: RejectedExecutionException) {
            Timber.d(e, "Abort executor rejected task during shutdown")
        }
    }

    private fun getOrCreateAbortExecutor(): ExecutorService = synchronized(executorLock) {
        val existing = abortExecutor
        if (existing != null && !existing.isShutdown) {
            return existing
        }
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "GekkaVideoAbort").apply { isDaemon = true }
        }.also { abortExecutor = it }
    }

    private fun shutdownAbortExecutor() {
        val exec = synchronized(executorLock) {
            abortExecutor.also { abortExecutor = null }
        }
        exec?.shutdown()
    }

    private fun requestRecordingAudioFocusLocked() {
        val am = audioManager ?: return
        abandonRecordingAudioFocusLocked()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
        val focusResult = try {
            am.requestAudioFocus(request)
        } catch (e: IllegalStateException) {
            Timber.d(e, "Best-effort audio focus request")
            AudioManager.AUDIOFOCUS_REQUEST_FAILED
        }
        if (focusResult == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
            focusResult == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
        ) {
            activeAudioFocusRequest = request
        }
    }

    private fun abandonRecordingAudioFocusLocked() {
        val request = activeAudioFocusRequest ?: return
        activeAudioFocusRequest = null
        safeCleanup { audioManager?.abandonAudioFocusRequest(request) }
    }

    override fun release() {
        stopRecording()
        unbindGlSurfaceHooks()
        shutdownAbortExecutor()
    }

    @Suppress("TooGenericExceptionCaught")
    private inline fun safeCleanup(action: () -> Unit) {
        try {
            action()
        } catch (e: IOException) {
            Timber.d(e, "Best-effort MediaRecorder / file descriptor teardown")
        } catch (e: SecurityException) {
            Timber.d(e, "Best-effort MediaRecorder / file descriptor teardown")
        } catch (e: RuntimeException) {
            Timber.d(e, "Best-effort MediaRecorder / file descriptor teardown")
        }
    }

    private fun computeBitrate(width: Int, height: Int, fps: Int): Int {
        val is4k = maxOf(width, height) >= 2160
        return when {
            is4k && fps >= 60 -> 45_000_000
            is4k -> 32_000_000
            fps >= 60 -> 18_000_000
            else -> 12_000_000
        }
    }

    private companion object {
        private const val AUDIO_SAMPLE_RATE = 48_000
        private const val AUDIO_BITRATE = 192_000
    }
}
