package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Matrix
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.util.rethrowIfCancellation
import timber.log.Timber

/**
 * Executes the still-photo export pipeline (`BitmapGrader` -> `DateStampRenderer` ->
 * `SignatureFrameRenderer` -> `MediaStoreSaver`) and guarantees intermediate bitmap recycling.
 */
internal class PhotoExportPipeline(
    private val saver: MediaStoreSaver,
    private val bitmapGrader: BitmapGrader
) {

    fun mirrorBitmapHorizontally(source: Bitmap): Bitmap {
        if (source.isRecycled) return source
        val matrix = Matrix().apply { postScale(-1f, 1f, source.width * 0.5f, source.height * 0.5f) }
        val mirrored = runCatching {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }.getOrNull() ?: return source
        if (mirrored !== source && !source.isRecycled) {
            source.recycle()
        }
        return mirrored
    }

    fun gradeFrameAndSave(
        decoded: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        dateStampText: String?,
        exifMetadata: SafeExifMetadata? = null
    ): MediaUri? {
        var graded: Bitmap? = null
        var stamped: Bitmap? = null
        var finalBitmap: Bitmap? = null
        return try {
            graded = bitmapGrader.grade(decoded, grade, lutData)
            if (graded !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }
            stamped = DateStampRenderer.applyIfEnabled(graded, dateStampText)
            if (stamped !== graded && !graded.isRecycled) {
                graded.recycle()
            }
            finalBitmap = SignatureFrameRenderer.applyIfEnabled(
                source = stamped,
                config = frameConfig,
                deviceMarketingName = deviceMarketingName,
                presetName = presetName
            )
            if (finalBitmap !== stamped && !stamped.isRecycled) {
                stamped.recycle()
            }
            saver.saveJpeg(
                bitmap = finalBitmap,
                presetSlug = presetName,
                exifMetadata = exifMetadata
            )?.let { MediaUri(it.toString()) }
        } catch (e: Throwable) {
            e.rethrowIfCancellation()
            Timber.w(e, "Failed to grade and save photo")
            null
        } finally {
            if (finalBitmap != null && finalBitmap !== stamped && finalBitmap !== graded && finalBitmap !== decoded && !finalBitmap.isRecycled) {
                finalBitmap.recycle()
            }
            if (stamped != null && stamped !== graded && stamped !== decoded && !stamped.isRecycled) {
                stamped.recycle()
            }
            if (graded != null && graded !== decoded && !graded.isRecycled) {
                graded.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }
}
