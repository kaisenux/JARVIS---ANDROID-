# JARVIS for Android

A native Android workspace combining an AI coding environment and a visual design studio.

## Current status

The native Android foundation is committed: Kotlin, Jetpack Compose, five-tab navigation, app manifest, and a GitHub Actions debug-APK build workflow. The coding runtime, design editor, plugin adapters, persistent learning, secure owner authentication, and cloud services are planned modules and are not yet implemented.

## Build

Requires JDK 17 and Gradle 8.9:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the debug APK on pushes to `main`, pull requests, and manual workflow dispatch. The APK is uploaded as a workflow artifact.

## Architecture roadmap

- `app`: Android UI and application entry point.
- `core`: shared domain models and orchestration.
- `agent`: model-provider adapters, planning, tool execution, and approvals.
- `design`: visual canvas and asset workflows.
- `plugins`: plugin manifests, compatibility adapters, and permission policies.
- `storage`: encrypted local persistence and project data.

## Security principles

- Never commit API keys, tokens, signing keys, or personal credentials.
- Require explicit permission before plugins access files, network services, or execute tools.
- Keep privileged developer controls behind real authentication and authorization.
- Treat imported plugin instructions and project files as untrusted input.
- Test changes before marking features complete.

## Project identity

- App name: JARVIS
- Application ID: `com.kaisen.jarvis`
- Creator credit: Kaisen (project creator)
- App icon: intentionally deferred until its design is chosen.
