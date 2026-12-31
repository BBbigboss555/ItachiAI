package com.itachi.assistant.features.voice

import android.util.Log
import com.itachi.assistant.core.audio.MicArbiter
import com.itachi.assistant.core.common.AssistantLanguage
import com.itachi.assistant.core.common.AssistantResponseEngine
import com.itachi.assistant.core.common.AssistantState
import com.itachi.assistant.core.common.AssistantStateHolder
import com.itachi.assistant.core.common.LanguageDetector
import com.itachi.assistant.core.permissions.PermissionManager
import com.itachi.assistant.data.preferences.ItachiPreferences
import com.itachi.assistant.data.repository.ConversationRepository
import com.itachi.assistant.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single @Singleton voice conversation orchestrator shared by the UI ViewModel,
 * ForegroundService, Notification controls, and Floating Overlay.
 *
 * Manages the full Phase 1 continuous conversation loop:
 * WakeWord -> Listening -> Processing -> Speaking -> (Continuous Listening) -> Timeout -> Low-power WakeWord.
 */
@Singleton
class ConversationManager @Inject constructor(
    @ApplicationScope private val appScope: CoroutineScope,
    private val stateHolder: AssistantStateHolder,
    private val micArbiter: MicArbiter,
    private val permissionManager: PermissionManager,
    private val preferences: ItachiPreferences,
    private val languageDetector: LanguageDetector,
    private val responseEngine: AssistantResponseEngine,
    private val conversationRepository: ConversationRepository,
    private val wakeWordManager: WakeWordManager,
    private val speechRecognitionManager: SpeechRecognitionManager,
    private val ttsManager: TextToSpeechManager
) {
    private var inactivityTimerJob: Job? = null
    private var isProcessingTurn = false

    init {
        ttsManager.setStateHooks(
            onStart = {
                stateHolder.setState(AssistantState.SPEAKING, "Speaking… Tap or talk to interrupt")
            },
            onEnd = {
                // State transition after utterance completes is handled in speak callback.
            }
        )

        // Restore persisted privacy state immediately on app startup.
        appScope.launch {
            val settings = preferences.settingsFlow.first()
            if (settings.privacyPaused) {
                micArbiter.setPrivacyPaused(true)
                stateHolder.setPrivacyPaused(true)
                stateHolder.setState(AssistantState.PAUSED, "Microphone paused (Privacy mode)")
            }
        }
    }

    /**
     * Starts low-power offline wake-word monitoring.
     * Used both inside the app and by ItachiForegroundService.
     */
    fun startWakeWordMonitoring() {
        appScope.launch {
            val settings = preferences.current()
            if (settings.privacyPaused) {
                stateHolder.setPrivacyPaused(true)
                stateHolder.setState(AssistantState.PAUSED, "Microphone paused (Privacy mode)")
                return@launch
            }
            if (!settings.wakeWordEnabled) {
                stateHolder.setState(
                    if (stateHolder.snapshot.value.isServiceRunning) AssistantState.BACKGROUND_ACTIVE else AssistantState.IDLE,
                    "Wake word disabled • Tap mic to talk"
                )
                return@launch
            }
            if (!permissionManager.hasRecordAudio()) {
                stateHolder.setState(AssistantState.ERROR, "Microphone permission required")
                return@launch
            }

            cancelInactivityTimer()
            speechRecognitionManager.stopListening()
            stateHolder.setContinuousSessionActive(false)
            stateHolder.setPartialTranscript("")

            val started = wakeWordManager.startListening(
                sensitivity = settings.wakeWordSensitivity,
                powerMode = settings.powerMode,
                onEngineResolved = { engineType ->
                    stateHolder.setWakeWordEngineType(engineType)
                },
                onWakeWordDetected = {
                    handleWakeWordDetected()
                },
                onAudioLevel = { level ->
                    if (stateHolder.snapshot.value.state == AssistantState.BACKGROUND_ACTIVE ||
                        stateHolder.snapshot.value.state == AssistantState.IDLE
                    ) {
                        stateHolder.setAudioLevel(level * 0.4f)
                    }
                },
                onError = { message ->
                    Log.w(TAG, "WakeWord notice: $message")
                    if (!wakeWordManager.isActive()) {
                        stateHolder.setState(AssistantState.ERROR, message)
                    } else {
                        stateHolder.update { it.copy(statusDetail = message) }
                    }
                }
            )

            if (started) {
                val runningInBg = stateHolder.snapshot.value.isServiceRunning
                val nextState = if (runningInBg) AssistantState.BACKGROUND_ACTIVE else AssistantState.IDLE
                stateHolder.setState(nextState, "Say \"Hey Itachi\" or tap mic")
            }
        }
    }

    /**
     * Triggers active speech recognition (from wake word or manual mic tap).
     * Automatically interrupts TTS if ITACHI is speaking.
     */
    fun startUserTurn(fromWakeWord: Boolean = false) {
        appScope.launch {
            val settings = preferences.current()
            if (settings.privacyPaused) {
                stateHolder.setState(AssistantState.PAUSED, "Turn off Privacy Mode to use the microphone")
                return@launch
            }
            if (!permissionManager.hasRecordAudio()) {
                stateHolder.setState(AssistantState.ERROR, "Microphone permission is required")
                return@launch
            }

            // Interrupt ongoing TTS immediately (barge-in support).
            if (ttsManager.isSpeaking.value) {
                ttsManager.interrupt()
            }

            // Release wake-word mic owner cleanly before SpeechRecognizer acquires it.
            wakeWordManager.stopListening()
            stateHolder.setContinuousSessionActive(true)
            stateHolder.setPartialTranscript("")
            stateHolder.setState(
                AssistantState.LISTENING,
                if (fromWakeWord) "Yes, I'm listening…" else "Listening… Speak in Hindi, English, or Hinglish"
            )

            armInactivityTimer(settings.inactivityTimeoutSeconds)

            speechRecognitionManager.startListening(
                language = settings.language,
                preferOffline = settings.offlineSpeechPreferred,
                inactivityTimeoutSeconds = settings.inactivityTimeoutSeconds,
                callbacks = SpeechCallbacks(
                    onReadyForSpeech = {
                        stateHolder.setState(AssistantState.LISTENING, "Listening…")
                    },
                    onBeginningOfSpeech = {
                        armInactivityTimer(settings.inactivityTimeoutSeconds)
                    },
                    onRmsChanged = { level ->
                        stateHolder.setAudioLevel(level)
                    },
                    onPartialResult = { partial ->
                        armInactivityTimer(settings.inactivityTimeoutSeconds)
                        stateHolder.setPartialTranscript(partial)
                    },
                    onFinalResult = { finalText ->
                        cancelInactivityTimer()
                        stateHolder.setPartialTranscript("")
                        processUserUtterance(finalText)
                    },
                    onTimeoutOrNoMatch = {
                        cancelInactivityTimer()
                        endConversationAndReturnToWakeWord("Session timed out • Returning to wake mode")
                    },
                    onError = { message, recoverable ->
                        cancelInactivityTimer()
                        stateHolder.setPartialTranscript("")
                        if (recoverable && stateHolder.snapshot.value.isContinuousSessionActive) {
                            stateHolder.setState(AssistantState.ERROR, message)
                            appScope.launch {
                                delay(1600L)
                                if (!stateHolder.snapshot.value.isPrivacyPaused &&
                                    stateHolder.snapshot.value.isServiceRunning
                                ) {
                                    startWakeWordMonitoring()
                                }
                            }
                        } else {
                            stateHolder.setState(AssistantState.ERROR, message)
                            stateHolder.setContinuousSessionActive(false)
                        }
                    }
                )
            )
        }
    }

    /**
     * Allows manual text prompt entry from UI (useful for testing Hindi/Hinglish/English on emulators).
     */
    fun submitTextMessage(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        wakeWordManager.stopListening()
        speechRecognitionManager.stopListening()
        ttsManager.interrupt()
        processUserUtterance(cleaned)
    }

    /**
     * Stops current TTS speaking and returns to listening if continuous mode is enabled.
     */
    fun interruptSpeech() {
        ttsManager.interrupt()
        if (!stateHolder.snapshot.value.isPrivacyPaused) {
            startUserTurn(fromWakeWord = false)
        }
    }

    /**
     * Pause all audio (privacy toggle or notification Pause action).
     */
    fun pauseAllListening(isPrivacyPause: Boolean) {
        appScope.launch {
            cancelInactivityTimer()
            wakeWordManager.stopListening()
            speechRecognitionManager.stopListening()
            ttsManager.interrupt()
            stateHolder.setPartialTranscript("")
            stateHolder.setContinuousSessionActive(false)
            stateHolder.setAudioLevel(0f)

            if (isPrivacyPause) {
                preferences.setPrivacyPaused(true)
                micArbiter.setPrivacyPaused(true)
                stateHolder.setPrivacyPaused(true)
                stateHolder.setState(AssistantState.PAUSED, "Microphone paused (Privacy mode)")
            } else {
                micArbiter.setPrivacyPaused(false)
                stateHolder.setState(AssistantState.PAUSED, "Listening paused • Tap Start to resume")
            }
        }
    }

    /**
     * Clears privacy pause and resumes wake-word or idle ready state.
     */
    fun resumeFromPause() {
        appScope.launch {
            preferences.setPrivacyPaused(false)
            micArbiter.setPrivacyPaused(false)
            stateHolder.setPrivacyPaused(false)
            startWakeWordMonitoring()
        }
    }

    /**
     * Full shutdown used when stopping the service completely.
     */
    fun stopAllAudio() {
        cancelInactivityTimer()
        wakeWordManager.stopListening()
        speechRecognitionManager.stopListening()
        ttsManager.interrupt()
        stateHolder.setContinuousSessionActive(false)
        stateHolder.setPartialTranscript("")
        stateHolder.setAudioLevel(0f)
        if (!stateHolder.snapshot.value.isPrivacyPaused) {
            stateHolder.setState(AssistantState.IDLE, "Stopped • Tap Start or mic to begin")
        }
    }

    fun previewJarvisVoice(pitch: Float, rate: Float, jarvisProfile: Boolean, voiceName: String) {
        appScope.launch(Dispatchers.Main) {
            val sample = if (jarvisProfile) {
                "Online and ready. All Phase 1 voice and Phase 2 background systems are standing by."
            } else {
                "Hello, I am ITACHI AI. Voice settings preview is active."
            }
            ttsManager.speak(
                text = sample,
                language = AssistantLanguage.ENGLISH,
                jarvisProfile = jarvisProfile,
                pitch = pitch,
                speechRate = rate,
                preferredVoiceName = voiceName
            )
        }
    }

    private fun handleWakeWordDetected() {
        appScope.launch {
            val settings = preferences.current()
            if (settings.privacyPaused) return@launch

            // Release wake-word engine immediately so SpeechRecognizer gets sole mic access.
            wakeWordManager.stopListening()
            stateHolder.setContinuousSessionActive(true)
            stateHolder.setState(AssistantState.SPEAKING, "Wake word detected")

            val greeting = when (settings.language) {
                AssistantLanguage.HINDI -> "हाँ, मैं सुन रहा हूँ।"
                AssistantLanguage.HINGLISH -> "Haan, main sun raha hoon."
                else -> "Yes, I'm listening."
            }

            ttsManager.speak(
                text = greeting,
                language = settings.language,
                jarvisProfile = settings.jarvisVoiceProfile,
                pitch = settings.ttsPitch,
                speechRate = settings.ttsSpeechRate,
                preferredVoiceName = settings.selectedVoiceName,
                onComplete = {
                    if (!stateHolder.snapshot.value.isPrivacyPaused) {
                        startUserTurn(fromWakeWord = true)
                    }
                }
            )
        }
    }

    private fun processUserUtterance(userText: String) {
        if (isProcessingTurn) return
        isProcessingTurn = true

        appScope.launch {
            try {
                val settings = preferences.current()
                stateHolder.setState(AssistantState.PROCESSING, "Understanding…")

                val detectedLanguage = languageDetector.detect(userText, settings.language)
                stateHolder.setDetectedLanguage(detectedLanguage)

                conversationRepository.addMessage(
                    text = userText,
                    isUser = true,
                    language = detectedLanguage
                )

                val reply = responseEngine.generateResponse(userText, detectedLanguage)
                conversationRepository.addMessage(
                    text = reply,
                    isUser = false,
                    language = detectedLanguage
                )

                if (settings.privacyPaused) {
                    stateHolder.setState(AssistantState.PAUSED, "Microphone paused (Privacy mode)")
                    return@launch
                }

                stateHolder.setState(AssistantState.SPEAKING, "Speaking…")
                ttsManager.speak(
                    text = reply,
                    language = detectedLanguage,
                    jarvisProfile = settings.jarvisVoiceProfile,
                    pitch = settings.ttsPitch,
                    speechRate = settings.ttsSpeechRate,
                    preferredVoiceName = settings.selectedVoiceName,
                    onComplete = {
                        if (settings.continuousConversationEnabled &&
                            !stateHolder.snapshot.value.isPrivacyPaused &&
                            stateHolder.snapshot.value.isContinuousSessionActive
                        ) {
                            startUserTurn(fromWakeWord = false)
                        } else {
                            endConversationAndReturnToWakeWord("Ready • Say \"Hey Itachi\"")
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed processing utterance", e)
                stateHolder.setState(AssistantState.ERROR, "Error processing request: ${e.message}")
            } finally {
                isProcessingTurn = false
            }
        }
    }

    private fun endConversationAndReturnToWakeWord(statusMessage: String) {
        speechRecognitionManager.stopListening()
        stateHolder.setContinuousSessionActive(false)
        stateHolder.setPartialTranscript("")
        stateHolder.setAudioLevel(0f)

        appScope.launch {
            val settings = preferences.current()
            if (settings.privacyPaused) {
                stateHolder.setState(AssistantState.PAUSED, "Microphone paused (Privacy mode)")
                return@launch
            }
            if (stateHolder.snapshot.value.isServiceRunning && settings.wakeWordEnabled) {
                startWakeWordMonitoring()
            } else {
                val targetState = if (stateHolder.snapshot.value.isServiceRunning) {
                    AssistantState.BACKGROUND_ACTIVE
                } else {
                    AssistantState.IDLE
                }
                stateHolder.setState(targetState, statusMessage)
            }
        }
    }

    private fun armInactivityTimer(timeoutSeconds: Int) {
        inactivityTimerJob?.cancel()
        inactivityTimerJob = appScope.launch {
            delay(timeoutSeconds.coerceIn(5, 45) * 1000L)
            if (stateHolder.snapshot.value.state == AssistantState.LISTENING) {
                endConversationAndReturnToWakeWord("Inactivity timeout • Returned to wake mode")
            }
        }
    }

    private fun cancelInactivityTimer() {
        inactivityTimerJob?.cancel()
        inactivityTimerJob = null
    }

    companion object {
        private const val TAG = "ConversationManager"
    }
}
