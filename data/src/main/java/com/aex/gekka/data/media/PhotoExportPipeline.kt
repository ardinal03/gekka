package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Matrix
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.preset.CubeLutData
import kotlinx.coroutines.CancellationException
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
        val mirrored = try {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } catch (e: OutOfMemoryError) {
            Timber.w(e, "Out of memory mirroring selfie bitmap; keeping unmirrored")
            return source
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid bounds mirroring selfie bitmap; keeping unmirrored")
            return source
        }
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
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid argument grading/saving photo")
            null
        } catch (e: IllegalStateException) {
            Timber.w(e, "Illegal state grading/saving photo")
            null
        } catch (e: OutOfMemoryError) {
            Timber.w(e, "Out of memory grading/saving photo")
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
