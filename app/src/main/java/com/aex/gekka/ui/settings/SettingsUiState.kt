package com.aex.gekka.ui.settings

import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity

sealed interface SettingsFeedback {
    data class LutImported(val name: String) : SettingsFeedback
    data object LutImportFailed : SettingsFeedback
    data class PresetRenamed(val name: String) : SettingsFeedback
    data object PresetDeleted : SettingsFeedback
    data object PresetActionFailed : SettingsFeedback
}

data class SettingsUiState(
    val deviceIdentity: DeviceIdentity,
    val settings: AppSettings = AppSettings(),
    val isShutterSoundMandatory: Boolean = false,
    val supportsVideoStabilization: Boolean = true,
    val supportsRawSensor: Boolean = false,
    val customPresets: List<CameraPreset> = emptyList(),
    val renamingPreset: CameraPreset? = null,
    val feedback: SettingsFeedback? = null,
    val feedbackId: Long = 0L
)
