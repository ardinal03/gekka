package com.aex.noctis.domain.repository

import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.VideoRecordingConfig
import com.aex.noctis.domain.model.VideoRecordingState
import kotlinx.coroutines.flow.StateFlow

/**
 * Pure domain port abstracting GPU live-LUT video recording.
 * Implemented by `:engine` (`LiveLutVideoRecorder`).
 */
interface VideoRecorderGateway {
    val recordingState: StateFlow<VideoRecordingState>

    fun startRecording(outputUri: MediaUri, config: VideoRecordingConfig): Boolean
    /**
     * Stops recording and returns a pair of (outputUri, succeeded).
     * When `succeeded == false`, caller must discard the pending MediaStore entry to avoid ghost empty MP4s.
     */
    fun stopRecording(): Pair<MediaUri?, Boolean>
    fun release()
}
