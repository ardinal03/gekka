package com.aex.gekka.ui.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import com.aex.gekka.di.CameraAudioFeedback
import com.aex.gekka.di.ElapsedClock
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.usecase.PauseVideoRecordingUseCase
import com.aex.gekka.domain.usecase.ResumeVideoRecordingUseCase
import com.aex.gekka.domain.usecase.SaveVideoSnapshotUseCase
import com.aex.gekka.domain.usecase.StartVideoRecordingUseCase
import com.aex.gekka.domain.usecase.StopVideoRecordingUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.domain.util.rethrowIfCancellation
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/**
 * Coordinates video recording start/stop/pause/resume, recording timer ticks,
 * live-LUT video snapshots, and recorder error recovery for [CameraViewModel].
 */
internal class CameraVideoController(
    private val uiState: MutableStateFlow<CameraUiState>,
    private val cameraGateway: CameraGateway,
    private val mediaRepository: MediaRepository,
    private val updateAppSettings: UpdateAppSettingsUseCase,
    private val audioFeedback: CameraAudioFeedback,
    private val startVideoRecording: StartVideoRecordingUseCase,
    private val stopVideoRecording: StopVideoRecordingUseCase,
    private val pauseVideoRecording: PauseVideoRecordingUseCase,
    private val resumeVideoRecording: ResumeVideoRecordingUseCase,
    private val saveVideoSnapshot: SaveVideoSnapshotUseCase,
    private val videoRecordingStateFlow: StateFlow<VideoRecordingState>,
    private val elapsedClock: ElapsedClock,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope,
    private val teardownScope: CoroutineScope,
    private val host: Host
) {

    internal interface Host {
        val deviceRotationDegrees: Int
        val videoQualityOption: VideoQualityOption
        val pendingPauseStop: Boolean
        fun nextFeedbackId(): Long
        fun recomputePowerPolicy()
        fun syncCameraTargetVideoFps()
        fun refreshLastPhotoThumbnail(explicitUri: MediaUri?)
        fun cancelCountdown(): Boolean
        fun startCountdownForVideo(seconds: Int, onFinished: () -> Unit)
    }

    private var recordingTimerJob: Job? = null
    private var startRecordingJob: Job? = null
    private val isStoppingVideo = AtomicBoolean(false)
    private val isRecorderStarting = AtomicBoolean(false)

    @Volatile
    private var isTogglingVideoPause: Boolean = false

    fun observeRecorderErrors() {
        viewModelScope.launch {
            videoRecordingStateFlow.collect { recState ->
                when (recState) {
                    is VideoRecordingState.Recording -> {
                        if (!isTogglingVideoPause &&
                            (uiState.value.isVideoPaused != recState.isPaused ||
                                uiState.value.isRecordingVideoWithAudio != recState.hasAudioTrack)
                        ) {
                            uiState.update {
                                it.copy(
                                    video = it.video.copy(
                                        isVideoPaused = recState.isPaused,
                                        isRecordingVideoWithAudio = recState.hasAudioTrack
                                    )
                                )
                            }
                        }
                    }
                    is VideoRecordingState.Interrupted -> {
                        if (uiState.value.isRecordingVideo || uiState.value.isTransitioningVideo) {
                            stopActiveRecordingAsync(interrupted = true)
                        }
                    }
                    is VideoRecordingState.Error -> {
                        if (uiState.value.isRecordingVideo || uiState.value.isTransitioningVideo) {
                            stopActiveRecordingAsync()
                        }
                    }
                    VideoRecordingState.Idle -> Unit
                }
            }
        }
    }

    fun setRecordVideoAudio(enabled: Boolean) {
        if (uiState.value.recordVideoAudio == enabled) return
        uiState.update { it.copy(video = it.video.copy(recordVideoAudio = enabled)) }
        updateAppSettings { it.copy(recordVideoAudio = enabled) }
    }

    fun togglePauseVideoRecording() {
        val state = uiState.value
        if (!state.isRecordingVideo || state.isTransitioningVideo || isTogglingVideoPause) return
        val wantPause = !state.isVideoPaused
        if (!wantPause && state.isFlippingCameraWhilePaused) return
        isTogglingVideoPause = true
        viewModelScope.launch {
            var ok: Boolean
            try {
                ok = withContext(ioDispatcher) {
                    if (wantPause) pauseVideoRecording() else resumeVideoRecording()
                }
            } finally {
                isTogglingVideoPause = false
            }
            if (ok && uiState.value.isRecordingVideo) {
                uiState.update { it.copy(video = it.video.copy(isVideoPaused = wantPause)) }
            } else if (!ok && uiState.value.isRecordingVideo) {
                uiState.update {
                    it.copy(
                        overlay = it.overlay.copy(
                            feedback = CameraFeedback.VideoPauseFailed,
                            feedbackId = host.nextFeedbackId()
                        )
                    )
                }
            }
        }
    }

    fun markTakingVideoSnapshot(): Boolean {
        val state = uiState.value
        if (!state.isRecordingVideo || state.isTransitioningVideo || state.isTakingVideoSnapshot) return false
        uiState.update { it.copy(video = it.video.copy(isTakingVideoSnapshot = true)) }
        return true
    }

    fun onVideoSnapshotCaptured(rawBitmap: Bitmap?) {
        if (rawBitmap == null || rawBitmap.isRecycled) {
            uiState.update {
                it.copy(
                    video = it.video.copy(isTakingVideoSnapshot = false),
                    overlay = it.overlay.copy(
                        feedback = CameraFeedback.CaptureFailed,
                        feedbackId = host.nextFeedbackId()
                    )
                )
            }
            return
        }
        val state = uiState.value
        if (!mediaRepository.hasEnoughStorageBytes(MIN_PHOTO_STORAGE_BYTES)) {
            if (!rawBitmap.isRecycled) rawBitmap.recycle()
            uiState.update {
                it.copy(
                    video = it.video.copy(isTakingVideoSnapshot = false),
                    overlay = it.overlay.copy(
                        feedback = CameraFeedback.LowStorage,
                        feedbackId = host.nextFeedbackId()
                    )
                )
            }
            return
        }
        val presetName = state.activePreset.name
        val rotationDeg = host.deviceRotationDegrees
        val shouldUnmirrorFront = state.activeLens == LensType.FRONT && !state.mirrorFrontCamera
        viewModelScope.launch {
            val savedUri = try {
                withContext(ioDispatcher) {
                    var oriented: Bitmap = rawBitmap
                    try {
                        val rot = ((rotationDeg % 360) + 360) % 360
                        if (rot != 0 || shouldUnmirrorFront) {
                            val matrix = Matrix().apply {
                                if (rot != 0) postRotate(rot.toFloat())
                                if (shouldUnmirrorFront) {
                                    val rotW = if (rot == 90 || rot == 270) rawBitmap.height else rawBitmap.width
                                    val rotH = if (rot == 90 || rot == 270) rawBitmap.width else rawBitmap.height
                                    postScale(-1f, 1f, rotW * 0.5f, rotH * 0.5f)
                                }
                            }
                            oriented = Bitmap.createBitmap(
                                rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
                            )
                        }
                        val stream = ByteArrayOutputStream(SNAPSHOT_STREAM_INITIAL_BYTES)
                        val ok = oriented.compress(Bitmap.CompressFormat.JPEG, 95, stream)
                        if (!ok) return@withContext null
                        saveVideoSnapshot(stream.toByteArray(), presetName)
                    } catch (e: Throwable) {
                        e.rethrowIfCancellation()
                        Timber.w(e, "Failed to capture video snapshot")
                        null
                    } finally {
                        if (oriented !== rawBitmap && !oriented.isRecycled) {
                            oriented.recycle()
                        }
                        if (!rawBitmap.isRecycled) {
                            rawBitmap.recycle()
                        }
                    }
                }
            } finally {
                if (!rawBitmap.isRecycled) {
                    rawBitmap.recycle()
                }
            }
            uiState.update {
                it.copy(
                    video = it.video.copy(isTakingVideoSnapshot = false),
                    capture = it.capture.copy(lastSavedUri = savedUri ?: it.capture.lastSavedUri),
                    overlay = it.overlay.copy(
                        feedback = if (savedUri != null) CameraFeedback.SnapshotSaved else CameraFeedback.CaptureFailed,
                        feedbackId = host.nextFeedbackId()
                    )
                )
            }
            savedUri?.let { uri -> host.refreshLastPhotoThumbnail(uri) }
        }
    }

    fun toggleVideoRecording(
        hasAudioPermission: Boolean,
        onBeforeCountdown: () -> Unit
    ) {
        val state = uiState.value
        if (state.countdownSeconds > 0) {
            host.cancelCountdown()
            return
        }
        if (state.isTransitioningVideo || state.isCapturing) return
        if (state.isRecordingVideo) {
            stopActiveRecordingAsync()
        } else {
            if (!mediaRepository.hasEnoughStorageBytes(MIN_VIDEO_STORAGE_BYTES)) {
                uiState.update {
                    it.copy(
                        overlay = it.overlay.copy(
                            feedback = CameraFeedback.LowStorage,
                            feedbackId = host.nextFeedbackId()
                        )
                    )
                }
                return
            }
            onBeforeCountdown()
            val timerSeconds = state.timerOption.seconds
            if (timerSeconds > 0) {
                host.startCountdownForVideo(timerSeconds) {
                    startActiveRecordingAsync(hasAudioPermission)
                }
            } else {
                startActiveRecordingAsync(hasAudioPermission)
            }
        }
    }

    fun stopActiveRecordingAsync(
        useTeardownScope: Boolean = false,
        interrupted: Boolean = false
    ) {
        if (!isStoppingVideo.compareAndSet(false, true)) return
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val pendingStart = startRecordingJob
        uiState.update { it.copy(video = it.video.copy(isTransitioningVideo = true)) }
        val targetScope = if (useTeardownScope) teardownScope else viewModelScope
        targetScope.launch {
            try {
                if (isRecorderStarting.get() && pendingStart != null) {
                    pendingStart.join()
                }
                val savedUri = withContext(ioDispatcher + NonCancellable) {
                    runSuspendCatching { stopVideoRecording() }
                        .onFailure { Timber.w(it, "Failed to stop active video recording") }
                        .getOrNull()
                }
                withContext(Dispatchers.Main.immediate + NonCancellable) {
                    if (uiState.value.cameraSoundEnabled || audioFeedback.isMandatoryByRegion()) {
                        audioFeedback.playVideoStop()
                    }
                    uiState.update {
                        it.copy(
                            video = it.video.copy(
                                isRecordingVideo = false,
                                isRecordingVideoWithAudio = true,
                                isVideoPaused = false,
                                isFlippingCameraWhilePaused = false,
                                isTakingVideoSnapshot = false,
                                recordingSeconds = 0
                            ),
                            capture = it.capture.copy(lastSavedUri = savedUri ?: it.capture.lastSavedUri),
                            overlay = it.overlay.copy(
                                feedback = when {
                                    savedUri != null && interrupted -> CameraFeedback.VideoInterruptedSaved
                                    savedUri != null -> CameraFeedback.VideoSaved
                                    else -> CameraFeedback.VideoFailed
                                },
                                feedbackId = host.nextFeedbackId()
                            )
                        )
                    }
                    savedUri?.let { uri ->
                        viewModelScope.launch { host.refreshLastPhotoThumbnail(uri) }
                    }
                    host.recomputePowerPolicy()
                    host.syncCameraTargetVideoFps()
                }
            } finally {
                isStoppingVideo.set(false)
                uiState.update { it.copy(video = it.video.copy(isTransitioningVideo = false)) }
            }
        }
    }

    fun releaseOnCleared(cameraSessionToken: Long) {
        recordingTimerJob?.cancel()
        val pendingStart = startRecordingJob
        val needStop = (uiState.value.isRecordingVideo || isRecorderStarting.get()) &&
            isStoppingVideo.compareAndSet(false, true)
        teardownScope.launch {
            try {
                if (isRecorderStarting.get() && pendingStart != null) {
                    pendingStart.cancel()
                    runSuspendCatching { pendingStart.join() }
                        .onFailure { Timber.w(it, "Failed awaiting startRecordingJob during releaseOnCleared") }
                }
                if (needStop) {
                    withContext(ioDispatcher + NonCancellable) {
                        runSuspendCatching { stopVideoRecording() }
                            .onFailure { Timber.w(it, "Failed stopping video recording during releaseOnCleared") }
                    }
                }
            } finally {
                if (needStop) {
                    isStoppingVideo.set(false)
                }
                audioFeedback.release()
                cameraGateway.releaseSession(cameraSessionToken)
            }
        }
    }

    private fun startActiveRecordingAsync(hasAudioPermission: Boolean) {
        if (uiState.value.isTransitioningVideo || !isRecorderStarting.compareAndSet(false, true)) return
        uiState.update { it.copy(video = it.video.copy(isTransitioningVideo = true)) }
        startRecordingJob = viewModelScope.launch {
            try {
                val preset = uiState.value.activePreset
                val quality = host.videoQualityOption
                val targetFps = quality.fps
                val userWantsAudio = uiState.value.recordVideoAudio
                val requestedAudio = hasAudioPermission && userWantsAudio
                cameraGateway.setTargetVideoFps(targetFps)
                val startedUri = withContext(ioDispatcher) {
                    runSuspendCatching {
                        startVideoRecording(
                            presetName = preset.name,
                            quality = quality,
                            preferredPresetFps = null,
                            withAudio = requestedAudio,
                            rotationDegrees = host.deviceRotationDegrees
                        )
                    }.onFailure { Timber.w(it, "Failed to start video recording") }
                        .getOrNull()
                }
                if (startedUri == null) {
                    uiState.update {
                        it.copy(
                            overlay = it.overlay.copy(
                                feedback = CameraFeedback.VideoFailed,
                                feedbackId = host.nextFeedbackId()
                            )
                        )
                    }
                    return@launch
                }
                if (host.pendingPauseStop) {
                    withContext(ioDispatcher + NonCancellable) {
                        runSuspendCatching { stopVideoRecording() }
                            .onFailure { Timber.w(it, "Failed stopping video recording after pendingPauseStop") }
                    }
                    return@launch
                }
                val recorderAudioState = (videoRecordingStateFlow.value as? VideoRecordingState.Recording)?.hasAudioTrack
                val actualHasAudio = if (recorderAudioState != null) {
                    requestedAudio && recorderAudioState
                } else {
                    requestedAudio
                }
                val fellBackToSilent = userWantsAudio && !actualHasAudio
                uiState.update {
                    it.copy(
                        video = it.video.copy(
                            isRecordingVideo = true,
                            isRecordingVideoWithAudio = actualHasAudio,
                            isVideoPaused = false,
                            isTransitioningVideo = false,
                            recordingSeconds = 0
                        ),
                        overlay = it.overlay.copy(
                            isQuickTrayOpen = false,
                            feedback = if (fellBackToSilent) CameraFeedback.VideoMutedNoMic else it.overlay.feedback,
                            feedbackId = if (fellBackToSilent) host.nextFeedbackId() else it.overlay.feedbackId
                        ),
                        capture = it.capture
                    ).let { updated ->
                        updated.copy(overlay = updated.overlay.copy(activeHint = null))
                    }
                }
                if (uiState.value.cameraSoundEnabled || audioFeedback.isMandatoryByRegion()) {
                    audioFeedback.playVideoStart()
                }
                host.recomputePowerPolicy()
                recordingTimerJob?.cancel()
                recordingTimerJob = viewModelScope.launch {
                    var activeElapsedMs = 0L
                    var lastTickMs = elapsedClock.elapsedRealtimeMs()
                    while (isActive) {
                        delay(RECORDING_TIMER_TICK_MS.milliseconds)
                        val now = elapsedClock.elapsedRealtimeMs()
                        val deltaMs = (now - lastTickMs).coerceAtLeast(0L)
                        lastTickMs = now
                        if (!uiState.value.isVideoPaused) {
                            activeElapsedMs += deltaMs
                            val nextSec = (activeElapsedMs / 1_000L).toInt()
                            if (nextSec != uiState.value.recordingSeconds) {
                                uiState.update { it.copy(video = it.video.copy(recordingSeconds = nextSec)) }
                            }
                        }
                    }
                }
            } finally {
                isRecorderStarting.set(false)
                uiState.update { it.copy(video = it.video.copy(isTransitioningVideo = false)) }
            }
        }
    }

    private companion object {
        const val RECORDING_TIMER_TICK_MS = 200L
        const val SNAPSHOT_STREAM_INITIAL_BYTES = 64 * 1024
        const val MIN_PHOTO_STORAGE_BYTES = 25L * 1024L * 1024L
        const val MIN_VIDEO_STORAGE_BYTES = 100L * 1024L * 1024L
    }
}
