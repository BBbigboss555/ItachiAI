package com.itachi.assistant.features.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.itachi.assistant.core.common.AssistantLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class InstalledTtsVoice(
    val name: String,
    val localeTag: String,
    val displayLabel: String,
    val isOffline: Boolean
)

/**
 * Natural, interruptible Android TextToSpeech manager with Hindi/English voice discovery
 * and a selectable cinematic Jarvis-inspired parameter profile (uses only standard local
 * Android TTS voices without cloning any proprietary voice).
 */
@Singleton
class TextToSpeechManager @Inject constructor(
    @ApplicationContext private val context: Context
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<InstalledTtsVoice>>(emptyList())
    val availableVoices: StateFlow<List<InstalledTtsVoice>> = _availableVoices.asStateFlow()

    private var onSpeakingStarted: (() -> Unit)? = null
    private var onSpeakingEnded: (() -> Unit)? = null

    init {
        initialize()
    }

    fun initialize() {
        if (tts != null) return
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
            _isReady.value = false
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.e(TAG, "TextToSpeech init failed with status $status")
            _isReady.value = false
            return
        }

        val engine = tts ?: return
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                onSpeakingStarted?.invoke()
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
                onSpeakingEnded?.invoke()
                utteranceId?.let { completionCallbacks.remove(it)?.invoke() }
            }

            @Deprecated("Deprecated in Java", ReplaceWith("onError(utteranceId, errorCode)"))
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                onSpeakingEnded?.invoke()
                utteranceId?.let { completionCallbacks.remove(it)?.invoke() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                Log.w(TAG, "TTS utterance error code=$errorCode id=$utteranceId")
                _isSpeaking.value = false
                onSpeakingEnded?.invoke()
                utteranceId?.let { completionCallbacks.remove(it)?.invoke() }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                _isSpeaking.value = false
                onSpeakingEnded?.invoke()
                utteranceId?.let { completionCallbacks.remove(it) }
            }
        })

        refreshInstalledVoices()
        _isReady.value = true
    }

    fun setStateHooks(onStart: () -> Unit, onEnd: () -> Unit) {
        onSpeakingStarted = onStart
        onSpeakingEnded = onEnd
    }

    fun refreshInstalledVoices() {
        val engine = tts ?: return
        val voices = runCatching { engine.voices }
            .getOrNull()
            .orEmpty()
            .filter { voice ->
                val lang = voice.locale.language.lowercase(Locale.ROOT)
                lang == "en" || lang == "hi"
            }
            .sortedWith(compareBy({ it.locale.toLanguageTag() }, { it.isNetworkConnectionRequired }, { it.name }))
            .map { voice ->
                InstalledTtsVoice(
                    name = voice.name,
                    localeTag = voice.locale.toLanguageTag(),
                    displayLabel = "${voice.locale.displayName} • ${voice.name.substringAfterLast('-')}",
                    isOffline = !voice.isNetworkConnectionRequired
                )
            }
        _availableVoices.value = voices
    }

    fun speak(
        text: String,
        language: AssistantLanguage,
        jarvisProfile: Boolean,
        pitch: Float,
        speechRate: Float,
        preferredVoiceName: String,
        onComplete: () -> Unit = {}
    ) {
        val engine = tts
        if (!_isReady.value || engine == null || text.isBlank()) {
            onComplete()
            return
        }

        // Apply selected voice or best matching Hindi/English local voice.
        applyVoiceAndLocale(engine, language, preferredVoiceName, jarvisProfile)

        // Cinematic Jarvis-inspired parameter profile (deeper calm tone, crisp pacing).
        val effectivePitch = if (jarvisProfile) (pitch * 0.94f).coerceIn(0.65f, 1.3f) else pitch.coerceIn(0.6f, 1.5f)
        val effectiveRate = if (jarvisProfile) speechRate.coerceIn(0.8f, 1.35f) else speechRate.coerceIn(0.6f, 1.6f)
        engine.setPitch(effectivePitch)
        engine.setSpeechRate(effectiveRate)

        val utteranceId = UUID.randomUUID().toString()
        completionCallbacks[utteranceId] = onComplete

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            completionCallbacks.remove(utteranceId)
            _isSpeaking.value = false
            onComplete()
        }
    }

    /**
     * Immediately interrupts current speech (used for user barge-in or privacy pause).
     */
    fun interrupt() {
        completionCallbacks.clear()
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        completionCallbacks.clear()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        _isReady.value = false
        _isSpeaking.value = false
    }

    private fun applyVoiceAndLocale(
        engine: TextToSpeech,
        language: AssistantLanguage,
        preferredVoiceName: String,
        jarvisProfile: Boolean
    ) {
        val targetLocale = when (language) {
            AssistantLanguage.HINDI -> Locale("hi", "IN")
            AssistantLanguage.HINGLISH -> Locale("en", "IN")
            AssistantLanguage.ENGLISH, AssistantLanguage.AUTO -> Locale("en", "IN")
        }

        val allVoices: Set<Voice> = runCatching { engine.voices }.getOrNull().orEmpty()
        val chosenVoice = when {
            preferredVoiceName.isNotBlank() && language != AssistantLanguage.HINDI ->
                allVoices.firstOrNull { it.name == preferredVoiceName }
            language == AssistantLanguage.HINDI ->
                allVoices.firstOrNull {
                    it.locale.language.equals("hi", ignoreCase = true) && !it.isNetworkConnectionRequired
                } ?: allVoices.firstOrNull { it.locale.language.equals("hi", ignoreCase = true) }
            jarvisProfile ->
                allVoices.firstOrNull {
                    it.locale.toLanguageTag().equals("en-GB", ignoreCase = true) &&
                        !it.isNetworkConnectionRequired &&
                        (it.name.contains("male", true) || it.name.contains("rjs", true) || it.name.contains("gbd", true))
                } ?: allVoices.firstOrNull {
                    it.locale.toLanguageTag().equals("en-IN", ignoreCase = true) && !it.isNetworkConnectionRequired
                } ?: allVoices.firstOrNull {
                    it.locale.language.equals("en", ignoreCase = true) && !it.isNetworkConnectionRequired
                }
            else -> allVoices.firstOrNull {
                it.locale.toLanguageTag().equals(targetLocale.toLanguageTag(), ignoreCase = true)
            }
        }

        if (chosenVoice != null) {
            engine.voice = chosenVoice
        } else {
            val langResult = engine.setLanguage(targetLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.ENGLISH)
            }
        }
    }

    companion object {
        private const val TAG = "TextToSpeechManager"
    }
}
