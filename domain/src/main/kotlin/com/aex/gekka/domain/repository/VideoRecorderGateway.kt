package com.aex.gekka.domain.repository

import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import com.aex.gekka.domain.model.VideoRecordingState
import kotlinx.coroutines.flow.StateFlow

/**
 * Pure domain port abstracting GPU live-LUT video recording.
 * Implemented by `:engine` (`LiveLutVideoRecorder`).
 */
interface VideoRecorderGateway {
    val recordingState: StateFlow<VideoRecordingState>

    /** Returns hardware-supported video quality options in display order (always non-empty). */
    fun supportedVideoQualities(): List<VideoQualityOption> = VideoQualityOption.entries

    fun startRecording(outputUri: MediaUri, config: VideoRecordingConfig): Boolean
    fun pauseRecording(): Boolean = false
    fun resumeRecording(): Boolean = false

    /**
     * Stops recording and returns a pair of (outputUri, succeeded).
     * When `succeeded == false`, caller must discard the pending MediaStore entry to avoid ghost empty MP4s.
     */
    fun stopRecording(): Pair<MediaUri?, Boolean>
    fun release()
}
