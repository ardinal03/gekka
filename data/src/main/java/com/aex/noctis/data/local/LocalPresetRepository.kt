package com.aex.noctis.data.local

import com.aex.noctis.domain.model.AppSettings
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.NoctisConstants.Lut
import com.aex.noctis.domain.model.NoctisConstants.Storage
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.CubeLutParseException
import com.aex.noctis.domain.preset.CubeLutParser
import com.aex.noctis.domain.repository.PresetRepository
import com.google.gson.Gson
import com.google.gson.GsonBuilder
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

private data class PresetCatalogSnapshot(
    val favorites: List<String>? = null,
    val customPresets: List<CameraPreset>? = null
)

/**
 * Thread-safe, non-blocking, 100% offline implementation of [PresetRepository]:
 * - Persists custom presets & favorites atomically with Gson (`noctis_presets.json`) under lock.
 * - Persists [AppSettings] asynchronously via Jetpack DataStore (zero `runBlocking` on UI thread).
 * - Enforces a 12 MB streaming cap on imported `.cube` LUT files and canonical path checks on deletion.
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

    private val catalogLock = Any()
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
        rootDir.mkdirs()
        lutsDir.mkdirs()
        synchronized(catalogLock) {
            loadCatalogFromDisk()
            emitPresetsLocked()
        }

        // Non-blocking reactive settings hydration (zero ANR risk on Main Thread)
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
            persistCatalogAndEmitLocked()
        }
    }

    override fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe,
        lutAssetPath: String?
    ): CameraPreset = synchronized(catalogLock) {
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
        persistCatalogAndEmitLocked()
        preset
    }

    override fun renameCustomPreset(presetId: String, newName: String): Boolean = synchronized(catalogLock) {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return false
        val index = customPresets.indexOfFirst { it.id == presetId }
        if (index < 0) return false
        customPresets[index] = customPresets[index].copy(name = cleanName)
        persistCatalogAndEmitLocked()
        true
    }

    override fun deleteCustomPreset(presetId: String): Boolean {
        var resetSelectedPreset = false
        val deleted = synchronized(catalogLock) {
            val index = customPresets.indexOfFirst { it.id == presetId }
            if (index < 0) return@synchronized false
            val removed = customPresets.removeAt(index)
            favoriteIds.remove(presetId)
            removed.lutAssetPath?.let { path ->
                runCatching {
                    val lutFile = File(path).canonicalFile
                    if (lutFile.exists() && lutFile.parentFile == lutsDir.canonicalFile) {
                        lutFile.delete()
                    }
                }
            }
            resetSelectedPreset = (_settings.value.lastSelectedPresetId == presetId)
            persistCatalogAndEmitLocked()
            true
        }
        if (deleted && resetSelectedPreset) {
            updateSettings { it.copy(lastSelectedPresetId = BuiltInPresets.LEICA_NATURAL.id) }
        }
        return deleted
    }

    override fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset {
        val rawText = readBoundedUtf8(inputStream, Lut.MAX_FILE_BYTES)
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
        if (!file.exists() || file.length() > Lut.MAX_FILE_BYTES) return null
        return runCatching {
            file.inputStream().use { CubeLutParser.parse(it) }
        }.getOrNull()
    }

    override fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        lastSettingsWriteJob = ioScope.launch {
            settingsWriteMutex.withLock {
                settingsDataStore.write(updated)
            }
        }
    }

    /**
     * Suspends until all pending async DataStore writes & initial load have settled (useful in tests).
     */
    internal suspend fun awaitSettingsSync() {
        lastSettingsWriteJob?.join()
        _settings.value = settingsDataStore.settingsFlow.first()
    }

    private fun readBoundedUtf8(inputStream: InputStream, maxBytes: Long): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        inputStream.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw CubeLutParseException(
                        "LUT file exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)."
                    )
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun persistCatalogAndEmitLocked() {
        saveCatalogToDiskLocked()
        emitPresetsLocked()
    }

    private fun emitPresetsLocked() {
        val builtIns = BuiltInPresets.ALL.map { preset ->
            preset.copy(isFavorite = preset.id in favoriteIds)
        }
        val customs = customPresets.map { preset ->
            preset.copy(isFavorite = preset.id in favoriteIds)
        }
        _presets.value = customs + builtIns
    }

    private fun seedDefaultFavoritesLocked() {
        favoriteIds.clear()
        BuiltInPresets.ALL.filter { it.isFavorite }.forEach { favoriteIds.add(it.id) }
    }

    private fun loadCatalogFromDisk() {
        if (!storeFile.exists()) {
            seedDefaultFavoritesLocked()
            return
        }

        val loaded = runCatching {
            val snapshot = gson.fromJson(storeFile.readText(Charsets.UTF_8), PresetCatalogSnapshot::class.java)
            if (snapshot != null) {
                favoriteIds.clear()
                snapshot.favorites?.let { favoriteIds.addAll(it) }
                customPresets.clear()
                snapshot.customPresets?.let { list ->
                    customPresets.addAll(list.map { it.copy(isBuiltIn = false) })
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!loaded) {
            customPresets.clear()
            seedDefaultFavoritesLocked()
        }
    }

    private fun saveCatalogToDiskLocked() {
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
