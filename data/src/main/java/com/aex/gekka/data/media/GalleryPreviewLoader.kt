package com.aex.gekka.data.media

import android.graphics.Bitmap
import androidx.core.net.toUri
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.preset.CubeLutData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Decodes fast downsampled (`<= 1280px`) EXIF-oriented previews and renders GPU-graded bitmaps
 * (+ optional Leica Signature Frame) for the in-app Gallery Re-Preset Editor.
 */
class GalleryPreviewLoader(
    private val reader: GalleryPhotoReader,
    private val bitmapGrader: BitmapGrader
) {
    suspend fun loadOriginalPreview(sourceUri: MediaUri, maxEdgePx: Int = PREVIEW_MAX_EDGE): Bitmap? =
        withContext(Dispatchers.IO) {
            reader.decodeOrientedBitmap(sourceUri.value.toUri(), maxEdgePx)
        }

    suspend fun loadPhotoDateTakenMs(sourceUri: MediaUri): Long? =
        withContext(Dispatchers.IO) {
            reader.readPhotoDateTakenMs(sourceUri.value.toUri())
        }

    suspend fun renderGradedPreview(
        original: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String,
        dateStampText: String? = null
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (original.isRecycled) return@withContext null
        var graded: Bitmap? = null
        var stamped: Bitmap? = null
        runCatching {
            val safeGraded = bitmapGrader.grade(original, grade, lutData)
            graded = safeGraded
            if (!isActive) {
                if (safeGraded !== original && !safeGraded.isRecycled) safeGraded.recycle()
                return@runCatching null
            }
            val safeStamped = DateStampRenderer.applyIfEnabled(safeGraded, dateStampText)
            stamped = safeStamped
            if (safeStamped !== safeGraded && safeGraded !== original && !safeGraded.isRecycled) {
                safeGraded.recycle()
            }
            if (!isActive) {
                if (safeStamped !== original && !safeStamped.isRecycled) safeStamped.recycle()
                return@runCatching null
            }
            val framed = SignatureFrameRenderer.applyIfEnabled(
                source = safeStamped,
                config = frameConfig,
                deviceMarketingName = deviceMarketingName,
                presetName = presetName
            )
            if (framed !== safeStamped && safeStamped !== original && !safeStamped.isRecycled) {
                safeStamped.recycle()
            }
            if (!isActive) {
                if (framed !== original && !framed.isRecycled) framed.recycle()
                return@runCatching null
            }
            framed
        }.onFailure {
            val s = stamped
            if (s != null && s !== graded && s !== original && !s.isRecycled) s.recycle()
            val g = graded
            if (g != null && g !== original && !g.isRecycled) g.recycle()
        }.getOrNull()
    }

    companion object {
        private const val PREVIEW_MAX_EDGE = 1280
    }
}
