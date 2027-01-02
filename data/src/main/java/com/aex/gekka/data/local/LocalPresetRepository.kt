package com.aex.gekka.data.local

import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.LegacyPresetIdMigrator
import com.aex.gekka.domain.repository.PresetRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * Non-blocking, crash-resilient implementation of [PresetRepository]:
 * - Hydrates disk catalog asynchronously on [ioDispatcher] (`init` never blocks caller thread).
 * - Synchronizes catalog mutations & LUT cache population via [Mutex] with rollback on write failure.
 * - Deduplicates concurrent LUT misses (single-flight) and verifies ownership before caching.
 */
internal class LocalPresetRepository(
    rootDir: File,
    settingsDataStore: GekkaSettingsDataStore,
    ioScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    bundledLutOpener: ((String) -> InputStream?)? = null
) : PresetRepository {

    private val diskStore = PresetCatalogDiskStore(rootDir, bundledLutOpener)
    private val lutCache = BoundedLutCache()
    private val catalogMutex = Mutex()
    private val lutFlightLock = Any()
    private val inFlightLutLoads = HashMap<String, CompletableDeferred<CubeLutData?>>()
    private val settingsCoordinator = SettingsSyncCoordinator(settingsDataStore, ioScope)

    private val favoriteIds = mutableSetOf<String>()
    private val customPresets = mutableListOf<CameraPreset>()
    private var hydrated = false

    private val _presets = kotlinx.coroutines.flow.MutableStateFlow(BuiltInPresets.ALL)
    override val presets: StateFlow<List<CameraPreset>> = _presets

    override val settings: StateFlow<AppSettings> = settingsCoordinator.settings

    init {
        ioScope.launch {
            catalogMutex.withLock {
                ensureHydratedLocked()
                emitPresetsLocked()
            }
        }
    }

    override suspend fun toggleFavorite(presetId: String): Unit = withContext(ioDispatcher) {
        catalogMutex.withLock {
            ensureHydratedLocked()
            val prevFavorites = favoriteIds.toList()
            if (!favoriteIds.add(presetId)) {
                favoriteIds.remove(presetId)
            }
            if (!persistAndEmitLocked()) {
                favoriteIds.clear()
                favoriteIds.addAll(prevFavorites)
                emitPresetsLocked()
            }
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
    ): CameraPreset = withContext(ioDispatcher) {
        val normalizedLut = lutAssetPath?.let(diskStore::normalizeLutPath)
        val preset = CameraPreset(
            id = "${Storage.CUSTOM_PRESET_ID_PREFIX}${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifEmpty { Storage.DEFAULT_CUSTOM_PRESET_NAME },
            taglineId = taglineId.trim(),
            category = PresetCategory.CUSTOM,
            grade = grade.clamped(),
            hardware = hardware,
            defaultOpticalFx = defaultOpticalFx.copy(dateStampEnabled = false),
            lutAssetPath = normalizedLut,
            isBuiltIn = false,
            isFavorite = true
        )
        catalogMutex.withLock {
            ensureHydratedLocked()
            val prevFavorites = favoriteIds.toList()
            customPresets.add(0, preset)
            favoriteIds.add(preset.id)
            if (!persistAndEmitLocked()) {
                customPresets.removeAt(0)
                favoriteIds.clear()
                favoriteIds.addAll(prevFavorites)
                emitPresetsLocked()
                throw IOException("Failed to persist custom preset catalog.")
            }
        }
        preset
    }

    override suspend fun renameCustomPreset(presetId: String, newName: String): Boolean =
        withContext(ioDispatcher) {
            val cleanName = newName.trim()
            if (cleanName.isEmpty()) return@withContext false
            catalogMutex.withLock {
                ensureHydratedLocked()
                val index = customPresets.indexOfFirst { it.id == presetId }
                if (index < 0) return@withContext false
                val previous = customPresets[index]
                customPresets[index] = previous.copy(name = cleanName)
                if (!persistAndEmitLocked()) {
                    customPresets[index] = previous
                    emitPresetsLocked()
                    return@withContext false
                }
                true
            }
        }

    override suspend fun deleteCustomPreset(presetId: String): Boolean = withContext(ioDispatcher) {
        val deleted = catalogMutex.withLock {
            ensureHydratedLocked()
            val index = customPresets.indexOfFirst { it.id == presetId }
            if (index < 0) return@withLock false
            val removed = customPresets.removeAt(index)
            val prevFavorites = favoriteIds.toList()
            favoriteIds.remove(presetId)
            if (!persistAndEmitLocked()) {
                customPresets.add(index, removed)
                favoriteIds.clear()
                favoriteIds.addAll(prevFavorites)
                emitPresetsLocked()
                return@withLock false
            }
            val lutPath = removed.lutAssetPath
            if (lutPath != null &&
                !Storage.isBundledLutPath(lutPath) &&
                customPresets.none { it.lutAssetPath == lutPath }
            ) {
                diskStore.deleteOwnedLutIfPresent(lutPath)
                lutCache.remove(lutPath)
            }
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
        deleted
    }

    override suspend fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset =
        withContext(ioDispatcher) {
            val [parsed, lutPath] = diskStore.storeValidatedCubeLut(inputStream)
            val resolvedName = presetName?.trim()?.takeIf { it.isNotEmpty() }
                ?: parsed.title?.takeIf { it.isNotEmpty() }
                ?: Storage.DEFAULT_CUSTOM_LUT_NAME

            try {
                saveCustomPreset(
                    name = resolvedName,
                    taglineId = "",
                    grade = ColorGradeParams(),
                    hardware = HardwareRecipe(reduceEdgeSharpening = true),
                    lutAssetPath = lutPath
                )
            } catch (e: IOException) {
                diskStore.deleteOwnedLutIfPresent(lutPath)
                throw e
            }
        }

    override suspend fun loadLut(lutAssetPath: String): CubeLutData? = withContext(ioDispatcher) {
        lutCache.get(lutAssetPath)?.let { return@withContext it }
        val [deferred, isLeader] = synchronized(lutFlightLock) {
            val existing = inFlightLutLoads[lutAssetPath]
            if (existing != null) {
                existing to false
            } else {
                CompletableDeferred<CubeLutData?>().also { inFlightLutLoads[lutAssetPath] = it } to true
            }
        }
        if (!isLeader) return@withContext deferred.await()

        try {
            val loaded = diskStore.loadCubeLut(lutAssetPath)
            val cached = if (loaded != null) {
                catalogMutex.withLock {
                    ensureHydratedLocked()
                    val stillOwned = Storage.isBundledLutPath(lutAssetPath) ||
                        customPresets.any { it.lutAssetPath == lutAssetPath }
                    if (stillOwned) {
                        lutCache.put(lutAssetPath, loaded)
                        loaded
                    } else {
                        null
                    }
                }
            } else {
                null
            }
            deferred.complete(cached)
            cached
        } finally {
            synchronized(lutFlightLock) {
                if (inFlightLutLoads[lutAssetPath] === deferred) {
                    inFlightLutLoads.remove(lutAssetPath)
                }
            }
            if (!deferred.isCompleted) {
                deferred.complete(null)
            }
        }
    }

    override fun updateSettings(transform: (AppSettings) -> AppSettings) =
        settingsCoordinator.updateSettings(transform)

    internal suspend fun awaitSettingsSync() {
        settingsCoordinator.awaitSync()
        withContext(ioDispatcher) {
            catalogMutex.withLock {
                ensureHydratedLocked()
                emitPresetsLocked()
            }
        }
    }

    private fun ensureHydratedLocked() {
        if (hydrated) return
        val snapshot = diskStore.readSnapshot()
        if (snapshot == null) {
            customPresets.clear()
            favoriteIds.clear()
            BuiltInPresets.ALL.filter { it.isFavorite }.forEach { favoriteIds.add(it.id) }
        } else {
            favoriteIds.clear()
            favoriteIds.addAll(LegacyPresetIdMigrator.migrateSet(snapshot.favorites))
            customPresets.clear()
            customPresets.addAll(snapshot.customPresets)
        }
        hydrated = true
    }

    private fun persistAndEmitLocked(): Boolean {
        val persisted = try {
            diskStore.writeSnapshot(favoriteIds.toList(), customPresets.toList())
            true
        } catch (e: IOException) {
            Timber.w(e, "Failed to persist preset snapshot; rolling back in-memory state")
            false
        } catch (e: SerializationException) {
            Timber.w(e, "Failed to serialize preset snapshot; rolling back in-memory state")
            false
        }
        if (persisted) {
            emitPresetsLocked()
        }
        return persisted
    }

    private fun emitPresetsLocked() {
        val builtIns = BuiltInPresets.ALL.map { it.copy(isFavorite = it.id in favoriteIds) }
        val customs = customPresets.map { it.copy(isFavorite = it.id in favoriteIds) }
        _presets.value = customs + builtIns
    }
}
