package com.aex.gekka.data.media

import android.graphics.Bitmap
import androidx.core.net.toUri
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.preset.CubeLutData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Decodes fast downsampled (`<= 1280px`) EXIF-oriented previews and renders GPU-graded bitmaps
 * (+ optional Leica Signature Frame) for the in-app Gallery Re-Preset Editor.
 */
public class GalleryPreviewLoader(
    private val reader: GalleryPhotoReader,
    private val bitmapGrader: BitmapGrader,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    public suspend fun loadOriginalPreview(sourceUri: MediaUri, maxEdgePx: Int = PREVIEW_MAX_EDGE): Bitmap? =
        withContext(ioDispatcher) {
            reader.decodeOrientedBitmap(sourceUri.value.toUri(), maxEdgePx)
        }

    public suspend fun loadPhotoDateTakenMs(sourceUri: MediaUri): Long? =
        withContext(ioDispatcher) {
            reader.readPhotoDateTakenMs(sourceUri.value.toUri())
        }

    public suspend fun renderGradedPreview(
        original: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String,
        dateStampText: String? = null,
        cropTransform: PhotoCropTransform = PhotoCropTransform.IDENTITY
    ): Bitmap? = withContext(defaultDispatcher) {
        if (original.isRecycled) return@withContext null
        var cropped: Bitmap? = null
        var graded: Bitmap? = null
        var stamped: Bitmap? = null
        fun recycleIntermediates() {
            val s = stamped
            if (s != null && s !== graded && s !== cropped && s !== original && !s.isRecycled) s.recycle()
            val g = graded
            if (g != null && g !== cropped && g !== original && !g.isRecycled) g.recycle()
            val c = cropped
            if (c != null && c !== original && !c.isRecycled) c.recycle()
        }
        try {
            val safeCropped = PhotoCropRenderer.applyIfNeeded(original, cropTransform)
            cropped = safeCropped
            if (!isActive) {
                recycleIntermediates()
                return@withContext null
            }
            val safeGraded = if (lutData == null && grade.isNeutralIdentity) {
                safeCropped
            } else {
                bitmapGrader.grade(safeCropped, grade, lutData)
            }
            graded = safeGraded
            if (safeCropped !== original && safeGraded !== safeCropped && !safeCropped.isRecycled) {
                safeCropped.recycle()
            }
            if (!isActive) {
                recycleIntermediates()
                return@withContext null
            }
            val safeStamped = DateStampRenderer.applyIfEnabled(safeGraded, dateStampText)
            stamped = safeStamped
            if (safeStamped !== safeGraded && safeGraded !== original && !safeGraded.isRecycled) {
                safeGraded.recycle()
            }
            if (!isActive) {
                recycleIntermediates()
                return@withContext null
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
                return@withContext null
            }
            framed
        } catch (ce: CancellationException) {
            recycleIntermediates()
            throw ce
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid argument while rendering graded preview")
            recycleIntermediates()
            null
        } catch (e: IllegalStateException) {
            Timber.w(e, "Illegal state while rendering graded preview")
            recycleIntermediates()
            null
        } catch (e: OutOfMemoryError) {
            Timber.w(e, "Out of memory while rendering graded preview")
            recycleIntermediates()
            null
        }
    }

    public companion object {
        private const val PREVIEW_MAX_EDGE = 1280
    }
}
