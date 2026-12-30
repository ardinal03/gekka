package com.aex.gekka.ui.collage

import android.graphics.Bitmap
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.preset.SliderMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * In-memory slot bitmap & unified-preset grading cache owned by [CollageViewModel].
 */
internal class CollagePreviewCache(
    private val loadLut: (String) -> CubeLutData?,
    private val gradeBitmap: (Bitmap, ResolvedShaderGrade, CubeLutData?) -> Bitmap
) {
    private val rawSlotCache = LinkedHashMap<String, Bitmap>()
    private val gradedSlotCache = LinkedHashMap<String, Bitmap>()
    private var activeGradedPresetId: String? = null

    fun hasRaw(uriKey: String): Boolean = rawSlotCache.containsKey(uriKey)

    fun hasGraded(uriKey: String): Boolean = gradedSlotCache.containsKey(uriKey)

    fun putRaw(uriKey: String, bitmap: Bitmap) {
        rawSlotCache[uriKey] = bitmap
    }

    fun clearGraded() {
        activeGradedPresetId = null
        gradedSlotCache.clear()
    }

    fun ungradedKeysFor(spec: CollageSpec, presetId: String): List<String> {
        if (activeGradedPresetId != presetId) {
            gradedSlotCache.clear()
            activeGradedPresetId = presetId
        }
        return spec.activeSlotUris
            .mapNotNull { it?.value }
            .distinct()
            .filter { rawSlotCache.containsKey(it) && !gradedSlotCache.containsKey(it) }
    }

    suspend fun gradeKeys(preset: CameraPreset, keys: List<String>): List<Pair<String, Bitmap>> {
        val grade = SliderMapper.resolveGrade(preset)
        val lutData = withContext(Dispatchers.IO) { preset.lutAssetPath?.let(loadLut) }
        return withContext(Dispatchers.Default) {
            keys.mapNotNull { uriKey ->
                val raw = rawSlotCache[uriKey] ?: return@mapNotNull null
                if (raw.isRecycled) return@mapNotNull null
                uriKey to gradeBitmap(raw, grade, lutData)
            }
        }
    }

    fun commitGraded(entries: List<Pair<String, Bitmap>>) {
        entries.forEach { (k, bmp) -> gradedSlotCache[k] = bmp }
    }

    fun resolveDisplayBitmaps(spec: CollageSpec): List<Bitmap?> {
        val useGraded = spec.unifiedPresetId != null && activeGradedPresetId == spec.unifiedPresetId
        return spec.activeSlotUris.map { uri ->
            val key = uri?.value ?: return@map null
            if (useGraded) gradedSlotCache[key] ?: rawSlotCache[key] else rawSlotCache[key]
        }
    }
}
