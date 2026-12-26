package com.aex.noctis.data.local

import com.aex.noctis.domain.model.AppSettings
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.NoctisConstants.Storage
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Thread-safe, non-blocking implementation of [PresetRepository] delegating catalog I/O to
 * [PresetCatalogDiskStore] and preferences persistence to [NoctisSettingsDataStore].
 */
class LocalPresetRepository(
    rootDir: File,
    private val settingsDataStore: NoctisSettingsDataStore = NoctisSettingsDataStore.createForFile(
        File(rootDir, Storage.SETTINGS_DATASTORE_FILE)
    ),
    private val ioScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : PresetRepository {

    private val diskStore = PresetCatalogDiskStore(rootDir)
    private val catalogLock = Any()
    private val settingsLock = Any()
    private val settingsWriteMutex = Mutex()
    @Volatile
    private var lastSettingsWriteJob: Job? = null

    private val favoriteIds = mutableSetOf<String>()
    private val customPresets = mutableListOf<CameraPreset>()

    private val _presets = MutableStateFlow<List<CameraPreset>>(emptyList())
    override val presets: StateFlow<List<CameraPreset>> = _presets.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        synchronized(catalogLock) {
            hydrateCatalogLocked()
            emitPresetsLocked()
        }
        ioScope.launch {
            settingsDataStore.settingsFlow.collect { latest ->
                _settings.value = latest
            }
        }
    }

    override fun toggleFavorite(presetId: String) {
        synchronized(catalogLock) {
            if (!favoriteIds.add(presetId)) {
                favoriteIds.remove(presetId)
            }
            persistAndEmitLocked()
        }
    }

    override fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe,
        lutAssetPath: String?
    ): CameraPreset = synchronized(catalogLock) {
        val preset = CameraPreset(
            id = "${Storage.CUSTOM_PRESET_ID_PREFIX}${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifEmpty { Storage.DEFAULT_CUSTOM_PRESET_NAME },
            taglineId = taglineId.trim(),
            category = PresetCategory.CUSTOM,
            grade = grade,
            hardware = hardware,
            lutAssetPath = lutAssetPath,
            isBuiltIn = false,
            isFavorite = true
        )
        customPresets.add(0, preset)
        favoriteIds.add(preset.id)
        persistAndEmitLocked()
        preset
    }

    override fun renameCustomPreset(presetId: String, newName: String): Boolean = synchronized(catalogLock) {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return false
        val index = customPresets.indexOfFirst { it.id == presetId }
        if (index < 0) return false
        customPresets[index] = customPresets[index].copy(name = cleanName)
        persistAndEmitLocked()
        true
    }

    override fun deleteCustomPreset(presetId: String): Boolean {
        var resetSelected = false
        val deleted = synchronized(catalogLock) {
            val index = customPresets.indexOfFirst { it.id == presetId }
            if (index < 0) return@synchronized false
            val removed = customPresets.removeAt(index)
            favoriteIds.remove(presetId)
            diskStore.deleteOwnedLutIfPresent(removed.lutAssetPath)
            resetSelected = (_settings.value.lastSelectedPresetId == presetId)
            persistAndEmitLocked()
            true
        }
        if (deleted && resetSelected) {
            updateSettings { it.copy(lastSelectedPresetId = BuiltInPresets.LEICA_NATURAL.id) }
        }
        return deleted
    }

    override fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset {
        val (parsed, lutPath) = diskStore.storeValidatedCubeLut(inputStream)
        val resolvedName = presetName?.trim()?.takeIf { it.isNotEmpty() }
            ?: parsed.title?.takeIf { it.isNotEmpty() }
            ?: Storage.DEFAULT_CUSTOM_LUT_NAME

        return saveCustomPreset(
            name = resolvedName,
            taglineId = "",
            grade = ColorGradeParams(),
            hardware = HardwareRecipe(reduceEdgeSharpening = true),
            lutAssetPath = lutPath
        )
    }

    override fun loadLut(lutAssetPath: String): CubeLutData? = diskStore.loadCubeLut(lutAssetPath)

    override fun updateSettings(transform: (AppSettings) -> AppSettings) {
        synchronized(settingsLock) {
            _settings.value = transform(_settings.value)
        }
        lastSettingsWriteJob = ioScope.launch {
            settingsWriteMutex.withLock {
                val latestSnapshot = synchronized(settingsLock) { _settings.value }
                settingsDataStore.write(latestSnapshot)
            }
        }
    }

    internal suspend fun awaitSettingsSync() {
        lastSettingsWriteJob?.join()
        _settings.value = settingsDataStore.settingsFlow.first()
    }

    private fun hydrateCatalogLocked() {
        val snapshot = diskStore.readSnapshot()
        if (snapshot == null) {
            customPresets.clear()
            favoriteIds.clear()
            BuiltInPresets.ALL.filter { it.isFavorite }.forEach { favoriteIds.add(it.id) }
            return
        }
        favoriteIds.clear()
        snapshot.favorites?.let { favoriteIds.addAll(it) }
        customPresets.clear()
        snapshot.customPresets?.let { list ->
            customPresets.addAll(list.map { it.copy(isBuiltIn = false) })
        }
    }

    private fun persistAndEmitLocked() {
        diskStore.writeSnapshot(favoriteIds.toList(), customPresets.toList())
        emitPresetsLocked()
    }

    private fun emitPresetsLocked() {
        val builtIns = BuiltInPresets.ALL.map { it.copy(isFavorite = it.id in favoriteIds) }
        val customs = customPresets.map { it.copy(isFavorite = it.id in favoriteIds) }
        _presets.value = customs + builtIns
    }
}
