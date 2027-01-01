package com.aex.gekka.data.local

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ColorGradeParams
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.GrainLevel
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.GekkaConstants.Lut
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.GlowStyle
import com.aex.gekka.domain.model.OpticalFxState
import com.aex.gekka.domain.model.PresetCategory
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.CubeLutParseException
import com.aex.gekka.domain.preset.CubeLutParser
import timber.log.Timber
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

/**
 * Nullable `kotlinx.serialization` DTOs with defaults so partial or schema-drifted JSON files
 * decode safely without injecting invalid defaults into domain models.
 */
@Serializable
internal data class PresetCatalogSnapshotDto(
    val favorites: List<String?>? = null,
    val customPresets: List<CameraPresetDto?>? = null
)

@Serializable
internal data class CameraPresetDto(
    val id: String? = null,
    val name: String? = null,
    val taglineId: String? = null,
    val category: String? = null,
    val grade: ColorGradeParamsDto? = null,
    val hardware: HardwareRecipeDto? = null,
    val defaultGrain: String? = null,
    val defaultGlow: Boolean? = null,
    val lutAssetPath: String? = null,
    val isBuiltIn: Boolean? = null,
    val isFavorite: Boolean? = null
)

@Serializable
internal data class ColorGradeParamsDto(
    val exposureBias: Float? = null,
    val contrast: Float? = null,
    val highlights: Float? = null,
    val shadows: Float? = null,
    val warmth: Float? = null,
    val tint: Float? = null,
    val saturation: Float? = null,
    val vibrance: Float? = null,
    val clarity: Float? = null,
    val grainAmount: Float? = null,
    val halationAmount: Float? = null,
    val vignetteAmount: Float? = null,
    val fadeBlack: Float? = null,
    val defaultLutIntensity: Float? = null,
    val glowStyle: String? = null,
    val highlightRollOff: Float? = null,
    val skinProtection: Float? = null,
    val chromaticAberration: Float? = null
)

@Serializable
internal data class HardwareRecipeDto(
    val preferredLens: String? = null,
    val preferredExtension: String? = null,
    val cameraEvOffset: Int? = null,
    val reduceEdgeSharpening: Boolean? = null,
    val preferredVideoFps: Int? = null
)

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
    private val builtInIds: Set<String> = BuiltInPresets.ALL.map { it.id }.toSet()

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
                sanitizePreset(presetDto, seenIds)
            }
            PresetCatalogSnapshot(favorites = safeFavorites, customPresets = safeCustoms)
        }.getOrNull()
    }

    fun writeSnapshot(favorites: List<String>, customPresets: List<CameraPreset>) {
        val dto = PresetCatalogSnapshotDto(
            favorites = favorites,
            customPresets = customPresets.map(::toDto)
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
        } catch (e: Exception) {
            Timber.d(e, "Best-effort cleanup of internal LUT file %s", lutAssetPath)
        }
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
        try {
            FileOutputStream(temp).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            if (!temp.renameTo(target)) {
                FileOutputStream(target).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    fos.fd.sync()
                }
                temp.delete()
            }
        } catch (t: Throwable) {
            try {
                if (temp.exists()) temp.delete()
            } catch (cleanupErr: Exception) {
                Timber.d(cleanupErr, "Best-effort temp file cleanup")
            }
            throw t
        }
    }

    private fun cleanupOrphanTempFiles(dir: File) {
        try {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        } catch (e: Exception) {
            Timber.d(e, "Best-effort orphan temp file cleanup")
        }
    }

    private fun sanitizePreset(dto: CameraPresetDto?, seenIds: MutableSet<String>): CameraPreset? {
        val id = dto?.id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (id in builtInIds || !seenIds.add(id)) return null
        val name = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: Storage.DEFAULT_CUSTOM_PRESET_NAME
        val category = dto.category?.let { raw ->
            runCatching { PresetCategory.valueOf(raw) }.getOrDefault(PresetCategory.CUSTOM)
        } ?: PresetCategory.CUSTOM
        val g = dto.grade
        val grade = ColorGradeParams(
            exposureBias = g?.exposureBias.finiteOr(0f),
            contrast = g?.contrast.finiteOr(1.0f),
            highlights = g?.highlights.finiteOr(0f),
            shadows = g?.shadows.finiteOr(0f),
            warmth = g?.warmth.finiteOr(0f),
            tint = g?.tint.finiteOr(0f),
            saturation = g?.saturation.finiteOr(1.0f),
            vibrance = g?.vibrance.finiteOr(0f),
            clarity = g?.clarity.finiteOr(0f),
            grainAmount = g?.grainAmount.finiteOr(0f),
            halationAmount = g?.halationAmount.finiteOr(0f),
            vignetteAmount = g?.vignetteAmount.finiteOr(0f),
            fadeBlack = g?.fadeBlack.finiteOr(0f),
            defaultLutIntensity = g?.defaultLutIntensity.finiteOr(1.0f).coerceIn(0f, 1f),
            glowStyle = g?.glowStyle?.let { raw ->
                runCatching { GlowStyle.valueOf(raw) }.getOrNull()
            } ?: GlowStyle.PRO_MIST,
            highlightRollOff = g?.highlightRollOff.finiteOr(0f),
            skinProtection = g?.skinProtection.finiteOr(0f),
            chromaticAberration = g?.chromaticAberration.finiteOr(0f)
        )
        val h = dto.hardware
        val hardware = HardwareRecipe(
            preferredLens = h?.preferredLens?.let { raw ->
                runCatching { LensType.valueOf(raw) }.getOrNull()
            },
            preferredExtension = h?.preferredExtension?.let { raw ->
                runCatching { ExtensionMode.valueOf(raw) }.getOrDefault(ExtensionMode.AUTO)
            } ?: ExtensionMode.AUTO,
            cameraEvOffset = h?.cameraEvOffset ?: 0,
            reduceEdgeSharpening = h?.reduceEdgeSharpening ?: true,
            preferredVideoFps = h?.preferredVideoFps?.takeIf { it > 0 }
        )
        val normalizedLut = dto.lutAssetPath?.let { path ->
            if (Storage.isBundledLutPath(path)) {
                resolveBundledAssetRelativePath(path)?.let {
                    "${Storage.BUNDLED_LUT_PREFIX}${it.removePrefix("${Storage.LUTS_SUBDIR}/")}"
                }
            } else {
                resolveOwnedLutFile(path)?.name
            }
        }
        val parsedGrain = dto.defaultGrain?.let { raw ->
            runCatching { GrainLevel.valueOf(raw) }.getOrNull()
        } ?: when {
            grade.grainAmount >= 0.13f -> GrainLevel.COARSE
            grade.grainAmount > 0.005f -> GrainLevel.SOFT
            else -> GrainLevel.OFF
        }
        val parsedGlow = dto.defaultGlow ?: (grade.halationAmount > 0.005f)
        return CameraPreset(
            id = id,
            name = name,
            taglineId = dto.taglineId?.trim().orEmpty(),
            category = category,
            grade = grade,
            hardware = hardware,
            defaultOpticalFx = OpticalFxState(
                grain = parsedGrain,
                glowEnabled = parsedGlow,
                dateStampEnabled = false
            ),
            lutAssetPath = normalizedLut,
            isBuiltIn = false,
            isFavorite = dto.isFavorite ?: false
        )
    }

    private fun toDto(preset: CameraPreset): CameraPresetDto = CameraPresetDto(
        id = preset.id,
        name = preset.name,
        taglineId = preset.taglineId,
        category = preset.category.name,
        grade = ColorGradeParamsDto(
            exposureBias = preset.grade.exposureBias,
            contrast = preset.grade.contrast,
            highlights = preset.grade.highlights,
            shadows = preset.grade.shadows,
            warmth = preset.grade.warmth,
            tint = preset.grade.tint,
            saturation = preset.grade.saturation,
            vibrance = preset.grade.vibrance,
            clarity = preset.grade.clarity,
            grainAmount = preset.grade.grainAmount,
            halationAmount = preset.grade.halationAmount,
            vignetteAmount = preset.grade.vignetteAmount,
            fadeBlack = preset.grade.fadeBlack,
            defaultLutIntensity = preset.grade.defaultLutIntensity,
            glowStyle = preset.grade.glowStyle.name,
            highlightRollOff = preset.grade.highlightRollOff,
            skinProtection = preset.grade.skinProtection,
            chromaticAberration = preset.grade.chromaticAberration
        ),
        hardware = HardwareRecipeDto(
            preferredLens = preset.hardware.preferredLens?.name,
            preferredExtension = preset.hardware.preferredExtension.name,
            cameraEvOffset = preset.hardware.cameraEvOffset,
            reduceEdgeSharpening = preset.hardware.reduceEdgeSharpening,
            preferredVideoFps = preset.hardware.preferredVideoFps
        ),
        defaultGrain = preset.defaultOpticalFx.grain.name,
        defaultGlow = preset.defaultOpticalFx.glowEnabled,
        lutAssetPath = preset.lutAssetPath,
        isBuiltIn = false,
        isFavorite = preset.isFavorite
    )

    private fun Float?.finiteOr(fallback: Float): Float =
        if (this != null && this.isFinite()) this else fallback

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
