package com.aex.noctis.data.media

import android.graphics.Bitmap
import androidx.core.net.toUri
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.preset.CubeLutData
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

    suspend fun renderGradedPreview(
        original: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (original.isRecycled) return@withContext null
        var graded: Bitmap? = null
        runCatching {
            val safeGraded = bitmapGrader.grade(original, grade, lutData)
            graded = safeGraded
            if (!isActive) {
                if (safeGraded !== original && !safeGraded.isRecycled) safeGraded.recycle()
                return@runCatching null
            }
            val framed = SignatureFrameRenderer.applyIfEnabled(
                source = safeGraded,
                config = frameConfig,
                deviceMarketingName = deviceMarketingName,
                presetName = presetName
            )
            if (framed !== safeGraded && safeGraded !== original && !safeGraded.isRecycled) {
                safeGraded.recycle()
            }
            framed
        }.onFailure {
            val g = graded
            if (g != null && g !== original && !g.isRecycled) g.recycle()
        }.getOrNull()
    }

    companion object {
        private const val PREVIEW_MAX_EDGE = 1280
    }
}
