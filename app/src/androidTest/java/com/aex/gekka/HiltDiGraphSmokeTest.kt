package com.aex.gekka

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aex.gekka.di.CameraAudioFeedback
import com.aex.gekka.di.ContentUriResolver
import com.aex.gekka.di.GalleryTransitionCache
import com.aex.gekka.di.GekkaAppInitializer
import com.aex.gekka.di.ProcessHardwareLifecycleObserver
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.repository.CameraGateway
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PermissionStateStore
import com.aex.gekka.domain.repository.PresetRepository
import com.aex.gekka.domain.repository.VideoRecorderGateway
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import javax.inject.Inject

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class HiltDiGraphSmokeTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var presetRepository: PresetRepository

    @Inject
    lateinit var deviceIdentity: DeviceIdentity

    @Inject
    lateinit var backgroundDevelopQueue: BackgroundDevelopQueue

    @Inject
    lateinit var galleryTransitionCache: GalleryTransitionCache

    @Inject
    lateinit var cameraGateway: CameraGateway

    @Inject
    lateinit var videoRecorderGateway: VideoRecorderGateway

    @Inject
    lateinit var mediaRepository: MediaRepository

    @Inject
    lateinit var appInitializer: GekkaAppInitializer

    @Inject
    lateinit var cameraAudioFeedback: CameraAudioFeedback

    @Inject
    lateinit var contentUriResolver: ContentUriResolver

    @Inject
    lateinit var permissionStateStore: PermissionStateStore

    @Inject
    lateinit var processHardwareLifecycleObserver: ProcessHardwareLifecycleObserver

    @Test
    fun injectsCoreSingletonBindingsAcrossAllModules() {
        hiltRule.inject()
        assertNotNull(presetRepository)
        assertTrue(presetRepository.presets.value.isNotEmpty())
        assertNotNull(deviceIdentity)
        assertNotNull(backgroundDevelopQueue)
        assertNotNull(galleryTransitionCache)
        assertNotNull(cameraGateway)
        assertNotNull(videoRecorderGateway)
        assertNotNull(mediaRepository)
        assertNotNull(appInitializer)
        assertNotNull(cameraAudioFeedback)
        assertNotNull(contentUriResolver)
        assertNotNull(permissionStateStore)
        assertNotNull(processHardwareLifecycleObserver)
    }
}
