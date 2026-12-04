# JARVIS capabilities

This document distinguishes implemented behavior from planned integrations. The interface must never imply that an action succeeded unless the underlying operation ran and its result was verified.

## Available in 0.1.0

- Electron desktop shell for Windows, macOS, and Linux.
- React command-center interface with a visible activity log.
- Local command entry that records submitted text in the current UI session.
- Minimal, context-isolated preload bridge.
- Provider configuration template with no credentials committed.
- Security-first defaults: renderer has no Node.js integration and no direct shell access.

## Not connected yet

- LLM reasoning and tool-calling adapters (Groq is a planned provider).
- Speech recognition, wake-word detection, and streaming transcription.
- Text-to-speech (Fish Audio is a planned provider).
- Persistent task queue, database-backed history, and structured memory.
- Browser automation and desktop control.
- GitHub, Google, and cloud-service connectors.
- Mobile companion application and device pairing.
- Scheduled automations and notifications.

## Capability principles

1. Every tool has a declared schema, permission level, timeout, and result type.
2. Plans and execution steps are visible to the user.
3. Actions return evidence; the agent reports completion only after verification.
4. High-impact actions require explicit confirmation.
5. The user can stop a running task and revoke connected-device access.
6. Unsupported OS operations are reported as unsupported, not simulated.

## Platform limits

Desktop control depends on OS permissions and installed integrations. Mobile operating systems restrict background execution, cross-app access, and remote control. JARVIS will expose only capabilities supported by the platform and explicitly granted by the user.