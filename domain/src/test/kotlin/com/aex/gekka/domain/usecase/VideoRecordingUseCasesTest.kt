package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.VideoRecorderGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoRecordingUseCasesTest {

    private class FakeMediaRepo(private val shouldCommitSucceed: Boolean = true) : MediaRepository {
        var committedUri: MediaUri? = null
        var discardedUri: MediaUri? = null
        var lastSnapshotPreset: String? = null
        var lastFramePositionMs: Long? = null

        override suspend fun listRecentPhotos(limit: Int): List<GalleryPhotoItem> = emptyList()
        override suspend fun saveCapturedJpeg(
            jpegBytes: ByteArray,
            grade: ResolvedShaderGrade,
            lutData: CubeLutData?,
            presetName: String,
            frameConfig: SignatureFrameConfig,
            deviceMarketingName: String,
            aspectRatio: PhotoAspectRatio,
            dateStampText: String?
        ): MediaUri? = null

        override suspend fun exportGradedPhoto(
            sourceUri: MediaUri,
            grade: ResolvedShaderGrade,
            lutData: CubeLutData?,
            presetName: String,
            frameConfig: SignatureFrameConfig,
            deviceMarketingName: String,
            dateStampText: String?,
            cropTransform: PhotoCropTransform
        ): MediaUri? = null

        override suspend fun saveVideoSnapshotJpeg(jpegBytes: ByteArray, presetName: String): MediaUri {
            lastSnapshotPreset = presetName
            return MediaUri("content://media/external/images/media/77")
        }

        override suspend fun extractVideoFrameToGallery(videoUri: MediaUri, positionMs: Long): MediaUri {
            lastFramePositionMs = positionMs
            return MediaUri("content://media/external/images/media/88")
        }

        override fun createPendingVideoUri(presetSlug: String): MediaUri =
            MediaUri("content://media/external/video/media/42")

        override fun commitPendingVideo(uri: MediaUri): Boolean {
            if (!shouldCommitSucceed) {
                discardedUri = uri
                return false
            }
            committedUri = uri
            return true
        }

        override fun discardPendingVideo(uri: MediaUri) {
            discardedUri = uri
        }
    }

    private class FakeVideoRecorder(
        private val shouldStart: Boolean,
        private val shouldStopCleanly: Boolean = true
    ) : VideoRecorderGateway {
        private val _state = MutableStateFlow<VideoRecordingState>(VideoRecordingState.Idle)
        override val recordingState: StateFlow<VideoRecordingState> = _state
        var lastConfig: VideoRecordingConfig? = null
        private var currentUri: MediaUri? = null

        override fun startRecording(outputUri: MediaUri, config: VideoRecordingConfig): Boolean {
            lastConfig = config
            if (!shouldStart) return false
            currentUri = outputUri
            _state.value = VideoRecordingState.Recording(outputUri)
            return true
        }

        override fun pauseRecording(): Boolean {
            val uri = currentUri ?: return false
            _state.value = VideoRecordingState.Recording(uri, isPaused = true)
            return true
        }

        override fun resumeRecording(): Boolean {
            val uri = currentUri ?: return false
            _state.value = VideoRecordingState.Recording(uri, isPaused = false)
            return true
        }

        override fun stopRecording(): Pair<MediaUri?, Boolean> {
            val uri = currentUri
            currentUri = null
            _state.value = VideoRecordingState.Idle
            return uri to (uri != null && shouldStopCleanly)
        }

        override fun release() = Unit
    }

    @Test
    fun `starts recording with preset fps override and commits pending video on stop`() {
        val mediaRepo = FakeMediaRepo()
        val recorder = FakeVideoRecorder(shouldStart = true)
        val startUseCase = StartVideoRecordingUseCase(mediaRepo, recorder)
        val stopUseCase = StopVideoRecordingUseCase(mediaRepo, recorder)

        val started = startUseCase(
            presetName = "Cinema Teal",
            quality = VideoQualityOption.UHD_4K_60,
            preferredPresetFps = 30,
            withAudio = true
        )
        assertEquals(MediaUri("content://media/external/video/media/42"), started)
        assertEquals(30, recorder.lastConfig?.fps)
        assertTrue(recorder.lastConfig?.withAudio == true)

        val stopped = stopUseCase()
        assertEquals(started, stopped)
        assertEquals(started, mediaRepo.committedUri)
        assertNull(mediaRepo.discardedUri)
    }

    @Test
    fun `discards pending MediaStore entry when recorder fails to start`() {
        val mediaRepo = FakeMediaRepo()
        val recorder = FakeVideoRecorder(shouldStart = false)
        val startUseCase = StartVideoRecordingUseCase(mediaRepo, recorder)

        val result = startUseCase(
            presetName = "Kyoto Night",
            quality = VideoQualityOption.UHD_4K_30,
            preferredPresetFps = null,
            withAudio = false
        )
        assertNull(result)
        assertEquals(MediaUri("content://media/external/video/media/42"), mediaRepo.discardedUri)
        assertNull(mediaRepo.committedUri)
    }

    @Test
    fun `discards pending MediaStore entry when recorder stop fails or is ultra-short`() {
        val mediaRepo = FakeMediaRepo()
        val recorder = FakeVideoRecorder(shouldStart = true, shouldStopCleanly = false)
        val startUseCase = StartVideoRecordingUseCase(mediaRepo, recorder)
        val stopUseCase = StopVideoRecordingUseCase(mediaRepo, recorder)

        val started = startUseCase(
            presetName = "Leica Natural",
            quality = VideoQualityOption.FHD_1080_30,
            preferredPresetFps = null,
            withAudio = false
        )
        assertEquals(MediaUri("content://media/external/video/media/42"), started)

        val stopped = stopUseCase()
        assertNull(stopped)
        assertEquals(started, mediaRepo.discardedUri)
        assertNull(mediaRepo.committedUri)
    }

    @Test
    fun `normalizes landscape and negative rotation degrees into right-angle hints`() {
        val mediaRepo = FakeMediaRepo()
        val recorder = FakeVideoRecorder(shouldStart = true)
        val startUseCase = StartVideoRecordingUseCase(mediaRepo, recorder)

        startUseCase(
            presetName = "Cinema Teal",
            quality = VideoQualityOption.UHD_4K_30,
            preferredPresetFps = null,
            withAudio = true,
            rotationDegrees = -90
        )
        assertEquals(270, recorder.lastConfig?.rotationDegrees)

        recorder.stopRecording()
        startUseCase(
            presetName = "Cinema Teal",
            quality = VideoQualityOption.UHD_4K_30,
            preferredPresetFps = null,
            withAudio = true,
            rotationDegrees = 450
        )
        assertEquals(90, recorder.lastConfig?.rotationDegrees)
    }

    @Test
    fun `returns null when MediaStore commitPendingVideo fails`() {
        val mediaRepo = FakeMediaRepo(shouldCommitSucceed = false)
        val recorder = FakeVideoRecorder(shouldStart = true, shouldStopCleanly = true)
        val startUseCase = StartVideoRecordingUseCase(mediaRepo, recorder)
        val stopUseCase = StopVideoRecordingUseCase(mediaRepo, recorder)

        val started = startUseCase(
            presetName = "Gold 200",
            quality = VideoQualityOption.FHD_1080_30,
            preferredPresetFps = null,
            withAudio = false
        )
        assertEquals(MediaUri("content://media/external/video/media/42"), started)

        val stopped = stopUseCase()
        assertNull(stopped)
        assertNull(mediaRepo.committedUri)
        assertEquals(started, mediaRepo.discardedUri)
    }

    @Test
    fun `pause and resume video recording updates state cleanly`() {
        val mediaRepo = FakeMediaRepo()
        val recorder = FakeVideoRecorder(shouldStart = true)
        val startUseCase = StartVideoRecordingUseCase(mediaRepo, recorder)
        val pauseUseCase = PauseVideoRecordingUseCase(recorder)
        val resumeUseCase = ResumeVideoRecordingUseCase(recorder)

        assertFalse(pauseUseCase())
        startUseCase("Gold 200", VideoQualityOption.UHD_4K_30, null, withAudio = true)
        assertTrue(pauseUseCase())
        assertTrue((recorder.recordingState.value as VideoRecordingState.Recording).isPaused)
        assertTrue(resumeUseCase())
        assertFalse((recorder.recordingState.value as VideoRecordingState.Recording).isPaused)
    }

    @Test
    fun `video snapshot and gallery video frame grab validate inputs and return saved uri`() = runBlocking {
        val mediaRepo = FakeMediaRepo()
        val saveSnapshot = SaveVideoSnapshotUseCase(mediaRepo)
        val extractFrame = ExtractVideoFrameUseCase(mediaRepo)

        assertNull(saveSnapshot(ByteArray(0), "Cine 800T"))
        val snapUri = saveSnapshot(byteArrayOf(1, 2, 3), "Cine 800T")
        assertEquals(MediaUri("content://media/external/images/media/77"), snapUri)
        assertEquals("Cine 800T", mediaRepo.lastSnapshotPreset)

        val frameUri = extractFrame(MediaUri("content://media/external/video/media/42"), -500L)
        assertEquals(MediaUri("content://media/external/images/media/88"), frameUri)
        assertEquals(0L, mediaRepo.lastFramePositionMs)
    }
}
