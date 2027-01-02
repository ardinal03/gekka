package com.aex.gekka.data.di

import android.content.Context
import com.aex.gekka.data.local.GekkaSettingsDataStore
import com.aex.gekka.data.local.LocalPresetRepository
import com.aex.gekka.data.media.AndroidMediaRepository
import com.aex.gekka.data.media.BitmapGrader
import com.aex.gekka.data.media.GalleryPhotoReader
import com.aex.gekka.data.media.GalleryPreviewLoader
import com.aex.gekka.data.media.MediaStoreSaver
import com.aex.gekka.data.media.PresetThumbnailRenderer
import com.aex.gekka.data.media.VideoFrameExtractor
import com.aex.gekka.data.media.VideoTrimmer
import com.aex.gekka.domain.di.DefaultDispatcher
import com.aex.gekka.domain.di.IoDispatcher
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import timber.log.Timber
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
public object DataModule {

    @Provides
    @Singleton
    public fun provideGalleryPhotoReader(@ApplicationContext context: Context): GalleryPhotoReader =
        GalleryPhotoReader(context.contentResolver)

    @Provides
    @Singleton
    public fun providePresetRepository(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): PresetRepository {
        val settingsDataStore = GekkaSettingsDataStore.create(
            context = context,
            scope = CoroutineScope(SupervisorJob() + ioDispatcher)
        )
        return LocalPresetRepository(
            rootDir = File(context.filesDir, Storage.PRESET_STORE_DIR),
            settingsDataStore = settingsDataStore,
            ioScope = CoroutineScope(
                SupervisorJob() + ioDispatcher + CoroutineExceptionHandler { _, err ->
                    Timber.e(err, "Uncaught exception in LocalPresetRepository ioScope")
                }
            ),
            bundledLutOpener = { assetPath ->
                runCatching { context.assets.open(assetPath) }.getOrNull()
            }
        )
    }

    @Provides
    @Singleton
    public fun provideVideoTrimmer(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): VideoTrimmer = VideoTrimmer(context, MediaStoreSaver(context.contentResolver), ioDispatcher)

    @Provides
    @Singleton
    public fun provideMediaRepository(
        @ApplicationContext context: Context,
        reader: GalleryPhotoReader,
        bitmapGrader: BitmapGrader,
        videoTrimmer: VideoTrimmer,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): MediaRepository {
        val saver = MediaStoreSaver(context.contentResolver)
        return AndroidMediaRepository(
            saver = saver,
            reader = reader,
            bitmapGrader = bitmapGrader,
            videoFrameExtractor = VideoFrameExtractor(context, saver),
            videoTrimmer = videoTrimmer,
            ioDispatcher = ioDispatcher
        )
    }

    @Provides
    @Singleton
    public fun provideGalleryPreviewLoader(
        reader: GalleryPhotoReader,
        bitmapGrader: BitmapGrader,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        @DefaultDispatcher defaultDispatcher: CoroutineDispatcher
    ): GalleryPreviewLoader = GalleryPreviewLoader(
        reader = reader,
        bitmapGrader = bitmapGrader,
        ioDispatcher = ioDispatcher,
        defaultDispatcher = defaultDispatcher
    )

    @Provides
    @Singleton
    public fun providePresetThumbnailRenderer(
        bitmapGrader: BitmapGrader,
        presetRepository: PresetRepository,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        @DefaultDispatcher defaultDispatcher: CoroutineDispatcher
    ): PresetThumbnailRenderer = PresetThumbnailRenderer(
        bitmapGrader = bitmapGrader,
        presetRepository = presetRepository,
        ioDispatcher = ioDispatcher,
        defaultDispatcher = defaultDispatcher
    )
}
