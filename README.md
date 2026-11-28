# JARVIS for Android

A native Android workspace for coding and visual design, created by Kaisen.

## Current build: 0.2.0-dev

Implemented in the current source:
- Kotlin + Jetpack Compose Android shell with five tabs.
- Create and locally persist Code and Design project metadata.
- Local multi-file code editor with create, open, edit, save and delete operations (stored in app-private preferences; not a filesystem project tree).
- Design brief editor with persistent on-device storage.
- Plugin manifest import with size, identifier, required-field and permission-name validation; manifests can be inspected and removed. Imported manifests are metadata only and are not executable.
- Settings screen with current privacy and release limitations.
- GitHub Actions workflow that builds and uploads a debug APK.

Not yet implemented:
- AI model connection or autonomous coding agent.
- Filesystem-backed project browser, terminal, test runner or Git operations.
- Visual design canvas, image generation or asset export.
- Plugin execution/runtime, Claude or ChatGPT compatibility adapters.
- Cloud sync, persistent learning, secure owner login or privileged developer mode.
- Full privacy policy, terms and jurisdiction-specific legal review.

## Build

The GitHub Actions workflow uses JDK 17 and Gradle 8.9:

```bash
gradle --no-daemon assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`. The workflow uploads it as the `JARVIS-debug-apk` artifact when a build succeeds.

## Project structure

- `app`: Android UI and application entry point.
- `docs/ARCHITECTURE.md`: planned module boundaries and agent architecture.
- `docs/SECURITY.md`: security baseline and testing plan.
- `docs/PLUGIN_FORMAT.md`: draft JARVIS plugin manifest and compatibility rules.

## Security principles

- Never commit API keys, tokens, signing keys or personal credentials.
- Require explicit permission before plugins access files, network services or execute tools.
- Keep privileged developer controls behind real authentication and authorization.
- Treat imported plugin instructions and project files as untrusted input.
- Test changes before marking features complete.

## Project identity

- App name: JARVIS
- Application ID: `com.kaisen.jarvis`
- Creator credit: Kaisen (project creator)
- App icon: intentionally deferred until its design is chosen.
