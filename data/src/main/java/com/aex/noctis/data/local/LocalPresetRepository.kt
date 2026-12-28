package com.aex.noctis.data.local

import com.aex.noctis.domain.model.AppSettings
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.NoctisConstants.Storage
import com.aex.noctis.domain.model.OpticalFxState
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.LegacyPresetIdMigrator
import com.aex.noctis.domain.repository.PresetRepository
import kotlinx.coroutines.CoroutineExceptionHandler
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
import java.util.concurrent.atomic.AtomicInteger

/**
 * Thread-safe, crash-resilient implementation of [PresetRepository]:
 * - Routes settings mutations through atomic `NoctisSettingsDataStore.update` (zero cold-start clobber or lost updates).
 * - Reference-counts shared `.cube` LUT files before deletion.
 * - Guards all disk writes against `IOException` / storage-full crashes.
 */
class LocalPresetRepository(
    rootDir: File,
    private val settingsDataStore: NoctisSettingsDataStore = NoctisSettingsDataStore.createForFile(
        File(rootDir, Storage.SETTINGS_DATASTORE_FILE)
    ),
    private val ioScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
) : PresetRepository {

    private val diskStore = PresetCatalogDiskStore(rootDir)
    private val catalogLock = Any()
    private val settingsLock = Any()
    private val settingsWriteMutex = Mutex()
    private val pendingSettingsWrites = AtomicInteger(0)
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
                synchronized(settingsLock) {
                    if (pendingSettingsWrites.get() == 0) {
                        _settings.value = latest
                    }
                }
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
    ): CameraPreset = saveCustomPresetWithFx(
        name = name,
        taglineId = taglineId,
        grade = grade,
        hardware = hardware,
        defaultOpticalFx = OpticalFxState.OFF,
        lutAssetPath = lutAssetPath
    )

    override fun saveCustomPresetWithFx(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe,
        defaultOpticalFx: OpticalFxState,
        lutAssetPath: String?
    ): CameraPreset = synchronized(catalogLock) {
        val preset = CameraPreset(
            id = "${Storage.CUSTOM_PRESET_ID_PREFIX}${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifEmpty { Storage.DEFAULT_CUSTOM_PRESET_NAME },
            taglineId = taglineId.trim(),
            category = PresetCategory.CUSTOM,
            grade = grade,
            hardware = hardware,
            defaultOpticalFx = defaultOpticalFx.copy(dateStampEnabled = false),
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
        val deleted = synchronized(catalogLock) {
            val index = customPresets.indexOfFirst { it.id == presetId }
            if (index < 0) return@synchronized false
            val removed = customPresets.removeAt(index)
            favoriteIds.remove(presetId)
            // Only delete internal .cube LUT if no surviving derived custom preset still references it
            val lutPath = removed.lutAssetPath
            if (lutPath != null && customPresets.none { it.lutAssetPath == lutPath }) {
                diskStore.deleteOwnedLutIfPresent(lutPath)
            }
            persistAndEmitLocked()
            true
        }
        if (deleted) {
            updateSettings { current ->
                if (current.lastSelectedPresetId == presetId) {
                    current.copy(lastSelectedPresetId = BuiltInPresets.DEFAULT.id)
                } else {
                    current
                }
            }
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
        pendingSettingsWrites.incrementAndGet()
        synchronized(settingsLock) {
            _settings.value = transform(_settings.value)
        }
        lastSettingsWriteJob = ioScope.launch {
            try {
                settingsWriteMutex.withLock {
                    val persisted = runCatching { settingsDataStore.update(transform) }.getOrNull()
                    if (persisted != null) {
                        synchronized(settingsLock) {
                            if (pendingSettingsWrites.get() == 1) {
                                _settings.value = persisted
                            }
                        }
                    }
                }
            } finally {
                pendingSettingsWrites.decrementAndGet()
            }
        }
    }

    internal suspend fun awaitSettingsSync() {
        lastSettingsWriteJob?.join()
        val latest = settingsDataStore.settingsFlow.first()
        synchronized(settingsLock) {
            _settings.value = latest
        }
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
        favoriteIds.addAll(LegacyPresetIdMigrator.migrateSet(snapshot.favorites))
        customPresets.clear()
        customPresets.addAll(snapshot.customPresets)
    }

    private fun persistAndEmitLocked() {
        try {
            diskStore.writeSnapshot(favoriteIds.toList(), customPresets.toList())
        } catch (_: Exception) {
            // Best-effort persistence on storage-full (ENOSPC); keep in-memory state consistent
        }
        emitPresetsLocked()
    }

    private fun emitPresetsLocked() {
        val builtIns = BuiltInPresets.ALL.map { it.copy(isFavorite = it.id in favoriteIds) }
        val customs = customPresets.map { it.copy(isFavorite = it.id in favoriteIds) }
        _presets.value = customs + builtIns
    }
}
