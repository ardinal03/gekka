package com.aex.gekka.di

import com.aex.gekka.data.media.BitmapGrader
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.di.DefaultDispatcher
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.model.VideoRecordingState
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.VideoRecorderGateway
import com.aex.gekka.engine.shader.OffscreenBitmapProcessor
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingsModule {

    @Binds
    @Singleton
    abstract fun bindCameraAudioFeedback(impl: AndroidCameraAudioFeedback): CameraAudioFeedback

    @Binds
    @Singleton
    abstract fun bindThermalStateSource(impl: AndroidThermalStateSource): ThermalStateSource

    @Binds
    @Singleton
    abstract fun bindContentUriResolver(impl: AndroidContentUriResolver): ContentUriResolver

    @Binds
    @Singleton
    abstract fun bindGalleryPreviewFacade(impl: AndroidGalleryPreviewFacade): GalleryPreviewFacade

    @Binds
    @Singleton
    abstract fun bindElapsedClock(impl: SystemElapsedClock): ElapsedClock
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideBitmapGrader(processor: OffscreenBitmapProcessor): BitmapGrader =
        BitmapGrader(processor::render)

    @OptIn(ExperimentalCoroutinesApi::class)
    @Provides
    @Singleton
    fun provideBackgroundDevelopQueue(
        @ApplicationScope appScope: CoroutineScope,
        @DefaultDispatcher defaultDispatcher: CoroutineDispatcher
    ): BackgroundDevelopQueue = BackgroundDevelopQueue(
        scope = appScope,
        workerDispatcher = defaultDispatcher.limitedParallelism(1)
    )

    @Provides
    fun provideSupportedVideoQualities(
        videoRecorderGateway: VideoRecorderGateway
    ): List<VideoQualityOption> = videoRecorderGateway.supportedVideoQualities()

    @Provides
    fun provideVideoRecordingStateFlow(
        videoRecorderGateway: VideoRecorderGateway
    ): StateFlow<VideoRecordingState> = videoRecorderGateway.recordingState

    @Provides
    fun provideCameraCapabilitiesFlow(
        cameraGateway: CameraGateway
    ): StateFlow<DeviceCameraCapabilities> = cameraGateway.capabilities
}
