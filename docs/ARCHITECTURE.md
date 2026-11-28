# JARVIS Android Architecture

## Current application

- **Platform:** native Android, Kotlin and Jetpack Compose.
- **Package:** `com.kaisen.jarvis`.
- **Minimum Android:** API 26.
- **UI:** Home, Design, Code, Plugins and Settings.
- **Local persistence:** SharedPreferences for project metadata, code drafts, design briefs and opt-in learning notes.
- **External files:** Android Storage Access Framework; the user explicitly chooses a document tree and JARVIS persists only that granted URI.
- **Build:** GitHub Actions runs unit tests and assembles a debug APK.

## Module boundaries and status

| Module | Responsibility | Status |
|---|---|---|
| app | Android entry point, navigation and screens | Working foundation |
| workspace | Local drafts and selected-folder file operations | Partial; top-level files only |
| design | Design briefs, canvas and assets | Brief CRUD implemented; canvas pending |
| agent-core | Planning, tool routing, approvals and sessions | Policy layer implemented; no model-driven loop |
| providers | Model-provider adapters | Not implemented |
| runtime | Filesystem tools, command isolation and tests | Named-file tools implemented; shell/runtime isolation pending |
| plugins | Manifest parsing, compatibility and permission grants | Metadata import only |
| memory | User-approved memory and project knowledge | Manual opt-in notes implemented; automatic learning pending |
| auth | Firebase Authentication via Google, GitHub and Facebook | UI and provider wiring added; Firebase project configuration pending |
| security | Owner authentication, secret storage and audit events | Policy baseline only; trusted owner service pending |
| self-edit | Reviewable changes to JARVIS source in an owner-selected source folder | Policy and approval rules implemented; editor/build workflow pending |

## Engineering rules

1. Keep provider-specific code behind adapters.
2. Treat imported manifests, project files and model output as untrusted input.
3. Require explicit approval for file writes, deletions, network access, command execution and publishing.
4. Keep secrets out of source control, logs, crash reports and exported project archives.
5. Never execute arbitrary downloaded plugin code inside the main app process.
6. Add unit and integration tests for every security-sensitive boundary.
7. Mark a capability complete only after automated and device-level tests pass.
8. Self-editing must use an owner-selected source folder, a separate proposed diff, explicit approval, and a rebuild; it must never patch the running APK.

## Current workspace tool boundary

`WorkspaceToolExecutor` supports read, write and delete for a single file name in the user-selected document tree. It does not accept arbitrary filesystem paths, recurse into subfolders, execute shell commands or make network requests. Reads require `project.read`; writes require `project.write` plus an approval for the operation ID; deletes require `project.delete` plus explicit approval.

## Self-modification boundary

`SelfModificationPolicy` requires both Developer Mode and an authenticated owner context. It permits source inspection and change proposals, but applying a change, building an update, or changing a security boundary requires explicit approval tied to the exact request ID. It rejects absolute paths, traversal segments and unsupported file types. The policy is not authentication: the booleans must eventually be supplied by a trusted owner-authentication and server-side authorization service.

The current app does not yet contain a complete self-editing agent, diff/review screen, isolated build runner or trusted owner-authentication service. Editing the app's source changes files in the selected source checkout; a successful rebuild and user-approved installation are required to update the installed app.

## Planned agent execution model

An agent request should become a structured plan. Each proposed operation includes its tool, target, requested permissions, expected effects and rollback strategy. The user reviews side-effecting operations before execution. Future terminal execution must run in an isolated workspace with resource limits and no implicit access to unrelated device data.

## Current limitations

No AI provider, chat loop, terminal, test runner, Git client, design canvas, executable plugin runtime, cloud sync or server-side owner authorization is connected yet. Federated sign-in requires owner-supplied Firebase configuration; it is not active in an unconfigured build.
