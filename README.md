# JARVIS

A native Android workspace with a Windows desktop companion, created by Kaisen.

## Current build: 0.2.0-dev

Implemented in the current source:
- Native Kotlin + Jetpack Compose app with Home, Assistant, Design, Code, Plugins and Settings tabs.
- Workspace opens directly without Firebase setup; Google/GitHub/Facebook authentication is deferred until its backend and provider configuration are ready.
- Locally persisted Code and Design project metadata.
- Multi-file local editor with create, open, edit, save and delete.
- Android Storage Access Framework folder selection. The Code Workspace recursively lists up to 500 items / 8 folder levels, opens nested files and saves nested edits only inside the folder the user explicitly selects.
- Safe relative-path validation for nested workspace operations, with traversal and absolute paths rejected.
- Interactive visual Design Studio with draggable text/card/button elements, editable labels, color choices, project-isolated persistence and JSON export.
- Plugin manifest import with size, identifier, required-field and permission-name validation. Users can approve/revoke each requested permission locally per plugin; approvals do not execute third-party code or activate integrations.
- Agent policy checks for read, write, delete, command, network and publish operations.\n- Remote MCP Streamable HTTP client with HTTPS-only endpoints, bounded responses and explicit approval before tool calls.\n- Built-in Composio Connect option using `https://connect.composio.dev/mcp`; JARVIS users do not enter a Composio API key. Composio provides app discovery, OAuth connection links and tool execution through its hosted MCP meta-tools.\n- Declarative HTTPS API plugin actions with per-plugin network permission, explicit invocation approval and encrypted API credentials.\n- Markdown skill manager with local import, enable/disable controls and bounded instruction injection.
- Restricted workspace tool executor for reading, writing and deleting named files inside the selected folder. Writes and deletions require explicit approval. No shell or arbitrary path execution is provided.
- Optional local learning notes. Users must enable the feature and manually add notes; disabling it clears the notes. This is not automatic chat ingestion or model retraining.
- Developer Studio can inspect selected source folders, edit a local proposal and export it without modifying the original source. Applying changes remains locked until trusted owner authentication and a reviewed update pipeline exist.
- Assistant includes Android speech-recognition input, text-to-speech playback and multiple locally persisted conversations with separate histories.
- Paid AI usage is disabled by default and requires an explicit in-app opt-in. The Assistant now connects through a JARVIS-managed HTTPS backend; the provider API key belongs in server secrets, while the app stores only a separate backend access token encrypted with Android Keystore. The app applies a local 10-request daily cap; the included Cloudflare Worker adds a per-IP 10-request daily and 15-request-per-minute limit and caps generated output at 256 tokens. These safeguards reduce accidental spending but do not make API usage free; provider billing still applies.
- Voice Studio lists installed Android TTS voices, supports voice selection and preview, and stores a user-selected audio sample reference locally. Custom voice generation is not active; a provider/backend and consent checks are required.
- GitHub Actions runs unit tests and assembles a debug APK.

## Not yet implemented

- Fully autonomous multi-step AI coding agent, model switching, streaming responses, image input or multimodal model support. The Assistant supports configured OpenAI-compatible and Claude provider paths, bounded tool orchestration and explicit action approval.
- Terminal, test runner, Git operations or command sandbox.
- Full JARVIS self-editing agent, authenticated apply/commit flow, isolated build runner or rollback workflow. Developer Studio only exports proposals.
- Image/asset library, image generation or export to production-ready design formats. The current canvas exports its editable JSON format.
- Arbitrary downloaded plugin code, stdio MCP servers, unrestricted plugin execution or a complete plugin sandbox. MCP and declarative HTTPS actions are supported; imported third-party code is not executed.
- Automatic learning from conversations, skill generation/versioning or cloud sync. Assistant conversations are stored locally on the device.
- Production per-user authentication and server-side developer authorization/audit service. The included backend is a private-test starter that uses a shared installation token.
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
- Imported manifests are metadata only. Local permission approvals do not activate plugins or authorize external execution.
- Treat project files, model output and plugin data as untrusted.
- Do not claim features are complete until automated and device-level tests pass.

## Project identity

- App name: JARVIS
- Application ID: `com.kaisen.jarvis`
- Creator credit: Kaisen (project creator)
- App icon: intentionally deferred until its design is chosen.

## Windows desktop companion

The first Windows desktop companion is in `windows/JARVIS-Windows`. It connects to the existing HTTPS Worker and packages as a single Windows x64 executable through GitHub Actions. It can propose local file and desktop actions; each action requires a one-time approval. File operations stay inside a user-selected workspace, file creation does not overwrite existing files, and PowerShell runs as the current user without elevation.

See [the Windows setup and security notes](windows/JARVIS-Windows/README.md). The access token is protected with Windows DPAPI. The current text-only backend cannot interpret screenshots.
