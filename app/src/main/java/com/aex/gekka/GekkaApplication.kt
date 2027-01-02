package com.aex.gekka

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.StrictMode
import androidx.lifecycle.ProcessLifecycleOwner
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.aex.gekka.di.GalleryTransitionCache
import com.aex.gekka.di.GekkaAppInitializer
import com.aex.gekka.di.ProcessHardwareLifecycleObserver
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class GekkaApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var appInitializer: GekkaAppInitializer

    @Inject
    lateinit var transitionCache: GalleryTransitionCache

    @Inject
    lateinit var hardwareLifecycleObserver: ProcessHardwareLifecycleObserver

    @Volatile
    private var imageLoaderCreated: Boolean = false

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .detectCustomSlowCalls()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectLeakedRegistrationObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(hardwareLifecycleObserver)
        appInitializer.initialize()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            if (::transitionCache.isInitialized) {
                transitionCache.evictTransientBitmaps()
            }
            if (imageLoaderCreated) {
                SingletonImageLoader.get(this).memoryCache?.clear()
            }
            Timber.d("Evicted transient transition & Coil memory caches (trim level=%d)", level)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        imageLoaderCreated = true
        return ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache(null)
            .crossfade(false)
            .build()
    }
}
