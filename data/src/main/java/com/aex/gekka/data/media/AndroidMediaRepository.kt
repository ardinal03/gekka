package com.aex.gekka.data.media

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.core.net.toUri
import com.aex.gekka.domain.model.GalleryPhotoItem
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.VideoTrimRequest
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.util.rethrowIfCancellation
import com.aex.gekka.domain.util.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import timber.log.Timber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Concrete Android implementation of `:domain`'s [MediaRepository].
 */
class AndroidMediaRepository(
    private val saver: MediaStoreSaver,
    private val reader: GalleryPhotoReader,
    private val bitmapGrader: BitmapGrader,
    private val videoFrameExtractor: VideoFrameExtractor? = null,
    private val videoTrimmer: VideoTrimmer? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : MediaRepository {

    override suspend fun listRecentPhotos(limit: Int): List<GalleryPhotoItem> =
        withContext(ioDispatcher) {
            reader.listAppOwnedPhotos(limit)
        }

    override suspend fun deleteAppPhoto(uri: MediaUri): Boolean =
        withContext(ioDispatcher) {
            reader.deleteAppOwnedPhoto(uri.value.toUri())
        }

    override suspend fun saveCapturedJpeg(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio,
        dateStampText: String?
    ): MediaUri? = saveCapturedJpegWithAspect(
        jpegBytes = jpegBytes,
        grade = grade,
        lutData = lutData,
        presetName = presetName,
        frameConfig = frameConfig,
        deviceMarketingName = deviceMarketingName,
        aspectRatio = aspectRatio,
        fullAspectOverride = null,
        dateStampText = dateStampText
    )

    override suspend fun saveCapturedJpegWithAspect(
        jpegBytes: ByteArray,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        aspectRatio: PhotoAspectRatio,
        fullAspectOverride: Float?,
        dateStampText: String?,
        mirrorHorizontal: Boolean,
        saveOriginalCopy: Boolean
    ): MediaUri? = withContext(ioDispatcher) {
        val targetAspect = if (aspectRatio == PhotoAspectRatio.FULL &&
            fullAspectOverride != null &&
            fullAspectOverride.isFinite() &&
            fullAspectOverride > 0.2f
        ) {
            fullAspectOverride
        } else {
            aspectRatio.portraitAspect
        }
        val exifMetadata = reader.readSafeExifFromBytes(jpegBytes)
        val decoded = reader.decodeOrientedBytes(
            jpegBytes = jpegBytes,
            portraitTargetAspect = targetAspect
        ) ?: return@withContext null
        val prepared = if (mirrorHorizontal) {
            mirrorBitmapHorizontally(decoded)
        } else {
            decoded
        }
        if (saveOriginalCopy) {
            try {
                saver.saveJpeg(
                    bitmap = prepared,
                    presetSlug = Storage.ORIGINAL_SUFFIX,
                    exifMetadata = exifMetadata,
                    relativePath = MediaStoreSaver.GEKKA_ORIGINALS_RELATIVE_PATH
                )
            } catch (e: Throwable) {
                e.rethrowIfCancellation()
                Timber.w(e, "Best-effort original backup failed; continuing primary graded save")
            }
        }
        gradeFrameAndSave(
            decoded = prepared,
            grade = grade,
            lutData = lutData,
            presetName = presetName,
            frameConfig = frameConfig,
            deviceMarketingName = deviceMarketingName,
            dateStampText = dateStampText,
            exifMetadata = exifMetadata
        )
    }

    override suspend fun saveOrganicDngBytes(
        dngBytes: ByteArray,
        presetName: String
    ): MediaUri? = withContext(ioDispatcher) {
        saver.saveDngBytes(dngBytes = dngBytes, presetSlug = presetName)?.let { MediaUri(it.toString()) }
    }

    private fun mirrorBitmapHorizontally(source: Bitmap): Bitmap {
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

    override fun hasEnoughStorageBytes(minBytes: Long): Boolean =
        saver.hasEnoughStorageBytes(minBytes)

    override fun cleanupStalePendingMedia() =
        saver.cleanupStalePendingMedia()

    override suspend fun exportGradedPhoto(
        sourceUri: MediaUri,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        presetName: String,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        dateStampText: String?,
        cropTransform: PhotoCropTransform
    ): MediaUri? = withContext(ioDispatcher) {
        val uri = sourceUri.value.toUri()
        val exifMetadata = reader.readSafeExifFromUri(uri)
        val decoded = reader.decodeOrientedBitmap(uri) ?: return@withContext null
        val cropped = try {
            PhotoCropRenderer.applyIfNeeded(decoded, cropTransform)
        } catch (e: Throwable) {
            e.rethrowIfCancellation()
            Timber.w(e, "Failed to apply crop transform during export")
            if (!decoded.isRecycled) decoded.recycle()
            return@withContext null
        }
        if (cropped !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        gradeFrameAndSave(
            decoded = cropped,
            grade = grade,
            lutData = lutData,
            presetName = presetName,
            frameConfig = frameConfig,
            deviceMarketingName = deviceMarketingName,
            dateStampText = dateStampText,
            exifMetadata = exifMetadata
        )
    }

    override suspend fun saveVideoSnapshotJpeg(
        jpegBytes: ByteArray,
        presetName: String
    ): MediaUri? = withContext(ioDispatcher) {
        if (jpegBytes.isEmpty()) return@withContext null
        saver.saveRawJpegBytes(
            jpegBytes = jpegBytes,
            presetSlug = presetName
        )?.let { MediaUri(it.toString()) }
    }

    override suspend fun extractVideoFrameToGallery(
        videoUri: MediaUri,
        positionMs: Long
    ): MediaUri? = withContext(ioDispatcher) {
        videoFrameExtractor?.extractAndSaveFrame(videoUri.value.toUri(), positionMs)
            ?.let { MediaUri(it.toString()) }
    }

    override suspend fun trimVideoToGallery(request: VideoTrimRequest): MediaUri? =
        withContext(ioDispatcher) {
            videoTrimmer?.trimToGallery(
                sourceUri = request.sourceUri.value.toUri(),
                startMs = request.startMs,
                endMs = request.endMs,
                keepAudio = request.keepAudio
            )?.let { MediaUri(it.toString()) }
        }

    override fun createPendingVideoUri(presetSlug: String): MediaUri? =
        saver.createPendingVideoUri(presetSlug)?.let { MediaUri(it.toString()) }

    override fun commitPendingVideo(uri: MediaUri): Boolean =
        saver.commitPendingVideo(uri.value.toUri())

    override fun discardPendingVideo(uri: MediaUri) =
        saver.discardPendingUri(uri.value.toUri())

    private fun gradeFrameAndSave(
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
