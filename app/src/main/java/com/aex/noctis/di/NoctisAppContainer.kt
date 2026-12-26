package com.aex.noctis.di

import android.content.Context
import android.hardware.camera2.CameraManager
import android.os.Build
import com.aex.noctis.data.local.LocalPresetRepository
import com.aex.noctis.data.local.NoctisSettingsDataStore
import com.aex.noctis.data.media.AndroidMediaRepository
import com.aex.noctis.data.media.GalleryPhotoReader
import com.aex.noctis.data.media.MediaStoreSaver
import com.aex.noctis.domain.model.NoctisConstants.Storage
import com.aex.noctis.domain.repository.CameraGateway
import com.aex.noctis.domain.repository.MediaRepository
import com.aex.noctis.domain.repository.PresetRepository
import com.aex.noctis.domain.usecase.ApplyPresetToCameraUseCase
import com.aex.noctis.domain.usecase.CaptureGradedPhotoUseCase
import com.aex.noctis.domain.usecase.DeleteCustomPresetUseCase
import com.aex.noctis.domain.usecase.EvaluateSmartHintUseCase
import com.aex.noctis.domain.usecase.ExportGradedPhotoUseCase
import com.aex.noctis.domain.usecase.GetDeviceIdentityUseCase
import com.aex.noctis.domain.usecase.ImportCubeLutUseCase
import com.aex.noctis.domain.usecase.ListGalleryPhotosUseCase
import com.aex.noctis.domain.usecase.ObserveAppSettingsUseCase
import com.aex.noctis.domain.usecase.ObservePresetsUseCase
import com.aex.noctis.domain.usecase.RenameCustomPresetUseCase
import com.aex.noctis.domain.usecase.ResolveShaderGradeUseCase
import com.aex.noctis.domain.usecase.SaveCustomPresetUseCase
import com.aex.noctis.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.noctis.domain.usecase.UpdateAppSettingsUseCase
import com.aex.noctis.engine.camera.CameraEngine
import com.aex.noctis.engine.shader.NoctisViewfinderSurface
import com.aex.noctis.engine.shader.OffscreenBitmapProcessor
import com.aex.noctis.ui.camera.CameraViewModel
import java.io.File

/**
 * Manual DI Composition Root — the ONLY class allowed to instantiate concrete `:data` and `:engine`
 * implementations and bind them to `:domain` contracts. UI screens & ViewModels receive Use Cases only.
 */
class NoctisAppContainer(appContext: Context) {

    private val offscreenBitmapProcessor = OffscreenBitmapProcessor()

    private val settingsDataStore by lazy {
        NoctisSettingsDataStore.create(appContext)
    }

    private val cameraEngineImpl by lazy {
        val manager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        CameraEngine(manager)
    }

    val cameraGateway: CameraGateway
        get() = cameraEngineImpl

    val presetRepository: PresetRepository by lazy {
        LocalPresetRepository(
            rootDir = File(appContext.filesDir, Storage.PRESET_STORE_DIR),
            settingsDataStore = settingsDataStore
        )
    }

    val mediaRepository: MediaRepository by lazy {
        AndroidMediaRepository(
            saver = MediaStoreSaver(appContext.contentResolver),
            reader = GalleryPhotoReader(appContext.contentResolver),
            bitmapGrader = offscreenBitmapProcessor::render
        )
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
    val exportGradedPhoto by lazy { ExportGradedPhotoUseCase(presetRepository, mediaRepository) }
    val applyPresetToCamera by lazy { ApplyPresetToCameraUseCase(cameraGateway) }
    val captureGradedPhoto by lazy {
        CaptureGradedPhotoUseCase(cameraGateway, presetRepository, mediaRepository)
    }

    fun createViewfinderSurface(context: Context): NoctisViewfinderSurface =
        NoctisViewfinderSurface(context).apply {
            setSurfaceCallbacks(
                onReady = { surfaceTexture, width, height ->
                    cameraEngineImpl.attachPreviewSurface(surfaceTexture, width, height)
                },
                onDestroyed = {
                    cameraEngineImpl.detachPreviewSurface()
                }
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
        captureGradedPhoto = captureGradedPhoto,
        loadLut = presetRepository::loadLut
    )
}
