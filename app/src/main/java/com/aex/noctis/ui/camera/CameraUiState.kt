package com.aex.noctis.ui.camera

import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.CaptureMode
import com.aex.noctis.domain.model.DeviceIdentity
import com.aex.noctis.domain.model.FlashMode
import com.aex.noctis.domain.model.LensType
import com.aex.noctis.domain.model.MediaUri
import com.aex.noctis.domain.model.ResolvedShaderGrade
import com.aex.noctis.domain.model.SimpleTweak
import com.aex.noctis.domain.model.SmartHint
import com.aex.noctis.domain.model.TimerOption
import com.aex.noctis.domain.preset.BuiltInPresets
import com.aex.noctis.domain.preset.CubeLutData

sealed interface CameraFeedback {
    data object PhotoSaved : CameraFeedback
    data object VideoSaved : CameraFeedback
    data object VideoFailed : CameraFeedback
    data object CaptureFailed : CameraFeedback
    data class PresetSaved(val name: String) : CameraFeedback
    data object SettingsComingInM5 : CameraFeedback
}

data class CameraUiState(
    val deviceIdentity: DeviceIdentity,
    val presets: List<CameraPreset> = BuiltInPresets.ALL,
    val activePreset: CameraPreset = BuiltInPresets.LEICA_NATURAL,
    val tweak: SimpleTweak = SimpleTweak.DEFAULT,
    val resolvedGrade: ResolvedShaderGrade,
    val activeLutData: CubeLutData? = null,
    val availableBackLenses: List<LensType> = listOf(LensType.WIDE),
    val hasFrontCamera: Boolean = false,
    val activeLens: LensType = LensType.WIDE,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val flashMode: FlashMode = FlashMode.OFF,
    val timerOption: TimerOption = TimerOption.OFF,
    val activeHint: SmartHint? = null,
    val showStandardModeBanner: Boolean = false,
    val isCapturing: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val recordingSeconds: Int = 0,
    val countdownSeconds: Int = 0,
    val lastSavedUri: MediaUri? = null,
    val isTweakSheetOpen: Boolean = false,
    val isSavePresetDialogOpen: Boolean = false,
    val feedback: CameraFeedback? = null
)
