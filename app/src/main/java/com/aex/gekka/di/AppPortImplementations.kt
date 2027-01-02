package com.aex.gekka.di

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.aex.gekka.data.media.GalleryPhotoReader
import com.aex.gekka.data.media.GalleryPreviewLoader
import com.aex.gekka.data.media.PresetThumbnailRenderer
import com.aex.gekka.data.media.VideoTrimmer
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ExternalMediaMeta
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.ThermalLevel
import com.aex.gekka.domain.preset.CubeLutData
import com.aex.gekka.domain.repository.PresetRepository
import com.aex.gekka.engine.camera.GekkaShutterSound
import com.aex.gekka.engine.camera.ThermalMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidCameraAudioFeedback @Inject constructor(
    private val shutterSound: GekkaShutterSound
) : CameraAudioFeedback {
    override fun playShutterClick() = shutterSound.playShutterClick()
    override fun playVideoStart() = shutterSound.playVideoStart()
    override fun playVideoStop() = shutterSound.playVideoStop()
    override fun isMandatoryByRegion(): Boolean = shutterSound.isMandatoryByRegion()
    override fun release() = shutterSound.releaseAudioResources()
}

@Singleton
class AndroidThermalStateSource @Inject constructor(
    private val thermalMonitor: ThermalMonitor
) : ThermalStateSource {
    override val thermalLevel: StateFlow<ThermalLevel> get() = thermalMonitor.thermalLevel
    override fun start() = thermalMonitor.start()
    override fun stop() = thermalMonitor.stop()
}

@Singleton
class AndroidContentUriResolver @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val galleryPhotoReader: GalleryPhotoReader
) : ContentUriResolver {

    override fun openInputStream(uriString: String): InputStream? {
        val uri = parseContentUri(uriString) ?: return null
        return try {
            appContext.contentResolver.openInputStream(uri)
        } catch (e: SecurityException) {
            Timber.w(e, "Permission denied opening content URI stream")
            null
        } catch (e: IOException) {
            Timber.w(e, "I/O error opening content URI stream")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid content URI for stream")
            null
        }
    }

    override fun resolveDisplayName(uriString: String): String? {
        val uri = parseContentUri(uriString) ?: return null
        return try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx < 0) return@use null
                cursor.getString(idx)
                    ?.replace(CUBE_EXT_REGEX, "")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
        } catch (e: SecurityException) {
            Timber.w(e, "Permission denied resolving display name")
            null
        } catch (e: IOException) {
            Timber.w(e, "I/O error resolving display name")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid content URI resolving display name")
            null
        }
    }

    override fun resolveFileSizeBytes(uriString: String): Long? {
        val uri = parseContentUri(uriString) ?: return null
        return try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx < 0) return@use null
                cursor.getLong(idx).takeIf { it > 0L }
            }
        } catch (e: SecurityException) {
            Timber.w(e, "Permission denied resolving file size")
            null
        } catch (e: IOException) {
            Timber.w(e, "I/O error resolving file size")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid content URI resolving file size")
            null
        }
    }

    override fun resolveExternalMediaInfo(uriString: String): ExternalMediaMeta? {
        val uri = parseContentUri(uriString) ?: return null
        return try {
            val info = galleryPhotoReader.readExternalMediaInfo(uri)
            ExternalMediaMeta(
                isVideo = info.isVideo,
                width = info.width,
                height = info.height,
                durationMs = info.durationMs
            )
        } catch (e: SecurityException) {
            Timber.w(e, "Permission denied reading external media metadata")
            null
        } catch (e: IOException) {
            Timber.w(e, "I/O error reading external media metadata")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid content URI reading external media metadata")
            null
        }
    }

    private fun parseContentUri(uriString: String): Uri? {
        if (uriString.isBlank()) return null
        val parsed = try {
            uriString.toUri()
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Malformed URI string")
            return null
        }
        if (!parsed.scheme.equals("content", ignoreCase = true)) {
            Timber.w("Rejected non-content URI scheme")
            return null
        }
        return parsed
    }

    companion object {
        private val CUBE_EXT_REGEX = Regex("\\.cube$", RegexOption.IGNORE_CASE)
    }
}

@Singleton
class AndroidGalleryPreviewFacade @Inject constructor(
    private val presetRepository: PresetRepository,
    private val galleryPreviewLoader: GalleryPreviewLoader,
    private val presetThumbnailRenderer: PresetThumbnailRenderer,
    private val videoTrimmer: VideoTrimmer
) : GalleryPreviewFacade {

    override suspend fun loadLut(path: String): CubeLutData? = presetRepository.loadLut(path)

    override suspend fun loadOriginalPreview(uri: MediaUri): Bitmap? =
        galleryPreviewLoader.loadOriginalPreview(uri)

    override suspend fun loadThumbnail(uri: MediaUri): Bitmap? =
        galleryPreviewLoader.loadOriginalPreview(uri, maxEdgePx = 160)

    override suspend fun loadPhotoDateTakenMs(uri: MediaUri): Long? =
        galleryPreviewLoader.loadPhotoDateTakenMs(uri)

    override suspend fun renderPreview(
        original: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String,
        dateStampText: String?,
        cropTransform: PhotoCropTransform
    ): Bitmap? = galleryPreviewLoader.renderGradedPreview(
        original = original,
        grade = grade,
        lutData = lutData,
        frameConfig = frameConfig,
        deviceMarketingName = deviceMarketingName,
        presetName = presetName,
        dateStampText = dateStampText,
        cropTransform = cropTransform
    )

    override suspend fun renderCameraPresetThumbnails(
        rawSnapshot: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap> = presetThumbnailRenderer.renderThumbnails(rawSnapshot, presets)

    override suspend fun renderEditorPresetThumbnails(
        fullBitmap: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap> {
        val seed = presetThumbnailRenderer.createSquareSeed(fullBitmap) ?: return emptyMap()
        return try {
            presetThumbnailRenderer.renderThumbnails(seed, presets)
        } finally {
            if (!seed.isRecycled) seed.recycle()
        }
    }

    override suspend fun loadVideoTimelineStrip(uri: MediaUri, durationMs: Long): List<Bitmap> =
        videoTrimmer.extractTimelineStrip(uri.value.toUri(), durationMs)
}

@Singleton
class SystemElapsedClock @Inject constructor() : ElapsedClock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}
