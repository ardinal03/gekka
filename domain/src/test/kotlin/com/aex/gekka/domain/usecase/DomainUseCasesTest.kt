package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.DeviceTier
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

        override suspend fun toggleFavorite(presetId: String) {
            _presets.value = _presets.value.map {
                if (it.id == presetId) it.copy(isFavorite = !it.isFavorite) else it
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
                id = "custom_1",
                name = name,
                taglineId = taglineId,
                category = PresetCategory.CUSTOM,
                grade = grade,
                hardware = hardware,
                defaultOpticalFx = defaultOpticalFx,
                lutAssetPath = lutAssetPath,
                isBuiltIn = false,
                isFavorite = true
            )
            lastSavedPreset = created
            _presets.value = listOf(created) + _presets.value
            return created
        }

        override suspend fun renameCustomPreset(presetId: String, newName: String): Boolean = true
        override suspend fun deleteCustomPreset(presetId: String): Boolean = true
        override suspend fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset =
            error("unused")
        override suspend fun loadLut(lutAssetPath: String): CubeLutData? = null
        override fun updateSettings(transform: (AppSettings) -> AppSettings) {
            _settings.value = transform(_settings.value)
        }
    }

    @Suppress("unused", "SameReturnValue")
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
            dateStampText: String?,
            cropTransform: PhotoCropTransform
        ): MediaUri {
            lastExportedGrade = grade
            lastPresetName = presetName
            return MediaUri("content://media/external/images/media/999")
        }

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
        ): MediaUri = saveCapturedJpeg(
            jpegBytes, grade, lutData, presetName, frameConfig, deviceMarketingName, aspectRatio, dateStampText
        )

        override fun hasEnoughStorageBytes(minBytes: Long): Boolean = true

        override fun createPendingVideoUri(presetSlug: String): MediaUri? = null
        override fun commitPendingVideo(uri: MediaUri): Boolean = true
        override fun discardPendingVideo(uri: MediaUri) = Unit
    }

    @Test
    fun `SaveCustomPresetUseCase bakes human slider tweaks into saved preset`() = runTest {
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
    fun `SaveCustomPresetUseCase preserves cube LUT intensity and Optical FX identically on reload`() = runTest {
        val repo = FakePresetRepository()
        val useCase = SaveCustomPresetUseCase(repo)
        val lutPreset = CameraPreset(
            id = "custom_lut_base",
            name = "My Film LUT",
            taglineId = "",
            category = PresetCategory.CUSTOM,
            grade = ColorGradeParams(),
            lutAssetPath = "luts/my_film.cube",
            isBuiltIn = false
        )
        val tweak = SimpleTweak(intensity = 0.35f, brightness = 0.2f, warmth = 0.3f)
        val fx = OpticalFxState(grain = GrainLevel.COARSE, glowEnabled = true, dateStampEnabled = true)

        val expectedBeforeSave = SliderMapper.resolveGrade(lutPreset, tweak, fx)
        val saved = useCase(
            name = "Soft Film",
            basePreset = lutPreset,
            tweak = tweak,
            opticalFx = fx
        )
        val reloaded = SliderMapper.resolveGrade(saved, SimpleTweak.DEFAULT, saved.defaultOpticalFx)

        assertEquals(expectedBeforeSave, reloaded)
        assertEquals(false, saved.defaultOpticalFx.dateStampEnabled)
        assertEquals("luts/my_film.cube", saved.lutAssetPath)
    }

    @Test
    fun `SaveCustomPresetUseCase at zero intensity saves neutral preset without LUT or Optical FX`() = runTest {
        val repo = FakePresetRepository()
        val useCase = SaveCustomPresetUseCase(repo)

        val saved = useCase(
            name = "Zeroed",
            basePreset = BuiltInPresets.CINE_800T.copy(lutAssetPath = "luts/cine.cube"),
            tweak = SimpleTweak(intensity = 0f),
            opticalFx = OpticalFxState(grain = GrainLevel.COARSE, glowEnabled = true)
        )

        assertEquals(ColorGradeParams(), saved.grade)
        assertEquals(OpticalFxState.OFF, saved.defaultOpticalFx)
        assertEquals(null, saved.lutAssetPath)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `ExportGradedPhotoUseCase resolves shader grade and delegates to MediaRepository`() = runTest {
        val presetRepo = FakePresetRepository()
        val mediaRepo = FakeMediaRepository()
        val exportUseCase = ExportGradedPhotoUseCase(presetRepo, mediaRepo, UnconfinedTestDispatcher(testScheduler))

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
