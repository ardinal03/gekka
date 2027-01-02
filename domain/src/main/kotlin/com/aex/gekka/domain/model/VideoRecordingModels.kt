package com.aex.gekka.domain.model

import com.aex.gekka.domain.preset.CubeLutData

data class VideoRecordingConfig(
    val width: Int,
    val height: Int,
    val fps: Int,
    val withAudio: Boolean,
    val rotationDegrees: Int = 0
) {
    init {
        require(width > 0) { "VideoRecordingConfig width must be > 0, was $width" }
        require(height > 0) { "VideoRecordingConfig height must be > 0, was $height" }
        require(fps > 0) { "VideoRecordingConfig fps must be > 0, was $fps" }
    }
}

data class VideoTrimRequest(
    val sourceUri: MediaUri,
    val startMs: Long,
    val endMs: Long,
    val totalDurationMs: Long,
    val keepAudio: Boolean = true,
    val grade: ResolvedShaderGrade? = null,
    val lutData: CubeLutData? = null
) {
    init {
        require(startMs >= 0L) { "VideoTrimRequest startMs must be >= 0, was $startMs" }
        require(endMs >= 0L) { "VideoTrimRequest endMs must be >= 0, was $endMs" }
        require(totalDurationMs >= 0L) { "VideoTrimRequest totalDurationMs must be >= 0, was $totalDurationMs" }
    }
}

sealed interface VideoRecordingState {
    data object Idle : VideoRecordingState
    data class Recording(
        val outputUri: MediaUri,
        val elapsedSeconds: Int = 0,
        val isPaused: Boolean = false,
        val hasAudioTrack: Boolean = true
    ) : VideoRecordingState
    data class Interrupted(val reason: String) : VideoRecordingState
    data class Error(val reason: String) : VideoRecordingState
}
