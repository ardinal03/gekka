package com.aex.noctis.ui.editor

import com.aex.noctis.domain.device.DeviceTierClassifier
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.GrainLevel
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.usecase.DeleteGalleryPhotoUseCase
import com.aex.noctis.domain.usecase.ExportGradedPhotoUseCase
import com.aex.noctis.domain.usecase.ImportCubeLutUseCase
import com.aex.noctis.domain.usecase.ListGalleryPhotosUseCase
import com.aex.noctis.domain.usecase.ObserveAppSettingsUseCase
import com.aex.noctis.domain.usecase.ObservePresetsUseCase
import com.aex.noctis.domain.usecase.ResolveShaderGradeUseCase
import com.aex.noctis.domain.usecase.SaveCustomPresetUseCase
import com.aex.noctis.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.noctis.ui.FakeMediaRepository
import com.aex.noctis.ui.FakePresetRepository
import com.aex.noctis.ui.MainDispatcherRule
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GalleryEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        sourceUri: MediaUri,
        presetRepo: FakePresetRepository = FakePresetRepository(),
        mediaRepo: FakeMediaRepository = FakeMediaRepository(),
        startInEditMode: Boolean = false,
        onPreviewRequested: (MediaUri) -> Unit = {}
    ): GalleryEditorViewModel = GalleryEditorViewModel(
        sourceUri = sourceUri,
        deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
        initialThumbnail = null,
        startInEditMode = startInEditMode,
        listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
        deleteGalleryPhoto = DeleteGalleryPhotoUseCase(mediaRepo),
        observePresets = ObservePresetsUseCase(presetRepo),
        observeAppSettings = ObserveAppSettingsUseCase(presetRepo),
        resolveShaderGrade = ResolveShaderGradeUseCase(),
        toggleFavoritePreset = ToggleFavoritePresetUseCase(presetRepo),
        saveCustomPreset = SaveCustomPresetUseCase(presetRepo),
        importCubeLut = ImportCubeLutUseCase(presetRepo),
        exportGradedPhoto = ExportGradedPhotoUseCase(presetRepo, mediaRepo),
        hasEnoughStorage = mediaRepo::hasEnoughStorageBytes,
        loadLut = { null },
        loadOriginalPreview = { uri ->
            onPreviewRequested(uri)
            null
        },
        loadThumbnail = { null },
        renderPreview = { _, _, _, _, _, _, _ -> null },
        openContentStream = { null }
    )

    @Test
    fun `loads carousel focused on non-zero index and preloads initial seed URI immediately`() = runBlocking {
        val photo0 = GalleryPhotoItem(10L, MediaUri("content://media/external/images/media/10"), "IMG_10.jpg", 3000L, 3000, 4000)
        val photo1 = GalleryPhotoItem(11L, MediaUri("content://media/external/images/media/11"), "IMG_11.jpg", 2000L, 3000, 4000)
        val video2 = GalleryPhotoItem(12L, MediaUri("content://media/external/video/media/12"), "VID_12.mp4", 1000L, 1080, 1920, isVideo = true, durationMs = 5000L)
        val mediaRepo = FakeMediaRepository(mutableListOf(photo0, photo1, video2))
        val requestedPreviews = mutableListOf<MediaUri>()

        val vm = createViewModel(
            sourceUri = video2.uri,
            mediaRepo = mediaRepo,
            onPreviewRequested = { requestedPreviews += it }
        )

        awaitCondition { vm.uiState.value.galleryPhotos.size == 3 }
        assertEquals(2, vm.uiState.value.currentPhotoIndex)
        assertEquals(video2.uri, vm.uiState.value.sourceUri)
        assertTrue(requestedPreviews.contains(video2.uri))

        // Selecting another page updates active index & source URI
        vm.onGalleryPageSelected(1)
        assertEquals(1, vm.uiState.value.currentPhotoIndex)
        assertEquals(photo1.uri, vm.uiState.value.sourceUri)
    }

    @Test
    fun `delete distinguishes video vs photo success, failure, and external preview removal`() = runBlocking {
        val photo0 = GalleryPhotoItem(1L, MediaUri("content://media/external/images/media/1"), "IMG_1.jpg", 3000L, 3000, 4000)
        val video1 = GalleryPhotoItem(2L, MediaUri("content://media/external/video/media/2"), "VID_2.mp4", 2000L, 1080, 1920, isVideo = true, durationMs = 4000L)
        val mediaRepo = FakeMediaRepository(mutableListOf(photo0, video1))
        val vm = createViewModel(sourceUri = video1.uri, mediaRepo = mediaRepo)

        awaitCondition { vm.uiState.value.galleryPhotos.size == 2 }
        assertEquals(1, vm.uiState.value.currentPhotoIndex)

        // Delete failure on video emits VideoDeleteFailed
        mediaRepo.deleteResult = false
        vm.deleteActiveNoctisPhoto(onGalleryBecameEmpty = {})
        awaitCondition { vm.uiState.value.feedback == EditorFeedback.VideoDeleteFailed }
        assertEquals(2, vm.uiState.value.galleryPhotos.size)

        // Delete success on video emits VideoDeleted and focuses remaining photo
        mediaRepo.deleteResult = true
        vm.deleteActiveNoctisPhoto(onGalleryBecameEmpty = {})
        awaitCondition { vm.uiState.value.galleryPhotos.size == 1 }
        assertEquals(EditorFeedback.VideoDeleted, vm.uiState.value.feedback)
        assertEquals(photo0.uri, vm.uiState.value.sourceUri)

        // Picking an external photo prepends negative-ID item; removing it emits RemovedFromPreview without MediaStore delete
        val extUri = MediaUri("content://picker/external/99")
        vm.loadNewSourcePhoto(extUri)
        awaitCondition { vm.uiState.value.galleryPhotos.size == 2 && vm.uiState.value.sourceUri == extUri }
        val deletesBefore = mediaRepo.deleteCalls
        vm.deleteActiveNoctisPhoto(onGalleryBecameEmpty = {})
        awaitCondition { vm.uiState.value.galleryPhotos.size == 1 }
        assertEquals(deletesBefore, mediaRepo.deleteCalls)
        assertEquals(EditorFeedback.RemovedFromPreview, vm.uiState.value.feedback)
    }

    @Test
    fun `undo and redo restore preset selection and custom preset save persists optical FX`() = runBlocking {
        val presetRepo = FakePresetRepository()
        val vm = createViewModel(
            sourceUri = MediaUri("content://media/external/images/media/50"),
            presetRepo = presetRepo,
            startInEditMode = true
        )

        val initialPreset = vm.uiState.value.activePreset
        vm.selectPreset(BuiltInPresets.LEICA_MONO_BW)
        assertEquals(BuiltInPresets.LEICA_MONO_BW.id, vm.uiState.value.activePreset.id)
        assertTrue(vm.uiState.value.canUndo)

        vm.undo()
        assertEquals(initialPreset.id, vm.uiState.value.activePreset.id)
        assertTrue(vm.uiState.value.canRedo)

        vm.redo()
        assertEquals(BuiltInPresets.LEICA_MONO_BW.id, vm.uiState.value.activePreset.id)
        assertFalse(vm.uiState.value.canRedo)

        while (vm.uiState.value.opticalFx.grain != GrainLevel.SOFT) {
            vm.cycleGrainLevel()
        }
        if (!vm.uiState.value.opticalFx.glowEnabled) {
            vm.toggleGlow()
        }
        vm.confirmSaveCustomPreset("Mono Halus")
        awaitCondition { presetRepo.presets.value.any { it.name == "Mono Halus" } }

        val saved = presetRepo.presets.value.first { it.name == "Mono Halus" }
        assertEquals(GrainLevel.SOFT, saved.defaultOpticalFx.grain)
        assertTrue(saved.defaultOpticalFx.glowEnabled)
    }

    private suspend fun awaitCondition(timeoutMs: Long = 1_500L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            delay(10L)
        }
        assertTrue("Condition not met within ${timeoutMs}ms", predicate())
    }
}
