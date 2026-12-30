package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.BatchExportProgress
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.GekkaConstants
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.ShareIntentRoute
import com.aex.gekka.domain.model.ShareIntentRoutingPolicy
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

class BatchAndSharePolicyTest {

    @Test
    fun `routes empty, single, 2-3 choice, and 4+ clamped batch share intents`() {
        assertEquals(ShareIntentRoute.None, ShareIntentRoutingPolicy.resolve(emptyList()))
        assertEquals(
            ShareIntentRoute.None,
            ShareIntentRoutingPolicy.resolve(listOf(MediaUri("  "), MediaUri("")))
        )

        val one = listOf(MediaUri("content://a"), MediaUri("content://a"))
        assertEquals(ShareIntentRoute.SingleEditor(MediaUri("content://a")), ShareIntentRoutingPolicy.resolve(one))

        val two = listOf(MediaUri("content://1"), MediaUri("content://2"))
        assertEquals(ShareIntentRoute.ChooseCollageOrBatch(two), ShareIntentRoutingPolicy.resolve(two))

        val three = listOf(MediaUri("content://1"), MediaUri("content://2"), MediaUri("content://3"))
        assertEquals(ShareIntentRoute.ChooseCollageOrBatch(three), ShareIntentRoutingPolicy.resolve(three))

        val twentyFive = (1..25).map { MediaUri("content://photo/$it") }
        val route = ShareIntentRoutingPolicy.resolve(twentyFive) as ShareIntentRoute.BatchStudio
        assertEquals(GekkaConstants.Storage.MAX_BATCH_PHOTOS, route.uris.size)
        assertEquals(5, route.truncatedCount)
    }

    @Test
    fun `batch export loads LUT once, emits serial progress, handles failures and cancellation`() = runBlocking {
        val fakePresets = StubPresetRepo()
        val fakeMedia = StubMediaRepo(failOnUri = MediaUri("content://2"))
        val useCase = BatchExportPhotosUseCase(fakePresets, fakeMedia)

        val progressEvents = mutableListOf<BatchExportProgress>()
        var cancelRequested = false

        val result = useCase(
            sourceUris = listOf(
                MediaUri("content://1"),
                MediaUri("content://2"),
                MediaUri("content://3"),
                MediaUri("content://4")
            ),
            preset = BuiltInPresets.DEFAULT,
            tweak = SimpleTweak(),
            opticalFx = OpticalFxState(dateStampEnabled = true),
            frameConfig = SignatureFrameConfig(),
            deviceMarketingName = "Galaxy A73 5G",
            resolveDateStamp = { "'26 12 30" },
            isCancelled = { cancelRequested },
            onProgress = { progress ->
                progressEvents += progress
                if (progress.completedCount == 3) cancelRequested = true
            }
        )

        assertEquals(1, fakePresets.lutLoadCount)
        assertTrue(result.cancelled)
        assertEquals(2, result.savedUris.size)
        assertEquals(1, result.failedCount)
        assertEquals(3, progressEvents.size)
        assertEquals(3, progressEvents.last().completedCount)
        assertEquals(4, progressEvents.last().totalCount)
        assertEquals("'26 12 30", fakeMedia.lastDateStamp)
    }

    private class StubPresetRepo : PresetRepository {
        var lutLoadCount = 0
        override val presets: StateFlow<List<CameraPreset>> = MutableStateFlow(BuiltInPresets.ALL)
        override val settings: StateFlow<AppSettings> = MutableStateFlow(AppSettings())
        override fun toggleFavorite(presetId: String) = Unit
        override fun saveCustomPreset(
            name: String,
            taglineId: String,
            grade: ColorGradeParams,
            hardware: HardwareRecipe,
            lutAssetPath: String?
        ): CameraPreset = BuiltInPresets.DEFAULT
        override fun renameCustomPreset(presetId: String, newName: String): Boolean = true
        override fun deleteCustomPreset(presetId: String): Boolean = true
        override fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset =
            BuiltInPresets.DEFAULT
        override fun loadLut(lutAssetPath: String): CubeLutData? {
            lutLoadCount += 1
            return null
        }
        override fun updateSettings(transform: (AppSettings) -> AppSettings) = Unit
    }

    private class StubMediaRepo(private val failOnUri: MediaUri? = null) : MediaRepository {
        var lastDateStamp: String? = null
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
        ): MediaUri? {
            lastDateStamp = dateStampText
            if (sourceUri == failOnUri) return null
            return MediaUri("content://saved/${sourceUri.value.substringAfterLast('/')}")
        }

        override fun createPendingVideoUri(presetSlug: String): MediaUri? = null
        override fun commitPendingVideo(uri: MediaUri): Boolean = true
        override fun discardPendingVideo(uri: MediaUri) = Unit
    }
}
