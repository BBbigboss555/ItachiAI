# ITACHI AI — Phase 1 + Phase 2 (Android Voice Assistant Foundation)

Dark anime-inspired Android voice assistant built with **Kotlin**, **Jetpack Compose**, **MVVM + Clean Architecture**, **Hilt**, **Room**, **DataStore**, **Coroutines/Flow**, **Android SpeechRecognizer**, **Picovoice Porcupine** (with transparent on-device VAD fallback), **Android TextToSpeech**, and **Android 10–15 compliant Foreground Service** background operation.

> **Current Scope**: Phase 1 (Voice & Wake Word) and Phase 2 (Background Operation) **only**. Phase 3–7 are intentionally excluded; clean extension ports (`AssistantResponseEngine`, pre-wired Retrofit/OkHttp in `AppModule`) are ready for future integration.

---

## 1. Key Android & Engine Realities (No Fake Claims)

1. **Custom `"Hey Itachi"` `.ppn` Asset & Key**:
   - No API keys are hardcoded. Copy `local.properties.example` to `local.properties` and add `PICOVOICE_ACCESS_KEY=<your_key>`.
   - Train a custom `"Hey Itachi"` keyword file in Picovoice Console and place it at `app/src/main/assets/hey_itachi.ppn`.
   - Without `hey_itachi.ppn`, Porcupine uses its built-in `JARVIS` keyword when a key is set.
   - Without any Picovoice key, `WakeWordManager` transparently uses a **local on-device AudioRecord RMS/VAD trigger** (zero cloud streaming) and displays that exact engine mode in the UI.
2. **Android 12–15 `BOOT_COMPLETED` Restriction**:
   - Starting a `microphone` foreground service directly from `BOOT_COMPLETED` is restricted on Android 12+ (`ForegroundServiceStartNotAllowedException`).
   - `BootReceiver` restores preferences and posts a compliant **"Tap to resume listening"** notification instead of violating OS restrictions.
3. **Single Microphone Owner**:
   - `MicArbiter` guarantees `WakeWordManager` and `SpeechRecognitionManager` never access the microphone simultaneously, and enforces the Privacy Lock switch immediately.
4. **Build Environment Note**:
   - Created in an offline VM where `dl.google.com` and `repo.maven.apache.org` cannot be reached. Run Gradle sync/build on a machine with internet access or in Android Studio.

---

## 2. Project Structure

```text
ItachiAI/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── local.properties.example
├── DEVELOPMENT_STATE.md
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── res/
        │   │   ├── drawable/ (ic_launcher_itachi.xml, ic_stat_itachi.xml)
        │   │   ├── values/ (strings.xml, themes.xml)
        │   │   └── xml/ (backup_rules.xml, data_extraction_rules.xml)
        │   └── java/com/itachi/assistant/
        │       ├── ItachiApplication.kt
        │       ├── MainActivity.kt
        │       ├── core/
        │       │   ├── audio/MicArbiter.kt
        │       │   ├── common/ (AssistantModels.kt, AssistantStateHolder.kt, LanguageDetector.kt, AssistantResponseEngine.kt)
        │       │   └── permissions/PermissionManager.kt
        │       ├── data/
        │       │   ├── database/ (ConversationEntity.kt, ConversationDao.kt, ItachiDatabase.kt)
        │       │   ├── preferences/ItachiPreferences.kt
        │       │   └── repository/ConversationRepository.kt
        │       ├── di/AppModule.kt
        │       ├── navigation/AppNavigation.kt
        │       ├── features/
        │       │   ├── voice/ (WakeWordManager.kt, SpeechRecognitionManager.kt, TextToSpeechManager.kt, ConversationManager.kt, ItachiViewModel.kt, VoiceScreen.kt)
        │       │   ├── background/ (ItachiForegroundService.kt, ItachiNotificationManager.kt, BootReceiver.kt, NotificationActionReceiver.kt, ItachiBatteryManager.kt, OverlayManager.kt)
        │       │   └── settings/ (SettingsScreen.kt, PermissionScreen.kt)
        │       └── ui/
        │           ├── theme/ItachiTheme.kt
        │           └── animations/SharinganAnimations.kt
        └── test/java/com/itachi/assistant/
            ├── LanguageDetectorTest.kt
            └── MicArbiterTest.kt
```

---

## 3. Build Instructions

### Option A — Android Studio (Recommended)
1. Open `/home/antigravity/ItachiAI` in **Android Studio Ladybug (2024.2+)**.
2. Copy `local.properties.example` → `local.properties` and verify `sdk.dir`.
3. (Optional) Add `PICOVOICE_ACCESS_KEY=...` and place `hey_itachi.ppn` in `app/src/main/assets/`.
4. Click **Sync Project with Gradle Files**.
5. Run unit tests: `./gradlew :app:testDebugUnitTest` (or right-click `app/src/test`).
6. Connect an Android 10+ (API 29–35) device and click **Run**.

### Option B — Command Line (with internet for first dependency download)
```bash
cd ItachiAI
cp local.properties.example local.properties
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 4. Real-Device Testing Checklist

### Phase 1 — Voice & Wake Word
- [ ] Tap mic without permission → prompts `RECORD_AUDIO` once; denial redirects cleanly to Permission Manager.
- [ ] Grant mic → test English (`"What time is it?"`), Hindi (`"आज बैटरी कितनी है?"`), and Hinglish (`"Time kya hua hai?"`).
- [ ] Verify partial transcripts stream in crimson box while speaking.
- [ ] Verify TTS speaks response in matching language; test **Jarvis-Inspired Voice Profile**, pitch, and speed sliders in Settings.
- [ ] Tap mic / Sharingan orb while ITACHI is speaking → verifies immediate TTS barge-in interruption.
- [ ] Leave silent after ITACHI finishes → verifies inactivity timeout returns cleanly to wake mode.
- [ ] Turn on **Microphone Privacy Lock** → verifies immediate pause and zero mic access.
- [ ] Disable Wi-Fi/data → verify local wake-word monitoring works offline.

### Phase 2 — Background Operation
- [ ] Tap **Start BG** → persistent notification appears with **Start / Pause / Stop** actions.
- [ ] Press Home and lock screen → verify foreground service stays alive with notification status reflecting real state.
- [ ] Tap **Pause** and **Resume** from the notification shade → verify UI & orb update immediately.
- [ ] Tap **Bubble** → grant `SYSTEM_ALERT_WINDOW` → verify Sharingan overlay drags, snaps to screen edge, opens voice on tap, and hides on `×`.
- [ ] Reboot device with **Resume Prompt After Reboot** ON → verify tap-to-resume notification appears on Android 12–15.
- [ ] Open Settings → check live battery telemetry and optional battery optimization exemption dialog.

---

## 5. Troubleshooting Guide

| Issue | Likely Cause | Fix |
|---|---|---|
| `Speech recognition service unavailable` | Google Speech Services missing/disabled | Install/enable **Speech Services by Google** from Play Store and download `English (India)` & `Hindi` offline packs. |
| Hindi TTS sounds robotic or silent | Hindi voice data not installed | Open Android Settings → Text-to-speech output → install Hindi voice data. |
| `Background microphone start blocked` | Android 14+ requires foreground start for `microphone` FGS | Open ITACHI AI and tap **Start BG** while app is visible. |
| Porcupine falls back to Local VAD | Missing/invalid `PICOVOICE_ACCESS_KEY` or `hey_itachi.ppn` | Check `local.properties` (no quotes/spaces) and place `hey_itachi.ppn` inside `app/src/main/assets/`. |
| OEM kills service with screen off | Aggressive Xiaomi/Oppo/Vivo/OnePlus battery killer | Use Settings → optional Battery Exemption and enable Auto-start in OEM device settings. |
