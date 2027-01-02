package com.aex.gekka.engine.di

import android.content.Context
import android.hardware.camera2.CameraManager
import android.os.Build
import com.aex.gekka.domain.di.DefaultDispatcher
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.VideoRecorderGateway
import com.aex.gekka.domain.usecase.GetDeviceIdentityUseCase
import com.aex.gekka.engine.camera.CameraEngine
import com.aex.gekka.engine.camera.GekkaShutterSound
import com.aex.gekka.engine.camera.ThermalMonitor
import com.aex.gekka.engine.shader.OffscreenBitmapProcessor
import com.aex.gekka.engine.video.LiveLutVideoRecorder
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class EngineBindingsModule {

    @Binds
    @Singleton
    abstract fun bindCameraGateway(impl: CameraEngine): CameraGateway

    @Binds
    @Singleton
    abstract fun bindVideoRecorderGateway(impl: LiveLutVideoRecorder): VideoRecorderGateway
}

@Module
@InstallIn(SingletonComponent::class)
object EngineModule {

    @Provides
    @Singleton
    fun provideDeviceIdentity(getDeviceIdentity: GetDeviceIdentityUseCase): DeviceIdentity =
        getDeviceIdentity(Build.MANUFACTURER, Build.MODEL)

    @Provides
    @Singleton
    fun provideCameraManager(@ApplicationContext context: Context): CameraManager =
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    @Provides
    @Singleton
    fun provideCameraEngine(
        cameraManager: CameraManager,
        @DefaultDispatcher defaultDispatcher: CoroutineDispatcher
    ): CameraEngine = CameraEngine(
        cameraManager = cameraManager,
        defaultDispatcher = defaultDispatcher
    )

    @Provides
    @Singleton
    fun provideLiveLutVideoRecorder(@ApplicationContext context: Context): LiveLutVideoRecorder =
        LiveLutVideoRecorder(context)

    @Provides
    @Singleton
    fun provideThermalMonitor(@ApplicationContext context: Context): ThermalMonitor =
        ThermalMonitor(context)

    @Provides
    @Singleton
    fun provideGekkaShutterSound(@ApplicationContext context: Context): GekkaShutterSound =
        GekkaShutterSound(context)

    @Provides
    @Singleton
    fun provideOffscreenBitmapProcessor(): OffscreenBitmapProcessor =
        OffscreenBitmapProcessor()
}
