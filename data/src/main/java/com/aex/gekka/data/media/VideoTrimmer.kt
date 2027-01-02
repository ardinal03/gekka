package com.aex.gekka.data.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.preset.CubeLutData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

/**
 * MP4 video trimmer & optional audio stripper backed by Media3 [Transformer] with trim optimization
 * enabled, main-looper safe cancellation, and `IS_PENDING` cleanup.
 */
class VideoTrimmer internal constructor(
    context: Context,
    private val saver: MediaStoreSaver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val videoEffectFactory: VideoEffectFactory? = null,
    private val mainLooperDispatch: (() -> Unit) -> Unit = { block ->
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            Handler(Looper.getMainLooper()).post(block)
        }
    }
) {
    private val appContext = context.applicationContext
    private val stripExtractor = VideoTimelineStripExtractor(appContext.contentResolver, ioDispatcher)

    @OptIn(UnstableApi::class, ExperimentalApi::class)
    suspend fun trimToGallery(
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        keepAudio: Boolean,
        grade: ResolvedShaderGrade? = null,
        lutData: CubeLutData? = null,
        onProgress: (Float) -> Unit = {}
    ): Uri? {
        if (!sourceUri.isAllowedMediaScheme()) return null
        val safeStartMs = startMs.coerceIn(0L, MAX_SAFE_TRIM_MS)
        val safeEndMs = endMs.coerceIn(safeStartMs + 100L, MAX_SAFE_TRIM_MS + 100L)

        val pendingUri = withContext(ioDispatcher) {
            saver.createPendingVideoUri(presetSlug = "trim")
        } ?: return null
        val tempFile = File(appContext.cacheDir, "$TEMP_PREFIX${UUID.randomUUID()}$TEMP_EXT")
        var committed = false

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

            val videoEffect = if (grade != null && videoEffectFactory != null) {
                videoEffectFactory.create(grade, lutData)
            } else {
                null
            }
            val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(!keepAudio)
                .apply {
                    if (videoEffect != null) {
                        setEffects(Effects(emptyList(), listOf(videoEffect)))
                    }
                }
                .build()

            val exported = withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine { cont ->
                    var progressJob: kotlinx.coroutines.Job? = null
                    val transformer = Transformer.Builder(appContext)
                        .experimentalSetTrimOptimizationEnabled(videoEffect == null)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(
                                composition: Composition,
                                exportResult: ExportResult
                            ) {
                                progressJob?.cancel()
                                onProgress(1f)
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                progressJob?.cancel()
                                Timber.w(exportException, "Media3 Transformer trim failed")
                                if (cont.isActive) cont.resume(false)
                            }
                        })
                        .build()

                    cont.invokeOnCancellation {
                        progressJob?.cancel()
                        dispatchCancelOnMain(mainLooperDispatch, transformer::cancel)
                    }
                    transformer.start(editedMediaItem, tempFile.absolutePath)
                    val progressHolder = ProgressHolder()
                    progressJob = CoroutineScope(cont.context).launch {
                        while (isActive && cont.isActive) {
                            val state = transformer.getProgress(progressHolder)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress((progressHolder.progress / 100f).coerceIn(0f, 1f))
                            }
                            delay(PROGRESS_POLL_MS.milliseconds)
                        }
                    }
                }
            }

            if (!exported || !tempFile.isFile || tempFile.length() <= 0L) {
                return null
            }

            val copied = withContext(ioDispatcher) {
                copyTempFileToPendingUri(tempFile, pendingUri)
            }
            if (!copied) return null

            committed = withContext(ioDispatcher) {
                saver.commitPendingVideo(pendingUri)
            }
            if (committed) pendingUri else null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: IOException) {
            Timber.w(e, "IO failure trimming video to gallery")
            null
        } catch (e: SecurityException) {
            Timber.w(e, "Security failure trimming video to gallery")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Invalid argument trimming video to gallery")
            null
        } catch (e: IllegalStateException) {
            Timber.w(e, "Illegal state trimming video to gallery")
            null
        } finally {
            withContext(NonCancellable + ioDispatcher) {
                if (!committed) {
                    saver.discardPendingUri(pendingUri)
                }
                if (tempFile.exists() && !tempFile.delete()) {
                    Timber.d("Best-effort temp trim file delete returned false")
                }
            }
        }
    }

    suspend fun extractTimelineStrip(
        videoUri: Uri,
        durationMs: Long,
        count: Int = 8
    ): List<Bitmap> = stripExtractor.extract(videoUri, durationMs, count)

    internal fun cleanupStaleTempFiles(olderThanMs: Long = DEFAULT_STALE_TEMP_AGE_MS) {
        val cutoffMs = System.currentTimeMillis() - olderThanMs.coerceAtLeast(0L)
        try {
            appContext.cacheDir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    file.name.startsWith(TEMP_PREFIX) &&
                    file.name.endsWith(TEMP_EXT) &&
                    file.lastModified() < cutoffMs
                ) {
                    file.delete()
                }
            }
        } catch (e: SecurityException) {
            Timber.d(e, "Best-effort stale trim temp cleanup")
        }
    }

    private suspend fun copyTempFileToPendingUri(tempFile: File, pendingUri: Uri): Boolean = try {
        appContext.contentResolver.openOutputStream(pendingUri)?.use { out ->
            tempFile.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
            }
            out.flush()
            true
        } ?: false
    } catch (e: IOException) {
        Timber.w(e, "Failed to copy trimmed MP4 into MediaStore")
        false
    } catch (e: SecurityException) {
        Timber.w(e, "Security failure copying trimmed MP4 into MediaStore")
        false
    }

    internal companion object {
        private const val TEMP_PREFIX = "gekka_trim_"
        private const val TEMP_EXT = ".mp4"
        private const val DEFAULT_STALE_TEMP_AGE_MS = 10L * 60L * 1_000L
        private const val MAX_SAFE_TRIM_MS = (Long.MAX_VALUE / 1_000L) - 1_000L
        private const val PROGRESS_POLL_MS = 80L

        internal fun dispatchCancelOnMain(
            dispatcher: (() -> Unit) -> Unit,
            cancelAction: () -> Unit
        ) {
            dispatcher {
                try {
                    cancelAction()
                } catch (e: IllegalStateException) {
                    Timber.d(e, "Transformer cancel ignored")
                }
            }
        }
    }
}
