package com.itachi.assistant.features.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.itachi.assistant.core.audio.MicArbiter
import com.itachi.assistant.core.audio.MicOwner
import com.itachi.assistant.core.common.AssistantLanguage
import com.itachi.assistant.core.permissions.PermissionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class SpeechCallbacks(
    val onReadyForSpeech: () -> Unit = {},
    val onBeginningOfSpeech: () -> Unit = {},
    val onRmsChanged: (Float) -> Unit = {},
    val onPartialResult: (String) -> Unit = {},
    val onFinalResult: (String) -> Unit = {},
    val onTimeoutOrNoMatch: () -> Unit = {},
    val onError: (message: String, recoverable: Boolean) -> Unit = { _, _ -> }
)

/**
 * Lifecycle-safe wrapper around Android SpeechRecognizer supporting Hindi, English,
 * and Hinglish-friendly recognition with partial results, noise recovery, and
 * strict Main-thread enforcement.
 */
@Singleton
class SpeechRecognitionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val micArbiter: MicArbiter,
    private val permissionManager: PermissionManager
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isListening = AtomicBoolean(false)

    private var speechRecognizer: SpeechRecognizer? = null
    private var activeCallbacks: SpeechCallbacks? = null
    private var retryCount = 0

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: AssistantLanguage,
        preferOffline: Boolean,
        inactivityTimeoutSeconds: Int,
        callbacks: SpeechCallbacks
    ) {
        if (!permissionManager.hasRecordAudio()) {
            callbacks.onError("Microphone permission is required to listen.", false)
            return
        }
        if (!isAvailable()) {
            callbacks.onError("No speech recognition service is installed on this device.", false)
            return
        }
        if (!micArbiter.tryAcquire(MicOwner.SPEECH_RECOGNITION)) {
            callbacks.onError("Microphone is currently paused by privacy controls.", false)
            return
        }

        mainHandler.post {
            activeCallbacks = callbacks
            retryCount = 0
            startInternal(language, preferOffline, inactivityTimeoutSeconds)
        }
    }

    fun stopListening() {
        mainHandler.post {
            isListening.set(false)
            runCatching { speechRecognizer?.stopListening() }
                .onFailure { Log.w(TAG, "stopListening error", it) }
            activeCallbacks = null
            micArbiter.release(MicOwner.SPEECH_RECOGNITION)
        }
    }

    fun cancelAndDestroy() {
        mainHandler.post {
            isListening.set(false)
            activeCallbacks = null
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            micArbiter.release(MicOwner.SPEECH_RECOGNITION)
        }
    }

    private fun startInternal(
        language: AssistantLanguage,
        preferOffline: Boolean,
        inactivityTimeoutSeconds: Int
    ) {
        val recognizer = ensureRecognizer() ?: run {
            activeCallbacks?.onError("Could not initialize Android SpeechRecognizer.", false)
            micArbiter.release(MicOwner.SPEECH_RECOGNITION)
            return
        }

        val localeTag = when (language) {
            AssistantLanguage.HINDI -> "hi-IN"
            AssistantLanguage.ENGLISH -> "en-IN"
            AssistantLanguage.HINGLISH -> "en-IN"
            AssistantLanguage.AUTO -> "en-IN"
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                2200L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                1600L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                (inactivityTimeoutSeconds.coerceIn(5, 30) * 500L)
            )

            // API 34+ automatic bilingual language detection for Hindi / English / Hinglish.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                (language == AssistantLanguage.AUTO || language == AssistantLanguage.HINGLISH)
            ) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    arrayListOf("en-IN", "hi-IN")
                )
            }
        }

        try {
            isListening.set(true)
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isListening.set(false)
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            activeCallbacks?.onError("Speech recognition failed to start: ${e.message}", true)
            micArbiter.release(MicOwner.SPEECH_RECOGNITION)
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        speechRecognizer?.let { return it }
        return try {
            SpeechRecognizer.createSpeechRecognizer(context).also { created ->
                created.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        activeCallbacks?.onReadyForSpeech()
                    }

                    override fun onBeginningOfSpeech() {
                        activeCallbacks?.onBeginningOfSpeech()
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Typical Android rmsdB ranges roughly from -2 dB to +10 dB.
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        activeCallbacks?.onRmsChanged(normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        activeCallbacks?.onRmsChanged(0f)
                    }

                    override fun onError(error: Int) {
                        isListening.set(false)
                        activeCallbacks?.onRmsChanged(0f)
                        val cb = activeCallbacks ?: run {
                            micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                            return
                        }

                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                                micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                                cb.onTimeoutOrNoMatch()
                            }
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                                if (retryCount < MAX_BUSY_RETRIES) {
                                    retryCount++
                                    runCatching { speechRecognizer?.cancel() }
                                    micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                                    cb.onError("Recognizer busy, retrying…", true)
                                } else {
                                    cancelAndDestroy()
                                    cb.onError("Speech recognizer is busy. Tap mic to retry.", false)
                                }
                            }
                            SpeechRecognizer.ERROR_AUDIO -> {
                                micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                                cb.onError("Audio recording error. Check if another app is using the mic.", true)
                            }
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                                cb.onError("Microphone permission denied.", false)
                            }
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                                micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                                cb.onError("Network unavailable for cloud speech. Enable offline language pack or retry.", true)
                            }
                            SpeechRecognizer.ERROR_CLIENT -> {
                                micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                                cb.onTimeoutOrNoMatch()
                            }
                            else -> {
                                micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                                cb.onError(mapErrorMessage(error), true)
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        isListening.set(false)
                        activeCallbacks?.onRmsChanged(0f)
                        micArbiter.release(MicOwner.SPEECH_RECOGNITION)
                        val best = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (best.isNotEmpty()) {
                            activeCallbacks?.onFinalResult(best)
                        } else {
                            activeCallbacks?.onTimeoutOrNoMatch()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            activeCallbacks?.onPartialResult(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                speechRecognizer = created
            }
        } catch (e: Exception) {
            Log.e(TAG, "createSpeechRecognizer failed", e)
            null
        }
    }

    private fun mapErrorMessage(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Selected language is not supported by this speech engine."
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Language pack is not downloaded. Check Google Speech settings."
        else -> "Speech recognition error (code $errorCode)."
    }

    companion object {
        private const val TAG = "SpeechRecManager"
        private const val MAX_BUSY_RETRIES = 2
    }
}
