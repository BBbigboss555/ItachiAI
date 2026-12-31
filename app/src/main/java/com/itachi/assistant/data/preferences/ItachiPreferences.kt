package com.itachi.assistant.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.itachi.assistant.core.common.AssistantLanguage
import com.itachi.assistant.core.common.PowerMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.itachiDataStore: DataStore<Preferences> by preferencesDataStore(name = "itachi_prefs")

data class UserSettings(
    val language: AssistantLanguage = AssistantLanguage.AUTO,
    val wakeWordEnabled: Boolean = true,
    val wakeWordSensitivity: Float = 0.6f,
    val continuousConversationEnabled: Boolean = true,
    val inactivityTimeoutSeconds: Int = 12,
    val offlineSpeechPreferred: Boolean = false,
    val privacyPaused: Boolean = false,
    val jarvisVoiceProfile: Boolean = true,
    val ttsPitch: Float = 0.88f,
    val ttsSpeechRate: Float = 1.02f,
    val selectedVoiceName: String = "",
    val backgroundServiceDesired: Boolean = false,
    val autoStartOnBootEnabled: Boolean = true,
    val overlayBubbleEnabled: Boolean = false,
    val powerMode: PowerMode = PowerMode.BALANCED,
    val micPermissionRequestedBefore: Boolean = false,
    val notifPermissionRequestedBefore: Boolean = false
)

@Singleton
class ItachiPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        val CONTINUOUS_ENABLED = booleanPreferencesKey("continuous_conversation_enabled")
        val INACTIVITY_TIMEOUT_SEC = intPreferencesKey("inactivity_timeout_sec")
        val OFFLINE_SPEECH_PREFERRED = booleanPreferencesKey("offline_speech_preferred")
        val PRIVACY_PAUSED = booleanPreferencesKey("privacy_paused")
        val JARVIS_VOICE_PROFILE = booleanPreferencesKey("jarvis_voice_profile")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val SELECTED_VOICE_NAME = stringPreferencesKey("selected_voice_name")
        val BG_SERVICE_DESIRED = booleanPreferencesKey("bg_service_desired")
        val AUTO_START_BOOT = booleanPreferencesKey("auto_start_boot")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val POWER_MODE = stringPreferencesKey("power_mode")
        val MIC_REQ_BEFORE = booleanPreferencesKey("mic_req_before")
        val NOTIF_REQ_BEFORE = booleanPreferencesKey("notif_req_before")
    }

    val settingsFlow: Flow<UserSettings> = context.itachiDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            UserSettings(
                language = runCatching {
                    AssistantLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AssistantLanguage.AUTO.name)
                }.getOrDefault(AssistantLanguage.AUTO),
                wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
                wakeWordSensitivity = (prefs[Keys.WAKE_WORD_SENSITIVITY] ?: 0.6f).coerceIn(0.1f, 1.0f),
                continuousConversationEnabled = prefs[Keys.CONTINUOUS_ENABLED] ?: true,
                inactivityTimeoutSeconds = (prefs[Keys.INACTIVITY_TIMEOUT_SEC] ?: 12).coerceIn(5, 45),
                offlineSpeechPreferred = prefs[Keys.OFFLINE_SPEECH_PREFERRED] ?: false,
                privacyPaused = prefs[Keys.PRIVACY_PAUSED] ?: false,
                jarvisVoiceProfile = prefs[Keys.JARVIS_VOICE_PROFILE] ?: true,
                ttsPitch = (prefs[Keys.TTS_PITCH] ?: 0.88f).coerceIn(0.5f, 1.5f),
                ttsSpeechRate = (prefs[Keys.TTS_RATE] ?: 1.02f).coerceIn(0.5f, 1.6f),
                selectedVoiceName = prefs[Keys.SELECTED_VOICE_NAME] ?: "",
                backgroundServiceDesired = prefs[Keys.BG_SERVICE_DESIRED] ?: false,
                autoStartOnBootEnabled = prefs[Keys.AUTO_START_BOOT] ?: true,
                overlayBubbleEnabled = prefs[Keys.OVERLAY_ENABLED] ?: false,
                powerMode = runCatching {
                    PowerMode.valueOf(prefs[Keys.POWER_MODE] ?: PowerMode.BALANCED.name)
                }.getOrDefault(PowerMode.BALANCED),
                micPermissionRequestedBefore = prefs[Keys.MIC_REQ_BEFORE] ?: false,
                notifPermissionRequestedBefore = prefs[Keys.NOTIF_REQ_BEFORE] ?: false
            )
        }

    suspend fun current(): UserSettings = settingsFlow.first()

    suspend fun setLanguage(language: AssistantLanguage) {
        context.itachiDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.itachiDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setWakeWordSensitivity(sensitivity: Float) {
        context.itachiDataStore.edit { it[Keys.WAKE_WORD_SENSITIVITY] = sensitivity.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setContinuousConversation(enabled: Boolean) {
        context.itachiDataStore.edit { it[Keys.CONTINUOUS_ENABLED] = enabled }
    }

    suspend fun setInactivityTimeoutSeconds(seconds: Int) {
        context.itachiDataStore.edit { it[Keys.INACTIVITY_TIMEOUT_SEC] = seconds.coerceIn(5, 45) }
    }

    suspend fun setOfflineSpeechPreferred(preferred: Boolean) {
        context.itachiDataStore.edit { it[Keys.OFFLINE_SPEECH_PREFERRED] = preferred }
    }

    suspend fun setPrivacyPaused(paused: Boolean) {
        context.itachiDataStore.edit { it[Keys.PRIVACY_PAUSED] = paused }
    }

    suspend fun setJarvisVoiceProfile(enabled: Boolean) {
        context.itachiDataStore.edit { it[Keys.JARVIS_VOICE_PROFILE] = enabled }
    }

    suspend fun setTtsPitch(pitch: Float) {
        context.itachiDataStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.5f, 1.5f) }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.itachiDataStore.edit { it[Keys.TTS_RATE] = rate.coerceIn(0.5f, 1.6f) }
    }

    suspend fun setSelectedVoiceName(voiceName: String) {
        context.itachiDataStore.edit { it[Keys.SELECTED_VOICE_NAME] = voiceName }
    }

    suspend fun setBackgroundServiceDesired(desired: Boolean) {
        context.itachiDataStore.edit { it[Keys.BG_SERVICE_DESIRED] = desired }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.itachiDataStore.edit { it[Keys.AUTO_START_BOOT] = enabled }
    }

    suspend fun setOverlayBubbleEnabled(enabled: Boolean) {
        context.itachiDataStore.edit { it[Keys.OVERLAY_ENABLED] = enabled }
    }

    suspend fun setPowerMode(mode: PowerMode) {
        context.itachiDataStore.edit { it[Keys.POWER_MODE] = mode.name }
    }

    suspend fun markMicPermissionRequested() {
        context.itachiDataStore.edit { it[Keys.MIC_REQ_BEFORE] = true }
    }

    suspend fun markNotifPermissionRequested() {
        context.itachiDataStore.edit { it[Keys.NOTIF_REQ_BEFORE] = true }
    }
}
