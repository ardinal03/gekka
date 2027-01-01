package com.aex.gekka.di

import android.content.Context
import androidx.core.content.res.ResourcesCompat
import com.aex.gekka.R
import com.aex.gekka.data.media.DateStampRenderer
import com.aex.gekka.data.media.SignatureFrameRenderer
import com.aex.gekka.domain.repository.MediaRepository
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
            mediaRepository.cleanupStalePendingMedia()
            SignatureFrameRenderer.customBoldTypeface = runCatching {
                ResourcesCompat.getFont(appContext, R.font.plus_jakarta_sans_bold)
            }.getOrNull()
            SignatureFrameRenderer.customRegularTypeface = runCatching {
                ResourcesCompat.getFont(appContext, R.font.plus_jakarta_sans_regular)
            }.getOrNull()
            DateStampRenderer.customDateTypeface = runCatching {
                ResourcesCompat.getFont(appContext, R.font.jetbrains_mono_semibold)
            }.getOrNull()
        }
    }
}
