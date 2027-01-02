package com.aex.gekka.engine.camera

import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.ProOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraSettingsStoreTest {

    @Test
    fun `effectiveSessionExtension bypasses extension on front lens, flash, pro overrides, or organic raw`() {
        val store = CameraSettingsStore()
        store.requestedExtension = ExtensionMode.NIGHT
        assertEquals(ExtensionMode.NIGHT, store.effectiveSessionExtension())

        store.activeLens = LensType.FRONT
        assertEquals(ExtensionMode.AUTO, store.effectiveSessionExtension())

        store.activeLens = LensType.WIDE
        store.flashMode = FlashMode.ON
        assertEquals(ExtensionMode.AUTO, store.effectiveSessionExtension())

        store.flashMode = FlashMode.OFF
        store.proOverrides = ProOverrides(enabled = true, iso = 400)
        assertEquals(ExtensionMode.AUTO, store.effectiveSessionExtension())

        store.proOverrides = ProOverrides()
        store.organicRawEnabled = true
        store.isVideoMode = false
        assertEquals(ExtensionMode.AUTO, store.effectiveSessionExtension())

        store.isVideoMode = true
        assertEquals(ExtensionMode.NIGHT, store.effectiveSessionExtension())
    }

    @Test
    fun `effectiveSessionExtension falls back to AUTO when requested extension failed`() {
        val store = CameraSettingsStore()
        store.requestedExtension = ExtensionMode.HDR
        store.failedExtension = ExtensionMode.HDR
        assertEquals(ExtensionMode.AUTO, store.effectiveSessionExtension())
    }

    @Test
    fun `buildRequestConfig clamps exposureOffset and sets zoom 1x for front lens`() {
        val store = CameraSettingsStore()
        store.activeLens = LensType.FRONT
        store.customZoomRatio = 3.0f
        store.exposureOffset = 99
        val chars = CameraCharacteristicsSnapshot(evRange = -4..4)
        val caps = DeviceCameraCapabilities(backCameraId = "0", frontCameraId = "1")

        val config = store.buildRequestConfig(
            capabilities = caps,
            chars = chars,
            isTapAfActive = false,
            isAeAfLocked = false,
            isAeLockSuspendedForEvDrag = false,
            pendingAfRegion = null,
            activeFaceMeteringRegion = null,
            supportedKeys = null
        )

        assertEquals(1.0f, config.zoomRatio, 0.0001f)
        assertEquals(4, config.exposureOffset)
    }

    @Test
    fun `resetOnRelease restores default camera settings`() {
        val store = CameraSettingsStore()
        store.activeLens = LensType.TELE_3X
        store.customZoomRatio = 5.0f
        store.requestedExtension = ExtensionMode.BOKEH
        store.activeExtension = ExtensionMode.BOKEH
        store.failedExtension = ExtensionMode.NIGHT
        store.exposureOffset = 2
        store.flashMode = FlashMode.AUTO
        store.proOverrides = ProOverrides(enabled = true, iso = 800)
        store.targetVideoFps = 60
        store.isVideoMode = true
        store.organicRawEnabled = true

        store.resetOnRelease()

        assertEquals(LensType.WIDE, store.activeLens)
        assertNull(store.customZoomRatio)
        assertEquals(ExtensionMode.AUTO, store.requestedExtension)
        assertEquals(ExtensionMode.AUTO, store.activeExtension)
        assertNull(store.failedExtension)
        assertEquals(0, store.exposureOffset)
        assertEquals(FlashMode.OFF, store.flashMode)
        assertFalse(store.proOverrides.enabled)
        assertNull(store.targetVideoFps)
        assertFalse(store.isVideoMode)
        assertFalse(store.organicRawEnabled)
        assertTrue(store.reduceEdgeSharpening)
    }
}
