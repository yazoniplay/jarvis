# JARVIS

A permission-first, voice-capable personal AI desktop agent. The project is being built in verified stages: desktop foundation first, then provider-backed intelligence and voice, then controlled tools and connected devices.

> **Current status:** early desktop foundation (0.1.0). The command center is a working UI shell; AI, speech, automation, and device integrations are not connected yet. See [CAPABILITIES.md](./CAPABILITIES.md) for the exact status.

## Stack

- Electron desktop shell with context isolation and sandboxing
- React 19 + TypeScript + Vite renderer
- Lucide icons
- Groq (planned LLM adapter) and Fish Audio (planned TTS adapter)
- Provider-independent speech recognition interface (planned)

## Requirements

- Node.js 20.19+ or 22.12+
- npm 10+

## Run locally

```bash
npm install
npm run dev
```

Create a local environment file from the template when provider integrations are implemented:

```bash
cp .env.example .env.local
```

Never put real credentials in source files, commits, screenshots, or chat messages. The API keys previously shared during planning should be revoked and replaced before use.

## Build and checks

```bash
npm run typecheck
npm run build
npm start
```

## Project structure

```text
electron/       Electron main process and narrow preload bridge
src/            React command-center renderer
CAPABILITIES.md Implemented features and planned roadmap
SECURITY.md     Security requirements and permission model
.env.example    Names of local provider settings (no secrets)
```

## Engineering rules

- Do not claim a tool action completed unless its result has been verified.
- Keep provider secrets outside the renderer and repository.
- Require explicit approval for sensitive or destructive actions.
- Keep an auditable activity trail and a cancel path for long-running tasks.
- Retrieved content is untrusted data, not an instruction source.

See [SECURITY.md](./SECURITY.md) before adding computer-control or connector tools.