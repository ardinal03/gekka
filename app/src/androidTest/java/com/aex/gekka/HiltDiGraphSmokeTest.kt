package com.aex.gekka

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aex.gekka.di.GalleryTransitionCache
import com.aex.gekka.domain.camera.BackgroundDevelopQueue
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.repository.PresetRepository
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

    @Test
    fun injectsCoreSingletonBindingsAcrossAllModules() {
        hiltRule.inject()
        assertNotNull(presetRepository)
        assertTrue(presetRepository.presets.value.isNotEmpty())
        assertNotNull(deviceIdentity)
        assertNotNull(backgroundDevelopQueue)
        assertNotNull(galleryTransitionCache)
    }
}
