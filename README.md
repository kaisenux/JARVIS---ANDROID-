# JARVIS for Android

A native Android workspace for coding and visual design, created by Kaisen.

## Current build: 0.2.0-dev

Implemented in the current source:
- Native Kotlin + Jetpack Compose app with Home, Assistant, Design, Code, Plugins and Settings tabs.
- Workspace opens directly without Firebase setup; Google/GitHub/Facebook authentication is deferred until its backend and provider configuration are ready.
- Locally persisted Code and Design project metadata.
- Multi-file local editor with create, open, edit, save and delete.
- Android Storage Access Framework folder selection. The Code Workspace recursively lists up to 500 items / 8 folder levels, opens nested files and saves nested edits only inside the folder the user explicitly selects.
- Safe relative-path validation for nested workspace operations, with traversal and absolute paths rejected.
- Interactive visual Design Studio with draggable text/card/button elements, editable labels, color choices, project-isolated persistence and JSON export.
- Plugin manifest import with size, identifier, required-field and permission-name validation. Imported manifests remain metadata only; no third-party code is executed.
- Agent policy checks for read, write, delete, command, network and publish operations.
- Restricted workspace tool executor for reading, writing and deleting named files inside the selected folder. Writes and deletions require explicit approval. No shell or arbitrary path execution is provided.
- Optional local learning notes. Users must enable the feature and manually add notes; disabling it clears the notes. This is not automatic chat ingestion or model retraining.
- Developer Studio can inspect selected source folders, edit a local proposal and export it without modifying the original source. Applying changes remains locked until trusted owner authentication and a reviewed update pipeline exist.
- Assistant includes Android speech-recognition input and text-to-speech playback; device recognition services may vary.
- GitHub Actions runs unit tests and assembles a debug APK.

## Not yet implemented

- Autonomous multi-step AI coding agent, model switching, streaming responses, tool calling, image input or multimodal model support. The current Assistant supports one user-configured OpenAI-compatible HTTPS chat endpoint.
- Terminal, test runner, Git operations or command sandbox.
- Full JARVIS self-editing agent, authenticated apply/commit flow, isolated build runner or rollback workflow. Developer Studio only exports proposals.
- Image/asset library, image generation or export to production-ready design formats. The current canvas exports its editable JSON format.
- Executable plugin runtime, MCP support, Claude/ChatGPT adapters or plugin sandbox.
- Automatic learning from conversations, skill generation/versioning or cloud sync. Assistant currently persists one local chat history with a clear control.
- Server-side developer authorization or audit service.
- Complete privacy policy, terms, dependency/license audit and jurisdiction-specific legal review.

## Build

GitHub Actions uses JDK 17 and Gradle 8.9:

```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`. Successful workflow runs upload the `JARVIS-debug-apk` artifact.

## Project structure

- `app`: Android UI and application entry point.
- `WorkspaceStorage.kt`: scoped access to a user-selected Android document tree.
- `WorkspaceToolExecutor.kt`: permission-gated named-file operations.
- `LearningStore.kt`: opt-in local learning notes.
- `AgentPolicy.kt`: pure permission and approval decisions.
- `SelfModificationPolicy.kt`: Developer Mode, owner-context and approval gate for future self-edit operations.
- `docs/ARCHITECTURE.md`: module boundaries and agent architecture.
- `docs/SECURITY.md`: security baseline and test plan.
- `docs/AUTHENTICATION.md`: deferred Firebase project and Google/GitHub/Facebook provider setup.
- `docs/PLUGIN_FORMAT.md`: early JARVIS plugin manifest format.

## Security principles

- Never commit API keys, tokens, signing keys or personal credentials.
- Use the Android folder picker; do not request broad storage access.
- Require explicit approval for file writes and deletions.
- Imported manifests are metadata only and do not grant permissions.
- Treat project files, model output and plugin data as untrusted.
- Do not claim features are complete until automated and device-level tests pass.

## Project identity

- App name: JARVIS
- Application ID: `com.kaisen.jarvis`
- Creator credit: Kaisen (project creator)
- App icon: intentionally deferred until its design is chosen.
