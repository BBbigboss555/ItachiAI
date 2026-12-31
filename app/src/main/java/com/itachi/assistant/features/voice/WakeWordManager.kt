package com.itachi.assistant.features.voice

import ai.picovoice.porcupine.Porcupine
import ai.picovoice.porcupine.PorcupineException
import ai.picovoice.porcupine.PorcupineManager
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.itachi.assistant.BuildConfig
import com.itachi.assistant.core.audio.MicArbiter
import com.itachi.assistant.core.audio.MicOwner
import com.itachi.assistant.core.common.PowerMode
import com.itachi.assistant.core.common.WakeWordEngineType
import com.itachi.assistant.core.permissions.PermissionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/**
 * Offline wake-word manager supporting:
 * 1. Picovoice Porcupine with custom assets/hey_itachi.ppn (when AccessKey + asset present).
 * 2. Picovoice Porcupine built-in JARVIS keyword (when AccessKey present, custom .ppn absent).
 * 3. Local on-device PCM AudioRecord energy/VAD trigger (when no AccessKey is configured).
 *
 * Audio is ALWAYS processed locally on-device — zero continuous cloud streaming.
 */
@Singleton
class WakeWordManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val micArbiter: MicArbiter,
    private val permissionManager: PermissionManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isRunning = AtomicBoolean(false)

    @Volatile
    private var porcupineManager: PorcupineManager? = null
    private var vadJob: Job? = null

    @Volatile
    private var lastTriggerTimestampMs: Long = 0L

    var activeEngineType: WakeWordEngineType = WakeWordEngineType.LOCAL_VAD_ENERGY
        private set

    /**
     * Starts local wake-word listening if RECORD_AUDIO is granted and MicArbiter allows it.
     */
    fun startListening(
        sensitivity: Float,
        powerMode: PowerMode,
        onEngineResolved: (WakeWordEngineType) -> Unit,
        onWakeWordDetected: () -> Unit,
        onAudioLevel: (Float) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        if (isRunning.get()) return true
        if (!permissionManager.hasRecordAudio()) {
            onError("Microphone permission is required for wake-word detection.")
            return false
        }
        if (!micArbiter.tryAcquire(MicOwner.WAKE_WORD)) {
            return false
        }

        isRunning.set(true)
        val accessKey = BuildConfig.PICOVOICE_ACCESS_KEY.trim()
        val customKeywordFile = extractAssetIfExists(CUSTOM_KEYWORD_ASSET)

        if (accessKey.isNotBlank()) {
            val startedPorcupine = tryStartPorcupine(
                accessKey = accessKey,
                customPpnPath = customKeywordFile?.absolutePath,
                sensitivity = sensitivity.coerceIn(0.1f, 1.0f),
                onWakeWordDetected = onWakeWordDetected,
                onError = onError
            )
            if (startedPorcupine) {
                activeEngineType = if (customKeywordFile != null) {
                    WakeWordEngineType.PORCUPINE_CUSTOM_PPN
                } else {
                    WakeWordEngineType.PORCUPINE_BUILTIN
                }
                onEngineResolved(activeEngineType)
                return true
            }
        }

        // Honest local fallback: on-device RMS voice-activity trigger (no cloud audio).
        activeEngineType = WakeWordEngineType.LOCAL_VAD_ENERGY
        onEngineResolved(activeEngineType)
        startLocalVadLoop(
            sensitivity = sensitivity,
            powerMode = powerMode,
            onWakeWordDetected = onWakeWordDetected,
            onAudioLevel = onAudioLevel,
            onError = onError
        )
        return true
    }

    fun stopListening() {
        if (!isRunning.getAndSet(false)) {
            micArbiter.release(MicOwner.WAKE_WORD)
            return
        }

        vadJob?.cancel()
        vadJob = null

        val manager = porcupineManager
        porcupineManager = null
        if (manager != null) {
            runCatching { manager.stop() }
                .onFailure { Log.w(TAG, "Porcupine stop error", it) }
            runCatching { manager.delete() }
                .onFailure { Log.w(TAG, "Porcupine delete error", it) }
        }

        micArbiter.release(MicOwner.WAKE_WORD)
    }

    fun isActive(): Boolean = isRunning.get()

    private fun tryStartPorcupine(
        accessKey: String,
        customPpnPath: String?,
        sensitivity: Float,
        onWakeWordDetected: () -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        return try {
            val builder = PorcupineManager.Builder()
                .setAccessKey(accessKey)
                .setSensitivity(sensitivity)
                .setErrorCallback { error ->
                    Log.e(TAG, "Porcupine runtime error: ${error.message}")
                    onError("Wake-word engine error: ${error.message ?: "unknown"}")
                }

            if (customPpnPath != null) {
                builder.setKeywordPaths(arrayOf(customPpnPath))
            } else {
                builder.setKeywords(arrayOf(Porcupine.BuiltInKeyword.JARVIS))
            }

            val manager = builder.build(context) {
                handleWakeWordTrigger(onWakeWordDetected)
            }
            manager.start()
            porcupineManager = manager
            true
        } catch (e: PorcupineException) {
            Log.w(TAG, "Porcupine init failed, falling back to local VAD: ${e.message}")
            onError("Porcupine unavailable (${e.message}). Using local on-device VAD fallback.")
            false
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected wake-word init error: ${e.message}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocalVadLoop(
        sensitivity: Float,
        powerMode: PowerMode,
        onWakeWordDetected: () -> Unit,
        onAudioLevel: (Float) -> Unit,
        onError: (String) -> Unit
    ) {
        vadJob?.cancel()
        vadJob = scope.launch {
            val sampleRate = 16000
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT
            val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            if (minBufferSize <= 0) {
                onError("AudioRecord is not supported on this device.")
                stopListening()
                return@launch
            }

            val bufferSize = maxOf(minBufferSize, sampleRate / 5 * 2)
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    bufferSize
                )
            } catch (e: SecurityException) {
                onError("Microphone permission denied.")
                stopListening()
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                onError("Could not initialize microphone for local wake monitoring.")
                stopListening()
                return@launch
            }

            val pcmBuffer = ShortArray(minBufferSize / 2)
            // Higher sensitivity lowers the normalized RMS threshold required to trigger.
            val rmsThreshold = (0.28f - (sensitivity.coerceIn(0.1f, 1.0f) * 0.18f)).coerceIn(0.08f, 0.28f)
            val requiredConsecutiveHits = when (powerMode) {
                PowerMode.LOW_POWER_WAKE -> 4
                PowerMode.BALANCED -> 3
                PowerMode.PERFORMANCE -> 2
            }
            val sleepMs = when (powerMode) {
                PowerMode.LOW_POWER_WAKE -> 140L
                PowerMode.BALANCED -> 60L
                PowerMode.PERFORMANCE -> 20L
            }

            var consecutiveHits = 0
            try {
                recorder.startRecording()
                while (isActive && isRunning.get()) {
                    val read = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until read) {
                            val normalized = pcmBuffer[i] / 32768.0
                            sumSquares += normalized * normalized
                        }
                        val rms = sqrt(sumSquares / read).toFloat()
                        onAudioLevel((rms * 3.5f).coerceIn(0f, 1f))

                        if (rms >= rmsThreshold) {
                            consecutiveHits++
                            if (consecutiveHits >= requiredConsecutiveHits) {
                                consecutiveHits = 0
                                if (handleWakeWordTrigger(onWakeWordDetected)) {
                                    // Triggered; exit VAD loop so SpeechRecognizer can take exclusive mic control.
                                    break
                                }
                            }
                        } else {
                            consecutiveHits = (consecutiveHits - 1).coerceAtLeast(0)
                        }
                    } else if (read < 0) {
                        delay(100L)
                    }

                    if (sleepMs > 0L) {
                        delay(sleepMs)
                    }
                }
            } catch (_: CancellationException) {
                // Normal cancellation when switching to SpeechRecognizer or pausing.
            } catch (e: Exception) {
                Log.w(TAG, "Local VAD loop error", e)
                if (isRunning.get()) {
                    onError("Wake monitor interrupted: ${e.message ?: "audio error"}")
                }
            } finally {
                onAudioLevel(0f)
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
            }
        }
    }

    private fun handleWakeWordTrigger(onWakeWordDetected: () -> Unit): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastTriggerTimestampMs < DEBOUNCE_WINDOW_MS) {
            return false
        }
        lastTriggerTimestampMs = now
        onWakeWordDetected()
        return true
    }

    private fun extractAssetIfExists(assetName: String): File? {
        return try {
            val assetsList = context.assets.list("") ?: return null
            if (assetName !in assetsList) return null
            val outFile = File(context.filesDir, assetName)
            if (!outFile.exists() || outFile.length() == 0L) {
                context.assets.open(assetName).use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
            }
            outFile
        } catch (e: Exception) {
            Log.w(TAG, "Could not extract custom keyword asset $assetName", e)
            null
        }
    }

    companion object {
        private const val TAG = "WakeWordManager"
        private const val CUSTOM_KEYWORD_ASSET = "hey_itachi.ppn"
        private const val DEBOUNCE_WINDOW_MS = 2500L
    }
}
