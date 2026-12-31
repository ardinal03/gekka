package com.aex.gekka.domain.model

data class VideoRecordingConfig(
    val width: Int,
    val height: Int,
    val fps: Int,
    val withAudio: Boolean,
    val rotationDegrees: Int = 0
)

data class VideoTrimRequest(
    val sourceUri: MediaUri,
    val startMs: Long,
    val endMs: Long,
    val totalDurationMs: Long,
    val keepAudio: Boolean = true
)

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
