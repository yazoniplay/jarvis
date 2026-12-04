# JARVIS for Android

Native Android voice assistant for the Google Pixel 9a, initially targeting Android 17.

## Current implementation

- Kotlin + Jetpack Compose native app shell.
- Android assistant-role onboarding and VoiceInteractionService entry point.
- Explicit, user-enabled accessibility service with scoped visible-node click, text-entry, scroll, and swipe primitives.
- User-started double-clap detector running as a foreground microphone service with a persistent notification and stop action.
- Voice session with Android speech recognition and text-to-speech.
- Initial voice command router for opening Settings, YouTube, Gmail, Chrome, Maps, Camera, Messages, Calendar, and Spotify.
- GitHub Actions builds a debug APK and publishes it as a 14-day workflow artifact.

## Current limitations

This is an early functional foundation, not yet a full general-purpose AI assistant. General questions currently receive an explicit “AI provider not connected” response. No LLM credentials are bundled or committed. A provider adapter, secure credential storage, conversation history, and richer command planning are still required.

“Hey JARVIS” is not implemented as a custom always-on hotword. Android controls access to assistant hotword services; JARVIS will use only supported system APIs exposed to third-party assistants. Double-clap monitoring is an opt-in fallback that must be started by the user and remains visible through Android's microphone indicator and foreground notification.

## Permissions and privacy

- Microphone access is requested at runtime and used only after the user enables voice or clap activation.
- Accessibility is optional and must be enabled manually in Android Settings.
- Screen content is not logged globally. UI interaction methods operate on the active visible window when explicitly invoked.
- Sending messages, deleting content, purchases, account changes, and other consequential actions must require a clear user confirmation before execution.
- JARVIS does not bypass Android permission prompts, secure screens, or application security boundaries.

## Build

Open the project in a recent Android Studio version, allow Gradle sync, then run the app configuration on a Pixel device or emulator.

The CI workflow installs Android SDK 37, builds the debug APK, and uploads app-debug.apk as the jarvis-android-debug artifact. Download it from the latest successful run under Actions → Android CI → Artifacts.
