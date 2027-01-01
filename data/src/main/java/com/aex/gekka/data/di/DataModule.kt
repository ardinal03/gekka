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
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideGalleryPhotoReader(@ApplicationContext context: Context): GalleryPhotoReader =
        GalleryPhotoReader(context.contentResolver)

    @Provides
    @Singleton
    fun provideGekkaSettingsDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): GekkaSettingsDataStore = GekkaSettingsDataStore.create(
        context = context,
        scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    )

    @Provides
    @Singleton
    fun providePresetRepository(
        @ApplicationContext context: Context,
        settingsDataStore: GekkaSettingsDataStore,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): PresetRepository = LocalPresetRepository(
        rootDir = File(context.filesDir, Storage.PRESET_STORE_DIR),
        settingsDataStore = settingsDataStore,
        ioScope = CoroutineScope(
            SupervisorJob() + ioDispatcher + CoroutineExceptionHandler { _, _ -> }
        ),
        bundledLutOpener = { assetPath ->
            runCatching { context.assets.open(assetPath) }.getOrNull()
        }
    )

    @Provides
    @Singleton
    fun provideMediaStoreSaver(@ApplicationContext context: Context): MediaStoreSaver =
        MediaStoreSaver(context.contentResolver)

    @Provides
    @Singleton
    fun provideVideoFrameExtractor(
        @ApplicationContext context: Context,
        saver: MediaStoreSaver
    ): VideoFrameExtractor = VideoFrameExtractor(context, saver)

    @Provides
    @Singleton
    fun provideVideoTrimmer(
        @ApplicationContext context: Context,
        saver: MediaStoreSaver
    ): VideoTrimmer = VideoTrimmer(context, saver)

    @Provides
    @Singleton
    fun provideMediaRepository(
        saver: MediaStoreSaver,
        reader: GalleryPhotoReader,
        bitmapGrader: BitmapGrader,
        videoFrameExtractor: VideoFrameExtractor,
        videoTrimmer: VideoTrimmer,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): MediaRepository = AndroidMediaRepository(
        saver = saver,
        reader = reader,
        bitmapGrader = bitmapGrader,
        videoFrameExtractor = videoFrameExtractor,
        videoTrimmer = videoTrimmer,
        ioDispatcher = ioDispatcher
    )

    @Provides
    @Singleton
    fun provideGalleryPreviewLoader(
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
    fun providePresetThumbnailRenderer(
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
