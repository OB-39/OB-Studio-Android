package com.obstudio.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.obstudio.app.media.AudioMode
import com.obstudio.app.media.CustomVideoConfig
import com.obstudio.app.media.CustomVideoResolution
import com.obstudio.app.media.ImagePreset
import com.obstudio.app.media.VideoPreset
import com.obstudio.app.media.WhatsAppTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.obStudioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ob_studio_preferences"
)

data class UserSettings(
    val defaultVideoPreset: VideoPreset = VideoPreset.STATUS_MASTER_HD,
    val defaultImagePreset: ImagePreset = ImagePreset.STANDARD_STATUS,
    val preferredWhatsAppTarget: WhatsAppTarget = WhatsAppTarget.AUTO,
    val customVideoConfig: CustomVideoConfig = CustomVideoConfig(),
    val autoCropBlackBars: Boolean = true,
    val enableClarityFilter: Boolean = true
)

/**
 * Stockage local 100 % hors ligne des préférences utilisateur via Jetpack DataStore.
 */
class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DEFAULT_VIDEO_PRESET = stringPreferencesKey("default_video_preset")
        val DEFAULT_IMAGE_PRESET = stringPreferencesKey("default_image_preset")
        val PREFERRED_WHATSAPP_TARGET = stringPreferencesKey("preferred_whatsapp_target")
        val CUSTOM_VIDEO_RESOLUTION = stringPreferencesKey("custom_video_resolution")
        val CUSTOM_VIDEO_BITRATE_MBPS = floatPreferencesKey("custom_video_bitrate_mbps")
        val CUSTOM_VIDEO_AUDIO_MODE = stringPreferencesKey("custom_video_audio_mode")
        val AUTO_CROP_BLACK_BARS = booleanPreferencesKey("auto_crop_black_bars")
        val ENABLE_CLARITY_FILTER = booleanPreferencesKey("enable_clarity_filter")
    }

    val settingsFlow: Flow<UserSettings> = context.obStudioDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserSettings(
                defaultVideoPreset = VideoPreset.fromKey(prefs[Keys.DEFAULT_VIDEO_PRESET]),
                defaultImagePreset = ImagePreset.fromKey(prefs[Keys.DEFAULT_IMAGE_PRESET]),
                preferredWhatsAppTarget = WhatsAppTarget.fromKey(prefs[Keys.PREFERRED_WHATSAPP_TARGET]),
                customVideoConfig = CustomVideoConfig(
                    resolution = CustomVideoResolution.fromKey(prefs[Keys.CUSTOM_VIDEO_RESOLUTION]),
                    bitrateMbps = (prefs[Keys.CUSTOM_VIDEO_BITRATE_MBPS] ?: 6.0f).coerceIn(1.0f, 8.0f),
                    fps = 30,
                    audioMode = AudioMode.fromKey(prefs[Keys.CUSTOM_VIDEO_AUDIO_MODE])
                ),
                autoCropBlackBars = prefs[Keys.AUTO_CROP_BLACK_BARS] ?: true,
                enableClarityFilter = prefs[Keys.ENABLE_CLARITY_FILTER] ?: true
            )
        }

    suspend fun saveDefaultVideoPreset(preset: VideoPreset) {
        context.obStudioDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_VIDEO_PRESET] = preset.storageKey
        }
    }

    suspend fun saveDefaultImagePreset(preset: ImagePreset) {
        context.obStudioDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_IMAGE_PRESET] = preset.storageKey
        }
    }

    suspend fun savePreferredWhatsAppTarget(target: WhatsAppTarget) {
        context.obStudioDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_WHATSAPP_TARGET] = target.storageKey
        }
    }

    suspend fun saveCustomVideoConfig(config: CustomVideoConfig) {
        context.obStudioDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_VIDEO_RESOLUTION] = config.resolution.storageKey
            prefs[Keys.CUSTOM_VIDEO_BITRATE_MBPS] = config.bitrateMbps.coerceIn(1.0f, 8.0f)
            prefs[Keys.CUSTOM_VIDEO_AUDIO_MODE] = config.audioMode.storageKey
        }
    }

    suspend fun saveAutoCropBlackBars(enabled: Boolean) {
        context.obStudioDataStore.edit { prefs ->
            prefs[Keys.AUTO_CROP_BLACK_BARS] = enabled
        }
    }

    suspend fun saveEnableClarityFilter(enabled: Boolean) {
        context.obStudioDataStore.edit { prefs ->
            prefs[Keys.ENABLE_CLARITY_FILTER] = enabled
        }
    }
}
