package com.aex.gekka.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aex.gekka.di.CameraAudioFeedback
import com.aex.gekka.di.ContentUriResolver
import com.aex.gekka.domain.di.DefaultDispatcher
import com.aex.gekka.domain.di.IoDispatcher
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceIdentity
import com.aex.gekka.domain.usecase.DeleteCustomPresetUseCase
import com.aex.gekka.domain.usecase.ImportCubeLutUseCase
import com.aex.gekka.domain.usecase.ObserveAppSettingsUseCase
import com.aex.gekka.domain.usecase.ObservePresetsUseCase
import com.aex.gekka.domain.usecase.RenameCustomPresetUseCase
import com.aex.gekka.domain.usecase.UpdateAppSettingsUseCase
import com.aex.gekka.domain.util.runSuspendCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Pure Clean Architecture ViewModel for Gekka Settings Sheet consuming ONLY `:domain` Use Cases.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    deviceIdentity: DeviceIdentity,
    private val observeAppSettings: ObserveAppSettingsUseCase,
    private val updateAppSettings: UpdateAppSettingsUseCase,
    private val observePresets: ObservePresetsUseCase,
    private val renameCustomPreset: RenameCustomPresetUseCase,
    private val deleteCustomPreset: DeleteCustomPresetUseCase,
    private val importCubeLut: ImportCubeLutUseCase,
    private val contentUriResolver: ContentUriResolver,
    private val audioFeedback: CameraAudioFeedback,
    capabilitiesFlow: StateFlow<@JvmSuppressWildcards DeviceCameraCapabilities>,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher
) : ViewModel() {

    private var feedbackSeq: Long = 0L
    private val lutImportMutex = Mutex()
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            deviceIdentity = deviceIdentity,
            isShutterSoundMandatory = audioFeedback.isMandatoryByRegion()
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            observeAppSettings().collect { appSettings ->
                _uiState.update {
                    it.copy(
                        settings = appSettings,
                        isShutterSoundMandatory = audioFeedback.isMandatoryByRegion()
                    )
                }
            }
        }
        viewModelScope.launch {
            observePresets()
                .map { all -> all.filter { p -> !p.isBuiltIn }.toImmutableList() }
                .flowOn(defaultDispatcher)
                .collect { filtered ->
                    _uiState.update { it.copy(customPresets = filtered) }
                }
        }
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

    fun setCameraSoundEnabled(enabled: Boolean) {
        if (audioFeedback.isMandatoryByRegion()) return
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
        if (!_uiState.value.supportsRawSensor) return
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
        val clean = newName.trim().take(MAX_PRESET_NAME_LENGTH)
        _uiState.update { it.copy(renamingPreset = null) }
        if (clean.isEmpty() || clean == target.name) return
        viewModelScope.launch {
            val renamed = withContext(ioDispatcher) {
                runSuspendCatching {
                    renameCustomPreset(target.id, clean)
                }.onFailure { err ->
                    Timber.w(err, "Failed renaming custom preset")
                }.getOrDefault(false)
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

    fun requestDeletePreset(preset: CameraPreset) {
        _uiState.update { it.copy(pendingDeletePreset = preset) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeletePreset = null) }
    }

    fun confirmDeletePreset() {
        val target = _uiState.value.pendingDeletePreset ?: return
        _uiState.update { it.copy(pendingDeletePreset = null) }
        deletePreset(target.id)
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            val deleted = withContext(ioDispatcher) {
                runSuspendCatching {
                    deleteCustomPreset(presetId)
                }.onFailure { err ->
                    Timber.w(err, "Failed deleting custom preset")
                }.getOrDefault(false)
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
        _uiState.update {
            it.copy(
                renamingPreset = null,
                pendingDeletePreset = null,
                feedback = null
            )
        }
    }

    fun onLutPickerUnavailable() {
        _uiState.update {
            it.copy(
                feedback = SettingsFeedback.LutImportFailed,
                feedbackId = ++feedbackSeq
            )
        }
    }

    fun importCubeLutFromUri(uriString: String) {
        if (!lutImportMutex.tryLock()) return
        viewModelScope.launch {
            try {
                val imported = withContext(ioDispatcher) {
                    runSuspendCatching {
                        val stream = contentUriResolver.openInputStream(uriString)
                            ?: return@runSuspendCatching null
                        val displayName = contentUriResolver.resolveDisplayName(uriString)
                        stream.use { importCubeLut(displayName, it) }
                    }.onFailure { err ->
                        Timber.w(err, "Failed importing .cube LUT")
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
            } finally {
                lutImportMutex.unlock()
            }
        }
    }

    fun clearFeedback() = _uiState.update { it.copy(feedback = null) }

    private companion object {
        private const val MAX_PRESET_NAME_LENGTH = 40
    }
}
