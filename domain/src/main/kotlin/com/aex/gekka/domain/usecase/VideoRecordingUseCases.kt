package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import com.aex.gekka.domain.model.VideoTrimRequest
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.VideoRecorderGateway
import com.aex.gekka.domain.util.rethrowIfCancellation
import javax.inject.Inject

class StartVideoRecordingUseCase @Inject constructor(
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
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            false
        }
        if (!started) {
            safeDiscardPendingVideo(mediaRepository, pendingUri)
            return null
        }
        return pendingUri
    }
}

class PauseVideoRecordingUseCase @Inject constructor(
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(): Boolean = try {
        videoRecorder.pauseRecording()
    } catch (e: Exception) {
        e.rethrowIfCancellation()
        false
    }
}

class ResumeVideoRecordingUseCase @Inject constructor(
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(): Boolean = try {
        videoRecorder.resumeRecording()
    } catch (e: Exception) {
        e.rethrowIfCancellation()
        false
    }
}

class StopVideoRecordingUseCase @Inject constructor(
    private val mediaRepository: MediaRepository,
    private val videoRecorder: VideoRecorderGateway
) {
    operator fun invoke(): MediaUri? {
        val stopResult = try {
            videoRecorder.stopRecording()
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            return null
        }
        val uri = stopResult.first
        val succeeded = stopResult.second
        if (uri == null) return null
        if (!succeeded) {
            safeDiscardPendingVideo(mediaRepository, uri)
            return null
        }
        val committed = try {
            mediaRepository.commitPendingVideo(uri)
        } catch (e: Exception) {
            e.rethrowIfCancellation()
            false
        }
        if (!committed) {
            safeDiscardPendingVideo(mediaRepository, uri)
            return null
        }
        return uri
    }
}

private fun safeDiscardPendingVideo(mediaRepository: MediaRepository, uri: MediaUri) {
    try {
        mediaRepository.discardPendingVideo(uri)
    } catch (e: Exception) {
        e.rethrowIfCancellation()
    }
}

class SaveVideoSnapshotUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(jpegBytes: ByteArray, presetName: String): MediaUri? {
        if (jpegBytes.isEmpty()) return null
        return mediaRepository.saveVideoSnapshotJpeg(jpegBytes, presetName)
    }
}

class ExtractVideoFrameUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(videoUri: MediaUri, positionMs: Long): MediaUri? {
        return mediaRepository.extractVideoFrameToGallery(
            videoUri = videoUri,
            positionMs = positionMs.coerceAtLeast(0L)
        )
    }
}

class TrimVideoUseCase @Inject constructor(
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(
        request: VideoTrimRequest,
        onProgress: (Float) -> Unit = {}
    ): MediaUri? {
        val safeTotal = request.totalDurationMs.coerceAtLeast(0L)
        val safeStart = request.startMs.coerceAtLeast(0L)
        val safeEnd = if (safeTotal > 0L) request.endMs.coerceAtMost(safeTotal) else request.endMs
        val minSpan = if (safeTotal in 1L until MIN_TRIM_SPAN_MS) safeTotal else MIN_TRIM_SPAN_MS
        if (safeEnd <= safeStart || (safeEnd - safeStart) < minSpan) return null
        return mediaRepository.trimVideoToGallery(
            request = request.copy(startMs = safeStart, endMs = safeEnd, totalDurationMs = safeTotal),
            onProgress = onProgress
        )
    }

    companion object {
        const val MIN_TRIM_SPAN_MS = 1_000L
    }
}
