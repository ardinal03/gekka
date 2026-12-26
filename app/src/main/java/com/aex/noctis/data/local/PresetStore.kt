package com.aex.noctis.data.local

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.ColorGradeParams
import com.aex.noctis.domain.model.ExtensionMode
import com.aex.noctis.domain.model.HardwareRecipe
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.PresetCategory
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.model.SignatureFrameStyle
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.preset.CubeLutParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

enum class VideoQualityOption(val labelId: String, val width: Int, val height: Int, val fps: Int) {
    UHD_4K_30("4K 30fps", 3840, 2160, 30),
    UHD_4K_60("4K 60fps", 3840, 2160, 60),
    FHD_1080_30("1080p 30fps", 1920, 1080, 30),
    FHD_1080_60("1080p 60fps", 1920, 1080, 60)
}

data class AppSettings(
    val lastSelectedPresetId: String = BuiltInPresets.LEICA_NATURAL.id,
    val proModeEnabled: Boolean = false,
    val signatureFrame: SignatureFrameConfig = SignatureFrameConfig(enabled = false),
    val videoQuality: VideoQualityOption = VideoQualityOption.UHD_4K_30,
    val standardModeBannerDismissed: Boolean = false
)

interface PresetRepository {
    val presets: StateFlow<List<CameraPreset>>
    val settings: StateFlow<AppSettings>

    fun toggleFavorite(presetId: String)
    fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe = HardwareRecipe(),
        lutAssetPath: String? = null
    ): CameraPreset

    fun renameCustomPreset(presetId: String, newName: String): Boolean
    fun deleteCustomPreset(presetId: String): Boolean
    fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset
    fun loadLut(lutAssetPath: String): CubeLutData?
    fun updateSettings(transform: (AppSettings) -> AppSettings)
}

/**
 * 100% offline atomic JSON file-backed PresetRepository.
 * Uses pure File + org.json (bundled in Android & JVM tests via org.json stub-free serializer)
 * without annotation-processor overhead so both runtime and unit tests stay fast and reliable.
 */
class LocalPresetStore(private val rootDir: File) : PresetRepository {

    private val storeFile = File(rootDir, "noctis_store.json")
    private val lutsDir = File(rootDir, "luts")

    private val favoriteIds = mutableSetOf<String>()
    private val customPresets = mutableListOf<CameraPreset>()
    private var currentSettings = AppSettings()

    private val _presets = MutableStateFlow<List<CameraPreset>>(emptyList())
    override val presets: StateFlow<List<CameraPreset>> = _presets.asStateFlow()

    private val _settings = MutableStateFlow(currentSettings)
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        rootDir.mkdirs()
        lutsDir.mkdirs()
        loadFromDisk()
        emitState()
    }

    override fun toggleFavorite(presetId: String) {
        if (!favoriteIds.add(presetId)) {
            favoriteIds.remove(presetId)
        }
        persistAndEmit()
    }

    override fun saveCustomPreset(
        name: String,
        taglineId: String,
        grade: ColorGradeParams,
        hardware: HardwareRecipe,
        lutAssetPath: String?
    ): CameraPreset {
        val cleanName = name.trim().ifEmpty { "Preset Saya" }
        val cleanTagline = taglineId.trim().ifEmpty { "Preset racikan pribadi" }
        val preset = CameraPreset(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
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
        persistAndEmit()
        return preset
    }

    override fun renameCustomPreset(presetId: String, newName: String): Boolean {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return false
        val index = customPresets.indexOfFirst { it.id == presetId }
        if (index < 0) return false
        customPresets[index] = customPresets[index].copy(name = cleanName)
        persistAndEmit()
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
        if (currentSettings.lastSelectedPresetId == presetId) {
            currentSettings = currentSettings.copy(lastSelectedPresetId = BuiltInPresets.LEICA_NATURAL.id)
        }
        persistAndEmit()
        return true
    }

    override fun importCubeLutAsPreset(presetName: String?, inputStream: InputStream): CameraPreset {
        val rawText = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val parsed = CubeLutParser.parse(rawText)
        val lutFile = File(lutsDir, "lut_${UUID.randomUUID().toString().take(8)}.cube")
        lutFile.writeText(rawText, Charsets.UTF_8)

        val resolvedName = presetName?.trim()?.takeIf { it.isNotEmpty() }
            ?: parsed.title?.takeIf { it.isNotEmpty() }
            ?: "Custom LUT"

        return saveCustomPreset(
            name = resolvedName,
            taglineId = "Filter 3D LUT impor (.cube)",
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
        currentSettings = transform(currentSettings)
        persistAndEmit()
    }

    private fun persistAndEmit() {
        saveToDisk()
        emitState()
    }

    private fun emitState() {
        val builtIns = BuiltInPresets.ALL.map { preset ->
            preset.copy(isFavorite = preset.id in favoriteIds)
        }
        val customs = customPresets.map { preset ->
            preset.copy(isFavorite = preset.id in favoriteIds)
        }
        _presets.value = customs + builtIns
        _settings.value = currentSettings
    }

    private fun loadFromDisk() {
        if (!storeFile.exists()) {
            // Seed default favorites from BuiltInPresets on first launch
            BuiltInPresets.ALL.filter { it.isFavorite }.forEach { favoriteIds.add(it.id) }
            return
        }

        runCatching {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))

            favoriteIds.clear()
            val favArray = root.optJSONArray("favorites")
            if (favArray != null) {
                for (i in 0 until favArray.length()) {
                    favoriteIds.add(favArray.getString(i))
                }
            }

            customPresets.clear()
            val customArray = root.optJSONArray("customPresets")
            if (customArray != null) {
                for (i in 0 until customArray.length()) {
                    customPresets.add(deserializePreset(customArray.getJSONObject(i)))
                }
            }

            root.optJSONObject("settings")?.let { s ->
                val frameJson = s.optJSONObject("signatureFrame")
                val frameStyle = runCatching {
                    SignatureFrameStyle.valueOf(
                        frameJson?.optString("style", SignatureFrameStyle.CLEAN_WHITE.name)
                            ?: SignatureFrameStyle.CLEAN_WHITE.name
                    )
                }.getOrDefault(SignatureFrameStyle.CLEAN_WHITE)

                val videoQuality = runCatching {
                    VideoQualityOption.valueOf(
                        s.optString("videoQuality", VideoQualityOption.UHD_4K_30.name)
                    )
                }.getOrDefault(VideoQualityOption.UHD_4K_30)

                currentSettings = AppSettings(
                    lastSelectedPresetId = s.optString("lastSelectedPresetId", BuiltInPresets.LEICA_NATURAL.id),
                    proModeEnabled = s.optBoolean("proModeEnabled", false),
                    signatureFrame = SignatureFrameConfig(
                        enabled = frameJson?.optBoolean("enabled", false) ?: false,
                        style = frameStyle,
                        showDeviceName = frameJson?.optBoolean("showDeviceName", true) ?: true,
                        showPresetName = frameJson?.optBoolean("showPresetName", true) ?: true
                    ),
                    videoQuality = videoQuality,
                    standardModeBannerDismissed = s.optBoolean("standardModeBannerDismissed", false)
                )
            }
        }
    }

    private fun saveToDisk() {
        val root = JSONObject()
        root.put("favorites", JSONArray(favoriteIds.toList()))
        root.put("customPresets", JSONArray().apply {
            customPresets.forEach { put(serializePreset(it)) }
        })
        root.put("settings", JSONObject().apply {
            put("lastSelectedPresetId", currentSettings.lastSelectedPresetId)
            put("proModeEnabled", currentSettings.proModeEnabled)
            put("videoQuality", currentSettings.videoQuality.name)
            put("standardModeBannerDismissed", currentSettings.standardModeBannerDismissed)
            put("signatureFrame", JSONObject().apply {
                put("enabled", currentSettings.signatureFrame.enabled)
                put("style", currentSettings.signatureFrame.style.name)
                put("showDeviceName", currentSettings.signatureFrame.showDeviceName)
                put("showPresetName", currentSettings.signatureFrame.showPresetName)
            })
        })

        val tempFile = File(rootDir, "noctis_store.json.tmp")
        tempFile.writeText(root.toString(2), Charsets.UTF_8)
        if (!tempFile.renameTo(storeFile)) {
            tempFile.copyTo(storeFile, overwrite = true)
            tempFile.delete()
        }
    }

    private fun serializePreset(preset: CameraPreset): JSONObject = JSONObject().apply {
        put("id", preset.id)
        put("name", preset.name)
        put("taglineId", preset.taglineId)
        put("category", preset.category.name)
        put("lutAssetPath", preset.lutAssetPath ?: JSONObject.NULL)
        put("grade", JSONObject().apply {
            put("exposureBias", preset.grade.exposureBias.toDouble())
            put("contrast", preset.grade.contrast.toDouble())
            put("highlights", preset.grade.highlights.toDouble())
            put("shadows", preset.grade.shadows.toDouble())
            put("warmth", preset.grade.warmth.toDouble())
            put("tint", preset.grade.tint.toDouble())
            put("saturation", preset.grade.saturation.toDouble())
            put("vibrance", preset.grade.vibrance.toDouble())
            put("clarity", preset.grade.clarity.toDouble())
            put("grainAmount", preset.grade.grainAmount.toDouble())
            put("halationAmount", preset.grade.halationAmount.toDouble())
            put("vignetteAmount", preset.grade.vignetteAmount.toDouble())
            put("fadeBlack", preset.grade.fadeBlack.toDouble())
        })
        put("hardware", JSONObject().apply {
            put("preferredLens", preset.hardware.preferredLens?.name ?: JSONObject.NULL)
            put("preferredExtension", preset.hardware.preferredExtension.name)
            put("cameraEvOffset", preset.hardware.cameraEvOffset)
            put("reduceEdgeSharpening", preset.hardware.reduceEdgeSharpening)
            put("preferredVideoFps", preset.hardware.preferredVideoFps ?: JSONObject.NULL)
        })
    }

    private fun deserializePreset(obj: JSONObject): CameraPreset {
        val g = obj.getJSONObject("grade")
        val h = obj.optJSONObject("hardware")
        val preferredLens = h?.optString("preferredLens", "")
            ?.takeIf { it.isNotEmpty() && it != "null" }
            ?.let { runCatching { LensType.valueOf(it) }.getOrNull() }
        val preferredExt = h?.optString("preferredExtension", ExtensionMode.AUTO.name)
            ?.let { runCatching { ExtensionMode.valueOf(it) }.getOrDefault(ExtensionMode.AUTO) }
            ?: ExtensionMode.AUTO
        val preferredFps = if (h != null && !h.isNull("preferredVideoFps")) h.optInt("preferredVideoFps") else null
        val lutPath = if (obj.isNull("lutAssetPath")) null else obj.optString("lutAssetPath").takeIf { it.isNotEmpty() }

        return CameraPreset(
            id = obj.getString("id"),
            name = obj.getString("name"),
            taglineId = obj.optString("taglineId", "Preset racikan pribadi"),
            category = runCatching {
                PresetCategory.valueOf(obj.optString("category", PresetCategory.CUSTOM.name))
            }.getOrDefault(PresetCategory.CUSTOM),
            grade = ColorGradeParams(
                exposureBias = g.optDouble("exposureBias", 0.0).toFloat(),
                contrast = g.optDouble("contrast", 1.0).toFloat(),
                highlights = g.optDouble("highlights", 0.0).toFloat(),
                shadows = g.optDouble("shadows", 0.0).toFloat(),
                warmth = g.optDouble("warmth", 0.0).toFloat(),
                tint = g.optDouble("tint", 0.0).toFloat(),
                saturation = g.optDouble("saturation", 1.0).toFloat(),
                vibrance = g.optDouble("vibrance", 0.0).toFloat(),
                clarity = g.optDouble("clarity", 0.0).toFloat(),
                grainAmount = g.optDouble("grainAmount", 0.0).toFloat(),
                halationAmount = g.optDouble("halationAmount", 0.0).toFloat(),
                vignetteAmount = g.optDouble("vignetteAmount", 0.0).toFloat(),
                fadeBlack = g.optDouble("fadeBlack", 0.0).toFloat()
            ),
            hardware = HardwareRecipe(
                preferredLens = preferredLens,
                preferredExtension = preferredExt,
                cameraEvOffset = h?.optInt("cameraEvOffset", 0) ?: 0,
                reduceEdgeSharpening = h?.optBoolean("reduceEdgeSharpening", true) ?: true,
                preferredVideoFps = preferredFps
            ),
            lutAssetPath = lutPath,
            isBuiltIn = false
        )
    }
}
