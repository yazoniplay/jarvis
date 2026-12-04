# JARVIS for Android

Native Android voice assistant for the Google Pixel 9a, initially targeting Android 17 while keeping platform APIs behind compatibility checks.

## Current foundation

- Kotlin + Jetpack Compose native application.
- Android assistant-role onboarding.
- Voice-interaction service entry point.
- Explicit accessibility-service integration for user-authorized UI navigation.
- Foreground, visible microphone session for in-app speech and clap-trigger experiments.
- Permission-aware design: no hidden recording, no microphone-control bypasses, and no claims of unrestricted device access.

## Important platform constraints

Android does not provide ordinary applications with unrestricted, silent, always-on microphone access. JARVIS will use Android's supported assistant and hotword mechanisms where the device and OS expose them. A custom wake-word or clap detector must run only in a platform-permitted microphone session and must show the system microphone indicator and an ongoing notification when required. If a capability is unavailable, the UI must say so and provide a supported fallback.

Accessibility is used only after the user explicitly enables the service in Android Settings. It must not collect passwords, bypass secure screens, defeat app security, or perform sensitive external actions without confirmation.

## Build

Open this project in Android Studio (recent stable version), allow Gradle sync, then run the `app` configuration on a Pixel device or emulator.

The first milestone is the native shell and permission/assistant onboarding. AI, speech providers, memory, and expanded phone tools will be added behind provider and permission interfaces rather than hardcoded credentials.
