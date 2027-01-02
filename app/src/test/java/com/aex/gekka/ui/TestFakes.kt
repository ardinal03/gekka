package com.aex.gekka.ui

import android.graphics.Bitmap
import com.aex.gekka.di.CameraAudioFeedback
import com.aex.gekka.di.ContentUriResolver
import com.aex.gekka.di.ElapsedClock
import com.aex.gekka.di.GalleryPreviewFacade
import com.aex.gekka.di.ThermalStateSource
import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CameraSessionState
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.OrganicCaptureResult
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.model.ProOverrides
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SceneMetrics
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.ThermalLevel
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingConfig
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.model.VideoTrimRequest
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.model.ExternalMediaMeta
import com.aex.gekka.domain.repository.PresetRepository
import com.aex.gekka.domain.repository.VideoRecorderGateway
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.InputStream

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

class FakePresetRepository(
    initialSettings: AppSettings = AppSettings(),
    initialPresets: List<CameraPreset> = BuiltInPresets.ALL
) : PresetRepository {
    private val _presets = MutableStateFlow(initialPresets)
    override val presets: StateFlow<List<CameraPreset>> = _presets.asStateFlow()

    private val _settings = MutableStateFlow(initialSettings)
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    var renameResult: Boolean = true
    var deleteResult: Boolean = true
    private var nextCustomSeq = 1

    override suspend fun toggleFavorite(presetId: String) {
        _presets.update { list ->
            list.map { p -> if (p.id == presetId) p.copy(isFavorite = !p.isFavorite) else p }
        }
    }

    override suspend fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe,
        lutAssetPath: String?
    ): CameraPreset = saveCustomPresetWithFx(
        name = name,
        taglineId = taglineId,
        grade = grade,
        hardware = hardware,
        defaultOpticalFx = OpticalFxState.OFF,
        lutAssetPath = lutAssetPath
    )

    override suspend fun saveCustomPresetWithFx(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe,
        defaultOpticalFx: OpticalFxState,
        lutAssetPath: String?
    ): CameraPreset {
        val created = CameraPreset(
            id = "custom_${nextCustomSeq++}",
            name = name.trim(),
            taglineId = taglineId,
            category = PresetCategory.CUSTOM,
            isBuiltIn = false,
            isFavorite = true,
            grade = grade,
            hardware = hardware,
            defaultOpticalFx = defaultOpticalFx.copy(dateStampEnabled = false),
            lutAssetPath = lutAssetPath
        )
        _presets.update { it + created }
        return created
    }

    override suspend fun renameCustomPreset(presetId: String, newName: String): Boolean {
        if (!renameResult) return false
        val target = _presets.value.firstOrNull { it.id == presetId && !it.isBuiltIn } ?: return false
        _presets.update { list ->
            list.map { if (it.id == target.id) it.copy(name = newName.trim()) else it }
        }
        return true
    }

    override suspend fun deleteCustomPreset(presetId: String): Boolean {
        if (!deleteResult) return false
        val existed = _presets.value.any { it.id == presetId && !it.isBuiltIn }
        if (!existed) return false
        _presets.update { list -> list.filterNot { it.id == presetId } }
        return true
    }

    override suspend fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset =
        saveCustomPreset(
            name = presetName ?: "Imported LUT",
            taglineId = "Custom LUT",
            grade = ColorGradeParams(),
            lutAssetPath = "luts/fake.cube"
        )

    override suspend fun loadLut(lutAssetPath: String): CubeLutData? = null

    override fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _settings.update(transform)
    }
}

class FakeCameraGateway(
    initialCapabilities: DeviceCameraCapabilities = DeviceCameraCapabilities(
        backCameraId = "0",
        frontCameraId = "1",
        availableBackLenses = persistentListOf(
            LensType.ULTRAWIDE,
            LensType.WIDE,
            LensType.TELE_3X,
            LensType.PERISCOPE_5X
        ),
        hasFrontCamera = true,
        minZoomRatio = 0.6f,
        maxZoomRatio = 10.0f
    )
) : CameraGateway {
    private val _capabilities = MutableStateFlow(initialCapabilities)
    override val capabilities: StateFlow<DeviceCameraCapabilities> = _capabilities.asStateFlow()

    val mutableSessionState = MutableStateFlow<CameraSessionState>(
        CameraSessionState.Active(LensType.WIDE, ExtensionMode.AUTO, 1.0f)
    )
    override val sessionState: StateFlow<CameraSessionState> = mutableSessionState.asStateFlow()

    val mutableSceneMetrics = MutableStateFlow(SceneMetrics())
    override val sceneMetrics: StateFlow<SceneMetrics> = mutableSceneMetrics.asStateFlow()

    var jpegToReturn: ByteArray? = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
    var organicResultToReturn: OrganicCaptureResult? = null
    var captureCalls: Int = 0
    var organicCaptureCalls: Int = 0
    var lastOrganicFrameCount: Int = 0
    var lastOrganicIncludeDng: Boolean = false
    var organicRawModeActive: Boolean = false
    var lastLens: LensType = LensType.WIDE
    var lastExtensionMode: ExtensionMode = ExtensionMode.AUTO
    var lastFlashMode: FlashMode = FlashMode.OFF
    var lastTargetVideoFps: Int? = null
    var targetVideoFpsChanges: Int = 0
    var canLockAeAfResult: Boolean = true
    var isAeAfLocked: Boolean = false
    var isAeLockSuspendedForEv: Boolean = false
    var releaseCalls: Int = 0
    private var tokenSeq: Long = 0L

    override fun probeCapabilities(deviceIdentity: DeviceIdentity): DeviceCameraCapabilities = _capabilities.value
    override fun setLens(lens: LensType) { lastLens = lens }
    override fun setZoomRatio(zoomRatio: Float) = Unit
    override fun setExtensionMode(mode: ExtensionMode) { lastExtensionMode = mode }
    override fun setExposureOffset(evSteps: Int) = Unit
    override fun setReduceEdgeSharpening(enabled: Boolean) = Unit
    override fun setFlashMode(mode: FlashMode) { lastFlashMode = mode }
    override fun setProOverrides(overrides: ProOverrides) = Unit
    override fun setDeviceRotationDegrees(degrees: Int) = Unit
    override fun setTargetVideoFps(fps: Int?) {
        if (lastTargetVideoFps != fps) {
            lastTargetVideoFps = fps
            targetVideoFpsChanges++
        }
    }
    override fun triggerTapToFocus(normalizedX: Float, normalizedY: Float) {
        isAeAfLocked = false
        isAeLockSuspendedForEv = false
    }
    override fun canLockAeAf(): Boolean = canLockAeAfResult
    override fun lockAeAf(normalizedX: Float, normalizedY: Float, viewportWidth: Int, viewportHeight: Int) {
        if (canLockAeAfResult) isAeAfLocked = true
    }
    override fun unlockAeAf() {
        isAeAfLocked = false
        isAeLockSuspendedForEv = false
    }
    override fun setAeLockSuspendedForEvDrag(suspended: Boolean) {
        isAeLockSuspendedForEv = suspended
    }
    override fun setOrganicRawEnabled(enabled: Boolean) {
        organicRawModeActive = enabled
    }
    override suspend fun captureOrganicPhoto(
        frameCount: Int,
        includeDng: Boolean,
        onBurstProgress: (Float) -> Unit
    ): OrganicCaptureResult? {
        organicCaptureCalls++
        lastOrganicFrameCount = frameCount
        lastOrganicIncludeDng = includeDng
        onBurstProgress(1f)
        return organicResultToReturn
    }
    override suspend fun captureJpegBytes(): ByteArray? {
        captureCalls++
        return jpegToReturn
    }
    override fun acquireSessionToken(): Long = ++tokenSeq
    override fun releaseSession(token: Long) {
        if (token == tokenSeq) release()
    }
    override fun release() { releaseCalls++ }
}

class FakeVideoRecorderGateway : VideoRecorderGateway {
    val mutableRecordingState = MutableStateFlow<VideoRecordingState>(VideoRecordingState.Idle)
    override val recordingState: StateFlow<VideoRecordingState> = mutableRecordingState.asStateFlow()

    override fun supportedVideoQualities(): List<VideoQualityOption> = VideoQualityOption.entries

    var startResult: Boolean = true
    var stopSucceeded: Boolean = true
    var pauseResult: Boolean = true
    var resumeResult: Boolean = true
    var activeUri: MediaUri? = null
    var lastWithAudio: Boolean? = null
    var startCalls: Int = 0
    var pauseCalls: Int = 0
    var resumeCalls: Int = 0
    var stopCalls: Int = 0

    override fun startRecording(outputUri: MediaUri, config: VideoRecordingConfig): Boolean {
        startCalls++
        lastWithAudio = config.withAudio
        if (!startResult) return false
        activeUri = outputUri
        mutableRecordingState.value = VideoRecordingState.Recording(outputUri, isPaused = false)
        return true
    }

    override fun pauseRecording(): Boolean {
        pauseCalls++
        val uri = activeUri ?: return false
        if (!pauseResult) return false
        mutableRecordingState.value = VideoRecordingState.Recording(uri, isPaused = true)
        return true
    }

    override fun resumeRecording(): Boolean {
        resumeCalls++
        val uri = activeUri ?: return false
        if (!resumeResult) return false
        mutableRecordingState.value = VideoRecordingState.Recording(uri, isPaused = false)
        return true
    }

    override fun stopRecording(): Pair<MediaUri?, Boolean> {
        stopCalls++
        val uri = activeUri
        activeUri = null
        mutableRecordingState.value = VideoRecordingState.Idle
        return uri to stopSucceeded
    }

    override fun release() = Unit
}

@Suppress("unused", "SameReturnValue")
class FakeMediaRepository(
    var galleryPhotos: MutableList<GalleryPhotoItem> = mutableListOf()
) : MediaRepository {
    var enoughStorage: Boolean = true
    var deleteResult: Boolean = true
    var deleteCalls: Int = 0
    var lastSavedFullAspectOverride: Float? = null
    var lastMirrorHorizontal: Boolean? = null
    var lastSaveOriginalCopy: Boolean? = null
    var nextSavedPhotoUri: MediaUri? = MediaUri("content://media/external/images/media/9001")
    var nextExportUri: MediaUri? = MediaUri("content://media/external/images/media/9002")
    var nextVideoUri: MediaUri? = MediaUri("content://media/external/video/media/9100")
    var nextVideoSnapshotUri: MediaUri? = MediaUri("content://media/external/images/media/9200")
    var nextExtractedFrameUri: MediaUri? = MediaUri("content://media/external/images/media/9300")
    var nextTrimmedVideoUri: MediaUri? = MediaUri("content://media/external/video/media/9400")
    var lastExtractedFramePosMs: Long? = null
    var lastTrimRequest: VideoTrimRequest? = null
    val committedVideos = mutableListOf<MediaUri>()
    val discardedVideos = mutableListOf<MediaUri>()

    override suspend fun listRecentPhotos(limit: Int): List<GalleryPhotoItem> =
        galleryPhotos.take(limit)

    override suspend fun deleteAppPhoto(uri: MediaUri): Boolean {
        deleteCalls++
        if (!deleteResult) return false
        galleryPhotos.removeAll { it.uri == uri }
        return true
    }

    override suspend fun saveCapturedJpeg(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio,
        dateStampText: String?
    ): MediaUri? = nextSavedPhotoUri

    override suspend fun saveCapturedJpegWithAspect(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio,
        fullAspectOverride: Float?,
        dateStampText: String?,
        mirrorHorizontal: Boolean,
        saveOriginalCopy: Boolean
    ): MediaUri? {
        lastSavedFullAspectOverride = fullAspectOverride
        lastMirrorHorizontal = mirrorHorizontal
        lastSaveOriginalCopy = saveOriginalCopy
        return nextSavedPhotoUri
    }

    override fun hasEnoughStorageBytes(minBytes: Long): Boolean = enoughStorage

    var onSaveOrganicDng: suspend (ByteArray, String) -> MediaUri? = { _, _ -> null }

    override suspend fun saveOrganicDngBytes(dngBytes: ByteArray, presetName: String): MediaUri? =
        onSaveOrganicDng(dngBytes, presetName)

    override suspend fun exportGradedPhoto(
        sourceUri: MediaUri,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        dateStampText: String?,
        cropTransform: PhotoCropTransform
    ): MediaUri? = nextExportUri

    override suspend fun saveVideoSnapshotJpeg(
        jpegBytes: ByteArray,
        presetName: String
    ): MediaUri? = if (jpegBytes.isNotEmpty()) nextVideoSnapshotUri else null

    override suspend fun extractVideoFrameToGallery(
        videoUri: MediaUri,
        positionMs: Long
    ): MediaUri? {
        lastExtractedFramePosMs = positionMs
        val saved = nextExtractedFrameUri ?: return null
        galleryPhotos.add(
            0,
            GalleryPhotoItem(
                id = 9300L,
                uri = saved,
                displayName = "GEKKA_frame.jpg",
                dateTakenMs = System.currentTimeMillis(),
                width = 1080,
                height = 1920
            )
        )
        return saved
    }

    override suspend fun trimVideoToGallery(
        request: VideoTrimRequest,
        onProgress: (Float) -> Unit
    ): MediaUri? {
        lastTrimRequest = request
        onProgress(0.5f)
        val saved = nextTrimmedVideoUri ?: return null
        onProgress(1f)
        galleryPhotos.add(
            0,
            GalleryPhotoItem(
                id = 9400L,
                uri = saved,
                displayName = "GEKKA_VID_trim.mp4",
                dateTakenMs = System.currentTimeMillis(),
                width = 1080,
                height = 1920,
                isVideo = true,
                durationMs = (request.endMs - request.startMs).coerceAtLeast(1_000L)
            )
        )
        return saved
    }

    override fun createPendingVideoUri(presetSlug: String): MediaUri? = nextVideoUri
    override fun commitPendingVideo(uri: MediaUri): Boolean {
        committedVideos += uri
        return true
    }
    override fun discardPendingVideo(uri: MediaUri) { discardedVideos += uri }
}

class FakeCameraAudioFeedback(var mandatory: Boolean = false) : CameraAudioFeedback {
    var shutterSoundCalls: Int = 0
    var videoStartSoundCalls: Int = 0
    var videoStopSoundCalls: Int = 0
    var releaseCalls: Int = 0

    override fun playShutterClick() { shutterSoundCalls++ }
    override fun playVideoStart() { videoStartSoundCalls++ }
    override fun playVideoStop() { videoStopSoundCalls++ }
    override fun isMandatoryByRegion(): Boolean = mandatory
    override fun release() { releaseCalls++ }
}

class FakeThermalStateSource(initial: ThermalLevel = ThermalLevel.NORMAL) : ThermalStateSource {
    val mutableThermalLevel = MutableStateFlow(initial)
    override val thermalLevel: StateFlow<ThermalLevel> = mutableThermalLevel.asStateFlow()
    var startCalls: Int = 0
    var stopCalls: Int = 0

    override fun start() { startCalls++ }
    override fun stop() { stopCalls++ }
}

class FakeContentUriResolver(
    var openStream: (String) -> InputStream? = { null },
    var displayName: (String) -> String? = { null },
    var fileSizeBytes: (String) -> Long? = { null },
    var externalMediaInfo: (String) -> ExternalMediaMeta? = { null }
) : ContentUriResolver {
    override fun openInputStream(uriString: String): InputStream? = openStream(uriString)
    override fun resolveDisplayName(uriString: String): String? = displayName(uriString)
    override fun resolveFileSizeBytes(uriString: String): Long? = fileSizeBytes(uriString)
    override fun resolveExternalMediaInfo(uriString: String): ExternalMediaMeta? = externalMediaInfo(uriString)
}

@Suppress("unused", "SameReturnValue")
class FakeGalleryPreviewFacade(
    var lutLoader: (String) -> CubeLutData? = { null },
    var originalPreviewLoader: suspend (MediaUri) -> Bitmap? = { null },
    var thumbnailLoader: suspend (MediaUri) -> Bitmap? = { null }
) : GalleryPreviewFacade {
    override suspend fun loadLut(path: String): CubeLutData? = lutLoader(path)
    override suspend fun loadOriginalPreview(uri: MediaUri): Bitmap? = originalPreviewLoader(uri)
    override suspend fun loadThumbnail(uri: MediaUri): Bitmap? = thumbnailLoader(uri)
    override suspend fun loadPhotoDateTakenMs(uri: MediaUri): Long? = null
    override suspend fun renderPreview(
        original: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String,
        dateStampText: String?,
        cropTransform: PhotoCropTransform
    ): Bitmap? = null

    override suspend fun renderCameraPresetThumbnails(
        rawSnapshot: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap> = emptyMap()

    override suspend fun renderEditorPresetThumbnails(
        fullBitmap: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap> = emptyMap()

    override suspend fun loadVideoTimelineStrip(uri: MediaUri, durationMs: Long): List<Bitmap> = emptyList()
}

class FakeElapsedClock(var nowMs: Long = 10_000L) : ElapsedClock {
    override fun elapsedRealtimeMs(): Long = nowMs
}
