package com.aex.noctis.domain.usecase

import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.VideoQualityOption
import com.aex.noctis.domain.model.VideoRecordingConfig
import com.aex.noctis.domain.repository.MediaRepository
import com.aex.noctis.domain.repository.VideoRecorderGateway

class StartVideoRecordingUseCase(
    private val mediaRepository: MediaRepository,
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(
        presetName: String,
        quality: VideoQualityOption,
        preferredPresetFps: Int?,
        withAudio: Boolean
    ): MediaUri? {
        val pendingUri = mediaRepository.createPendingVideoUri(presetName) ?: return null
        val targetFps = preferredPresetFps ?: quality.fps
        val config = VideoRecordingConfig(
            width = quality.width,
            height = quality.height,
            fps = targetFps,
            withAudio = withAudio
        )
        val started = videoRecorder.startRecording(pendingUri, config)
        if (!started) {
            mediaRepository.discardPendingVideo(pendingUri)
            return null
        }
        return pendingUri
    }
}

class StopVideoRecordingUseCase(
    private val mediaRepository: MediaRepository,
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(): MediaUri? {
        val recordedUri = videoRecorder.stopRecording() ?: return null
        mediaRepository.commitPendingVideo(recordedUri)
        return recordedUri
    }
}
