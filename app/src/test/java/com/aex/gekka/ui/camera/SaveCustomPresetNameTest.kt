package com.aex.gekka.ui.camera

import com.aex.gekka.domain.device.DeviceTierClassifier
import com.aex.gekka.domain.model.CaptureMode
import com.aex.gekka.domain.model.FlashMode
import com.aex.gekka.domain.model.LensType
import com.aex.gekka.domain.model.PresetTab
import com.aex.gekka.domain.model.SimpleTweak
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.usecase.ResolveShaderGradeUseCase
import com.aex.gekka.ui.camera.components.suggestCustomPresetName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveCustomPresetNameTest {

    @Test
    fun `suggestCustomPresetName picks dominant tweak axis and respects 40-char cap`() {
        assertEquals("Gold 200 · Warm", suggestCustomPresetName("Gold 200", SimpleTweak(warmth = 0.4f)))
        assertEquals("Gold 200 · Cool", suggestCustomPresetName("Gold 200", SimpleTweak(warmth = -0.4f)))
        assertEquals("Gold 200 · Bright", suggestCustomPresetName("Gold 200", SimpleTweak(brightness = 0.5f)))
        assertEquals("Gold 200 · Dark", suggestCustomPresetName("Gold 200", SimpleTweak(brightness = -0.5f)))
        assertEquals("Gold 200 · Crisp", suggestCustomPresetName("Gold 200", SimpleTweak(clarity = 0.6f)))
        assertEquals("Gold 200 · Soft", suggestCustomPresetName("Gold 200", SimpleTweak(clarity = -0.6f)))
        assertEquals("Gold 200 · Subtle", suggestCustomPresetName("Gold 200", SimpleTweak(warmth = 0.02f)))

        val longResult = suggestCustomPresetName(
            "Extremely Long Custom Preset Name Beyond Limit",
            SimpleTweak(warmth = 0.8f)
        )
        assertTrue(longResult.length <= 40)
    }

    @Test
    fun `CameraUiState delegating getters match underlying slices`() {
        val resolved = ResolveShaderGradeUseCase()(
            BuiltInPresets.DEFAULT,
            SimpleTweak.DEFAULT,
            BuiltInPresets.DEFAULT.defaultOpticalFx
        )
        val state = CameraUiState(
            deviceIdentity = DeviceTierClassifier.classify("Samsung", "SM-S938B"),
            preset = PresetUiSlice(
                activePresetTab = PresetTab.ANALOG,
                resolvedGrade = resolved
            ),
            optics = OpticsUiSlice(activeLens = LensType.TELE_3X, currentZoomRatio = 3.0f),
            capture = CaptureUiSlice(captureMode = CaptureMode.VIDEO, flashMode = FlashMode.ON),
            video = VideoUiSlice(isRecordingVideo = true, recordingSeconds = 12),
            overlay = OverlayUiSlice(gridEnabled = true)
        )

        assertEquals(PresetTab.ANALOG, state.activePresetTab)
        assertEquals(resolved, state.resolvedGrade)
        assertEquals(LensType.TELE_3X, state.activeLens)
        assertEquals(3.0f, state.currentZoomRatio, 0.001f)
        assertEquals(CaptureMode.VIDEO, state.captureMode)
        assertEquals(FlashMode.ON, state.flashMode)
        assertTrue(state.isRecordingVideo)
        assertEquals(12, state.recordingSeconds)
        assertTrue(state.gridEnabled)
    }
}
