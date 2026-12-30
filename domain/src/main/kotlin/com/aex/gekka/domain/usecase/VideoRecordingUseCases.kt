package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.VideoRecorderGateway

class StartVideoRecordingUseCase(
    private val mediaRepository: MediaRepository,
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(
        presetName: String,
        quality: VideoQualityOption,
        preferredPresetFps: Int?,
        withAudio: Boolean,
        rotationDegrees: Int = 0
    ): MediaUri? {
        val pendingUri = mediaRepository.createPendingVideoUri(presetName) ?: return null
        val targetFps = preferredPresetFps?.takeIf { it > 0 } ?: quality.fps
        val normalizedRotation = (((rotationDegrees % 360) + 360) % 360)
            .let { (((it + 45) / 90) * 90) % 360 }
        val config = VideoRecordingConfig(
            width = quality.width,
            height = quality.height,
            fps = targetFps,
            withAudio = withAudio,
            rotationDegrees = normalizedRotation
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

class PauseVideoRecordingUseCase(
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(): Boolean = try {
        videoRecorder.pauseRecording()
    } catch (_: Throwable) {
        false
    }
}

class ResumeVideoRecordingUseCase(
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(): Boolean = try {
        videoRecorder.resumeRecording()
    } catch (_: Throwable) {
        false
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
            if (mediaRepository.commitPendingVideo(uri)) uri else null
        } else {
            mediaRepository.discardPendingVideo(uri)
            null
        }
    }
}

class SaveVideoSnapshotUseCase(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(jpegBytes: ByteArray, presetName: String): MediaUri? {
        if (jpegBytes.isEmpty()) return null
        return mediaRepository.saveVideoSnapshotJpeg(jpegBytes, presetName)
    }
}

class ExtractVideoFrameUseCase(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(videoUri: MediaUri, positionMs: Long): MediaUri? {
        return mediaRepository.extractVideoFrameToGallery(
            videoUri = videoUri,
            positionMs = positionMs.coerceAtLeast(0L)
        )
    }
}
