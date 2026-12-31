package com.itachi.assistant.core.common

/**
 * Represents the true, live operational state of ITACHI AI.
 * Both the Sharingan UI orb and floating overlay bubble render directly from this state.
 */
enum class AssistantState(val displayLabel: String) {
    IDLE("Idle"),
    LISTENING("Listening"),
    PROCESSING("Processing"),
    SPEAKING("Speaking"),
    PAUSED("Paused"),
    BACKGROUND_ACTIVE("Background Active"),
    ERROR("Error")
}

/**
 * Supported conversation languages for Phase 1 & 2.
 */
enum class AssistantLanguage(
    val code: String,
    val badge: String,
    val speechLocaleTag: String,
    val displayName: String
) {
    AUTO("auto", "AUTO", "en-IN", "Auto Detect"),
    ENGLISH("en", "EN", "en-IN", "English"),
    HINDI("hi", "HI", "hi-IN", "Hindi"),
    HINGLISH("hi-Latn", "HINGLISH", "en-IN", "Hinglish")
}

/**
 * Battery/power listening behavior profiles.
 */
enum class PowerMode(val displayName: String, val description: String) {
    LOW_POWER_WAKE(
        "Low Power",
        "Longer silence intervals and duty-cycled audio checks to conserve battery."
    ),
    BALANCED(
        "Balanced",
        "Recommended mix of wake-word responsiveness and battery efficiency."
    ),
    PERFORMANCE(
        "Responsive",
        "Lowest detection latency while active (higher battery usage)."
    )
}

/**
 * Wake-word engine mode transparency: never pretends a fallback is Porcupine.
 */
enum class WakeWordEngineType(val displayName: String) {
    PORCUPINE_CUSTOM_PPN("Porcupine (\"Hey Itachi\" .ppn)"),
    PORCUPINE_BUILTIN("Porcupine (Built-in \"Jarvis\" fallback)"),
    LOCAL_VAD_ENERGY("Local On-Device VAD (Add Picovoice key for keyword)")
}

data class ConversationMessage(
    val id: Long = 0L,
    val text: String,
    val isUser: Boolean,
    val language: AssistantLanguage,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AssistantRuntimeSnapshot(
    val state: AssistantState = AssistantState.IDLE,
    val statusDetail: String = "Tap mic or start listening",
    val partialTranscript: String = "",
    val lastDetectedLanguage: AssistantLanguage = AssistantLanguage.ENGLISH,
    val audioLevel: Float = 0f,
    val isServiceRunning: Boolean = false,
    val isOverlayVisible: Boolean = false,
    val isPrivacyPaused: Boolean = false,
    val isContinuousSessionActive: Boolean = false,
    val wakeWordEngineType: WakeWordEngineType = WakeWordEngineType.LOCAL_VAD_ENERGY,
    val errorMessage: String? = null
)
