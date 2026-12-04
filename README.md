# JARVIS for Android

Native Android assistant project for the Google Pixel 9a, targeting Android 17.

## Current implementation

- Native Kotlin + Jetpack Compose interface with a layered animated energy orb, rotating orbital tracks, ambient glow, chat bubbles, and responsive thinking state.
- Gemini general conversation through the Gemini generateContent API.
- Provider API key entry in the app, encrypted at rest using an AES-GCM key held by Android Keystore.
- Conversation context is included in requests (most recent 24 turns); current chat transcript is held in app memory.
- Android assistant-role onboarding and VoiceInteractionService session.
- Opt-in “Hey JARVIS” phrase listener using Android's configured SpeechRecognizer, started explicitly from the app and shown as an ongoing microphone notification.
- Opt-in double-clap activation as a separate foreground microphone service.
- Accessibility bridge for visible UI taps, text entry into non-password fields, scrolling, swiping, global navigation, and explicit on-demand reading of visible screen text.
- Generic launcher-app discovery so voice commands can open installed apps.
- Consequential visible controls with labels such as Send, Delete, Buy, Pay, Transfer, Submit, Post and Publish require a spoken confirmation.
- GitHub Actions builds and uploads a debug APK artifact.

## Setup

1. Install the debug APK from the latest successful Android CI run.
2. Open JARVIS and choose AI Settings.
3. Add a Gemini API key from your Google AI Studio project. The key is encrypted locally with Android Keystore; it is not committed to this repository.
4. Choose Default assistant and select JARVIS in Android's system prompt.
5. For phone UI control, enable JARVIS phone controls in Android Accessibility settings.
6. For “Hey JARVIS”, tap the activation control and grant microphone and notification permissions. The ongoing notification includes a Stop listening action.

## Wake phrase and microphone behavior

The wake phrase listener is an opt-in foreground service. It uses Android's configured speech recognition provider to listen for “Hey JARVIS”; depending on the provider and device, recognition may use network processing and may not be fully offline. Android's microphone indicator and persistent notification remain visible. Battery use and phrase-detection reliability depend on the device's speech service. This is not a private DSP hotword model and is not guaranteed to work while Android restricts microphone use.

The double-clap listener is an alternative opt-in foreground microphone service. Only one activation listener should be used at a time.

## Phone-control boundaries

Accessibility can interact with visible controls in apps that expose accessibility nodes. It cannot legitimately bypass secure screens, permission dialogs, app sandbox boundaries, or Android system restrictions. Some apps expose incomplete accessibility trees. Hardware and privacy settings may require opening Android Settings instead of changing them directly.

JARVIS does not silently capture the screen. Screen text is read only after an explicit “read screen” command and password fields are excluded. Message sending, deletion, purchases, payments, account changes, and similar consequential actions require confirmation when routed through the voice tap command. This is not unrestricted control of every app or system surface.

## AI and privacy

- Requests are sent directly from the device to Google's Gemini API using the key entered by the user.
- API usage, rate limits, and possible charges are governed by the user's Google AI account.
- Do not share API keys in chat or commit them to Git.
- The current app keeps conversation history in memory only; it is not yet a persistent, synchronized chat database.
- No AI provider credentials are bundled in the APK.

## Build

Open the project in Android Studio and run the app configuration on a Pixel device or emulator.

GitHub Actions installs Android SDK 37, runs the app assembleDebug task, and uploads app-debug.apk as jarvis-android-debug under the workflow's Artifacts section.
