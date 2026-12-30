package com.aex.gekka.domain.usecase

import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.CollageSpec
import com.aex.gekka.domain.model.GekkaConstants.Brand
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.preset.SliderMapper
import com.aex.gekka.domain.repository.MediaRepository
import com.aex.gekka.domain.repository.PresetRepository
import java.util.Locale

/**
 * Exports an editorial Diptych or Triptych collage into `DCIM/Gekka`, optionally unifying all
 * slots with a chosen Gekka preset through the shared GPU color pipeline.
 */
class ExportCollageUseCase(
    private val presetRepository: PresetRepository,
    private val mediaRepository: MediaRepository
) {
    suspend operator fun invoke(
        spec: CollageSpec,
        maxLongEdgePx: Int = DEFAULT_EXPORT_MAX_EDGE_PX
    ): MediaUri? {
        if (!spec.isReadyToExport) return null
        val presetId = spec.unifiedPresetId?.takeIf { it != CameraPreset.ORIGINAL_ID }
        val preset = presetId?.let { id ->
            presetRepository.presets.value.firstOrNull { it.id == id }
        }
        val grade = preset?.let { SliderMapper.resolveGrade(it) }
        val lutData = preset?.lutAssetPath?.let { presetRepository.loadLut(it) }
        val footerLabel = buildString {
            if (preset != null) {
                append(preset.name.trim().uppercase(Locale.US))
                append(Brand.FRAME_SEPARATOR)
            }
            append(Brand.FRAME_BRAND_MARK)
        }
        return mediaRepository.exportCollage(
            spec = spec,
            grade = grade,
            lutData = lutData,
            footerLabel = footerLabel,
            maxLongEdgePx = maxLongEdgePx
        )
    }

    companion object {
        const val DEFAULT_EXPORT_MAX_EDGE_PX = 2400
    }
}
