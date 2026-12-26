package com.aex.noctis.data.local

import com.aex.noctis.domain.model.AppSettings
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.NoctisConstants.Storage
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.CubeLutParser
import com.aex.noctis.domain.repository.PresetRepository
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.InputStream
import java.util.UUID

private data class PresetCatalogSnapshot(
    val favorites: List<String> = emptyList(),
    val customPresets: List<CameraPreset> = emptyList()
)

/**
 * 100% offline implementation of [PresetRepository]:
 * - Persists custom presets & favorites atomically using Gson (`noctis_presets.json`).
 * - Persists user preferences reactively via Jetpack DataStore ([NoctisSettingsDataStore]).
 * - Stores imported `.cube` 3D LUT files safely inside app-internal `luts/`.
 */
class LocalPresetRepository(
    private val rootDir: File,
    private val settingsDataStore: NoctisSettingsDataStore = NoctisSettingsDataStore.createForFile(
        File(rootDir, Storage.SETTINGS_DATASTORE_FILE)
    ),
    private val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : PresetRepository {

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val storeFile = File(rootDir, Storage.PRESET_CATALOG_FILE)
    private val lutsDir = File(rootDir, Storage.LUTS_SUBDIR)

    private val favoriteIds = mutableSetOf<String>()
    private val customPresets = mutableListOf<CameraPreset>()

    private val _presets = MutableStateFlow<List<CameraPreset>>(emptyList())
    override val presets: StateFlow<List<CameraPreset>> = _presets.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        rootDir.mkdirs()
        lutsDir.mkdirs()
        loadCatalogFromDisk()
        _settings.value = runBlocking { settingsDataStore.settingsFlow.first() }
        emitPresets()

        ioScope.launch {
            settingsDataStore.settingsFlow.collect { latest ->
                _settings.value = latest
            }
        }
    }

    override fun toggleFavorite(presetId: String) {
        if (!favoriteIds.add(presetId)) {
            favoriteIds.remove(presetId)
        }
        persistCatalogAndEmit()
    }

    override fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe,
        lutAssetPath: String?
    ): CameraPreset {
        val cleanName = name.trim().ifEmpty { Storage.DEFAULT_CUSTOM_PRESET_NAME }
        val cleanTagline = taglineId.trim()
        val preset = CameraPreset(
            id = "${Storage.CUSTOM_PRESET_ID_PREFIX}${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            taglineId = cleanTagline,
            category = PresetCategory.CUSTOM,
            grade = grade,
            hardware = hardware,
            lutAssetPath = lutAssetPath,
            isBuiltIn = false,
            isFavorite = true
        )
        customPresets.add(0, preset)
        favoriteIds.add(preset.id)
        persistCatalogAndEmit()
        return preset
    }

    override fun renameCustomPreset(presetId: String, newName: String): Boolean {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return false
        val index = customPresets.indexOfFirst { it.id == presetId }
        if (index < 0) return false
        customPresets[index] = customPresets[index].copy(name = cleanName)
        persistCatalogAndEmit()
        return true
    }

    override fun deleteCustomPreset(presetId: String): Boolean {
        val index = customPresets.indexOfFirst { it.id == presetId }
        if (index < 0) return false
        val removed = customPresets.removeAt(index)
        favoriteIds.remove(presetId)
        removed.lutAssetPath?.let { path ->
            val lutFile = File(path)
            if (lutFile.exists() && lutFile.parentFile == lutsDir) {
                lutFile.delete()
            }
        }
        if (_settings.value.lastSelectedPresetId == presetId) {
            updateSettings { it.copy(lastSelectedPresetId = BuiltInPresets.LEICA_NATURAL.id) }
        }
        persistCatalogAndEmit()
        return true
    }

    override fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset {
        val rawText = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val parsed = CubeLutParser.parse(rawText)
        val lutFile = File(
            lutsDir,
            "${Storage.LUT_FILE_PREFIX}${UUID.randomUUID().toString().take(8)}${Storage.LUT_FILE_EXT}"
        )
        lutFile.writeText(rawText, Charsets.UTF_8)

        val resolvedName = presetName?.trim()?.takeIf { it.isNotEmpty() }
            ?: parsed.title?.takeIf { it.isNotEmpty() }
            ?: Storage.DEFAULT_CUSTOM_LUT_NAME

        return saveCustomPreset(
            name = resolvedName,
            taglineId = "",
            grade = ColorGradeParams(),
            hardware = HardwareRecipe(reduceEdgeSharpening = true),
            lutAssetPath = lutFile.absolutePath
        )
    }

    override fun loadLut(lutAssetPath: String): CubeLutData? {
        val file = File(lutAssetPath)
        if (!file.exists()) return null
        return runCatching {
            file.inputStream().use { CubeLutParser.parse(it) }
        }.getOrNull()
    }

    override fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        runBlocking { settingsDataStore.write(updated) }
    }

    private fun persistCatalogAndEmit() {
        saveCatalogToDisk()
        emitPresets()
    }

    private fun emitPresets() {
        val builtIns = BuiltInPresets.ALL.map { preset ->
            preset.copy(isFavorite = preset.id in favoriteIds)
        }
        val customs = customPresets.map { preset ->
            preset.copy(isFavorite = preset.id in favoriteIds)
        }
        _presets.value = customs + builtIns
    }

    private fun loadCatalogFromDisk() {
        if (!storeFile.exists()) {
            BuiltInPresets.ALL.filter { it.isFavorite }.forEach { favoriteIds.add(it.id) }
            return
        }

        runCatching {
            val snapshot = gson.fromJson(storeFile.readText(Charsets.UTF_8), PresetCatalogSnapshot::class.java)
            if (snapshot != null) {
                favoriteIds.clear()
                favoriteIds.addAll(snapshot.favorites)
                customPresets.clear()
                customPresets.addAll(snapshot.customPresets.map { it.copy(isBuiltIn = false) })
            }
        }
    }

    private fun saveCatalogToDisk() {
        val snapshot = PresetCatalogSnapshot(
            favorites = favoriteIds.toList(),
            customPresets = customPresets.toList()
        )
        val tempFile = File(rootDir, Storage.PRESET_CATALOG_TEMP_FILE)
        tempFile.writeText(gson.toJson(snapshot), Charsets.UTF_8)
        if (!tempFile.renameTo(storeFile)) {
            tempFile.copyTo(storeFile, overwrite = true)
            tempFile.delete()
        }
    }
}
