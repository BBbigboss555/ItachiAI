package com.itachi.assistant.features.voice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itachi.assistant.core.common.AssistantLanguage
import com.itachi.assistant.core.common.AssistantRuntimeSnapshot
import com.itachi.assistant.core.common.AssistantState
import com.itachi.assistant.core.common.AssistantStateHolder
import com.itachi.assistant.core.common.ConversationMessage
import com.itachi.assistant.core.common.PowerMode
import com.itachi.assistant.core.permissions.PermissionItemState
import com.itachi.assistant.core.permissions.PermissionManager
import com.itachi.assistant.data.preferences.ItachiPreferences
import com.itachi.assistant.data.preferences.UserSettings
import com.itachi.assistant.data.repository.ConversationRepository
import com.itachi.assistant.features.background.BatteryStatusInfo
import com.itachi.assistant.features.background.ItachiBatteryManager
import com.itachi.assistant.features.background.ItachiForegroundService
import com.itachi.assistant.features.background.OverlayManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Shared Hilt ViewModel connecting Compose UI screens to the singleton Phase 1
 * voice engine and Phase 2 background service without duplicating managers.
 */
@HiltViewModel
class ItachiViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stateHolder: AssistantStateHolder,
    private val conversationManager: ConversationManager,
    private val conversationRepository: ConversationRepository,
    private val preferences: ItachiPreferences,
    private val permissionManager: PermissionManager,
    private val ttsManager: TextToSpeechManager,
    private val batteryManager: ItachiBatteryManager,
    private val overlayManager: OverlayManager
) : ViewModel() {

    val runtimeState: StateFlow<AssistantRuntimeSnapshot> = stateHolder.snapshot

    val messages: StateFlow<List<ConversationMessage>> = conversationRepository
        .observeMessages(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<UserSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val permissions: StateFlow<List<PermissionItemState>> = permissionManager.items

    val availableVoices: StateFlow<List<InstalledTtsVoice>> = ttsManager.availableVoices

    private val _batteryStatus = MutableStateFlow(batteryManager.readStatus())
    val batteryStatus: StateFlow<BatteryStatusInfo> = _batteryStatus.asStateFlow()

    fun refreshSystemStatus() {
        permissionManager.refresh()
        ttsManager.refreshInstalledVoices()
        _batteryStatus.value = batteryManager.readStatus()
    }

    fun hasMicPermission(): Boolean = permissionManager.hasRecordAudio()
    fun hasNotificationPermission(): Boolean = permissionManager.hasNotifications()
    fun hasOverlayPermission(): Boolean = permissionManager.hasOverlay()

    fun onMicButtonClicked() {
        val snap = runtimeState.value
        when {
            snap.isPrivacyPaused -> conversationManager.resumeFromPause()
            snap.state == AssistantState.SPEAKING -> conversationManager.interruptSpeech()
            snap.state == AssistantState.LISTENING -> conversationManager.startWakeWordMonitoring()
            else -> conversationManager.startUserTurn(fromWakeWord = false)
        }
    }

    fun sendTypedMessage(text: String) {
        conversationManager.submitTextMessage(text)
    }

    fun startBackgroundService() {
        if (!permissionManager.hasRecordAudio()) {
            stateHolder.setState(AssistantState.ERROR, "Grant Microphone permission first")
            return
        }
        viewModelScope.launch {
            preferences.setBackgroundServiceDesired(true)
            val started = ItachiForegroundService.sendAction(context, ItachiForegroundService.ACTION_START)
            if (!started) {
                stateHolder.setState(
                    AssistantState.ERROR,
                    "Could not start background service. Check Android restrictions."
                )
            }
        }
    }

    fun pauseListening() {
        if (runtimeState.value.isServiceRunning) {
            ItachiForegroundService.sendAction(context, ItachiForegroundService.ACTION_PAUSE)
        } else {
            conversationManager.pauseAllListening(isPrivacyPause = false)
        }
    }

    fun resumeListening() {
        if (runtimeState.value.isServiceRunning) {
            ItachiForegroundService.sendAction(context, ItachiForegroundService.ACTION_RESUME)
        } else {
            conversationManager.resumeFromPause()
        }
    }

    fun stopBackgroundService() {
        viewModelScope.launch { preferences.setBackgroundServiceDesired(false) }
        ItachiForegroundService.sendAction(context, ItachiForegroundService.ACTION_STOP)
    }

    fun togglePrivacyPause(paused: Boolean) {
        if (paused) {
            conversationManager.pauseAllListening(isPrivacyPause = true)
        } else {
            conversationManager.resumeFromPause()
        }
    }

    fun toggleOverlayBubble(enabled: Boolean): Boolean {
        if (enabled && !permissionManager.hasOverlay()) {
            return false
        }
        viewModelScope.launch { preferences.setOverlayBubbleEnabled(enabled) }
        if (enabled) {
            overlayManager.show()
        } else {
            overlayManager.hide()
        }
        return true
    }

    fun setLanguage(language: AssistantLanguage) {
        viewModelScope.launch { preferences.setLanguage(language) }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setWakeWordEnabled(enabled)
            if (enabled && !runtimeState.value.isPrivacyPaused) {
                conversationManager.startWakeWordMonitoring()
            } else if (!enabled) {
                conversationManager.stopAllAudio()
            }
        }
    }

    fun setWakeWordSensitivity(sensitivity: Float) {
        viewModelScope.launch { preferences.setWakeWordSensitivity(sensitivity) }
    }

    fun setContinuousConversation(enabled: Boolean) {
        viewModelScope.launch { preferences.setContinuousConversation(enabled) }
    }

    fun setInactivityTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { preferences.setInactivityTimeoutSeconds(seconds) }
    }

    fun setOfflineSpeechPreferred(preferred: Boolean) {
        viewModelScope.launch { preferences.setOfflineSpeechPreferred(preferred) }
    }

    fun setJarvisVoiceProfile(enabled: Boolean) {
        viewModelScope.launch { preferences.setJarvisVoiceProfile(enabled) }
    }

    fun setTtsPitch(pitch: Float) {
        viewModelScope.launch { preferences.setTtsPitch(pitch) }
    }

    fun setTtsSpeechRate(rate: Float) {
        viewModelScope.launch { preferences.setTtsSpeechRate(rate) }
    }

    fun setSelectedVoiceName(voiceName: String) {
        viewModelScope.launch { preferences.setSelectedVoiceName(voiceName) }
    }

    fun previewVoice() {
        val s = settings.value
        conversationManager.previewJarvisVoice(
            pitch = s.ttsPitch,
            rate = s.ttsSpeechRate,
            jarvisProfile = s.jarvisVoiceProfile,
            voiceName = s.selectedVoiceName
        )
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoStartOnBoot(enabled) }
    }

    fun setPowerMode(mode: PowerMode) {
        viewModelScope.launch { preferences.setPowerMode(mode) }
    }

    fun clearHistory() {
        viewModelScope.launch { conversationRepository.clearHistory() }
    }

    fun markMicRequested() {
        viewModelScope.launch { preferences.markMicPermissionRequested() }
    }

    fun markNotifRequested() {
        viewModelScope.launch { preferences.markNotifPermissionRequested() }
    }

    fun openPermissionSettings(type: com.itachi.assistant.core.permissions.ItachiPermissionType) {
        runCatching { context.startActivity(permissionManager.settingsIntentFor(type)) }
    }

    fun openBatteryOptimizationRequest() {
        runCatching { context.startActivity(batteryManager.createRequestIgnoreOptimizationsIntent()) }
    }

    fun openBatterySettingsList() {
        runCatching { context.startActivity(batteryManager.createBatteryOptimizationListIntent()) }
    }
}
