package com.aex.gekka.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.VideoQualityOption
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
    private val resolveDisplayName: (String) -> String? = { null }
) : ViewModel() {

    private var feedbackSeq: Long = 0L
    private val _uiState = MutableStateFlow(SettingsUiState(deviceIdentity = deviceIdentity))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeAppSettings().collect { appSettings ->
                _uiState.update { it.copy(settings = appSettings) }
            }
        }
        viewModelScope.launch {
            observePresets().collect { all ->
                _uiState.update { it.copy(customPresets = all.filter { p -> !p.isBuiltIn }) }
            }
        }
    }

    fun setVideoQuality(option: VideoQualityOption) {
        updateAppSettings { it.copy(videoQuality = option) }
    }

    fun setSignatureFrameEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(signatureFrame = it.signatureFrame.copy(enabled = enabled)) }
    }

    fun setSignatureFrameStyle(style: SignatureFrameStyle) {
        updateAppSettings { it.copy(signatureFrame = it.signatureFrame.copy(style = style)) }
    }

    fun setVolumeShutterEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(volumeShutterEnabled = enabled) }
    }

    fun setPhotoShutterSoundEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(photoShutterSoundEnabled = enabled) }
    }

    fun setVideoShutterSoundEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(videoShutterSoundEnabled = enabled) }
    }

    fun setDateStampEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(dateStampEnabled = enabled) }
    }

    fun setMirrorFrontCamera(enabled: Boolean) {
        updateAppSettings { it.copy(mirrorFrontCamera = enabled) }
    }

    fun setKeepOriginalPhoto(enabled: Boolean) {
        updateAppSettings { it.copy(keepOriginalPhoto = enabled) }
    }

    fun setProModeEnabled(enabled: Boolean) {
        updateAppSettings { it.copy(proModeEnabled = enabled) }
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
            if (!renamed) {
                _uiState.update {
                    it.copy(
                        feedback = SettingsFeedback.PresetActionFailed,
                        feedbackId = ++feedbackSeq
                    )
                }
            }
        }
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                deleteCustomPreset(presetId)
            }
            if (!deleted) {
                _uiState.update {
                    it.copy(
                        feedback = SettingsFeedback.PresetActionFailed,
                        feedbackId = ++feedbackSeq
                    )
                }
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
