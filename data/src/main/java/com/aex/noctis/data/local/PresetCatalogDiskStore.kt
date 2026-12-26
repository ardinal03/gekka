package com.aex.noctis.data.local

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.NoctisConstants.Lut
import com.aex.noctis.domain.model.NoctisConstants.Storage
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.CubeLutParseException
import com.aex.noctis.domain.preset.CubeLutParser
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

internal data class PresetCatalogSnapshot(
    val favorites: List<String>? = null,
    val customPresets: List<CameraPreset>? = null
)

/**
 * Focused disk persistence helper responsible solely for atomic Gson catalog serialization
 * and bounded internal `.cube` 3D LUT file storage/cleanup.
 */
internal class PresetCatalogDiskStore(private val rootDir: File) {

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val storeFile = File(rootDir, Storage.PRESET_CATALOG_FILE)
    private val lutsDir = File(rootDir, Storage.LUTS_SUBDIR)

    init {
        rootDir.mkdirs()
        lutsDir.mkdirs()
    }

    fun readSnapshot(): PresetCatalogSnapshot? {
        if (!storeFile.exists()) return null
        return runCatching {
            gson.fromJson(storeFile.readText(Charsets.UTF_8), PresetCatalogSnapshot::class.java)
        }.getOrNull()
    }

    fun writeSnapshot(favorites: List<String>, customPresets: List<CameraPreset>) {
        val snapshot = PresetCatalogSnapshot(favorites = favorites, customPresets = customPresets)
        val tempFile = File(rootDir, Storage.PRESET_CATALOG_TEMP_FILE)
        tempFile.writeText(gson.toJson(snapshot), Charsets.UTF_8)
        if (!tempFile.renameTo(storeFile)) {
            tempFile.copyTo(storeFile, overwrite = true)
            tempFile.delete()
        }
    }

    fun storeValidatedCubeLut(inputStream: InputStream): Pair<CubeLutData, String> {
        val rawText = readBoundedUtf8(inputStream, Lut.MAX_FILE_BYTES)
        val parsed = CubeLutParser.parse(rawText)
        val lutFile = File(
            lutsDir,
            "${Storage.LUT_FILE_PREFIX}${UUID.randomUUID().toString().take(8)}${Storage.LUT_FILE_EXT}"
        )
        lutFile.writeText(rawText, Charsets.UTF_8)
        return parsed to lutFile.absolutePath
    }

    fun loadCubeLut(lutAssetPath: String): CubeLutData? {
        val file = File(lutAssetPath)
        if (!file.exists() || file.length() > Lut.MAX_FILE_BYTES) return null
        return runCatching {
            file.inputStream().use { CubeLutParser.parse(it) }
        }.getOrNull()
    }

    fun deleteOwnedLutIfPresent(lutAssetPath: String?) {
        if (lutAssetPath == null) return
        try {
            val lutFile = File(lutAssetPath).canonicalFile
            if (lutFile.exists() && lutFile.parentFile == lutsDir.canonicalFile) {
                lutFile.delete()
            }
        } catch (_: Exception) {
            // Best-effort cleanup of internal LUT file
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
}
