package com.aex.gekka.ui.editor

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.EditorCropAspect
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.preset.BuiltInPresets
import java.io.ByteArrayInputStream
import com.aex.gekka.domain.usecase.DeleteGalleryPhotoUseCase
import com.aex.gekka.domain.usecase.ExportGradedPhotoUseCase
import com.aex.gekka.domain.usecase.ExtractVideoFrameUseCase
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.domain.usecase.SaveCustomPresetUseCase
import com.aex.gekka.domain.usecase.ToggleFavoritePresetUseCase
import com.aex.gekka.domain.usecase.TrimVideoUseCase
import com.aex.gekka.ui.FakeContentUriResolver
import com.aex.gekka.ui.FakeElapsedClock
import com.aex.gekka.ui.FakeGalleryPreviewFacade
import com.aex.gekka.ui.FakeMediaRepository
import com.aex.gekka.ui.FakePresetRepository
import com.aex.gekka.ui.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        sourceUri: MediaUri,
        presetRepo: FakePresetRepository = FakePresetRepository(),
        mediaRepo: FakeMediaRepository = FakeMediaRepository(),
        startInEditMode: Boolean = false,
        onPreviewRequested: (MediaUri) -> Unit = {},
        openContentStream: (String) -> java.io.InputStream? = { null },
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        dispatcher: TestDispatcher = mainDispatcherRule.dispatcher
    ): GalleryEditorViewModel = GalleryEditorViewModel(
        savedStateHandle = savedStateHandle,
        sourceUriValue = sourceUri.value,
        deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
        initialThumbnail = null,
        startInEditMode = startInEditMode,
        initialSeedIsFullPreview = false,
        mediaRepository = mediaRepo,
        listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
        deleteGalleryPhoto = DeleteGalleryPhotoUseCase(mediaRepo),
        observePresets = ObservePresetsUseCase(presetRepo),
        observeAppSettings = ObserveAppSettingsUseCase(presetRepo),
        resolveShaderGrade = ResolveShaderGradeUseCase(),
        toggleFavoritePreset = ToggleFavoritePresetUseCase(presetRepo),
        saveCustomPreset = SaveCustomPresetUseCase(presetRepo),
        importCubeLut = ImportCubeLutUseCase(presetRepo),
        exportGradedPhoto = ExportGradedPhotoUseCase(presetRepo, mediaRepo, dispatcher),
        extractVideoFrame = ExtractVideoFrameUseCase(mediaRepo),
        trimVideo = TrimVideoUseCase(mediaRepo),
        galleryPreviewFacade = FakeGalleryPreviewFacade(
            originalPreviewLoader = { uri ->
                onPreviewRequested(uri)
                null
            }
        ),
        contentUriResolver = FakeContentUriResolver(openStream = openContentStream),
        elapsedClock = FakeElapsedClock(),
        teardownScope = CoroutineScope(SupervisorJob() + dispatcher),
        ioDispatcher = dispatcher
    )

    @Test
    fun `loads carousel focused on non-zero index and preloads initial seed URI immediately`() =
        runTest(mainDispatcherRule.dispatcher) {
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

            advanceUntilIdle()
            assertEquals(3, vm.uiState.value.galleryPhotos.size)
            assertEquals(2, vm.uiState.value.currentPhotoIndex)
            assertEquals(video2.uri, vm.uiState.value.sourceUri)
            assertTrue(requestedPreviews.contains(video2.uri))

            // Selecting another page updates active index & source URI
            vm.onGalleryPageSelected(1)
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.currentPhotoIndex)
            assertEquals(photo1.uri, vm.uiState.value.sourceUri)
        }

    @Test
    fun `delete distinguishes video vs photo success, failure, and external preview removal`() =
        runTest(mainDispatcherRule.dispatcher) {
            val photo0 = GalleryPhotoItem(1L, MediaUri("content://media/external/images/media/1"), "IMG_1.jpg", 3000L, 3000, 4000)
            val video1 = GalleryPhotoItem(2L, MediaUri("content://media/external/video/media/2"), "VID_2.mp4", 2000L, 1080, 1920, isVideo = true, durationMs = 4000L)
            val mediaRepo = FakeMediaRepository(mutableListOf(photo0, video1))
            val vm = createViewModel(sourceUri = video1.uri, mediaRepo = mediaRepo)

            advanceUntilIdle()
            assertEquals(2, vm.uiState.value.galleryPhotos.size)
            assertEquals(1, vm.uiState.value.currentPhotoIndex)

            // Delete failure on video emits VideoDeleteFailed
            mediaRepo.deleteResult = false
            vm.deleteActiveGekkaPhoto(onGalleryBecameEmpty = {})
            advanceUntilIdle()
            assertEquals(EditorFeedback.VideoDeleteFailed, vm.uiState.value.feedback)
            assertEquals(2, vm.uiState.value.galleryPhotos.size)

            // Delete success on video emits VideoDeleted and focuses remaining photo
            mediaRepo.deleteResult = true
            vm.deleteActiveGekkaPhoto(onGalleryBecameEmpty = {})
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.galleryPhotos.size)
            assertEquals(EditorFeedback.VideoDeleted, vm.uiState.value.feedback)
            assertEquals(photo0.uri, vm.uiState.value.sourceUri)

            // Picking an external photo prepends negative-ID item; removing it emits RemovedFromPreview without MediaStore delete
            val extUri = MediaUri("content://picker/external/99")
            vm.loadNewSourcePhoto(extUri)
            advanceUntilIdle()
            assertEquals(2, vm.uiState.value.galleryPhotos.size)
            assertEquals(extUri, vm.uiState.value.sourceUri)
            val deletesBefore = mediaRepo.deleteCalls
            vm.deleteActiveGekkaPhoto(onGalleryBecameEmpty = {})
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.galleryPhotos.size)
            assertEquals(deletesBefore, mediaRepo.deleteCalls)
            assertEquals(EditorFeedback.RemovedFromPreview, vm.uiState.value.feedback)
        }

    @Test
    fun `undo and redo restore preset selection and custom preset save persists optical FX`() =
        runTest(mainDispatcherRule.dispatcher) {
            val presetRepo = FakePresetRepository()
            val vm = createViewModel(
                sourceUri = MediaUri("content://media/external/images/media/50"),
                presetRepo = presetRepo,
                startInEditMode = true
            )
            runCurrent()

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
            advanceUntilIdle()

            val saved = presetRepo.presets.value.first { it.name == "Mono Halus" }
            assertEquals(GrainLevel.SOFT, saved.defaultOpticalFx.grain)
            assertTrue(saved.defaultOpticalFx.glowEnabled)
        }

    @Test
    fun `editor opens on ORIGINAL neutral preset, revert resets to ORIGINAL, and cube import pushes undo`() =
        runTest(mainDispatcherRule.dispatcher) {
            val cubePayload = """
                TITLE "Cinema Test"
                LUT_3D_SIZE 2
                0.0 0.0 0.0
                1.0 0.0 0.0
                0.0 1.0 0.0
                1.0 1.0 0.0
                0.0 0.0 1.0
                1.0 0.0 1.0
                0.0 1.0 1.0
                1.0 1.0 1.0
            """.trimIndent()
            val presetRepo = FakePresetRepository()
            val vm = createViewModel(
                sourceUri = MediaUri("content://media/external/images/media/77"),
                presetRepo = presetRepo,
                startInEditMode = true,
                openContentStream = { ByteArrayInputStream(cubePayload.toByteArray()) }
            )
            runCurrent()

            // Fresh open starts on neutral ORIGINAL (never secretly Docu Neutral)
            assertEquals(CameraPreset.ORIGINAL_ID, vm.uiState.value.activePreset.id)
            assertEquals("", vm.uiState.value.activePreset.name)

            // Select B&W, revert all edits -> activePreset MUST return to ORIGINAL
            vm.selectPreset(BuiltInPresets.TRIX_400_BW)
            assertEquals(BuiltInPresets.TRIX_400_BW.id, vm.uiState.value.activePreset.id)
            vm.revertAllEdits()
            assertEquals(CameraPreset.ORIGINAL_ID, vm.uiState.value.activePreset.id)
            assertFalse(vm.uiState.value.hasAppliedEdit)

            // Enabling Signature Frame after revert must keep activePreset == ORIGINAL (not B&W)
            vm.setSignatureFrame(enabled = true, style = SignatureFrameStyle.CLEAN_WHITE)
            assertEquals(CameraPreset.ORIGINAL_ID, vm.uiState.value.activePreset.id)
            assertTrue(vm.uiState.value.hasAppliedEdit)

            // Selecting ORIGINAL after a preset preserves Atur edits while clearing color preset
            vm.selectPreset(BuiltInPresets.GOLD_200)
            vm.updateTweak { it.copy(brightness = 0.25f) }
            vm.selectPreset(CameraPreset.ORIGINAL)
            assertEquals(CameraPreset.ORIGINAL_ID, vm.uiState.value.activePreset.id)
            assertEquals(0.25f, vm.uiState.value.tweak.brightness, 0.001f)
            assertTrue(vm.uiState.value.hasAppliedEdit)

            // Importing a .cube LUT pushes Undo snapshot cleanly
            val preImportPresetId = vm.uiState.value.activePreset.id
            vm.importCubeLutFromUri("content://picker/film.cube", "Cinema Test")
            advanceUntilIdle()
            assertTrue(vm.uiState.value.feedback is EditorFeedback.LutImported)
            assertTrue(vm.uiState.value.canUndo)
            assertFalse(vm.uiState.value.canRedo)
            vm.undo()
            assertEquals(preImportPresetId, vm.uiState.value.activePreset.id)
            assertTrue(vm.uiState.value.canRedo)
        }

    @Test
    fun `programmatic gallery refresh and picker import increment galleryFocusEpoch`() =
        runTest(mainDispatcherRule.dispatcher) {
            val photo0 = GalleryPhotoItem(1L, MediaUri("content://media/external/images/media/1"), "IMG_1.jpg", 2000L, 3000, 4000)
            val mediaRepo = FakeMediaRepository(mutableListOf(photo0))
            val vm = createViewModel(sourceUri = photo0.uri, mediaRepo = mediaRepo)
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.galleryPhotos.size)
            val epochAfterInit = vm.uiState.value.galleryFocusEpoch
            assertTrue(epochAfterInit > 0L)

            // Prepending an external photo increments galleryFocusEpoch and focuses index 0
            val extUri = MediaUri("content://picker/external/55")
            vm.loadNewSourcePhoto(extUri)
            advanceUntilIdle()
            assertEquals(2, vm.uiState.value.galleryPhotos.size)
            assertEquals(0, vm.uiState.value.currentPhotoIndex)
            assertTrue(vm.uiState.value.galleryFocusEpoch > epochAfterInit)
        }

    @Test
    fun `crop, rotate, and straighten edits integrate cleanly with Undo, Redo, and Revert`() =
        runTest(mainDispatcherRule.dispatcher) {
            val uri = MediaUri("content://media/external/images/media/70")
            val vm = createViewModel(sourceUri = uri, startInEditMode = true)
            runCurrent()
            assertFalse(vm.uiState.value.hasAppliedEdit)
            assertEquals(PhotoCropTransform.IDENTITY, vm.uiState.value.cropTransform)

            vm.setCropAspect(EditorCropAspect.RATIO_1_1)
            assertTrue(vm.uiState.value.hasAppliedEdit)
            assertEquals(EditorCropAspect.RATIO_1_1, vm.uiState.value.cropTransform.aspect)
            assertTrue(vm.uiState.value.canUndo)

            vm.rotatePhotoClockwise()
            assertEquals(1, vm.uiState.value.cropTransform.normalizedQuarterTurns)

            vm.setStraightenDegrees(6.5f)
            assertEquals(6.5f, vm.uiState.value.cropTransform.straightenDegrees, 0.01f)

            vm.undo()
            assertEquals(0f, vm.uiState.value.cropTransform.straightenDegrees, 0.01f)
            assertEquals(1, vm.uiState.value.cropTransform.normalizedQuarterTurns)

            vm.revertAllEdits()
            assertEquals(PhotoCropTransform.IDENTITY, vm.uiState.value.cropTransform)
            assertFalse(vm.uiState.value.hasAppliedEdit)
        }

    @Test
    fun `grabVideoFrame saves frame keeps video focused and handles low storage and errors`() =
        runTest(mainDispatcherRule.dispatcher) {
            val video0 = GalleryPhotoItem(
                id = 20L,
                uri = MediaUri("content://media/external/video/media/20"),
                displayName = "GEKKA_vid.mp4",
                dateTakenMs = 5_000L,
                width = 1080,
                height = 1920,
                isVideo = true,
                durationMs = 6_000L
            )
            val mediaRepo = FakeMediaRepository(mutableListOf(video0))
            val vm = createViewModel(sourceUri = video0.uri, mediaRepo = mediaRepo)
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.galleryPhotos.size)

            // Success: frame inserted at index 0, while active sourceUri remains on the video (now index 1)
            vm.grabVideoFrame(video0.uri, positionMs = 2_450L)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isGrabbingVideoFrame)
            assertEquals(2, vm.uiState.value.galleryPhotos.size)
            assertEquals(2_450L, mediaRepo.lastExtractedFramePosMs)
            assertEquals(video0.uri, vm.uiState.value.sourceUri)
            assertEquals(1, vm.uiState.value.currentPhotoIndex)
            assertEquals(EditorFeedback.VideoFrameSaved, vm.uiState.value.feedback)

            // Failure path
            mediaRepo.nextExtractedFrameUri = null
            vm.grabVideoFrame(video0.uri, positionMs = 1_000L)
            advanceUntilIdle()
            assertEquals(EditorFeedback.VideoFrameFailed, vm.uiState.value.feedback)
            assertFalse(vm.uiState.value.isGrabbingVideoFrame)

            // Low storage path
            mediaRepo.enoughStorage = false
            vm.grabVideoFrame(video0.uri, positionMs = 1_000L)
            assertEquals(EditorFeedback.LowStorage, vm.uiState.value.feedback)
        }

    @Test
    fun `toggling optical fx or frame back to default clears hasAppliedEdit and flip composes with undo`() =
        runTest(mainDispatcherRule.dispatcher) {
            val vm = createViewModel(
                sourceUri = MediaUri("content://media/external/images/media/1"),
                startInEditMode = true
            )
            runCurrent()
            assertFalse(vm.uiState.value.hasAppliedEdit)

            vm.toggleGlow()
            assertTrue(vm.uiState.value.hasAppliedEdit)
            vm.toggleGlow()
            assertFalse(vm.uiState.value.hasAppliedEdit)

            vm.setSignatureFrame(true, SignatureFrameStyle.POLAROID)
            assertTrue(vm.uiState.value.hasAppliedEdit)
            vm.setSignatureFrame(false, SignatureFrameStyle.POLAROID)
            assertFalse(vm.uiState.value.hasAppliedEdit)

            vm.flipPhotoHorizontally()
            assertTrue(vm.uiState.value.cropTransform.flipHorizontal)
            assertTrue(vm.uiState.value.hasAppliedEdit)
            vm.undo()
            assertFalse(vm.uiState.value.cropTransform.flipHorizontal)
            assertFalse(vm.uiState.value.hasAppliedEdit)
        }

    @Test
    fun `trimActiveVideo saves lossless copy focuses new video and handles low storage`() =
        runTest(mainDispatcherRule.dispatcher) {
            val video0 = GalleryPhotoItem(
                id = 30L,
                uri = MediaUri("content://media/external/video/media/30"),
                displayName = "GEKKA_VID_30.mp4",
                dateTakenMs = 5_000L,
                width = 2160,
                height = 3840,
                isVideo = true,
                durationMs = 8_000L
            )
            val mediaRepo = FakeMediaRepository(mutableListOf(video0))
            val vm = createViewModel(sourceUri = video0.uri, mediaRepo = mediaRepo)
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.galleryPhotos.size)

            vm.openVideoTrim()
            assertTrue(vm.uiState.value.isTrimmingVideo)

            var savedCallbackUri: MediaUri? = null
            vm.trimActiveVideo(
                startMs = 1_000L,
                endMs = 5_000L,
                totalDurationMs = 8_000L,
                keepAudio = false,
                onSaved = { savedCallbackUri = it }
            )
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isSavingTrim)
            assertFalse(vm.uiState.value.isTrimmingVideo)
            assertEquals(2, vm.uiState.value.galleryPhotos.size)
            assertEquals(mediaRepo.nextTrimmedVideoUri, savedCallbackUri)
            assertEquals(mediaRepo.nextTrimmedVideoUri, vm.uiState.value.sourceUri)
            assertEquals(EditorFeedback.VideoTrimSaved, vm.uiState.value.feedback)
            assertEquals(false, mediaRepo.lastTrimRequest?.keepAudio)

            // Low storage guard
            mediaRepo.enoughStorage = false
            vm.openVideoTrim()
            vm.trimActiveVideo(0L, 3_000L, 4_000L, keepAudio = true)
            assertEquals(EditorFeedback.LowStorage, vm.uiState.value.feedback)
        }

    @Test
    fun `loadNewSourcePhoto resets undo history crop and edit flags cleanly`() =
        runTest(mainDispatcherRule.dispatcher) {
            val firstUri = MediaUri("content://media/external/images/media/1")
            val secondUri = MediaUri("content://media/external/images/media/2")
            val vm = createViewModel(sourceUri = firstUri, startInEditMode = true)
            runCurrent()
            vm.rotatePhotoClockwise()
            vm.flipPhotoHorizontally()
            assertTrue(vm.uiState.value.canUndo)
            assertTrue(vm.uiState.value.hasAppliedEdit)

            vm.loadNewSourcePhoto(secondUri)
            advanceUntilIdle()
            assertEquals(secondUri, vm.uiState.value.sourceUri)
            assertFalse(vm.uiState.value.canUndo)
            assertFalse(vm.uiState.value.canRedo)
            assertFalse(vm.uiState.value.hasAppliedEdit)
            assertEquals(PhotoCropTransform.IDENTITY, vm.uiState.value.cropTransform)
        }

    @Test
    fun `selecting a daily pick preset preserves daily picks tab and undo restores custom optical fx flag`() =
        runTest(mainDispatcherRule.dispatcher) {
            val vm = createViewModel(
                sourceUri = MediaUri("content://media/external/images/media/1"),
                startInEditMode = true
            )
            advanceUntilIdle()
            assertTrue(vm.uiState.value.presets.isNotEmpty())
            val dailyPick = vm.uiState.value.presets.first { it.isDailyPick }
            val noGlowPreset = vm.uiState.value.presets.first { !it.defaultOpticalFx.glowEnabled && it.id != dailyPick.id }
            val glowPreset = vm.uiState.value.presets.first { it.defaultOpticalFx.glowEnabled }

            assertEquals(PresetTab.DAILY_PICKS, vm.uiState.value.activePresetTab)
            vm.selectPreset(dailyPick)
            assertEquals(PresetTab.DAILY_PICKS, vm.uiState.value.activePresetTab)

            // Customize glow manually, then undo -> switching presets must resume preset default pairing
            vm.selectPreset(glowPreset)
            assertTrue(vm.uiState.value.opticalFx.glowEnabled)
            vm.toggleGlow()
            assertFalse(vm.uiState.value.opticalFx.glowEnabled)
            vm.undo()
            assertTrue(vm.uiState.value.opticalFx.glowEnabled)
            vm.selectPreset(noGlowPreset)
            assertFalse(vm.uiState.value.opticalFx.glowEnabled)
        }

    @Test
    fun `saving custom preset updates catalog immediately and preserves undo history`() =
        runTest(mainDispatcherRule.dispatcher) {
            val vm = createViewModel(
                sourceUri = MediaUri("content://media/external/images/media/1"),
                startInEditMode = true
            )
            advanceUntilIdle()
            assertTrue(vm.uiState.value.presets.isNotEmpty())
            val base = vm.uiState.value.presets.first { it.isDailyPick }
            vm.selectPreset(base)
            vm.updateTweak { it.copy(warmth = 0.4f) }

            vm.confirmSaveCustomPreset("My Warm Look")
            advanceUntilIdle()
            assertEquals("My Warm Look", vm.uiState.value.activePreset.name)

            assertEquals(PresetTab.CUSTOM, vm.uiState.value.activePresetTab)
            assertTrue(vm.uiState.value.presets.any { it.name == "My Warm Look" })
            assertTrue(vm.uiState.value.canUndo)
        }

    @Test
    fun `turbine observes reactive preset tab and crop transform emissions`() =
        runTest(mainDispatcherRule.dispatcher) {
            val vm = createViewModel(
                sourceUri = MediaUri("content://media/external/images/media/1"),
                startInEditMode = true
            )
            vm.uiState.test {
                val initial = awaitItem()
                assertEquals(PresetTab.DAILY_PICKS, initial.activePresetTab)

                vm.selectPresetTab(PresetTab.ANALOG)
                runCurrent()
                val tabbed = expectMostRecentItem()
                assertEquals(PresetTab.ANALOG, tabbed.activePresetTab)

                vm.setCropAspect(EditorCropAspect.RATIO_16_9)
                runCurrent()
                val cropped = expectMostRecentItem()
                assertEquals(EditorCropAspect.RATIO_16_9, cropped.cropTransform.aspect)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `savedStateHandle restores source uri edit mode and preset tab across process death`() =
        runTest(mainDispatcherRule.dispatcher) {
            val restoredUri = "content://media/external/images/media/99"
            val handle = SavedStateHandle(
                mapOf(
                    "editor_source_uri" to restoredUri,
                    "editor_is_edit_mode" to true,
                    "editor_active_preset_tab" to PresetTab.CCD_2000S.name
                )
            )
            val vm = createViewModel(
                sourceUri = MediaUri("content://media/external/images/media/1"),
                startInEditMode = false,
                savedStateHandle = handle
            )
            assertEquals(MediaUri(restoredUri), vm.uiState.value.sourceUri)
            assertTrue(vm.uiState.value.isEditing)
            assertEquals(PresetTab.CCD_2000S, vm.uiState.value.activePresetTab)
        }

    @Test
    fun `trimActiveVideo forwards cancelTrim and resets saving state`() =
        runTest(mainDispatcherRule.dispatcher) {
            val mediaRepo = FakeMediaRepository()
            val videoUri = MediaUri("content://media/external/video/media/77")
            mediaRepo.galleryPhotos.add(
                GalleryPhotoItem(77L, videoUri, "VID_77.mp4", 1000L, 1080, 1920, isVideo = true, durationMs = 5000L)
            )
            val vm = createViewModel(sourceUri = videoUri, mediaRepo = mediaRepo)
            advanceUntilIdle()
            vm.openVideoTrim()
            assertTrue(vm.uiState.value.isTrimmingVideo)
            vm.cancelTrim()
            assertFalse(vm.uiState.value.isSavingTrim)
            assertEquals(0f, vm.uiState.value.trimProgress, 0.001f)
        }
}
