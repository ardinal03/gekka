package com.aex.gekka.di

import android.graphics.Bitmap
import com.aex.gekka.domain.model.CameraPreset
import com.aex.gekka.domain.model.ExternalMediaMeta
import com.aex.gekka.domain.model.MediaUri
import com.aex.gekka.domain.model.PhotoCropTransform
import com.aex.gekka.domain.model.ResolvedShaderGrade
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.ThermalLevel
import com.aex.gekka.domain.preset.CubeLutData
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream

interface CameraAudioFeedback {
    fun playShutterClick()
    fun playVideoStart()
    fun playVideoStop()
    fun isMandatoryByRegion(): Boolean
    fun release()
}

interface ThermalStateSource {
    val thermalLevel: StateFlow<ThermalLevel>
    fun start()
    fun stop()
}

interface ContentUriResolver {
    fun openInputStream(uriString: String): InputStream?
    fun resolveDisplayName(uriString: String): String?
    fun resolveFileSizeBytes(uriString: String): Long?
    fun resolveExternalMediaInfo(uriString: String): ExternalMediaMeta?
}

interface GalleryPreviewFacade {
    suspend fun loadLut(path: String): CubeLutData?
    suspend fun loadOriginalPreview(uri: MediaUri): Bitmap?
    suspend fun loadThumbnail(uri: MediaUri): Bitmap?
    suspend fun loadPhotoDateTakenMs(uri: MediaUri): Long?
    suspend fun renderPreview(
        original: Bitmap,
        grade: ResolvedShaderGrade,
        lutData: CubeLutData?,
        frameConfig: SignatureFrameConfig,
        deviceMarketingName: String,
        presetName: String,
        dateStampText: String?,
        cropTransform: PhotoCropTransform
    ): Bitmap?

    suspend fun renderCameraPresetThumbnails(
        rawSnapshot: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap>

    suspend fun renderEditorPresetThumbnails(
        fullBitmap: Bitmap,
        presets: List<CameraPreset>
    ): Map<String, Bitmap>

    suspend fun loadVideoTimelineStrip(uri: MediaUri, durationMs: Long): List<Bitmap>
}

interface ElapsedClock {
    fun elapsedRealtimeMs(): Long
}
