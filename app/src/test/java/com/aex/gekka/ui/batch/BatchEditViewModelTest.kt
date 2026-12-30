package com.aex.gekka.ui.batch

import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.usecase.BatchExportPhotosUseCase
import com.aex.gekka.domain.usecase.ListGalleryPhotosUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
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
class BatchEditViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val testDevice = DeviceTierClassifier.classify("samsung", "SM-A736B")

    private fun createVm(
        initialUris: List<MediaUri> = listOf(MediaUri("content://p/1"), MediaUri("content://p/2")),
        hasStorage: Boolean = true,
        presetRepo: FakePresetRepository = FakePresetRepository(),
        mediaRepo: FakeMediaRepository = FakeMediaRepository()
    ): BatchEditViewModel = BatchEditViewModel(
        initialUris = initialUris,
        deviceIdentity = testDevice,
        observePresets = ObservePresetsUseCase(presetRepo),
        observeAppSettings = ObserveAppSettingsUseCase(presetRepo),
        listGalleryPhotos = ListGalleryPhotosUseCase(mediaRepo),
        batchExportPhotos = BatchExportPhotosUseCase(presetRepo, mediaRepo, mainDispatcherRule.dispatcher),
        hasEnoughStorage = { hasStorage },
        loadLut = { null },
        loadOriginalPreview = { null },
        loadThumbnail = { null },
        loadPhotoDateTakenMs = { 1_700_000_000_000L },
        renderPreview = { bmp, _, _, _, _, _, _, _ -> bmp },
        ioDispatcher = mainDispatcherRule.dispatcher
    )

    @Test
    fun `clamps added photos at 20 and emits max-limit feedback`() = runTest {
        val vm = createVm(initialUris = emptyList())
        advanceUntilIdle()

        val twentyThree = (1..23).map { MediaUri("content://batch/$it") }
        vm.addPhotos(twentyThree)
        advanceUntilIdle()

        assertEquals(GekkaConstants.Storage.MAX_BATCH_PHOTOS, vm.uiState.value.photoUris.size)
        assertEquals(BatchFeedback.MAX_LIMIT_REACHED, vm.uiState.value.feedback)
    }

    @Test
    fun `removing active photo shifts selection safely and toggles effects cleanly`() = runTest {
        val vm = createVm()
        advanceUntilIdle()

        vm.selectPhoto(1)
        assertEquals(1, vm.uiState.value.selectedIndex)
        vm.removePhotoAt(1)
        assertEquals(0, vm.uiState.value.selectedIndex)
        assertEquals(1, vm.uiState.value.photoUris.size)

        val initialGrain = vm.uiState.value.opticalFx.grain
        vm.cycleGrain()
        assertTrue(vm.uiState.value.opticalFx.grain != initialGrain)
        vm.updateSignatureFrame(enabled = true, style = SignatureFrameStyle.POLAROID)
        assertTrue(vm.uiState.value.signatureFrame.enabled)
        assertEquals(SignatureFrameStyle.POLAROID, vm.uiState.value.signatureFrame.style)
    }

    @Test
    fun `batch export saves all photos serially and updates exportResult`() = runTest {
        val vm = createVm()
        advanceUntilIdle()

        vm.startBatchExport()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isExporting)
        val result = vm.uiState.value.exportResult
        assertNotNull(result)
        assertEquals(2, result!!.savedUris.size)
        assertEquals(0, result.failedCount)
        assertFalse(result.cancelled)
    }

    @Test
    fun `low storage blocks batch export with LOW_STORAGE feedback`() = runTest {
        val vm = createVm(hasStorage = false)
        advanceUntilIdle()

        vm.startBatchExport()
        advanceUntilIdle()

        assertNull(vm.uiState.value.exportResult)
        assertEquals(BatchFeedback.LOW_STORAGE, vm.uiState.value.feedback)
    }
}
