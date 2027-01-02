package com.aex.gekka.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.aex.gekka.domain.model.AppSettings
import com.aex.gekka.domain.model.GekkaConstants.Storage
import com.aex.gekka.domain.model.PhotoAspectRatio
import com.aex.gekka.domain.model.SignatureFrameConfig
import com.aex.gekka.domain.model.SignatureFrameStyle
import com.aex.gekka.domain.model.VideoQualityOption
import com.aex.gekka.domain.preset.BuiltInPresets
import com.aex.gekka.domain.preset.LegacyPresetIdMigrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

/**
 * Jetpack DataStore Preferences adapter for Gekka [AppSettings].
 * Protected by [ReplaceFileCorruptionHandler] and provides atomic read-modify-write [update].
 */
internal class GekkaSettingsDataStore(
    private val dataStore: DataStore<Preferences>
) {
    val settingsFlow: Flow<AppSettings> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map(::decode)

    suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        var result = AppSettings()
        dataStore.edit { prefs ->
            val next = transform(decode(prefs))
            encode(prefs, next)
            result = next
        }
        return result
    }

    suspend fun write(settings: AppSettings) {
        dataStore.edit { prefs -> encode(prefs, settings) }
    }

    private fun decode(prefs: Preferences): AppSettings {
        val frameStyle = runCatching {
            SignatureFrameStyle.valueOf(
                prefs[KEY_FRAME_STYLE] ?: SignatureFrameStyle.CLEAN_WHITE.name
            )
        }.getOrDefault(SignatureFrameStyle.CLEAN_WHITE)

        val videoQuality = runCatching {
            VideoQualityOption.valueOf(
                prefs[KEY_VIDEO_QUALITY] ?: VideoQualityOption.UHD_4K_30.name
            )
        }.getOrDefault(VideoQualityOption.UHD_4K_30)

        val photoAspectRatio = runCatching {
            PhotoAspectRatio.valueOf(
                prefs[KEY_PHOTO_ASPECT_RATIO] ?: PhotoAspectRatio.RATIO_3_4.name
            )
        }.getOrDefault(PhotoAspectRatio.RATIO_3_4)

        val rawPresetId = prefs[KEY_LAST_PRESET_ID] ?: BuiltInPresets.DEFAULT.id
        val legacySoundEnabled = (prefs[KEY_PHOTO_SHUTTER_SOUND_ENABLED] == true) ||
            (prefs[KEY_VIDEO_SHUTTER_SOUND_ENABLED] == true) ||
            (prefs[KEY_SHUTTER_SOUND_ENABLED] == true)
        return AppSettings(
            lastSelectedPresetId = LegacyPresetIdMigrator.migrateOrKeep(rawPresetId),
            proModeEnabled = prefs[KEY_PRO_MODE_ENABLED] ?: false,
            gridEnabled = prefs[KEY_GRID_ENABLED] ?: false,
            cameraSoundEnabled = prefs[KEY_CAMERA_SOUND_ENABLED] ?: legacySoundEnabled,
            dateStampEnabled = prefs[KEY_DATE_STAMP_ENABLED] ?: false,
            photoAspectRatio = photoAspectRatio,
            signatureFrame = SignatureFrameConfig(
                enabled = prefs[KEY_FRAME_ENABLED] ?: false,
                style = frameStyle,
                showDeviceName = prefs[KEY_FRAME_SHOW_DEVICE] ?: true,
                showPresetName = prefs[KEY_FRAME_SHOW_PRESET] ?: true
            ),
            videoQuality = videoQuality,
            videoStabilizationEnabled = prefs[KEY_VIDEO_STABILIZATION_ENABLED] ?: true,
            recordVideoAudio = prefs[KEY_RECORD_VIDEO_AUDIO] ?: true,
            standardModeBannerDismissed = prefs[KEY_STANDARD_BANNER_DISMISSED] ?: false,
            hasSeenSwipeHint = prefs[KEY_HAS_SEEN_SWIPE_HINT] ?: false,
            mirrorFrontCamera = prefs[KEY_MIRROR_FRONT_CAMERA] ?: true,
            keepOriginalPhoto = prefs[KEY_KEEP_ORIGINAL_PHOTO] ?: false,
            saveOrganicDng = prefs[KEY_SAVE_ORGANIC_DNG] ?: false
        )
    }

    private fun encode(prefs: MutablePreferences, settings: AppSettings) {
        prefs[KEY_LAST_PRESET_ID] = settings.lastSelectedPresetId
        prefs[KEY_PRO_MODE_ENABLED] = settings.proModeEnabled
        prefs[KEY_GRID_ENABLED] = settings.gridEnabled
        prefs[KEY_CAMERA_SOUND_ENABLED] = settings.cameraSoundEnabled
        prefs[KEY_DATE_STAMP_ENABLED] = settings.dateStampEnabled
        prefs[KEY_PHOTO_ASPECT_RATIO] = settings.photoAspectRatio.name
        prefs[KEY_FRAME_ENABLED] = settings.signatureFrame.enabled
        prefs[KEY_FRAME_STYLE] = settings.signatureFrame.style.name
        prefs[KEY_FRAME_SHOW_DEVICE] = settings.signatureFrame.showDeviceName
        prefs[KEY_FRAME_SHOW_PRESET] = settings.signatureFrame.showPresetName
        prefs[KEY_VIDEO_QUALITY] = settings.videoQuality.name
        prefs[KEY_VIDEO_STABILIZATION_ENABLED] = settings.videoStabilizationEnabled
        prefs[KEY_RECORD_VIDEO_AUDIO] = settings.recordVideoAudio
        prefs[KEY_STANDARD_BANNER_DISMISSED] = settings.standardModeBannerDismissed
        prefs[KEY_HAS_SEEN_SWIPE_HINT] = settings.hasSeenSwipeHint
        prefs[KEY_MIRROR_FRONT_CAMERA] = settings.mirrorFrontCamera
        prefs[KEY_KEEP_ORIGINAL_PHOTO] = settings.keepOriginalPhoto
        prefs[KEY_SAVE_ORGANIC_DNG] = settings.saveOrganicDng
    }

    companion object {
        private val KEY_LAST_PRESET_ID = stringPreferencesKey("last_selected_preset_id")
        private val KEY_PRO_MODE_ENABLED = booleanPreferencesKey("pro_mode_enabled")
        private val KEY_GRID_ENABLED = booleanPreferencesKey("grid_enabled")
        private val KEY_CAMERA_SOUND_ENABLED = booleanPreferencesKey("camera_sound_enabled")
        private val KEY_SHUTTER_SOUND_ENABLED = booleanPreferencesKey("shutter_sound_enabled")
        private val KEY_PHOTO_SHUTTER_SOUND_ENABLED = booleanPreferencesKey("photo_shutter_sound_enabled")
        private val KEY_VIDEO_SHUTTER_SOUND_ENABLED = booleanPreferencesKey("video_shutter_sound_enabled")
        private val KEY_DATE_STAMP_ENABLED = booleanPreferencesKey("date_stamp_enabled")
        private val KEY_PHOTO_ASPECT_RATIO = stringPreferencesKey("photo_aspect_ratio")
        private val KEY_FRAME_ENABLED = booleanPreferencesKey("signature_frame_enabled")
        private val KEY_FRAME_STYLE = stringPreferencesKey("signature_frame_style")
        private val KEY_FRAME_SHOW_DEVICE = booleanPreferencesKey("signature_frame_show_device")
        private val KEY_FRAME_SHOW_PRESET = booleanPreferencesKey("signature_frame_show_preset")
        private val KEY_VIDEO_QUALITY = stringPreferencesKey("video_quality")
        private val KEY_VIDEO_STABILIZATION_ENABLED = booleanPreferencesKey("video_stabilization_enabled")
        private val KEY_RECORD_VIDEO_AUDIO = booleanPreferencesKey("record_video_audio")
        private val KEY_STANDARD_BANNER_DISMISSED = booleanPreferencesKey("standard_mode_banner_dismissed")
        private val KEY_HAS_SEEN_SWIPE_HINT = booleanPreferencesKey("has_seen_swipe_hint")
        private val KEY_MIRROR_FRONT_CAMERA = booleanPreferencesKey("mirror_front_camera")
        private val KEY_KEEP_ORIGINAL_PHOTO = booleanPreferencesKey("keep_original_photo")
        private val KEY_SAVE_ORGANIC_DNG = booleanPreferencesKey("save_organic_dng")

        private val corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }

        fun create(
            context: Context,
            scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        ): GekkaSettingsDataStore {
            val appContext = context.applicationContext
            val ds = PreferenceDataStoreFactory.create(
                corruptionHandler = corruptionHandler,
                scope = scope,
                produceFile = { appContext.preferencesDataStoreFile(Storage.SETTINGS_DATASTORE_NAME) }
            )
            return GekkaSettingsDataStore(ds)
        }

        fun createForFile(
            file: File,
            scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        ): GekkaSettingsDataStore {
            val ds = PreferenceDataStoreFactory.create(
                corruptionHandler = corruptionHandler,
                scope = scope,
                produceFile = { file }
            )
            return GekkaSettingsDataStore(ds)
        }
    }
}
