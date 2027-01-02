package com.aex.gekka.domain.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet

enum class FlashMode {
    OFF,
    AUTO,
    ON
}

enum class TimerOption(val seconds: Int) {
    OFF(0),
    THREE_SEC(3),
    TEN_SEC(10)
}

data class DeviceCameraCapabilities(
    val backCameraId: String?,
    val frontCameraId: String?,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,
    val availableBackLenses: ImmutableList<LensType> = persistentListOf(LensType.WIDE),
    val hasFrontCamera: Boolean = false,
    val hasBackFlashUnit: Boolean = true,
    val supportedExtensions: ImmutableSet<ExtensionMode> = persistentSetOf(ExtensionMode.AUTO),
    val supportsOpticalStabilization: Boolean = false,
    val supportsVideoStabilization: Boolean = false,
    val supportsPreviewStabilization: Boolean = false,
    val supportsRawSensor: Boolean = false,
    val isoRange: IntRange = 50..3200,
    val shutterRangeNanos: LongRange = 250_000L..1_000_000_000L,
    val maxFocusDiopters: Float = 10.0f,
    val exposureCompRange: IntRange = -2..2,
    val exposureCompStepEv: Float = 0.1f
) {
    val allAvailableLenses: ImmutableSet<LensType> = buildSet {
        addAll(availableBackLenses)
        if (hasFrontCamera) add(LensType.FRONT)
    }.toImmutableSet()
}

sealed interface CameraSessionState {
    data object Idle : CameraSessionState
    data object Opening : CameraSessionState
    data class Active(
        val activeLens: LensType,
        val activeExtension: ExtensionMode,
        val zoomRatio: Float
    ) : CameraSessionState
    data class Error(val reason: String) : CameraSessionState
}
