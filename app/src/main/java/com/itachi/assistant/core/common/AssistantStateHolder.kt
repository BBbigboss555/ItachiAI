package com.itachi.assistant.core.common

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for ITACHI's live assistant state shared across
 * Activity/ViewModel, ForegroundService, Notification, and Floating Overlay.
 */
@Singleton
class AssistantStateHolder @Inject constructor() {

    private val _snapshot = MutableStateFlow(AssistantRuntimeSnapshot())
    val snapshot: StateFlow<AssistantRuntimeSnapshot> = _snapshot.asStateFlow()

    fun update(transform: (AssistantRuntimeSnapshot) -> AssistantRuntimeSnapshot) {
        _snapshot.update(transform)
    }

    fun setState(
        state: AssistantState,
        detail: String,
        errorMessage: String? = if (state == AssistantState.ERROR) detail else null
    ) {
        _snapshot.update { current ->
            current.copy(
                state = state,
                statusDetail = detail,
                errorMessage = errorMessage,
                audioLevel = if (state == AssistantState.LISTENING || state == AssistantState.SPEAKING) {
                    current.audioLevel
                } else {
                    0f
                }
            )
        }
    }

    fun setAudioLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _snapshot.update { it.copy(audioLevel = clamped) }
    }

    fun setPartialTranscript(text: String) {
        _snapshot.update { it.copy(partialTranscript = text) }
    }

    fun setServiceRunning(running: Boolean) {
        _snapshot.update { current ->
            current.copy(isServiceRunning = running)
        }
    }

    fun setOverlayVisible(visible: Boolean) {
        _snapshot.update { it.copy(isOverlayVisible = visible) }
    }

    fun setPrivacyPaused(paused: Boolean) {
        _snapshot.update { it.copy(isPrivacyPaused = paused) }
    }

    fun setWakeWordEngineType(type: WakeWordEngineType) {
        _snapshot.update { it.copy(wakeWordEngineType = type) }
    }

    fun setContinuousSessionActive(active: Boolean) {
        _snapshot.update { it.copy(isContinuousSessionActive = active) }
    }

    fun setDetectedLanguage(language: AssistantLanguage) {
        _snapshot.update { it.copy(lastDetectedLanguage = language) }
    }
}
