# JARVIS for Android

Native Android assistant project for the Google Pixel 9a, targeting Android 17.

## AI and voice providers

- **Groq** is the primary general conversation engine, using the OpenAI-compatible Chat Completions endpoint and the `openai/gpt-oss-20b` model.
- **Fish Audio** provides natural speech output through `POST /v1/tts`, using `s2.1-pro-free` for the initial test integration.
- **Android SpeechRecognizer** handles voice input. Fish Audio is currently output-only.
- Existing Gemini credentials remain available as a fallback for older installs.

## Current implementation

- Native Kotlin + Jetpack Compose interface with a layered animated energy orb, rotating orbital tracks, ambient glow, chat bubbles, and responsive thinking state.
- Groq general conversation with recent-turn context.
- Fish Audio MP3 synthesis and playback, with Android TextToSpeech fallback if Fish Audio is not configured or a request fails.
- In-app **Test Groq** and **Test voice** controls.
- Groq and Fish Audio API keys encrypted at rest using AES-GCM with an Android Keystore key.
- Optional Fish Audio voice model ID (`reference_id`) saved locally; leave it blank to use the provider's default voice.
- Android assistant-role onboarding and VoiceInteractionService session.
- Opt-in “Hey JARVIS” phrase listener using Android's configured SpeechRecognizer, started explicitly from the app and shown as an ongoing microphone notification.
- Opt-in double-clap activation as a separate foreground microphone service.
- Accessibility bridge for visible UI taps, text entry into non-password fields, scrolling, swiping, global navigation, and explicit on-demand reading of visible screen text.
- Generic launcher-app discovery so voice commands can open installed apps.
- Consequential visible controls with labels such as Send, Delete, Buy, Pay, Transfer, Submit, Post and Publish require a spoken confirmation.
- GitHub Actions builds and uploads a debug APK artifact.

## Setup and first test

1. Install the debug APK from the latest successful Android CI run.
2. Open JARVIS → **AI Settings**.
3. Paste your Groq API key and tap **Save Groq**.
4. Tap **Test Groq**. A successful result updates the status to **GROQ TEST PASSED**.
5. Paste your Fish Audio API key and tap **Save voice**.
6. Optionally paste a Fish Audio voice model ID. Leave it blank to use the default voice.
7. Tap **Test voice**. JARVIS should speak a short test phrase.
8. Send a message to JARVIS. Groq generates the answer; Fish Audio speaks it when configured.

API keys are entered only in the app and are never required in chat or GitHub. Check provider terms, account permissions, usage limits and pricing before testing. The free Fish Audio model is selected for initial evaluation; other models may incur charges.

## Wake phrase and microphone behavior

The wake phrase listener is an opt-in foreground service. It uses Android's configured speech recognition provider to listen for “Hey JARVIS”; depending on the provider and device, recognition may use network processing and may not be fully offline. Android's microphone indicator and persistent notification remain visible. Battery use and phrase-detection reliability depend on the device's speech service. This is not a private DSP hotword model and is not guaranteed to work while Android restricts microphone use.

The double-clap listener is an alternative opt-in foreground microphone service. Only one activation listener should be used at a time.

## Phone-control boundaries

Accessibility can interact with visible controls in apps that expose accessibility nodes. It cannot legitimately bypass secure screens, permission dialogs, app sandbox boundaries, or Android system restrictions. Some apps expose incomplete accessibility trees. Hardware and privacy settings may require opening Android Settings instead of changing them directly.

JARVIS does not silently capture the screen. Screen text is read only after an explicit “read screen” command and password fields are excluded. Message sending, deletion, purchases, payments, account changes, and similar consequential actions require confirmation when routed through the voice tap command. This is not unrestricted control of every app or system surface.

## Privacy and reliability

- Provider requests are sent directly from the device to Groq or Fish Audio over HTTPS.
- API keys are encrypted locally with Android Keystore and stored in app-private preferences.
- Fish Audio MP3 output is kept in a temporary app-cache file and deleted after playback completes.
- Chat history currently remains in app memory; it is not a persistent, synchronized chat database.
- Network access, provider outages, account limits and device audio routing can affect results.
- No provider credentials are bundled in the APK.

## Build

Open the project in Android Studio and run the app configuration on a Pixel device or emulator.

GitHub Actions installs Android SDK 37, runs the app assembleDebug task, and uploads app-debug.apk as **jarvis-android-debug** under the workflow's Artifacts section.
