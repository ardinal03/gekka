package com.aex.gekka.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.usecase.DeleteCustomPresetUseCase
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.RenameCustomPresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Pure Clean Architecture ViewModel for Gekka Settings Sheet consuming ONLY `:domain` Use Cases.
 */
class SettingsViewModel(
    deviceIdentity: DeviceIdentity,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val updateAppSettings: UpdateAppSettingsUseCase,
    private val observePresets: ObservePresetsUseCase,
    private val renameCustomPreset: RenameCustomPresetUseCase,
    private val deleteCustomPreset: DeleteCustomPresetUseCase,
    private val importCubeLut: ImportCubeLutUseCase,
    private val openContentStream: (String) -> InputStream?,
    private val resolveDisplayName: (String) -> String? = { null },
    private val isShutterSoundMandatory: () -> Boolean = { false },
    capabilitiesFlow: StateFlow<DeviceCameraCapabilities>? = null
) : ViewModel() {

    private var feedbackSeq: Long = 0L
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            deviceIdentity = deviceIdentity,
            isShutterSoundMandatory = isShutterSoundMandatory()
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeAppSettings().collect { appSettings ->
                _uiState.update {
                    it.copy(
                        settings = appSettings,
                        isShutterSoundMandatory = isShutterSoundMandatory()
                    )
                }
            }
        }
        viewModelScope.launch {
            observePresets().collect { all ->
                _uiState.update { it.copy(customPresets = all.filter { p -> !p.isBuiltIn }) }
            }
        }
        if (capabilitiesFlow != null) {
            viewModelScope.launch {
                capabilitiesFlow.collect { caps ->
                    val supported = caps.backCameraId == null ||
                        caps.supportsVideoStabilization ||
                        caps.supportsPreviewStabilization
                    _uiState.update {
                        it.copy(
                            supportsVideoStabilization = supported,
                            supportsRawSensor = caps.supportsRawSensor
                        )
                    }
                }
            }
        }
    }

    fun setCameraSoundEnabled(enabled: Boolean) {
        if (isShutterSoundMandatory()) return
        updateAppSettings { it.copy(cameraSoundEnabled = enabled) }
    }

    fun setMirrorFrontCamera(enabled: Boolean) {
        updateAppSettings { it.copy(mirrorFrontCamera = enabled) }
    }

    fun setKeepOriginalPhoto(enabled: Boolean) {
        updateAppSettings { it.copy(keepOriginalPhoto = enabled) }
    }

    fun setVideoStabilizationEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(videoStabilizationEnabled = enabled) }
    }

    fun setProModeEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(proModeEnabled = enabled) }
    }

    fun setSaveOrganicDng(enabled: Boolean) {
        updateAppSettings { it.copy(saveOrganicDng = enabled) }
    }

    fun startRenamePreset(preset: CameraPreset) {
        _uiState.update { it.copy(renamingPreset = preset) }
    }

    fun dismissRenameDialog() {
        _uiState.update { it.copy(renamingPreset = null) }
    }

    fun confirmRenamePreset(newName: String) {
        val target = _uiState.value.renamingPreset ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        _uiState.update { it.copy(renamingPreset = null) }
        viewModelScope.launch {
            val renamed = withContext(Dispatchers.IO) {
                renameCustomPreset(target.id, clean)
            }
            _uiState.update {
                it.copy(
                    feedback = if (renamed) {
                        SettingsFeedback.PresetRenamed(clean)
                    } else {
                        SettingsFeedback.PresetActionFailed
                    },
                    feedbackId = ++feedbackSeq
                )
            }
        }
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                deleteCustomPreset(presetId)
            }
            _uiState.update {
                it.copy(
                    feedback = if (deleted) {
                        SettingsFeedback.PresetDeleted
                    } else {
                        SettingsFeedback.PresetActionFailed
                    },
                    feedbackId = ++feedbackSeq
                )
            }
        }
    }

    fun onSheetDismissed() {
        _uiState.update { it.copy(renamingPreset = null, feedback = null) }
    }

    fun importCubeLutFromUri(uriString: String) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = openContentStream(uriString) ?: return@runCatching null
                    val displayName = resolveDisplayName(uriString)
                    stream.use { importCubeLut(displayName, it) }
                }.getOrNull()
            }
            _uiState.update {
                it.copy(
                    feedback = if (imported != null) {
                        SettingsFeedback.LutImported(imported.name)
                    } else {
                        SettingsFeedback.LutImportFailed
                    },
                    feedbackId = ++feedbackSeq
                )
            }
        }
    }

    fun clearFeedback() = _uiState.update { it.copy(feedback = null) }
}
