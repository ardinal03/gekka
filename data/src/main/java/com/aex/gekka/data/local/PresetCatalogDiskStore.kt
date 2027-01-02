package com.aex.gekka.data.local

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.GekkaConstants.Lut
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.CubeLutParseException
import com.aex.gekka.domain.preset.CubeLutParser
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.UUID

internal data class PresetCatalogSnapshot(
    val favorites: List<String>,
    val customPresets: List<CameraPreset>
)

/**
 * Crash-safe (`fsync` + atomic rename) `kotlinx.serialization` catalog store and streaming,
 * canonicalized internal `.cube` 3D LUT store.
 */
internal class PresetCatalogDiskStore(
    private val rootDir: File,
    private val bundledLutOpener: ((String) -> InputStream?)? = null
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }
    private val storeFile = File(rootDir, Storage.PRESET_CATALOG_FILE)
    private val corruptFile = File(rootDir, "${Storage.PRESET_CATALOG_FILE}.corrupt")
    private val lutsDir = File(rootDir, Storage.LUTS_SUBDIR)

    @Volatile
    private var initialized: Boolean = false

    fun ensureInitialized() {
        if (initialized) return
        rootDir.mkdirs()
        lutsDir.mkdirs()
        AtomicFileWriter.cleanupOrphanTempFiles(rootDir)
        AtomicFileWriter.cleanupOrphanTempFiles(lutsDir)
        initialized = true
    }

    fun readSnapshot(): PresetCatalogSnapshot? {
        ensureInitialized()
        if (!storeFile.exists()) return null
        if (storeFile.length() > MAX_CATALOG_BYTES) {
            Timber.w("Preset catalog exceeds %d bytes; quarantining before reset", MAX_CATALOG_BYTES)
            AtomicFileWriter.quarantineCorruptFile(storeFile, corruptFile)
            return null
        }
        return try {
            val dto = json.decodeFromString<PresetCatalogSnapshotDto>(
                storeFile.readText(Charsets.UTF_8)
            )
            val safeFavorites = dto.favorites.orEmpty()
                .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                .distinct()
            val seenIds = mutableSetOf<String>()
            val safeCustoms = dto.customPresets.orEmpty().mapNotNull { presetDto ->
                PresetCatalogDtoMapper.sanitizePreset(presetDto, seenIds, ::normalizeLutPath)
            }
            PresetCatalogSnapshot(favorites = safeFavorites, customPresets = safeCustoms)
        } catch (e: SerializationException) {
            Timber.w(e, "Preset catalog JSON corrupted; quarantining before reset")
            AtomicFileWriter.quarantineCorruptFile(storeFile, corruptFile)
            null
        } catch (e: IOException) {
            Timber.w(e, "Failed reading preset catalog JSON; quarantining before reset")
            AtomicFileWriter.quarantineCorruptFile(storeFile, corruptFile)
            null
        }
    }

    fun writeSnapshot(favorites: List<String>, customPresets: List<CameraPreset>) {
        ensureInitialized()
        val dto = PresetCatalogSnapshotDto(
            schemaVersion = PresetCatalogSnapshotDto.CURRENT_SCHEMA_VERSION,
            favorites = favorites,
            customPresets = customPresets.map(PresetCatalogDtoMapper::toDto)
        )
        AtomicFileWriter.writeAtomically(
            target = storeFile,
            temp = File(rootDir, Storage.PRESET_CATALOG_TEMP_FILE),
            content = json.encodeToString(dto)
        )
    }

    /**
     * Streams `.cube` bytes to a temp file (`<= 12 MB`), parses via streaming [CubeLutParser], and
     * promotes durably via atomic rename.
     */
    fun storeValidatedCubeLut(inputStream: InputStream): Pair<CubeLutData, String> {
        ensureInitialized()
        val fileName = "${Storage.LUT_FILE_PREFIX}${UUID.randomUUID().toString().take(8)}${Storage.LUT_FILE_EXT}"
        val lutFile = File(lutsDir, fileName)
        val tempFile = File(lutsDir, "$fileName.tmp")
        var moved = false
        try {
            streamBoundedToTemp(inputStream, tempFile)
            val parsed = tempFile.inputStream().use { CubeLutParser.parse(it) }
            AtomicFileWriter.moveAtomically(tempFile, lutFile)
            moved = true
            return parsed to fileName
        } finally {
            if (!moved) {
                AtomicFileWriter.deleteQuietly(tempFile, "Best-effort temp LUT cleanup")
            }
        }
    }

    fun loadCubeLut(lutAssetPath: String): CubeLutData? {
        ensureInitialized()
        if (Storage.isBundledLutPath(lutAssetPath)) {
            val bundledAssetRelative = resolveBundledAssetRelativePath(lutAssetPath) ?: return null
            val stream = bundledLutOpener?.invoke(bundledAssetRelative) ?: return null
            return parseLutStream(stream)
        }
        val canonical = resolveOwnedLutFile(lutAssetPath) ?: return null
        if (!canonical.isFile || canonical.length() > Lut.MAX_FILE_BYTES) return null
        return try {
            parseLutStream(canonical.inputStream())
        } catch (e: IOException) {
            Timber.w(e, "Failed opening internal LUT file")
            null
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure opening internal LUT file")
            null
        }
    }

    fun deleteOwnedLutIfPresent(lutAssetPath: String?) {
        ensureInitialized()
        if (lutAssetPath == null || Storage.isBundledLutPath(lutAssetPath)) return
        val canonical = resolveOwnedLutFile(lutAssetPath) ?: return
        if (canonical.isFile) {
            AtomicFileWriter.deleteQuietly(canonical, "Best-effort internal LUT cleanup")
        }
    }

    fun normalizeLutPath(path: String): String? =
        if (Storage.isBundledLutPath(path)) {
            resolveBundledAssetRelativePath(path)?.let {
                "${Storage.BUNDLED_LUT_PREFIX}${it.removePrefix("${Storage.LUTS_SUBDIR}/")}"
            }
        } else {
            resolveOwnedLutFile(path)?.name
        }

    private fun parseLutStream(stream: InputStream): CubeLutData? = try {
        stream.use { CubeLutParser.parse(it) }
    } catch (e: CubeLutParseException) {
        Timber.w(e, "Invalid .cube LUT format")
        null
    } catch (e: IOException) {
        Timber.w(e, "IO failure parsing .cube LUT")
        null
    } catch (e: SecurityException) {
        Timber.w(e, "Security failure parsing .cube LUT")
        null
    }

    private fun streamBoundedToTemp(inputStream: InputStream, tempFile: File) {
        tempFile.parentFile?.mkdirs()
        val buffer = ByteArray(8 * 1024)
        var total = 0L
        inputStream.use { input ->
            FileOutputStream(tempFile).use { fos ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > Lut.MAX_FILE_BYTES) {
                        throw CubeLutParseException(
                            "LUT file exceeds maximum allowed size (${Lut.MAX_FILE_BYTES / (1024 * 1024)} MB)."
                        )
                    }
                    fos.write(buffer, 0, read)
                }
                fos.flush()
                fos.fd.sync()
            }
        }
    }

    private fun resolveBundledAssetRelativePath(lutAssetPath: String): String? {
        val fileName = lutAssetPath.removePrefix(Storage.BUNDLED_LUT_PREFIX).trim()
        if (!BUNDLED_LUT_FILENAME_REGEX.matches(fileName)) return null
        return "${Storage.LUTS_SUBDIR}/$fileName"
    }

    private fun resolveOwnedLutFile(lutAssetPath: String): File? = try {
        val trimmed = lutAssetPath.trim()
        if (trimmed.isEmpty() || !trimmed.endsWith(Storage.LUT_FILE_EXT, ignoreCase = true)) {
            null
        } else {
            val candidate = File(trimmed)
            val resolved = if (candidate.isAbsolute) candidate else File(lutsDir, trimmed)
            if (Files.isSymbolicLink(resolved.toPath())) {
                null
            } else {
                val canonical = resolved.canonicalFile
                if (canonical.parentFile == lutsDir.canonicalFile) canonical else null
            }
        }
    } catch (e: IOException) {
        Timber.d(e, "Failed resolving owned LUT path")
        null
    } catch (e: SecurityException) {
        Timber.d(e, "Security failure resolving owned LUT path")
        null
    }

    private companion object {
        private const val MAX_CATALOG_BYTES = 2L * 1024L * 1024L
        private val BUNDLED_LUT_FILENAME_REGEX = Regex("^[a-z0-9_]+\\.cube$")
    }
}
