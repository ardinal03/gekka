package com.aex.gekka.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

/**
 * MP4 video trimmer & optional audio stripper backed by Media3 [Transformer] with trim optimization
 * enabled (remuxing GOP-aligned segments without re-encoding when possible) and `MediaMetadataRetriever`
 * for lightweight timeline keyframe thumbnails.
 */
public class VideoTrimmer internal constructor(
    context: Context,
    private val saver: MediaStoreSaver
) {
    private val appContext = context.applicationContext

    @OptIn(UnstableApi::class, ExperimentalApi::class)
    public suspend fun trimToGallery(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        keepAudio: Boolean
    ): Uri? {
        val safeStartMs = startMs.coerceIn(0L, MAX_SAFE_TRIM_MS)
        val safeEndMs = endMs.coerceIn(safeStartMs + 100L, MAX_SAFE_TRIM_MS + 100L)

        val pendingUri = saver.createPendingVideoUri(presetSlug = "trim") ?: return null
        val tempFile = File(appContext.cacheDir, "gekka_trim_${UUID.randomUUID()}.mp4")

        return try {
            val mediaItem = MediaItem.Builder()
                .setUri(sourceUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(safeStartMs)
                        .setEndPositionMs(safeEndMs)
                        .build()
                )
                .build()

            val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(!keepAudio)
                .build()

            val exported = withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine { cont ->
                    val transformer = Transformer.Builder(appContext)
                        .experimentalSetTrimOptimizationEnabled(true)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(
                                composition: Composition,
                                exportResult: ExportResult
                            ) {
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                Timber.w(exportException, "Media3 Transformer trim failed for %s", sourceUri)
                                if (cont.isActive) cont.resume(false)
                            }
                        })
                        .build()

                    cont.invokeOnCancellation {
                        transformer.cancel()
                    }
                    transformer.start(editedMediaItem, tempFile.absolutePath)
                }
            }

            if (!exported || !tempFile.isFile || tempFile.length() <= 0L) {
                saver.discardPendingUri(pendingUri)
                return null
            }

            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openOutputStream(pendingUri)?.use { out ->
                        tempFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                        true
                    } ?: false
                }.onFailure { err ->
                    Timber.w(err, "Failed to copy trimmed MP4 into MediaStore")
                }.getOrDefault(false)
            }

            if (!copied) {
                saver.discardPendingUri(pendingUri)
                return null
            }

            if (saver.commitPendingVideo(pendingUri)) pendingUri else null
        } catch (e: Throwable) {
            Timber.w(e, "Failed to trim video to gallery")
            saver.discardPendingUri(pendingUri)
            null
        } finally {
            runCatching {
                if (tempFile.exists()) tempFile.delete()
            }.onFailure { err ->
                Timber.d(err, "Best-effort temp trim file cleanup")
            }
        }
    }

    /**
     * Extracts [count] lightweight keyframe thumbnails (`<=160px`, `<120ms` total on 4K 60fps)
     * for the `VideoTrimSheet` timeline strip.
     */
    public fun extractTimelineStrip(videoUri: Uri, durationMs: Long, count: Int = 8): List<Bitmap> {
        val safeCount = count.coerceIn(2, 12)
        val safeDur = durationMs.coerceIn(500L, MAX_SAFE_TRIM_MS)
        val pfd = runCatching {
            appContext.contentResolver.openFileDescriptor(videoUri, "r")
        }.getOrNull() ?: return emptyList()
        val retriever = MediaMetadataRetriever()
        val result = ArrayList<Bitmap>(safeCount)
        return try {
            retriever.setDataSource(pfd.fileDescriptor)
            for (i in 0 until safeCount) {
                val frac = if (safeCount <= 1) 0f else i.toFloat() / (safeCount - 1).toFloat()
                val timeUs = (safeDur * frac).toLong() * 1_000L
                val bmp = retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    160,
                    160
                )
                if (bmp != null) result += bmp
            }
            result
        } catch (e: Throwable) {
            Timber.w(e, "Failed to extract video timeline strip")
            result
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                Timber.d(e, "Best-effort MediaMetadataRetriever release")
            }
            closeQuietly(pfd)
        }
    }

    private fun closeQuietly(pfd: ParcelFileDescriptor) {
        try {
            pfd.close()
        } catch (e: Exception) {
            Timber.d(e, "Best-effort ParcelFileDescriptor close")
        }
    }

    public companion object {
        private const val MAX_SAFE_TRIM_MS = (Long.MAX_VALUE / 1_000L) - 1_000L
    }
}
