package com.aex.noctis.engine.video

import android.content.Context
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor
import android.view.Surface
import androidx.core.net.toUri
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.VideoRecordingConfig
import com.aex.noctis.domain.model.VideoRecordingState
import com.aex.noctis.domain.repository.VideoRecorderGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android 12+ (`minSdk 31`) MediaRecorder controller wired to [NoctisViewfinderSurface]'s
 * GPU shader pipeline for real-time live-LUT MP4 recording into scoped `DCIM/Noctis`.
 * Synchronously detaches the GL recording surface before stopping MediaRecorder to prevent native crashes.
 */
class LiveLutVideoRecorder(
    private val context: Context
) : VideoRecorderGateway {

    private var surfaceAttachCallback: ((Surface, Int, Int) -> Unit)? = null
    private var surfaceDetachBlockingCallback: (() -> Unit)? = null

    private var mediaRecorder: MediaRecorder? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var activeUri: MediaUri? = null

    private val _recordingState = MutableStateFlow<VideoRecordingState>(VideoRecordingState.Idle)
    override val recordingState: StateFlow<VideoRecordingState> = _recordingState.asStateFlow()

    fun bindGlSurfaceHooks(
        onAttach: (Surface, Int, Int) -> Unit,
        onDetachBlocking: () -> Unit
    ) {
        surfaceAttachCallback = onAttach
        surfaceDetachBlockingCallback = onDetachBlocking
    }

    override fun startRecording(outputUri: MediaUri, config: VideoRecordingConfig): Boolean {
        if (mediaRecorder != null) return false
        val attach = surfaceAttachCallback ?: return false

        if (startRecorderAttempt(outputUri, config, withAudio = config.withAudio, attach = attach)) {
            return true
        }
        // If microphone is held by another app (e.g., call/VOIP), gracefully fall back to silent video.
        if (config.withAudio) {
            return startRecorderAttempt(outputUri, config, withAudio = false, attach = attach)
        }
        return false
    }

    private fun startRecorderAttempt(
        outputUri: MediaUri,
        config: VideoRecordingConfig,
        withAudio: Boolean,
        attach: (Surface, Int, Int) -> Unit
    ): Boolean {
        val pfd = runCatching {
            context.contentResolver.openFileDescriptor(outputUri.value.toUri(), "rw")
        }.getOrNull() ?: return false

        val videoW = minOf(config.width, config.height)
        val videoH = maxOf(config.width, config.height)
        val bitrate = computeBitrate(videoW, videoH, config.fps)

        val recorder = MediaRecorder(context)
        return try {
            if (withAudio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(pfd.fileDescriptor)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(videoW, videoH)
            recorder.setVideoFrameRate(config.fps)
            recorder.setVideoEncodingBitRate(bitrate)
            if (withAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(AUDIO_SAMPLE_RATE)
                recorder.setAudioEncodingBitRate(AUDIO_BITRATE)
            }
            recorder.prepare()

            val inputSurface = recorder.surface
            attach(inputSurface, videoW, videoH)
            recorder.start()

            mediaRecorder = recorder
            activePfd = pfd
            activeUri = outputUri
            _recordingState.value = VideoRecordingState.Recording(outputUri = outputUri, elapsedSeconds = 0)
            true
        } catch (err: Throwable) {
            surfaceDetachBlockingCallback?.invoke()
            safeCleanup { recorder.reset() }
            safeCleanup { recorder.release() }
            safeCleanup { pfd.close() }
            _recordingState.value = VideoRecordingState.Error(err.message ?: "Failed to start video recorder.")
            false
        }
    }

    override fun stopRecording(): Pair<MediaUri?, Boolean> {
        val recorder = mediaRecorder ?: return null to false
        val uri = activeUri
        mediaRecorder = null
        activeUri = null

        // Synchronously detach GL EGLSurface BEFORE stopping MediaRecorder so GL thread never swaps on dead surface
        surfaceDetachBlockingCallback?.invoke()
        val stoppedCleanly = runCatching {
            recorder.stop()
            true
        }.getOrDefault(false)

        safeCleanup { recorder.reset() }
        safeCleanup { recorder.release() }
        safeCleanup { activePfd?.close() }
        activePfd = null
        _recordingState.value = VideoRecordingState.Idle
        return uri to stoppedCleanly
    }

    override fun release() {
        stopRecording()
        surfaceAttachCallback = null
        surfaceDetachBlockingCallback = null
    }

    private inline fun safeCleanup(action: () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            // Best-effort MediaRecorder / file descriptor teardown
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

    companion object {
        private const val AUDIO_SAMPLE_RATE = 48_000
        private const val AUDIO_BITRATE = 192_000
    }
}
