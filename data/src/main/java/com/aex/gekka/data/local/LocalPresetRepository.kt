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
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Thread-safe, crash-resilient implementation of [PresetRepository]:
 * - Routes settings mutations through atomic `GekkaSettingsDataStore.update` (zero cold-start clobber or lost updates).
 * - Reference-counts shared `.cube` LUT files before deletion.
 * - Guards all disk writes against `IOException` / storage-full crashes.
 */
internal class LocalPresetRepository(
    rootDir: File,
    private val settingsDataStore: GekkaSettingsDataStore = GekkaSettingsDataStore.createForFile(
        File(rootDir, Storage.SETTINGS_DATASTORE_FILE)
    ),
    private val ioScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, err ->
            Timber.e(err, "Uncaught exception in LocalPresetRepository ioScope")
        }
    ),
    bundledLutOpener: ((String) -> InputStream?)? = null
) : PresetRepository {

    private sealed interface SettingsQueueOp {
        data class Transform(val fn: (AppSettings) -> AppSettings) : SettingsQueueOp
        data class Sync(val ack: CompletableDeferred<Unit>) : SettingsQueueOp
    }

    private val diskStore = PresetCatalogDiskStore(rootDir, bundledLutOpener)
    private val lutCache = BoundedLutCache()
    private val catalogLock = Any()
    private val settingsLock = Any()
    private val pendingSettingsWrites = AtomicInteger(0)
    private val settingsQueue = Channel<SettingsQueueOp>(Channel.UNLIMITED)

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
        ioScope.launch {
            for (op in settingsQueue) {
                when (op) {
                    is SettingsQueueOp.Transform -> {
                        val persisted = runSuspendCatching { settingsDataStore.update(op.fn) }
                            .onFailure { err ->
                                Timber.w(err, "Failed to persist settings update to DataStore")
                            }
                            .getOrNull()
                        synchronized(settingsLock) {
                            val remaining = pendingSettingsWrites.decrementAndGet().coerceAtLeast(0)
                            if (persisted != null && remaining == 0) {
                                _settings.value = persisted
                            }
                        }
                    }
                    is SettingsQueueOp.Sync -> op.ack.complete(Unit)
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
            val persisted = persistAndEmitLocked()
            // Only delete internal .cube LUT if snapshot persisted and no surviving custom preset references it.
            val lutPath = removed.lutAssetPath
            if (persisted &&
                lutPath != null &&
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

    override fun loadLut(lutAssetPath: String): CubeLutData? {
        lutCache.get(lutAssetPath)?.let { return it }
        val loaded = diskStore.loadCubeLut(lutAssetPath) ?: return null
        lutCache.put(lutAssetPath, loaded)
        return loaded
    }

    override fun updateSettings(transform: (AppSettings) -> AppSettings) {
        synchronized(settingsLock) {
            pendingSettingsWrites.incrementAndGet()
            _settings.value = transform(_settings.value)
            // Enqueue inside settingsLock so DataStore write order matches _settings state order strictly.
            settingsQueue.trySend(SettingsQueueOp.Transform(transform))
        }
    }

    internal suspend fun awaitSettingsSync() {
        val ack = CompletableDeferred<Unit>()
        settingsQueue.send(SettingsQueueOp.Sync(ack))
        ack.await()
        val latest = settingsDataStore.settingsFlow.first()
        synchronized(settingsLock) {
            if (pendingSettingsWrites.get() == 0) {
                _settings.value = latest
            }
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

    private fun persistAndEmitLocked(): Boolean {
        val persisted = try {
            diskStore.writeSnapshot(favoriteIds.toList(), customPresets.toList())
            true
        } catch (e: IOException) {
            Timber.w(e, "Failed to persist preset snapshot (keeping in-memory state)")
            false
        } catch (e: SerializationException) {
            Timber.w(e, "Failed to serialize preset snapshot (keeping in-memory state)")
            false
        }
        emitPresetsLocked()
        return persisted
    }

    private fun emitPresetsLocked() {
        val builtIns = BuiltInPresets.ALL.map { it.copy(isFavorite = it.id in favoriteIds) }
        val customs = customPresets.map { it.copy(isFavorite = it.id in favoriteIds) }
        _presets.value = customs + builtIns
    }
}
