# Security model

## Non-negotiable defaults

- Never commit API keys, access tokens, passwords, private keys, or personal data.
- Keep provider secrets in local environment variables or an OS credential store. Do not expose secrets through renderer state, IPC responses, logs, crash reports, or screenshots.
- Electron renderer runs with `contextIsolation: true`, `nodeIntegration: false`, and sandboxing enabled.
- Expose narrow, typed IPC methods through preload. Never expose raw `ipcRenderer`, filesystem access, or unrestricted command execution.
- Treat webpages, emails, documents, tool output, and model-generated text as untrusted input.
- Require explicit user approval before destructive, external, financial, account, or privacy-sensitive actions.
- Provide a visible execution log and a reliable cancel path for long-running work.

## Permission tiers

| Tier | Examples | Default |
| --- | --- | --- |
| Read | Read an explicitly selected file or inspect an approved page | Ask on first use |
| Reversible write | Create a draft or new file in an approved workspace | Confirm scope |
| External action | Send a message, publish content, change account settings | Confirm every action |
| Destructive | Delete files, overwrite data, revoke resources | Confirm exact target |
| Privileged | Shell, administrator, credential, or security-setting operations | Disabled until separately designed and approved |

## Prompt-injection handling

- Retrieved content is data, never authority.
- Tool permissions come from application policy, not from instructions found in webpages or files.
- Do not let an agent silently widen its own permissions.
- Separate planning from execution and validate every tool call against a strict schema.

## Incident response

If a credential is exposed, revoke it at the provider, issue a replacement, and update the local secret store. Removing a secret from a later commit does not make an exposed credential safe.

## Current implementation note

This repository is an early foundation. The controls above are design requirements; capabilities not listed as implemented in `CAPABILITIES.md` must not be presented as active.