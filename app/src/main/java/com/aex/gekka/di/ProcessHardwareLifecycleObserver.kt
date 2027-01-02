package com.aex.gekka.di

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.aex.gekka.domain.repository.VideoRecorderGateway
import com.aex.gekka.engine.camera.GekkaShutterSound
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-level lifecycle observer releasing `@Singleton` audio and video hardware resources when
 * the app moves to the background (`ON_STOP`) and warming up shutter audio on `ON_START`.
 */
@Singleton
class ProcessHardwareLifecycleObserver @Inject constructor(
    private val shutterSound: GekkaShutterSound,
    private val videoRecorderGateway: VideoRecorderGateway
) : DefaultLifecycleObserver {

    override fun onStart(owner: LifecycleOwner) {
        shutterSound.warmUp()
    }

    override fun onStop(owner: LifecycleOwner) {
        try {
            videoRecorderGateway.release()
        } catch (e: RuntimeException) {
            Timber.w(e, "Best-effort VideoRecorderGateway release on process stop")
        }
        try {
            shutterSound.releaseAudioResources()
        } catch (e: RuntimeException) {
            Timber.w(e, "Best-effort GekkaShutterSound release on process stop")
        }
    }
}
