package com.aex.gekka.di

import android.content.Context
import androidx.core.content.res.ResourcesCompat
import com.aex.gekka.R
import com.aex.gekka.data.media.DateStampRenderer
import com.aex.gekka.data.media.SignatureFrameRenderer
import com.aex.gekka.domain.di.ApplicationScope
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PermissionStateStore
import com.aex.gekka.domain.util.runSuspendCatching
import com.aex.gekka.ui.camera.PermissionStateHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs one-shot application startup initialization off the main thread:
 * binds [PermissionStateStore], cleans up stale pending MediaStore entries & orphan temp
 * video-trim files, and loads editorial fonts in parallel.
 */
@Singleton
class GekkaAppInitializer @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    @param:ApplicationScope private val appScope: CoroutineScope,
    private val mediaRepository: MediaRepository,
    private val permissionStateStore: PermissionStateStore
) {
    private val initialized = AtomicBoolean(false)

    fun initialize() {
        if (!initialized.compareAndSet(false, true)) return
        PermissionStateHelper.bindStore(permissionStateStore)
        appScope.launch {
            launch {
                runSuspendCatching { permissionStateStore.preload() }
                    .onFailure { err -> Timber.w(err, "Failed to preload permission state") }
            }
            launch {
                runSuspendCatching { mediaRepository.cleanupStalePendingMedia() }
                    .onFailure { err -> Timber.w(err, "Failed to clean up stale pending media") }
                cleanupOrphanTrimTempFiles()
            }
            launch {
                SignatureFrameRenderer.customBoldTypeface = loadFontOrNull(R.font.plus_jakarta_sans_bold)
                SignatureFrameRenderer.customRegularTypeface = loadFontOrNull(R.font.plus_jakarta_sans_regular)
                DateStampRenderer.customDateTypeface = loadFontOrNull(R.font.jetbrains_mono_semibold)
            }
        }
    }

    private fun loadFontOrNull(resId: Int) = try {
        ResourcesCompat.getFont(appContext, resId)
    } catch (e: RuntimeException) {
        Timber.w(e, "Failed to load bundled font resource")
        null
    }

    private fun cleanupOrphanTrimTempFiles() {
        try {
            val cacheDir = appContext.cacheDir ?: return
            val files = cacheDir.listFiles { _, name ->
                name.startsWith(TRIM_TEMP_PREFIX) && name.endsWith(TRIM_TEMP_SUFFIX)
            } ?: return
            files.forEach { file ->
                if (!file.delete()) {
                    Timber.d("Unable to delete orphan trim temp file: %s", file.name)
                }
            }
        } catch (e: SecurityException) {
            Timber.w(e, "Failed scanning cacheDir for orphan trim temp files")
        }
    }

    private companion object {
        private const val TRIM_TEMP_PREFIX = "gekka_trim_"
        private const val TRIM_TEMP_SUFFIX = ".mp4"
    }
}
