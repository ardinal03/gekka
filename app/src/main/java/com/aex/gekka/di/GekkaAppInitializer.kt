package com.aex.gekka.di

import android.content.Context
import androidx.core.content.res.ResourcesCompat
import com.aex.gekka.R
import com.aex.gekka.data.media.DateStampRenderer
import com.aex.gekka.data.media.SignatureFrameRenderer
import com.aex.gekka.domain.di.ApplicationScope
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.util.runSuspendCatching
import com.aex.gekka.ui.camera.PermissionStateHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs one-shot application startup initialization off the main thread:
 * cleans up stale pending MediaStore entries and loads editorial fonts.
 */
@Singleton
class GekkaAppInitializer @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    @param:ApplicationScope private val appScope: CoroutineScope,
    private val mediaRepository: MediaRepository
) {
    fun initialize() {
        appScope.launch {
            PermissionStateHelper.preload(appContext)
            mediaRepository.cleanupStalePendingMedia()
            SignatureFrameRenderer.customBoldTypeface = runSuspendCatching {
                ResourcesCompat.getFont(appContext, R.font.plus_jakarta_sans_bold)
            }.getOrNull()
            SignatureFrameRenderer.customRegularTypeface = runSuspendCatching {
                ResourcesCompat.getFont(appContext, R.font.plus_jakarta_sans_regular)
            }.getOrNull()
            DateStampRenderer.customDateTypeface = runSuspendCatching {
                ResourcesCompat.getFont(appContext, R.font.jetbrains_mono_semibold)
            }.getOrNull()
        }
    }
}
