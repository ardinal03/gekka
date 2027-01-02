package com.aex.gekka.ui.camera

import com.aex.gekka.di.CameraAudioFeedback
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.camera.OrganicRawPolicy
import com.aex.gekka.domain.camera.PhotoSceneBoostPolicy
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.ThermalLevel
import com.aex.gekka.domain.preset.DateStampFormatter
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.usecase.DevelopCapturedJpegUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * Coordinates still-photo shutter execution, timer countdown, selfie screen flash,
 * RAW Organik multi-frame capture, and background JPEG development submission.
 */
internal class CameraPhotoCaptureController(
    private val uiState: MutableStateFlow<CameraUiState>,
    private val deviceIdentity: DeviceIdentity,
    private val cameraGateway: CameraGateway,
    private val mediaRepository: MediaRepository,
    private val developCapturedJpeg: DevelopCapturedJpegUseCase,
    private val backgroundDevelopQueue: BackgroundDevelopQueue,
    private val audioFeedback: CameraAudioFeedback,
    private val ioDispatcher: CoroutineDispatcher,
    private val viewModelScope: CoroutineScope,
    private val host: Host
) {

    internal interface Host {
        val signatureFrameConfig: SignatureFrameConfig
        val activeFullAspectRatio: Float?
        val currentThermalLevel: ThermalLevel
        val pendingPauseStop: Boolean
        fun nextFeedbackId(): Long
    }

    private var captureJob: Job? = null

    fun cancelCountdown(): Boolean {
        if (uiState.value.countdownSeconds <= 0) return false
        captureJob?.cancel()
        captureJob = null
        uiState.update {
            it.copy(capture = it.capture.copy(isCapturing = false, countdownSeconds = 0))
        }
        return true
    }

    fun cancelActiveJob() {
        captureJob?.cancel()
        captureJob = null
    }

    fun startCountdownForVideo(
        seconds: Int,
        onFinished: () -> Unit
    ) {
        captureJob?.cancel()
        captureJob = viewModelScope.launch {
            uiState.update { it.copy(capture = it.capture.copy(isCapturing = true)) }
            var finishedCountdown: Boolean
            try {
                for (remaining in seconds downTo 1) {
                    uiState.update { it.copy(capture = it.capture.copy(countdownSeconds = remaining)) }
                    delay(1_000L.milliseconds)
                }
                finishedCountdown = !host.pendingPauseStop
            } finally {
                uiState.update {
                    it.copy(capture = it.capture.copy(isCapturing = false, countdownSeconds = 0))
                }
            }
            if (finishedCountdown) {
                onFinished()
            }
        }
    }

    fun onPhotoShutterClicked() {
        val state = uiState.value
        if (state.isRecordingVideo) return
        if (state.countdownSeconds > 0) {
            cancelCountdown()
            return
        }
        if (state.isCapturing) return
        if (!mediaRepository.hasEnoughStorageBytes(MIN_PHOTO_STORAGE_BYTES)) {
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
        if (state.pendingDevelopCount >= BackgroundDevelopQueue.DEFAULT_MAX_PENDING_JOBS) {
            uiState.update {
                it.copy(
                    overlay = it.overlay.copy(
                        feedback = CameraFeedback.DevelopQueueFull,
                        feedbackId = host.nextFeedbackId()
                    )
                )
            }
            return
        }

        uiState.update { it.copy(capture = it.capture.copy(isCapturing = true)) }
        captureJob = viewModelScope.launch {
            try {
                for (remaining in state.timerOption.seconds downTo 1) {
                    uiState.update { it.copy(capture = it.capture.copy(countdownSeconds = remaining)) }
                    delay(1_000L.milliseconds)
                }
                uiState.update { it.copy(capture = it.capture.copy(countdownSeconds = 0)) }

                val current = uiState.value
                val frameSnapshot = host.signatureFrameConfig
                val dateStampText = if (current.opticalFx.dateStampEnabled) {
                    DateStampFormatter.format()
                } else {
                    null
                }
                val triggerSelfieFlash = PhotoSceneBoostPolicy.shouldTriggerSelfieScreenFlash(
                    activeLens = current.activeLens,
                    captureMode = current.captureMode,
                    flashMode = current.flashMode,
                    metrics = cameraGateway.sceneMetrics.value
                )
                if (triggerSelfieFlash) {
                    uiState.update { it.copy(capture = it.capture.copy(isSelfieScreenFlashActive = true)) }
                    delay(SELFIE_FLASH_PRE_CAPTURE_MS.milliseconds)
                }
                if (current.cameraSoundEnabled || audioFeedback.isMandatoryByRegion()) {
                    audioFeedback.playShutterClick()
                }
                val useOrganicRaw = OrganicRawPolicy.shouldUseOrganicRaw(
                    boost = current.activeSceneBoost,
                    activeLens = current.activeLens,
                    flashMode = current.flashMode,
                    currentZoomRatio = current.currentZoomRatio,
                    thermalLevel = host.currentThermalLevel,
                    supportsRawSensor = cameraGateway.capabilities.value.supportsRawSensor
                )
                val organicResult = if (useOrganicRaw) {
                    val frameCount = OrganicRawPolicy.resolveBurstFrameCount(
                        iso = cameraGateway.sceneMetrics.value.iso,
                        thermalLevel = host.currentThermalLevel
                    )
                    if (frameCount > 1) {
                        uiState.update { it.copy(capture = it.capture.copy(organicBurstProgress = 0.08f)) }
                    }
                    cameraGateway.captureOrganicPhoto(
                        frameCount = frameCount,
                        includeDng = current.saveOrganicDng,
                        onBurstProgress = { progress ->
                            if (frameCount > 1) {
                                uiState.update {
                                    it.copy(
                                        capture = it.capture.copy(
                                            organicBurstProgress = progress.coerceIn(0.08f, 1f)
                                        )
                                    )
                                }
                            }
                        }
                    ).also {
                        uiState.update { it.copy(capture = it.capture.copy(organicBurstProgress = null)) }
                    }
                } else {
                    null
                }
                val dngBytes = organicResult?.dngBytes
                if (dngBytes != null) {
                    val dngPresetName = current.activePreset.name
                    viewModelScope.launch(ioDispatcher) {
                        com.aex.gekka.domain.util.runSuspendCatching {
                            mediaRepository.saveOrganicDngBytes(dngBytes, dngPresetName)
                        }.onFailure { timber.log.Timber.w(it, "Failed to save organic DNG") }
                    }
                }
                val rawJpeg = organicResult?.jpegBytes ?: cameraGateway.captureJpegBytes()
                if (triggerSelfieFlash) {
                    uiState.update { it.copy(capture = it.capture.copy(isSelfieScreenFlashActive = false)) }
                }
                if (rawJpeg == null) {
                    if (!host.pendingPauseStop) {
                        uiState.update {
                            it.copy(
                                overlay = it.overlay.copy(
                                    feedback = CameraFeedback.CaptureFailed,
                                    feedbackId = host.nextFeedbackId()
                                )
                            )
                        }
                    }
                } else {
                    val fullAspectSnapshot = host.activeFullAspectRatio
                    val shouldMirror = current.activeLens == LensType.FRONT && current.mirrorFrontCamera
                    val shouldSaveOriginal = current.keepOriginalPhoto
                    val enqueued = backgroundDevelopQueue.tryEnqueue {
                        developCapturedJpeg(
                            rawJpegBytes = rawJpeg,
                            preset = current.activePreset,
                            tweak = current.tweak,
                            frameConfig = frameSnapshot,
                            deviceMarketingName = deviceIdentity.marketingName,
                            aspectRatio = current.photoAspectRatio,
                            opticalFx = current.opticalFx,
                            dateStampText = dateStampText,
                            fullAspectOverride = fullAspectSnapshot,
                            mirrorHorizontal = shouldMirror,
                            saveOriginalCopy = shouldSaveOriginal
                        )
                    }
                    if (!enqueued) {
                        uiState.update {
                            it.copy(
                                overlay = it.overlay.copy(
                                    feedback = CameraFeedback.DevelopQueueFull,
                                    feedbackId = host.nextFeedbackId()
                                )
                            )
                        }
                    }
                }
            } finally {
                uiState.update {
                    it.copy(
                        capture = it.capture.copy(
                            isCapturing = false,
                            countdownSeconds = 0,
                            organicBurstProgress = null,
                            isSelfieScreenFlashActive = false
                        )
                    )
                }
            }
        }
    }

    private companion object {
        const val SELFIE_FLASH_PRE_CAPTURE_MS = 140L
        const val MIN_PHOTO_STORAGE_BYTES = 25L * 1024L * 1024L
    }
}
