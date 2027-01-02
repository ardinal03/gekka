package com.aex.gekka.data.media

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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Concrete Android implementation of `:domain`'s [MediaRepository].
 */
internal class AndroidMediaRepository(
    private val saver: MediaStoreSaver,
    private val reader: GalleryPhotoReader,
    bitmapGrader: BitmapGrader,
    private val videoFrameExtractor: VideoFrameExtractor? = null,
    private val videoTrimmer: VideoTrimmer? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : MediaRepository {

    private val exportPipeline = PhotoExportPipeline(saver, bitmapGrader)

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
            exportPipeline.mirrorBitmapHorizontally(decoded)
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
            } catch (ce: CancellationException) {
                if (!prepared.isRecycled) prepared.recycle()
                throw ce
            } catch (e: IllegalArgumentException) {
                Timber.w(e, "Best-effort original backup failed; continuing primary graded save")
            } catch (e: IllegalStateException) {
                Timber.w(e, "Best-effort original backup failed; continuing primary graded save")
            } catch (e: OutOfMemoryError) {
                Timber.w(e, "Best-effort original backup OOM; continuing primary graded save")
            }
        }
        exportPipeline.gradeFrameAndSave(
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

    override fun hasEnoughStorageBytes(minBytes: Long): Boolean =
        saver.hasEnoughStorageBytes(minBytes)

    override suspend fun cleanupStalePendingMedia() = withContext(ioDispatcher) {
        saver.cleanupStalePendingMedia()
        videoTrimmer?.cleanupStaleTempFiles()
        Unit
    }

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
        var cropCompleted = false
        val cropped = try {
            PhotoCropRenderer.applyIfNeeded(decoded, cropTransform).also {
                cropCompleted = true
            }
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid crop transform during export")
            return@withContext null
        } catch (e: OutOfMemoryError) {
            Timber.w(e, "Out of memory applying crop transform during export")
            return@withContext null
        } finally {
            if (!cropCompleted && !decoded.isRecycled) {
                decoded.recycle()
            }
        }
        if (cropped !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        exportPipeline.gradeFrameAndSave(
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

    override suspend fun trimVideoToGallery(
        request: VideoTrimRequest,
        onProgress: (Float) -> Unit
    ): MediaUri? =
        withContext(ioDispatcher) {
            videoTrimmer?.trimToGallery(
                sourceUri = request.sourceUri.value.toUri(),
                startMs = request.startMs,
                endMs = request.endMs,
                keepAudio = request.keepAudio,
                grade = request.grade,
                lutData = request.lutData,
                onProgress = onProgress
            )?.let { MediaUri(it.toString()) }
        }

    override fun createPendingVideoUri(presetSlug: String): MediaUri? =
        saver.createPendingVideoUri(presetSlug)?.let { MediaUri(it.toString()) }

    override fun commitPendingVideo(uri: MediaUri): Boolean =
        saver.commitPendingVideo(uri.value.toUri())

    override fun discardPendingVideo(uri: MediaUri) =
        saver.discardPendingUri(uri.value.toUri())
}
