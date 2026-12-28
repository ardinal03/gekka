package com.aex.noctis.ui.settings

import com.aex.noctis.domain.model.AppSettings
import com.aex.noctis.domain.model.CameraPreset
import com.aex.noctis.domain.model.DeviceIdentity

sealed interface SettingsFeedback {
    data class LutImported(val name: String) : SettingsFeedback
    data object LutImportFailed : SettingsFeedback
    data object PresetActionFailed : SettingsFeedback
}

data class SettingsUiState(
    val deviceIdentity: DeviceIdentity,
    val settings: AppSettings = AppSettings(),
    val customPresets: List<CameraPreset> = emptyList(),
    val renamingPreset: CameraPreset? = null,
    val feedback: SettingsFeedback? = null,
    val feedbackId: Long = 0L
)
