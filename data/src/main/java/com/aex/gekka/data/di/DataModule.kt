package com.aex.gekka.data.di

import android.content.Context
import com.aex.gekka.data.local.GekkaSettingsDataStore
import com.aex.gekka.data.local.LocalPresetRepository
import com.aex.gekka.data.local.PermissionStateDataStore
import com.aex.gekka.data.media.AndroidMediaRepository
import com.aex.gekka.data.media.BitmapGrader
import com.aex.gekka.data.media.VideoEffectFactory
import com.aex.gekka.data.media.GalleryPhotoReader
import com.aex.gekka.data.media.GalleryPreviewLoader
import com.aex.gekka.data.media.MediaStoreSaver
import com.aex.gekka.data.media.PresetThumbnailRenderer
import com.aex.gekka.data.media.VideoFrameExtractor
import com.aex.gekka.data.media.VideoTrimmer
import com.aex.gekka.domain.di.ApplicationScope
import com.aex.gekka.domain.di.DefaultDispatcher
import com.aex.gekka.domain.di.IoDispatcher
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PermissionStateStore
import com.aex.gekka.domain.repository.PresetRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import timber.log.Timber
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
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
    internal fun provideMediaStoreSaver(@ApplicationContext context: Context): MediaStoreSaver =
        MediaStoreSaver(context.contentResolver)

    @Provides
    @Singleton
    fun providePermissionStateStore(
        @ApplicationContext context: Context,
        @ApplicationScope appScope: CoroutineScope
    ): PermissionStateStore = PermissionStateDataStore(context, appScope)

    @Provides
    @Singleton
    fun providePresetRepository(
        @ApplicationContext context: Context,
        @ApplicationScope appScope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): PresetRepository {
        val settingsDataStore = GekkaSettingsDataStore.create(
            context = context,
            scope = appScope
        )
        return LocalPresetRepository(
            rootDir = File(context.filesDir, Storage.PRESET_STORE_DIR),
            settingsDataStore = settingsDataStore,
            ioScope = appScope,
            ioDispatcher = ioDispatcher,
            bundledLutOpener = { assetPath ->
                try {
                    context.assets.open(assetPath)
                } catch (_: FileNotFoundException) {
                    null
                } catch (e: IOException) {
                    Timber.w(e, "Failed opening bundled LUT asset %s", assetPath)
                    null
                }
            }
        )
    }

    @Provides
    @Singleton
    internal fun provideVideoTrimmer(
        @ApplicationContext context: Context,
        saver: MediaStoreSaver,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        videoEffectFactory: VideoEffectFactory
    ): VideoTrimmer = VideoTrimmer(
        context = context,
        saver = saver,
        ioDispatcher = ioDispatcher,
        videoEffectFactory = videoEffectFactory
    )

    @Provides
    @Singleton
    internal fun provideMediaRepository(
        @ApplicationContext context: Context,
        saver: MediaStoreSaver,
        reader: GalleryPhotoReader,
        bitmapGrader: BitmapGrader,
        videoTrimmer: VideoTrimmer,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): MediaRepository = AndroidMediaRepository(
        saver = saver,
        reader = reader,
        bitmapGrader = bitmapGrader,
        videoFrameExtractor = VideoFrameExtractor(context, saver),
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
