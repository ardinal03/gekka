package com.aex.gekka.data.local

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.GekkaConstants.Lut
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.CubeLutParseException
import com.aex.gekka.domain.preset.CubeLutParser
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

internal data class PresetCatalogSnapshot(
    val favorites: List<String>,
    val customPresets: List<CameraPreset>
)

/**
 * Focused disk persistence helper responsible solely for crash-safe (`fsync` + atomic rename)
 * `kotlinx.serialization` catalog serialization and bounded, canonicalized internal `.cube` 3D LUT file storage.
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
    private val lutsDir = File(rootDir, Storage.LUTS_SUBDIR)

    init {
        rootDir.mkdirs()
        lutsDir.mkdirs()
        cleanupOrphanTempFiles(rootDir)
        cleanupOrphanTempFiles(lutsDir)
    }

    fun readSnapshot(): PresetCatalogSnapshot? {
        if (!storeFile.exists() || storeFile.length() > MAX_CATALOG_BYTES) return null
        return runCatching {
            val dto = json.decodeFromString<PresetCatalogSnapshotDto>(
                storeFile.readText(Charsets.UTF_8)
            )
            val safeFavorites = dto.favorites.orEmpty().mapNotNull { it?.takeIf(String::isNotBlank) }
            val seenIds = mutableSetOf<String>()
            val safeCustoms = dto.customPresets.orEmpty().mapNotNull { presetDto ->
                PresetCatalogDtoMapper.sanitizePreset(presetDto, seenIds, ::normalizeLutPath)
            }
            PresetCatalogSnapshot(favorites = safeFavorites, customPresets = safeCustoms)
        }.getOrNull()
    }

    fun writeSnapshot(favorites: List<String>, customPresets: List<CameraPreset>) {
        val dto = PresetCatalogSnapshotDto(
            favorites = favorites,
            customPresets = customPresets.map(PresetCatalogDtoMapper::toDto)
        )
        writeAtomically(
            target = storeFile,
            temp = File(rootDir, Storage.PRESET_CATALOG_TEMP_FILE),
            content = json.encodeToString(dto)
        )
    }

    /**
     * Stores validated `.cube` text inside `lutsDir` using a relative filename (portable across
     * device profiles/backups) written durably via temp + fsync + rename.
     */
    fun storeValidatedCubeLut(inputStream: InputStream): Pair<CubeLutData, String> {
        val rawText = readBoundedUtf8(inputStream, Lut.MAX_FILE_BYTES)
        val parsed = CubeLutParser.parse(rawText)
        val fileName = "${Storage.LUT_FILE_PREFIX}${UUID.randomUUID().toString().take(8)}${Storage.LUT_FILE_EXT}"
        val lutFile = File(lutsDir, fileName)
        val tempFile = File(lutsDir, "$fileName.tmp")
        writeAtomically(target = lutFile, temp = tempFile, content = rawText)
        return parsed to fileName
    }

    fun loadCubeLut(lutAssetPath: String): CubeLutData? {
        if (Storage.isBundledLutPath(lutAssetPath)) {
            val bundledAssetRelative = resolveBundledAssetRelativePath(lutAssetPath) ?: return null
            val stream = bundledLutOpener?.invoke(bundledAssetRelative) ?: return null
            return runCatching {
                val rawText = readBoundedUtf8(stream, Lut.MAX_FILE_BYTES)
                CubeLutParser.parse(rawText)
            }.getOrNull()
        }
        val canonical = resolveOwnedLutFile(lutAssetPath) ?: return null
        if (!canonical.isFile || canonical.length() > Lut.MAX_FILE_BYTES) return null
        return runCatching {
            val rawText = readBoundedUtf8(canonical.inputStream(), Lut.MAX_FILE_BYTES)
            CubeLutParser.parse(rawText)
        }.getOrNull()
    }

    fun deleteOwnedLutIfPresent(lutAssetPath: String?) {
        if (lutAssetPath == null || Storage.isBundledLutPath(lutAssetPath)) return
        try {
            val canonical = resolveOwnedLutFile(lutAssetPath) ?: return
            if (canonical.isFile) {
                canonical.delete()
            }
        } catch (e: IOException) {
            Timber.d(e, "Best-effort cleanup of internal LUT file %s", lutAssetPath)
        } catch (e: SecurityException) {
            Timber.d(e, "Best-effort cleanup of internal LUT file %s", lutAssetPath)
        }
    }

    private fun normalizeLutPath(path: String): String? =
        if (Storage.isBundledLutPath(path)) {
            resolveBundledAssetRelativePath(path)?.let {
                "${Storage.BUNDLED_LUT_PREFIX}${it.removePrefix("${Storage.LUTS_SUBDIR}/")}"
            }
        } else {
            resolveOwnedLutFile(path)?.name
        }

    private fun resolveBundledAssetRelativePath(lutAssetPath: String): String? {
        val fileName = lutAssetPath.removePrefix(Storage.BUNDLED_LUT_PREFIX).trim()
        if (!BUNDLED_LUT_FILENAME_REGEX.matches(fileName)) return null
        return "${Storage.LUTS_SUBDIR}/$fileName"
    }

    /**
     * Resolves either a relative LUT filename or legacy absolute path while strictly enforcing
     * canonical directory containment inside [lutsDir].
     */
    private fun resolveOwnedLutFile(lutAssetPath: String): File? = runCatching {
        val trimmed = lutAssetPath.trim()
        if (trimmed.isEmpty()) return null
        val candidate = File(trimmed)
        val resolved = if (candidate.isAbsolute) candidate else File(lutsDir, trimmed)
        val canonical = resolved.canonicalFile
        if (canonical.parentFile == lutsDir.canonicalFile) canonical else null
    }.getOrNull()

    private fun writeAtomically(target: File, temp: File, content: String) {
        val bytes = content.toByteArray(Charsets.UTF_8)
        var succeeded = false
        try {
            FileOutputStream(temp).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            try {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            succeeded = true
        } finally {
            if (!succeeded) {
                runCatching {
                    if (temp.exists()) temp.delete()
                }.onFailure { cleanupErr ->
                    Timber.d(cleanupErr, "Best-effort temp file cleanup")
                }
            }
        }
    }

    private fun cleanupOrphanTempFiles(dir: File) {
        try {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        } catch (e: SecurityException) {
            Timber.d(e, "Best-effort orphan temp file cleanup")
        }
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

    private companion object {
        private const val MAX_CATALOG_BYTES = 2L * 1024L * 1024L
        private val BUNDLED_LUT_FILENAME_REGEX = Regex("^[a-z0-9_]+\\.cube$")
    }
}
