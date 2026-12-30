package com.aex.gekka.ui.collage

import com.aex.gekka.domain.model.CollageAspectRatio
import com.aex.gekka.domain.model.CollageLayoutType
import com.aex.gekka.domain.model.CollagePaperStyle
import com.aex.gekka.domain.model.CollageSpacing
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.usecase.ExportCollageUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.ui.FakeMediaRepository
import com.aex.gekka.ui.FakePresetRepository
import com.aex.gekka.ui.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CollageViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial photo fills slot 0 and export unlocks once all active slots are filled`() = runTest {
        val presetRepo = FakePresetRepository()
        val mediaRepo = FakeMediaRepository()
        val vm = CollageViewModel(
            initialSlotUris = listOf(MediaUri("content://gekka/1")),
            observePresets = ObservePresetsUseCase(presetRepo),
            listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
            exportCollageUseCase = ExportCollageUseCase(presetRepo, mediaRepo),
            hasEnoughStorage = { true },
            loadLut = { null },
            loadSlotPreview = { null },
            loadThumbnail = { null },
            gradeBitmap = { bmp, _, _ -> bmp },
            ioDispatcher = mainDispatcherRule.dispatcher
        )

        assertFalse(vm.uiState.value.spec.isReadyToExport)
        vm.assignPhotoToSlot(1, MediaUri("content://gekka/2"))
        assertTrue(vm.uiState.value.spec.isReadyToExport)

        vm.selectLayout(CollageLayoutType.TRIPTYCH_STRIP)
        assertFalse(vm.uiState.value.spec.isReadyToExport)
        vm.assignPhotoToSlot(2, MediaUri("content://gekka/3"))
        assertTrue(vm.uiState.value.spec.isReadyToExport)

        vm.selectAspectRatio(CollageAspectRatio.STORY_9_16)
        vm.selectPaper(CollagePaperStyle.CREAM)
        vm.selectSpacing(CollageSpacing.TIGHT)
        vm.toggleFooterStamp()
        vm.exportCollage()
        advanceUntilIdle()

        assertEquals(mediaRepo.nextCollageUri, vm.uiState.value.exportedUri)
        assertEquals(CollageLayoutType.TRIPTYCH_STRIP, mediaRepo.lastExportedCollageSpec?.layout)
        assertEquals(CollagePaperStyle.CREAM, mediaRepo.lastExportedCollageSpec?.paper)
        assertEquals("GEKKA", mediaRepo.lastExportedCollageFooter)
    }

    @Test
    fun `sharing 3 photos into Collage auto-selects 3-slot editorial layout and unlocks export`() = runTest {
        val presetRepo = FakePresetRepository()
        val mediaRepo = FakeMediaRepository()
        val vm = CollageViewModel(
            initialSlotUris = listOf(
                MediaUri("content://share/1"),
                MediaUri("content://share/2"),
                MediaUri("content://share/3")
            ),
            observePresets = ObservePresetsUseCase(presetRepo),
            listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
            exportCollageUseCase = ExportCollageUseCase(presetRepo, mediaRepo),
            hasEnoughStorage = { true },
            loadLut = { null },
            loadSlotPreview = { null },
            loadThumbnail = { null },
            gradeBitmap = { bmp, _, _ -> bmp },
            ioDispatcher = mainDispatcherRule.dispatcher
        )

        assertEquals(CollageLayoutType.EDITORIAL_HERO_THREE, vm.uiState.value.spec.layout)
        assertTrue(vm.uiState.value.spec.isReadyToExport)
    }

    @Test
    fun `swapping slots exchanges URIs and clamped offsets cleanly`() = runTest {
        val presetRepo = FakePresetRepository()
        val mediaRepo = FakeMediaRepository()
        val vm = CollageViewModel(
            initialSlotUris = listOf(MediaUri("content://gekka/a")),
            observePresets = ObservePresetsUseCase(presetRepo),
            listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
            exportCollageUseCase = ExportCollageUseCase(presetRepo, mediaRepo),
            hasEnoughStorage = { true },
            loadLut = { null },
            loadSlotPreview = { null },
            loadThumbnail = { null },
            gradeBitmap = { bmp, _, _ -> bmp },
            ioDispatcher = mainDispatcherRule.dispatcher
        )

        vm.assignPhotoToSlot(1, MediaUri("content://gekka/b"))
        vm.updateSlotOffset(0, 0.4f, -2.0f)
        assertEquals(0.4f, vm.uiState.value.spec.activeSlotOffsets[0].offsetX, 0.001f)
        assertEquals(-1.0f, vm.uiState.value.spec.activeSlotOffsets[0].offsetY, 0.001f)

        vm.swapSlots(0, 1)
        assertEquals(MediaUri("content://gekka/b"), vm.uiState.value.spec.activeSlotUris[0])
        assertEquals(MediaUri("content://gekka/a"), vm.uiState.value.spec.activeSlotUris[1])
        assertEquals(0.4f, vm.uiState.value.spec.activeSlotOffsets[1].offsetX, 0.001f)

        vm.resetSlotOffset(1)
        assertEquals(0f, vm.uiState.value.spec.activeSlotOffsets[1].offsetX, 0.001f)
    }

    @Test
    fun `insufficient storage blocks export and emits storage feedback`() = runTest {
        val presetRepo = FakePresetRepository()
        val mediaRepo = FakeMediaRepository()
        val vm = CollageViewModel(
            initialSlotUris = listOf(MediaUri("content://gekka/a")),
            observePresets = ObservePresetsUseCase(presetRepo),
            listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
            exportCollageUseCase = ExportCollageUseCase(presetRepo, mediaRepo),
            hasEnoughStorage = { false },
            loadLut = { null },
            loadSlotPreview = { null },
            loadThumbnail = { null },
            gradeBitmap = { bmp, _, _ -> bmp },
            ioDispatcher = mainDispatcherRule.dispatcher
        )
        vm.assignPhotoToSlot(1, MediaUri("content://gekka/b"))
        vm.exportCollage()

        assertNull(vm.uiState.value.exportedUri)
        assertNotNull(vm.uiState.value.feedback)
        assertEquals(CollageFeedback.INSUFFICIENT_STORAGE, vm.uiState.value.feedback)
    }
}
