package com.aex.noctis.data.media

import android.graphics.Bitmap
import androidx.core.net.toUri
import com.aex.noctis.domain.camera.AspectRatioCropMath
import com.aex.noctis.domain.model.GalleryPhotoItem
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.PhotoAspectRatio
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SignatureFrameConfig
import com.aex.noctis.domain.preset.CubeLutData
import com.aex.noctis.domain.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Concrete Android implementation of `:domain`'s [MediaRepository].
 */
class AndroidMediaRepository(
    private val saver: MediaStoreSaver,
    private val reader: GalleryPhotoReader,
    private val bitmapGrader: BitmapGrader
) : MediaRepository {

    override suspend fun listRecentPhotos(limit: Int): List<GalleryPhotoItem> =
        withContext(Dispatchers.IO) {
            reader.listAppOwnedPhotos(limit)
        }

    override suspend fun saveCapturedJpeg(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio
    ): MediaUri? = withContext(Dispatchers.IO) {
        val decoded = reader.decodeOrientedBytes(jpegBytes) ?: return@withContext null
        val cropped = cropToAspectOrSelf(decoded, aspectRatio)
        gradeFrameAndSave(cropped, grade, lutData, presetName, frameConfig, deviceMarketingName)
    }

    private fun cropToAspectOrSelf(source: Bitmap, aspectRatio: PhotoAspectRatio): Bitmap {
        val rect = AspectRatioCropMath.computeStillCropRect(
            srcWidth = source.width,
            srcHeight = source.height,
            portraitTargetAspect = aspectRatio.portraitAspect
        )
        if (rect.left == 0 && rect.top == 0 && rect.width == source.width && rect.height == source.height) {
            return source
        }
        return try {
            val cropped = Bitmap.createBitmap(source, rect.left, rect.top, rect.width, rect.height)
            if (cropped !== source && !source.isRecycled) {
                source.recycle()
            }
            cropped
        } catch (_: Throwable) {
            source
        }
    }

    override suspend fun exportGradedPhoto(
        sourceUri: MediaUri,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String
    ): MediaUri? = withContext(Dispatchers.IO) {
        val decoded = reader.decodeOrientedBitmap(sourceUri.value.toUri()) ?: return@withContext null
        gradeFrameAndSave(decoded, grade, lutData, presetName, frameConfig, deviceMarketingName)
    }

    override fun createPendingVideoUri(presetSlug: String): MediaUri? =
        saver.createPendingVideoUri(presetSlug)?.let { MediaUri(it.toString()) }

    override fun commitPendingVideo(uri: MediaUri) =
        saver.commitPendingVideo(uri.value.toUri())

    override fun discardPendingVideo(uri: MediaUri) =
        saver.discardPendingUri(uri.value.toUri())

    private fun gradeFrameAndSave(
        decoded: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String
    ): MediaUri? {
        var graded: Bitmap? = null
        var finalBitmap: Bitmap? = null
        return try {
            graded = bitmapGrader.grade(decoded, grade, lutData)
            // Eagerly release decoded bitmap before framing (~50MB peak RAM reduction on 4K exports)
            if (graded !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }
            finalBitmap = SignatureFrameRenderer.applyIfEnabled(
                source = graded,
                config = frameConfig,
                deviceMarketingName = deviceMarketingName,
                presetName = presetName
            )
            // Eagerly release pre-frame bitmap before JPEG compression
            if (finalBitmap !== graded && !graded.isRecycled) {
                graded.recycle()
            }
            saver.saveJpeg(bitmap = finalBitmap, presetSlug = presetName)?.let { MediaUri(it.toString()) }
        } catch (_: Throwable) {
            null
        } finally {
            if (finalBitmap != null && finalBitmap !== graded && finalBitmap !== decoded && !finalBitmap.isRecycled) {
                finalBitmap.recycle()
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
