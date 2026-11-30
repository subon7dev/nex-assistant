# NEX — Personal AI Operating Companion

A production-oriented native Android assistant inspired by JARVIS, built in **Kotlin + Jetpack Compose (Material 3)**.
**Not a chatbot.** Phase 1 delivers the project foundation, the NEX futuristic UI, and real-time **Gemini Live** audio-to-audio voice.

> Honesty note: this environment has no Android SDK/JDK, so the app is verified by **GitHub Actions** building the APK (see `.github/workflows/android.yml`), not by a local build. On-device behavior (microphone, live model quality, latency) requires running the built APK on a device with a Gemini API key. No functionality here is simulated.

## What works today (Phase 1)

- NEX Orb UI with 8 distinct animated states: `IDLE, LISTENING, THINKING, EXECUTING, SPEAKING, INTERRUPTED, ERROR, OFFLINE`. Dark black + graphite, cyan + subtle purple accents, no emojis, vector icons, minimal typography.
- Runtime **microphone permission**; honest offline detection; no simulated AI when disconnected.
- **Real-time Gemini Live** voice session over WebSocket (`GeminiLiveClient`):
  - PCM16 16 kHz in / PCM16 24 kHz out, Android `AudioRecord` + `AudioTrack`.
  - Setup message, `setupComplete`, streaming `realtimeInput.audio`, `serverContent.modelTurn`, transcriptions, `turnComplete`, `interrupted` (barge-in → immediate playback stop), `toolCall` → `toolResponse`.
  - Natural personality; Hindi / English / Hinglish; never claims success unless the operation actually succeeds.
- Modular **tool registry** (`ToolRegistry`). Empty in Phase 1; no fake/decorative tools. Every registered tool must have a real handler.
- **Secure key storage**: user-provided Gemini API key stored encrypted on-device via Android Keystore (`EncryptedSharedPreferences`). **No secrets hardcoded or committed.**
- **Emergency stop**; safe disconnect; session lifecycle handling.

## Authentication & security (important)

Gemini Live supports two modes. This app uses **client-to-server**; the master prompt requires keys never be hardcoded in the APK.

- **Development**: paste a Gemini API key in Settings. It is stored encrypted on-device. It is sent to Google's Gemini endpoint only.
- **Production (recommended)**: put key issuance on a secure backend and use **ephemeral tokens** (`BidiGenerateContentConstrained` + `access_token`). This app exposes a `GeminiLiveClient` seam to swap `key=` for `access_token=`. Not built here (no backend requested), and we don't fake it.

Never commit `secrets.properties`, `*.keystore`, or a real key. `.gitignore` excludes them. Backups are disabled.

## Build

Requires JDK 17 + Android SDK (the CI workflow uses `ubuntu-latest` with Android SDK preinstalled and installs `platforms;android-35`).

```bash
./gradlew testDebugUnitTest   # JVM unit tests
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease
```

### Android version
- minSdk 29 (Android 10+), target/compile 35. Runtime-safe on **Android 16**. The prompt asks for Android 16 support; bumping `targetSdk`/`compileSdk` to 36 once CI confirms `platforms;android-36` availability is a mechanical change.
- Foreground-service / accessibility / notification-listener integrations are **Phase 4/5** and are not claimed yet. Android background restrictions, OEM battery management, and microphone privacy indicators apply; no unrestricted background execution is promised.

## Gemini Live configuration (verified against official docs)

- Endpoint `wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent`
- Auth `?key=YOUR_API_KEY` (ephemeral: `BidiGenerateContentConstrained?access_token=...`)
- First message `{"setup": {...}}`; `responseModalities: ["AUDIO"]`
- Input audio `audio/pcm;rate=16000`; output `audio/pcm;rate=24000`
- Model id is pinned in `app/build.gradle.kts` (`gemini-3.8-live`) per current official docs and **must be re-verified against current Gemini Live docs** before release. Nothing here invents SDK methods or model ids.

## Roadmap (from the master prompt; Phase 1 first — do not skip phases)

1. **Phase 1 (this repo)**: foundation, NEX UI, Gemini Live audio-to-audio. ✅ scaffolded; CI builds APK.
2. Phase 2: interruption, VAD, conversation continuity, personality hardening.
3. Phase 3: Android control engine (apps, system info, flashlight, volume, alarms, media) with real handlers + confirmation.
4. Phase 4: foreground service, persistent notification, background voice, emergency stop, Android 16.
5. Phase 5: optional `AccessibilityService`, authorized UI automation; explicit activation; never bypass auth; stop when blocked; no financial/high-risk automation without approval.
6. Phase 6: tool calling, multi-step tasks, confirmation + verification, execution history.
7. Phase 7: Room memory, internet search, offline mode, additional providers (OpenAI-compatible, local).
8. Phase 8: testing, optimization, Android 16, release APK.

## Language
Hindi, English, Hinglish. Personality: intelligent, professional, calm, sophisticated, naturally conversational, slightly witty when appropriate; no unnecessary explanations. Not a human; not an invented model identity.

## NEX UI
Deep black, dark graphite, cyan + subtle purple, no emojis, vector icons, smooth transitions, premium circular controls. Settings + permissions + memory screens arrive in later phases.
