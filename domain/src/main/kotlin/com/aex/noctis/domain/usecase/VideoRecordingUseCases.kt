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
        val targetFps = preferredPresetFps?.takeIf { it > 0 } ?: quality.fps
        val config = VideoRecordingConfig(
            width = quality.width,
            height = quality.height,
            fps = targetFps,
            withAudio = withAudio
        )
        val started = try {
            videoRecorder.startRecording(pendingUri, config)
        } catch (_: Throwable) {
            false
        }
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
        val (uri, succeeded) = videoRecorder.stopRecording()
        if (uri == null) return null
        return if (succeeded) {
            mediaRepository.commitPendingVideo(uri)
            uri
        } else {
            mediaRepository.discardPendingVideo(uri)
            null
        }
    }
}
