package com.aex.gekka.domain.camera

import com.aex.gekka.domain.model.DeviceCameraCapabilities
import com.aex.gekka.domain.model.DeviceTier
import com.aex.gekka.domain.model.ExtensionMode
import com.aex.gekka.domain.model.HardwareRecipe
import com.aex.gekka.domain.model.LensType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * Pure adaptive policy translating raw Camera2 zoom/physical capabilities into clean UI lens pills
 * and resolving graceful fallbacks across Tier 1 (S25U), Tier 2 (Galaxy Flagships), and Tier 3 (Standard Android).
 */
object LensSelectionPolicy {

    fun discoverBackLenses(
        minZoomRatio: Float,
        maxZoomRatio: Float,
        physicalFocalLengthsMm: List<Float> = emptyList(),
        tier: DeviceTier = DeviceTier.STANDARD_ANDROID
    ): ImmutableList<LensType> {
        val safeMin = minZoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val safeMax = maxZoomRatio.takeIf { it.isFinite() && it >= safeMin } ?: safeMin
        val lenses = mutableListOf<LensType>()
        if (safeMin <= 0.75f) {
            lenses += LensType.ULTRAWIDE
        }
        lenses += LensType.WIDE
        if (safeMax >= 1.5f) {
            lenses += LensType.STREET_1_5X
        }
        if (safeMax >= 3.0f && (physicalFocalLengthsMm.size >= 3 || tier != DeviceTier.STANDARD_ANDROID || safeMax >= 5.0f)) {
            lenses += LensType.TELE_3X
        }
        if (safeMax >= 5.0f && (physicalFocalLengthsMm.size >= 4 || tier == DeviceTier.HERO_S25_ULTRA || safeMax >= 10.0f)) {
            lenses += LensType.PERISCOPE_5X
        }
        if (safeMax >= 10.0f && (tier == DeviceTier.HERO_S25_ULTRA || physicalFocalLengthsMm.size >= 4)) {
            lenses += LensType.ZOOM_10X
        }
        return lenses.toImmutableList()
    }

    fun resolveLens(
        requested: LensType?,
        current: LensType,
        capabilities: DeviceCameraCapabilities
    ): LensType {
        if (requested == null) return current
        if (requested == LensType.FRONT) {
            return if (capabilities.hasFrontCamera) LensType.FRONT else current
        }
        if (requested in capabilities.availableBackLenses) {
            return requested
        }
        // Graceful fallback: pick the closest supported back lens by nominal zoom
        return capabilities.availableBackLenses.minByOrNull { lens ->
            kotlin.math.abs(lens.nominalZoom - requested.nominalZoom)
        } ?: LensType.WIDE
    }

    fun resolveZoomRatio(
        lens: LensType,
        capabilities: DeviceCameraCapabilities
    ): Float {
        if (lens == LensType.FRONT) return 1.0f
        val safeMin = capabilities.minZoomRatio.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val safeMax = capabilities.maxZoomRatio.takeIf { it.isFinite() && it >= safeMin } ?: safeMin
        return lens.nominalZoom.coerceIn(safeMin, safeMax)
    }

    fun resolveExtension(
        requested: ExtensionMode,
        capabilities: DeviceCameraCapabilities
    ): ExtensionMode {
        return if (requested in capabilities.supportedExtensions) {
            requested
        } else {
            ExtensionMode.AUTO
        }
    }

    fun resolveHardwareRecipe(
        recipe: HardwareRecipe,
        currentLens: LensType,
        capabilities: DeviceCameraCapabilities
    ): Pair<LensType, ExtensionMode> {
        val lens = resolveLens(
            requested = recipe.preferredLens,
            current = currentLens,
            capabilities = capabilities
        )
        val extension = resolveExtension(
            requested = recipe.preferredExtension,
            capabilities = capabilities
        )
        return lens to extension
    }
}
