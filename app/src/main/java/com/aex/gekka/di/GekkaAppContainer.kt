package com.aex.gekka.di

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.hardware.camera2.CameraManager
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.res.ResourcesCompat
import androidx.core.net.toUri
import com.aex.gekka.R
import com.aex.gekka.data.local.LocalPresetRepository
import com.aex.gekka.data.local.GekkaSettingsDataStore
import com.aex.gekka.data.media.AndroidMediaRepository
import com.aex.gekka.data.media.DateStampRenderer
import com.aex.gekka.data.media.GalleryPhotoReader
import com.aex.gekka.data.media.GalleryPreviewLoader
import com.aex.gekka.data.media.MediaStoreSaver
import com.aex.gekka.data.media.PresetThumbnailRenderer
import com.aex.gekka.data.media.SignatureFrameRenderer
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import com.aex.gekka.domain.repository.VideoRecorderGateway
import com.aex.gekka.domain.usecase.ApplyPresetToCameraUseCase
import com.aex.gekka.domain.usecase.BatchExportPhotosUseCase
import com.aex.gekka.domain.usecase.CaptureGradedPhotoUseCase
import com.aex.gekka.domain.usecase.DeleteCustomPresetUseCase
import com.aex.gekka.domain.usecase.DeleteGalleryPhotoUseCase
import com.aex.gekka.domain.usecase.DevelopCapturedJpegUseCase
import com.aex.gekka.domain.usecase.EvaluateSmartHintUseCase
import com.aex.gekka.domain.usecase.ExportCollageUseCase
import com.aex.gekka.domain.usecase.ExportGradedPhotoUseCase
import com.aex.gekka.domain.usecase.GetDeviceIdentityUseCase
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.RenameCustomPresetUseCase
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.usecase.SaveCustomPresetUseCase
import com.aex.gekka.domain.usecase.StartVideoRecordingUseCase
import com.aex.gekka.domain.usecase.StopVideoRecordingUseCase
import com.aex.gekka.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.engine.camera.CameraEngine
import com.aex.gekka.engine.camera.GekkaShutterSound
import com.aex.gekka.engine.camera.ThermalMonitor
import com.aex.gekka.engine.shader.GekkaViewfinderSurface
import com.aex.gekka.engine.shader.OffscreenBitmapProcessor
import com.aex.gekka.engine.video.LiveLutVideoRecorder
import com.aex.gekka.ui.batch.BatchEditViewModel
import com.aex.gekka.ui.camera.CameraViewModel
import com.aex.gekka.ui.collage.CollageViewModel
import com.aex.gekka.ui.editor.GalleryEditorViewModel
import com.aex.gekka.ui.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Manual DI Composition Root — the ONLY class allowed to instantiate concrete `:data` and `:engine`
 * implementations and bind them to `:domain` contracts. UI screens & ViewModels receive Use Cases only.
 */
class GekkaAppContainer(private val appContext: Context) {

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
    private val backgroundDevelopQueue by lazy { BackgroundDevelopQueue(scope = appScope) }
    private val thermalMonitor by lazy { ThermalMonitor(appContext) }
    private val shutterSound by lazy { GekkaShutterSound(appContext) }
    private val offscreenBitmapProcessor = OffscreenBitmapProcessor()
    private val galleryPhotoReader by lazy { GalleryPhotoReader(appContext.contentResolver) }
    private val settingsDataStore by lazy { GekkaSettingsDataStore.create(appContext) }
    private val surfaceLock = Any()
    private var activeViewfinder: GekkaViewfinderSurface? = null
    private var activeSurfaceTexture: android.graphics.SurfaceTexture? = null

    private val cameraEngineImpl by lazy {
        val manager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        CameraEngine(manager)
    }

    private val videoRecorderImpl by lazy {
        LiveLutVideoRecorder(appContext)
    }

    val cameraGateway: CameraGateway get() = cameraEngineImpl
    val videoRecorderGateway: VideoRecorderGateway get() = videoRecorderImpl

    val presetRepository: PresetRepository by lazy {
        LocalPresetRepository(
            rootDir = File(appContext.filesDir, Storage.PRESET_STORE_DIR),
            settingsDataStore = settingsDataStore,
            bundledLutOpener = { assetPath ->
                runCatching { appContext.assets.open(assetPath) }.getOrNull()
            }
        )
    }

    val mediaRepository: MediaRepository by lazy {
        AndroidMediaRepository(
            saver = MediaStoreSaver(appContext.contentResolver),
            reader = galleryPhotoReader,
            bitmapGrader = offscreenBitmapProcessor::render
        )
    }

    private val galleryPreviewLoader by lazy {
        GalleryPreviewLoader(
            reader = galleryPhotoReader,
            bitmapGrader = offscreenBitmapProcessor::render
        )
    }

    private val presetThumbnailRenderer by lazy {
        PresetThumbnailRenderer(
            bitmapGrader = offscreenBitmapProcessor::render,
            presetRepository = presetRepository
        )
    }

    init {
        appScope.launch {
            mediaRepository.cleanupStalePendingMedia()
            SignatureFrameRenderer.customBoldTypeface = runCatching {
                ResourcesCompat.getFont(appContext, R.font.plus_jakarta_sans_bold)
            }.getOrNull()
            SignatureFrameRenderer.customRegularTypeface = runCatching {
                ResourcesCompat.getFont(appContext, R.font.plus_jakarta_sans_regular)
            }.getOrNull()
            DateStampRenderer.customDateTypeface = runCatching {
                ResourcesCompat.getFont(appContext, R.font.jetbrains_mono_semibold)
            }.getOrNull()
        }
    }

    // Domain Use Cases
    val getDeviceIdentity = GetDeviceIdentityUseCase()
    val observePresets by lazy { ObservePresetsUseCase(presetRepository) }
    val observeAppSettings by lazy { ObserveAppSettingsUseCase(presetRepository) }
    val updateAppSettings by lazy { UpdateAppSettingsUseCase(presetRepository) }
    val toggleFavoritePreset by lazy { ToggleFavoritePresetUseCase(presetRepository) }
    val saveCustomPreset by lazy { SaveCustomPresetUseCase(presetRepository) }
    val renameCustomPreset by lazy { RenameCustomPresetUseCase(presetRepository) }
    val deleteCustomPreset by lazy { DeleteCustomPresetUseCase(presetRepository) }
    val importCubeLut by lazy { ImportCubeLutUseCase(presetRepository) }
    val resolveShaderGrade = ResolveShaderGradeUseCase()
    val evaluateSmartHint by lazy { EvaluateSmartHintUseCase() }
    val listGalleryPhotos by lazy { ListGalleryPhotosUseCase(mediaRepository) }
    val deleteGalleryPhoto by lazy { DeleteGalleryPhotoUseCase(mediaRepository) }
    val exportGradedPhoto by lazy { ExportGradedPhotoUseCase(presetRepository, mediaRepository) }
    val exportCollage by lazy { ExportCollageUseCase(presetRepository, mediaRepository) }
    val batchExportPhotos by lazy { BatchExportPhotosUseCase(presetRepository, mediaRepository) }
    val applyPresetToCamera by lazy { ApplyPresetToCameraUseCase(cameraGateway) }
    val developCapturedJpeg by lazy { DevelopCapturedJpegUseCase(presetRepository, mediaRepository) }
    val captureGradedPhoto by lazy {
        CaptureGradedPhotoUseCase(cameraGateway, presetRepository, mediaRepository)
    }
    val startVideoRecording by lazy {
        StartVideoRecordingUseCase(mediaRepository, videoRecorderGateway)
    }
    val stopVideoRecording by lazy {
        StopVideoRecordingUseCase(mediaRepository, videoRecorderGateway)
    }

    fun createViewfinderSurface(context: Context): GekkaViewfinderSurface =
        GekkaViewfinderSurface(context).apply {
            val surfaceRef = this
            synchronized(surfaceLock) {
                activeViewfinder = surfaceRef
            }
            setSurfaceCallbacks(
                onReady = { surfaceTexture, width, height ->
                    synchronized(surfaceLock) {
                        if (activeViewfinder !== surfaceRef) return@setSurfaceCallbacks
                        activeSurfaceTexture = surfaceTexture
                    }
                    videoRecorderImpl.bindGlSurfaceHooks(
                        onAttachBlocking = { surface, w, h -> attachRecordingSurfaceBlocking(surface, w, h) },
                        onDetachBlocking = { detachRecordingSurfaceBlocking() }
                    )
                    cameraEngineImpl.setPreviewBufferListener { uprightW, uprightH ->
                        updateCameraBufferSize(uprightW, uprightH)
                    }
                    cameraEngineImpl.setSessionActiveListener {
                        nudgeFrameDrain()
                    }
                    cameraEngineImpl.attachPreviewSurface(surfaceTexture, width, height)
                },
                onDestroyed = { permanent ->
                    val expectedTexture: android.graphics.SurfaceTexture?
                    val isStillActive = synchronized(surfaceLock) {
                        val active = activeViewfinder === surfaceRef
                        expectedTexture = if (active) activeSurfaceTexture else null
                        if (active) {
                            activeSurfaceTexture = null
                            if (permanent) {
                                activeViewfinder = null
                            }
                        }
                        active
                    }
                    // Release Camera2 on both pause & permanent detach; keep activeViewfinder ownership
                    // across temporary ON_PAUSE so ON_RESUME immediately re-opens Camera2.
                    if (isStillActive) {
                        videoRecorderImpl.unbindGlSurfaceHooks()
                        cameraEngineImpl.setPreviewBufferListener(null)
                        cameraEngineImpl.detachPreviewSurface(expectedTexture)
                    }
                }
            )
            videoRecorderImpl.bindGlSurfaceHooks(
                onAttachBlocking = { surface, w, h -> attachRecordingSurfaceBlocking(surface, w, h) },
                onDetachBlocking = { detachRecordingSurfaceBlocking() }
            )
        }

    fun createCameraViewModel(): CameraViewModel = CameraViewModel(
        deviceIdentity = getDeviceIdentity(Build.MANUFACTURER, Build.MODEL),
        cameraGateway = cameraGateway,
        observePresets = observePresets,
        observeAppSettings = observeAppSettings,
        updateAppSettings = updateAppSettings,
        toggleFavoritePreset = toggleFavoritePreset,
        saveCustomPreset = saveCustomPreset,
        resolveShaderGrade = resolveShaderGrade,
        evaluateSmartHint = evaluateSmartHint,
        applyPresetToCamera = applyPresetToCamera,
        developCapturedJpeg = developCapturedJpeg,
        backgroundDevelopQueue = backgroundDevelopQueue,
        thermalLevelFlow = thermalMonitor.thermalLevel,
        onStartThermalMonitor = thermalMonitor::start,
        onStopThermalMonitor = thermalMonitor::stop,
        onPlayShutterSound = shutterSound::playShutterClick,
        onPlayVideoStartSound = shutterSound::playVideoStart,
        onPlayVideoStopSound = shutterSound::playVideoStop,
        isShutterSoundMandatory = shutterSound::isMandatoryByRegion,
        onReleaseShutterSound = shutterSound::release,
        startVideoRecording = startVideoRecording,
        stopVideoRecording = stopVideoRecording,
        videoRecordingStateFlow = videoRecorderGateway.recordingState,
        hasEnoughStorage = mediaRepository::hasEnoughStorageBytes,
        listGalleryPhotos = listGalleryPhotos,
        loadLut = presetRepository::loadLut,
        loadThumbnail = { uri -> galleryPreviewLoader.loadOriginalPreview(uri, maxEdgePx = 160) },
        teardownScope = appScope,
        renderPresetThumbnails = { rawSnapshot, presets ->
            presetThumbnailRenderer.renderThumbnails(rawSnapshot, presets)
        }
    )

    @Volatile
    private var pendingGallerySeed: Pair<MediaUri, Bitmap>? = null

    @Volatile
    private var pendingEditorSeed: Triple<MediaUri, Bitmap, Boolean>? = null

    @Volatile
    private var galleryThumbBoundsPx: RectF? = null

    fun updateGalleryThumbBounds(left: Float, top: Float, right: Float, bottom: Float) {
        if (right > left && bottom > top) {
            galleryThumbBoundsPx = RectF(left, top, right, bottom)
        }
    }

    fun readGalleryThumbBounds(): RectF? = galleryThumbBoundsPx?.let { RectF(it) }

    fun seedGalleryThumbnail(uri: MediaUri, bitmap: Bitmap?) {
        pendingGallerySeed = if (bitmap != null && !bitmap.isRecycled) uri to bitmap else null
    }

    fun consumeGallerySeed(uri: MediaUri): Bitmap? {
        val current = pendingGallerySeed
        pendingGallerySeed = null
        return if (current != null && current.first == uri && !current.second.isRecycled) {
            current.second
        } else {
            null
        }
    }

    fun seedEditorPreviewSeed(uri: MediaUri, bitmap: Bitmap?, isFullPreview: Boolean) {
        pendingEditorSeed = if (bitmap != null && !bitmap.isRecycled) {
            Triple(uri, bitmap, isFullPreview)
        } else {
            null
        }
    }

    fun consumeEditorPreviewSeed(uri: MediaUri): Pair<Bitmap, Boolean>? {
        val current = pendingEditorSeed
        pendingEditorSeed = null
        return if (current != null && current.first == uri && !current.second.isRecycled) {
            current.second to current.third
        } else {
            null
        }
    }

    fun createGalleryEditorViewModel(
        sourceUri: MediaUri,
        initialThumbnail: Bitmap? = null,
        startInEditMode: Boolean = false,
        initialSeedIsFullPreview: Boolean = false
    ): GalleryEditorViewModel =
        GalleryEditorViewModel(
            sourceUri = sourceUri,
            deviceIdentity = getDeviceIdentity(Build.MANUFACTURER, Build.MODEL),
            initialThumbnail = initialThumbnail,
            startInEditMode = startInEditMode,
            initialSeedIsFullPreview = initialSeedIsFullPreview,
            listGalleryPhotos = listGalleryPhotos,
            deleteGalleryPhoto = deleteGalleryPhoto,
            observePresets = observePresets,
            observeAppSettings = observeAppSettings,
            resolveShaderGrade = resolveShaderGrade,
            toggleFavoritePreset = toggleFavoritePreset,
            saveCustomPreset = saveCustomPreset,
            importCubeLut = importCubeLut,
            exportGradedPhoto = exportGradedPhoto,
            hasEnoughStorage = mediaRepository::hasEnoughStorageBytes,
            teardownScope = appScope,
            loadLut = presetRepository::loadLut,
            loadOriginalPreview = { uri -> galleryPreviewLoader.loadOriginalPreview(uri) },
            loadThumbnail = { uri -> galleryPreviewLoader.loadOriginalPreview(uri, maxEdgePx = 160) },
            loadPhotoDateTakenMs = { uri -> galleryPreviewLoader.loadPhotoDateTakenMs(uri) },
            renderPreview = { bmp, grade, lut, frame, device, preset, dateStamp, cropTransform ->
                galleryPreviewLoader.renderGradedPreview(
                    bmp,
                    grade,
                    lut,
                    frame,
                    device,
                    preset,
                    dateStamp,
                    cropTransform
                )
            },
            openContentStream = { uriString ->
                runCatching { appContext.contentResolver.openInputStream(uriString.toUri()) }.getOrNull()
            },
            resolveDisplayName = ::resolveContentDisplayName,
            resolveFileSizeBytes = ::resolveContentSizeBytes,
            renderPresetThumbnails = { fullBitmap, presets ->
                val seed = presetThumbnailRenderer.createSquareSeed(fullBitmap)
                    ?: return@GalleryEditorViewModel emptyMap()
                try {
                    presetThumbnailRenderer.renderThumbnails(seed, presets)
                } finally {
                    if (!seed.isRecycled) seed.recycle()
                }
            }
        )

    fun createCollageViewModel(initialSlotUris: List<MediaUri>): CollageViewModel = CollageViewModel(
        initialSlotUris = initialSlotUris,
        observePresets = observePresets,
        listGalleryPhotos = listGalleryPhotos,
        exportCollageUseCase = exportCollage,
        hasEnoughStorage = mediaRepository::hasEnoughStorageBytes,
        loadLut = presetRepository::loadLut,
        loadSlotPreview = { uri -> galleryPreviewLoader.loadOriginalPreview(uri, maxEdgePx = 1080) },
        loadThumbnail = { uri -> galleryPreviewLoader.loadOriginalPreview(uri, maxEdgePx = 180) },
        gradeBitmap = offscreenBitmapProcessor::render
    )

    fun createBatchEditViewModel(
        initialUris: List<MediaUri>,
        initialTruncatedCount: Int = 0
    ): BatchEditViewModel = BatchEditViewModel(
        initialUris = initialUris,
        initialTruncatedCount = initialTruncatedCount,
        deviceIdentity = getDeviceIdentity(Build.MANUFACTURER, Build.MODEL),
        observePresets = observePresets,
        observeAppSettings = observeAppSettings,
        listGalleryPhotos = listGalleryPhotos,
        batchExportPhotos = batchExportPhotos,
        hasEnoughStorage = mediaRepository::hasEnoughStorageBytes,
        loadLut = presetRepository::loadLut,
        loadOriginalPreview = { uri -> galleryPreviewLoader.loadOriginalPreview(uri, maxEdgePx = 1080) },
        loadThumbnail = { uri -> galleryPreviewLoader.loadOriginalPreview(uri, maxEdgePx = 160) },
        loadPhotoDateTakenMs = { uri -> galleryPreviewLoader.loadPhotoDateTakenMs(uri) },
        renderPreview = { bmp, grade, lut, frame, device, preset, dateStamp, cropTransform ->
            galleryPreviewLoader.renderGradedPreview(
                bmp,
                grade,
                lut,
                frame,
                device,
                preset,
                dateStamp,
                cropTransform
            )
        },
        renderPresetThumbnails = { fullBitmap, presets ->
            val seed = presetThumbnailRenderer.createSquareSeed(fullBitmap)
                ?: return@BatchEditViewModel emptyMap()
            try {
                presetThumbnailRenderer.renderThumbnails(seed, presets)
            } finally {
                if (!seed.isRecycled) seed.recycle()
            }
        }
    )

    fun createSettingsViewModel(): SettingsViewModel = SettingsViewModel(
        deviceIdentity = getDeviceIdentity(Build.MANUFACTURER, Build.MODEL),
        observeAppSettings = observeAppSettings,
        updateAppSettings = updateAppSettings,
        observePresets = observePresets,
        renameCustomPreset = renameCustomPreset,
        deleteCustomPreset = deleteCustomPreset,
        importCubeLut = importCubeLut,
        openContentStream = { uriString ->
            runCatching { appContext.contentResolver.openInputStream(uriString.toUri()) }.getOrNull()
        },
        resolveDisplayName = ::resolveContentDisplayName
    )

    private fun resolveContentDisplayName(uriString: String): String? = runCatching {
        appContext.contentResolver.query(
            uriString.toUri(),
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx < 0) return@use null
            cursor.getString(idx)
                ?.replace(CUBE_EXT_REGEX, "")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }
    }.getOrNull()

    private fun resolveContentSizeBytes(uriString: String): Long? = runCatching {
        appContext.contentResolver.query(
            uriString.toUri(),
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (idx < 0) return@use null
            cursor.getLong(idx).takeIf { it > 0L }
        }
    }.getOrNull()

    companion object {
        private val CUBE_EXT_REGEX = Regex("\\.cube$", RegexOption.IGNORE_CASE)
    }
}
