# DEVELOPMENT_STATE.md — ITACHI AI (Phase 1 + Phase 2)

## Current Status
- **Scope**: Phase 1 (Voice & Wake Word) + Phase 2 (Compliant Background Operation)
- **Project Location**: `/home/antigravity/ItachiAI`
- **Source Origin**: Created fresh — no existing Android project or `ITACHI-AI-v2.0-compressed.apk` was present in the workspace.
- **Build Status**: **NOT COMPILED IN THIS VM** — Maven repositories (`dl.google.com`, `repo.maven.apache.org`) are unreachable in the offline sandbox and no pre-populated Gradle cache exists. Static XML/manifest/reference validation completed (see verification results below).

## Completed Modules
### Core & Data
- `core/common/AssistantModels.kt` — Unified state enum (`IDLE`, `LISTENING`, `PROCESSING`, `SPEAKING`, `PAUSED`, `BACKGROUND_ACTIVE`, `ERROR`), language enum (`AUTO`, `ENGLISH`, `HINDI`, `HINGLISH`), `PowerMode`, `WakeWordEngineType`
- `core/common/AssistantStateHolder.kt` — Single source of truth `StateFlow<AssistantRuntimeSnapshot>` shared by UI, ForegroundService, Notification, and Floating Overlay
- `core/common/LanguageDetector.kt` — Offline English / Hindi (Devanagari) / Hinglish detector
- `core/common/AssistantResponseEngine.kt` — Extensible Phase 3 port + honest local Phase 1 multilingual engine (time, date, battery, greetings, explicit Phase 3/4 boundaries)
- `core/audio/MicArbiter.kt` — Strict single-microphone-owner coordinator + privacy kill-switch
- `core/permissions/PermissionManager.kt` — Unified manager for all 8 permissions (runtime, overlay, install-time, future-only)
- `data/preferences/ItachiPreferences.kt` — DataStore reactive preferences
- `data/database/` (`ConversationEntity`, `ConversationDao`, `ItachiDatabase`) + `data/repository/ConversationRepository.kt` — Local Room conversation history
- `di/AppModule.kt` — Hilt bindings (Room, `ApplicationScope`, `Phase1LocalResponseEngine`, pre-wired Retrofit/OkHttp skeleton for Phase 3)

### Phase 1 — Voice & Wake Word
- `features/voice/WakeWordManager.kt` — Offline Porcupine (`assets/hey_itachi.ppn` when supplied, built-in `JARVIS` fallback with key) + honest local on-device PCM AudioRecord VAD fallback when no key is set
- `features/voice/SpeechRecognitionManager.kt` — Main-thread-safe Android `SpeechRecognizer` with EN/HI/Hinglish locale handling, API 34+ auto language detection, partial results, RMS audio level, error mapping & retry
- `features/voice/TextToSpeechManager.kt` — Interruptible Android `TextToSpeech` with installed EN/HI voice picker & selectable Jarvis-inspired profile
- `features/voice/ConversationManager.kt` — Singleton continuous conversation state machine with barge-in and inactivity timeout

### Phase 2 — Background Operation
- `features/background/ItachiForegroundService.kt` — Android 10–15 compliant `foregroundServiceType="microphone"` service reusing singleton `ConversationManager`
- `features/background/ItachiNotificationManager.kt` — Persistent Start/Pause/Stop controls + reboot resume notification
- `features/background/BootReceiver.kt` — `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` compliant recovery
- `features/background/NotificationActionReceiver.kt` — Handles notification controls outside Activity
- `features/background/ItachiBatteryManager.kt` — Real battery telemetry + optional optimization exemption request flow
- `features/background/OverlayManager.kt` — Draggable Sharingan-inspired animated bubble synced to `AssistantState`

### UI & Navigation
- `ui/theme/ItachiTheme.kt` — Dark obsidian & crimson palette
- `ui/animations/SharinganAnimations.kt` — State-driven `SharinganOrb` & `VoiceWaveform`
- `features/voice/ItachiViewModel.kt`, `features/voice/VoiceScreen.kt`
- `features/settings/SettingsScreen.kt`, `features/settings/PermissionScreen.kt`
- `navigation/AppNavigation.kt`, `MainActivity.kt`, `ItachiApplication.kt`

### Unit Tests
- `app/src/test/java/com/itachi/assistant/LanguageDetectorTest.kt`
- `app/src/test/java/com/itachi/assistant/MicArbiterTest.kt`

## Known Limitations / Next Step
1. Build & run unit tests on a machine with Maven/internet access (`gradle :app:assembleDebug :app:testDebugUnitTest`).
2. Supply your own `PICOVOICE_ACCESS_KEY` in `local.properties` and custom trained `hey_itachi.ppn` in `app/src/main/assets/` for exact custom `"Hey Itachi"` keyword spotting.
3. On Android 12–15, `BOOT_COMPLETED` cannot auto-start a microphone foreground service from the background; `BootReceiver` posts a compliant tap-to-resume notification instead.
4. Phase 3 (AI Brain), Phase 4 (Phone Control), Phase 5 (Vision), Phase 6 (Smart Features), and Phase 7 (Security) are intentionally unimplemented.
