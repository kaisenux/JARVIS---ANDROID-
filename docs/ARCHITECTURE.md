# JARVIS Android Architecture

## Current application

- **Platform:** native Android, Kotlin, Jetpack Compose.
- **Package:** `com.kaisen.jarvis`.
- **Minimum Android:** API 26.
- **UI:** Home, Design, Code, Plugins and Settings.
- **Local persistence:** Android SharedPreferences for project metadata and the code scratchpad.
- **Build:** GitHub Actions assembles a debug APK.

## Planned modular boundaries

| Module | Responsibility | Status |
|---|---|---|
| app | Android entry point and navigation | Foundation |
| workspace | Project metadata, files and workspace lifecycle | Local metadata prototype |
| design | Canvas, assets, reusable components and export | Brief editor only |
| agent-core | Planning, tool routing, approvals and session state | Not implemented |
| providers | Model-provider adapters | Not implemented |
| runtime | Sandboxed commands, filesystem and test execution | Not implemented |
| plugins | Manifest parsing, compatibility and permission grants | UI placeholder |
| memory | User-approved memory and project knowledge | Not implemented |
| security | Owner authentication, secret storage and audit events | Not implemented |

## Engineering rules

1. Keep provider-specific code behind adapters.
2. Treat imported plugin manifests and model output as untrusted input.
3. Require explicit approval for file writes, network access, command execution and sensitive actions.
4. Keep secrets out of source control, logs, crash reports and exported project archives.
5. Do not run arbitrary plugin code inside the app process.
6. Add unit and integration tests for every security-sensitive boundary.
7. Mark a capability complete only after automated and device-level tests pass.

## Planned agent execution model

A future agent request should be represented as a structured plan. Each proposed operation includes its tool, target, requested permissions, expected effects and rollback strategy. The user reviews the plan before execution. Terminal execution must run in an isolated workspace with resource limits and no implicit access to unrelated device data.

## Current limitations

This repository currently contains a functional navigation shell, local project list, design-brief form and local code scratchpad. It does not yet contain an AI model connection, agent loop, terminal, project filesystem editor, Git client, design canvas, plugin runtime or cloud sync.
