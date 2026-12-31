package com.itachi.assistant.core.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enforces the strict single-microphone-owner invariant across Phase 1 & Phase 2:
 * WakeWordManager and SpeechRecognitionManager can never hold the microphone simultaneously.
 */
enum class MicOwner {
    NONE,
    WAKE_WORD,
    SPEECH_RECOGNITION,
    PAUSED_BY_PRIVACY
}

@Singleton
class MicArbiter @Inject constructor() {

    private val lock = Any()
    private val _owner = MutableStateFlow(MicOwner.NONE)
    val owner: StateFlow<MicOwner> = _owner.asStateFlow()

    fun currentOwner(): MicOwner = _owner.value

    fun tryAcquire(requester: MicOwner): Boolean = synchronized(lock) {
        if (_owner.value == MicOwner.PAUSED_BY_PRIVACY && requester != MicOwner.NONE) {
            return false
        }
        val canAcquire = when (requester) {
            MicOwner.NONE -> true
            MicOwner.PAUSED_BY_PRIVACY -> true
            MicOwner.WAKE_WORD -> _owner.value == MicOwner.NONE || _owner.value == MicOwner.WAKE_WORD
            MicOwner.SPEECH_RECOGNITION ->
                _owner.value == MicOwner.NONE ||
                    _owner.value == MicOwner.WAKE_WORD ||
                    _owner.value == MicOwner.SPEECH_RECOGNITION
        }
        if (canAcquire) {
            _owner.value = requester
        }
        canAcquire
    }

    fun release(releasing: MicOwner) = synchronized(lock) {
        if (_owner.value == releasing) {
            _owner.value = MicOwner.NONE
        }
    }

    fun setPrivacyPaused(paused: Boolean) = synchronized(lock) {
        _owner.value = if (paused) MicOwner.PAUSED_BY_PRIVACY else MicOwner.NONE
    }
}
