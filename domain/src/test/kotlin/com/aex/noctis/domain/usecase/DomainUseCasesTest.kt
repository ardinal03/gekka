package com.aex.noctis.domain.usecase

import com.aex.noctis.domain.model.AppSettings
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.DeviceTier
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.repository.MediaRepository
import com.aex.noctis.domain.repository.PresetRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.InputStream

class DomainUseCasesTest {

    private class FakePresetRepository : PresetRepository {
        private val _presets = MutableStateFlow(BuiltInPresets.ALL)
        override val presets: StateFlow<List<CameraPreset>> = _presets
        private val _settings = MutableStateFlow(AppSettings())
        override val settings: StateFlow<AppSettings> = _settings

        var lastSavedPreset: CameraPreset? = null

        override fun toggleFavorite(presetId: String) {
            _presets.value = _presets.value.map {
                if (it.id == presetId) it.copy(isFavorite = !it.isFavorite) else it
            }
        }

        override fun saveCustomPreset(
            name: String,
            taglineId: String,
            grade: ColorGradeParams,
            hardware: HardwareRecipe,
            lutAssetPath: String?
        ): CameraPreset {
            val created = CameraPreset(
                id = "custom_1",
                name = name,
                taglineId = taglineId,
                category = PresetCategory.CUSTOM,
                grade = grade,
                hardware = hardware,
                lutAssetPath = lutAssetPath,
                isBuiltIn = false,
                isFavorite = true
            )
            lastSavedPreset = created
            _presets.value = listOf(created) + _presets.value
            return created
        }

        override fun renameCustomPreset(presetId: String, newName: String): Boolean = true
        override fun deleteCustomPreset(presetId: String): Boolean = true
        override fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset =
            error("unused")
        override fun loadLut(lutAssetPath: String): CubeLutData? = null
        override fun updateSettings(transform: (AppSettings) -> AppSettings) {
            _settings.value = transform(_settings.value)
        }
    }

    private class FakeMediaRepository : MediaRepository {
        var lastExportedGrade: ResolvedShaderGrade? = null
        var lastPresetName: String? = null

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
        ): MediaUri {
            lastExportedGrade = grade
            lastPresetName = presetName
            return MediaUri("content://media/external/images/media/888")
        }

        override suspend fun exportGradedPhoto(
            sourceUri: MediaUri,
            grade: ResolvedShaderGrade,
            lutData: CubeLutData?,
            presetName: String,
            frameConfig: SignatureFrameConfig,
            deviceMarketingName: String,
            dateStampText: String?
        ): MediaUri {
            lastExportedGrade = grade
            lastPresetName = presetName
            return MediaUri("content://media/external/images/media/999")
        }

        override fun createPendingVideoUri(presetSlug: String): MediaUri? = null
        override fun commitPendingVideo(uri: MediaUri) = Unit
        override fun discardPendingVideo(uri: MediaUri) = Unit
    }

    @Test
    fun `SaveCustomPresetUseCase bakes human slider tweaks into saved preset`() {
        val repo = FakePresetRepository()
        val useCase = SaveCustomPresetUseCase(repo)

        val saved = useCase(
            name = "Hangat Sore",
            basePreset = BuiltInPresets.DOCU_NEUTRAL,
            tweak = SimpleTweak(intensity = 1f, brightness = 0.5f, warmth = 1.0f, clarity = -0.5f)
        )

        assertEquals("Hangat Sore", saved.name)
        assertEquals(BuiltInPresets.DOCU_NEUTRAL.grade.warmth + 0.45f, saved.grade.warmth, 0.001f)
        assertNotNull(repo.lastSavedPreset)
    }

    @Test
    fun `ExportGradedPhotoUseCase resolves shader grade and delegates to MediaRepository`() = runTest {
        val presetRepo = FakePresetRepository()
        val mediaRepo = FakeMediaRepository()
        val exportUseCase = ExportGradedPhotoUseCase(presetRepo, mediaRepo)

        val result = exportUseCase(
            sourceUri = MediaUri("content://media/external/images/media/1"),
            preset = BuiltInPresets.CINE_800T,
            tweak = SimpleTweak(intensity = 0.8f, warmth = 0.5f),
            frameConfig = SignatureFrameConfig(enabled = true),
            deviceMarketingName = "Galaxy S25 Ultra"
        )

        assertEquals(MediaUri("content://media/external/images/media/999"), result)
        assertEquals("Cine 800T", mediaRepo.lastPresetName)
        assertEquals(0.8f, mediaRepo.lastExportedGrade?.intensity ?: 0f, 0.001f)
    }

    @Test
    fun `GetDeviceIdentityUseCase classifies S25 Ultra cleanly`() {
        val useCase = GetDeviceIdentityUseCase()
        val identity = useCase("samsung", "SM-S938B")
        assertEquals(DeviceTier.HERO_S25_ULTRA, identity.tier)
    }
}
