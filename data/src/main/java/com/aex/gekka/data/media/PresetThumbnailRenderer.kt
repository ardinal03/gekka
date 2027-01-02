package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.repository.PresetRepository
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Generates compact (`144×144` sRGB) GPU-graded visual thumbnails for preset cards in both
 * Camera `LookDrawer` (1-shot viewfinder snapshot) and Photo Editor (`EditorPresetPane`).
 */
class PresetThumbnailRenderer(
    private val bitmapGrader: BitmapGrader,
    private val presetRepository: PresetRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    /**
     * Center-crops and scales any source photo or GPU frame into a crisp square sRGB seed bitmap.
     */
    fun createSquareSeed(
        source: Bitmap,
        edgePx: Int = Storage.PRESET_THUMB_EDGE_PX
    ): Bitmap? {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val targetEdge = edgePx.coerceIn(64, 256)
        val side = min(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val srcRect = Rect(left, top, left + side, top + side)
        val dstRect = Rect(0, 0, targetEdge, targetEdge)
        val seed = createBitmap(
            width = targetEdge,
            height = targetEdge,
            config = Bitmap.Config.ARGB_8888,
            hasAlpha = true,
            colorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        )
        var succeeded = false
        return try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            Canvas(seed).drawBitmap(source, srcRect, dstRect, paint)
            succeeded = true
            seed
        } finally {
            if (!succeeded && !seed.isRecycled) seed.recycle()
        }
    }

    /**
     * Creates the square seed bitmap and renders all [presets] entirely on [defaultDispatcher].
     */
    suspend fun renderEditorThumbnailsFromSource(
        source: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap> = withContext(defaultDispatcher) {
        val seed = createSquareSeed(source) ?: return@withContext emptyMap()
        try {
            renderThumbnails(seed, presets)
        } finally {
            if (!seed.isRecycled) seed.recycle()
        }
    }

    /**
     * Grades a batch of presets against [seed] sequentially on a background thread using the
     * shared GPU shader pipeline + RAM-cached 3D `.cube` LUTs.
     */
    suspend fun renderThumbnails(
        seed: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap> = withContext(defaultDispatcher) {
        if (seed.isRecycled || presets.isEmpty()) return@withContext emptyMap()
        val output = LinkedHashMap<String, Bitmap>(presets.size)
        try {
            for (preset in presets) {
                if (!isActive || seed.isRecycled) break
                val thumb = renderSingle(seed, preset)
                if (thumb != null) {
                    output[preset.id] = thumb
                }
            }
            if (!isActive) {
                recycleAll(output, seed)
                return@withContext emptyMap()
            }
            output
        } catch (ce: CancellationException) {
            recycleAll(output, seed)
            throw ce
        }
    }

    private fun recycleAll(output: Map<String, Bitmap>, seed: Bitmap) {
        output.values.forEach { bmp ->
            if (bmp !== seed && !bmp.isRecycled) bmp.recycle()
        }
    }

    private suspend fun renderSingle(seed: Bitmap, preset: CameraPreset): Bitmap? {
        if (preset.isOriginal) {
            return runSuspendCatching { seed.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        }
        val grade = SliderMapper.resolveGrade(
            preset = preset,
            tweak = SimpleTweak.DEFAULT,
            opticalFx = preset.defaultOpticalFx
        )
        val lut = preset.lutAssetPath?.let { path ->
            withContext(ioDispatcher) { presetRepository.loadLut(path) }
        }
        return runSuspendCatching {
            bitmapGrader.grade(seed, grade, lut)
        }.getOrNull()
    }
}
