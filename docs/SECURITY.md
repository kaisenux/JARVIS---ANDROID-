# Security Baseline

This document is an engineering checklist, not a claim of certification or legal compliance.

## Current protections and limits

- Android Storage Access Framework grants access only to a folder explicitly selected by the user; no broad storage permission is requested.
- Workspace tools operate on named files in that selected folder and reject path separators.
- Read, write and delete operations are checked by `AgentPolicy`; write and delete require an explicit approval ID.
- `SelfModificationPolicy` denies self-edit actions unless Developer Mode and an authenticated owner context are both present. Applying edits, building updates and changing security boundaries require request-specific approval.
- Plugin manifest import validates metadata only. It does not execute code or grant permissions.
- Sign-in UI is wired to FirebaseUI Auth for Google, GitHub and Facebook. It is inactive until Firebase configuration and provider credentials are set up.
- Learning notes are optional, manually entered and local. Disabling the feature clears them. They are not encrypted in this prototype; do not store secrets or sensitive personal data there.

## Before enabling integrations

- Define a permission manifest for every plugin and tool.
- Show the user exact permissions requested and the reason.
- Default to deny; grant only the minimum permissions needed.
- Keep provider credentials in Android Keystore-backed encrypted storage.
- Never place secrets in Git, build logs, analytics, screenshots or crash reports.
- Validate network destinations and use TLS.
- Apply timeouts, response-size limits and rate limits.
- Treat prompt content, imported files, remote instructions and plugin output as untrusted data.
- Require confirmation before external side effects, file deletion, command execution or publishing.

## Owner / developer controls

Federated sign-in (Google, GitHub or Facebook) establishes a user identity through Firebase Authentication; it does not establish owner status. Owner status must be established by secure account authentication and server-side authorization. A local preference, hidden screen, hardcoded email or client-side flag is not sufficient. Privileged actions must be checked by a trusted service and recorded in an audit log. These controls are not implemented yet.

The self-edit policy is only a local decision layer; it does not authenticate the owner. Never connect it to a user-editable preference as proof of owner status. A production self-edit flow must stage changes separately, show a reviewable diff, require a fresh approval for applying the exact diff, run tests/builds in an isolated environment, preserve rollback, and ask the owner to install the resulting update.

## Testing plan

1. Static analysis and dependency/license review.
2. Unit tests for authorization and permission decisions.
3. Tests for malformed manifests, oversized payloads and invalid file names.
4. Prompt-injection and tool-output trust-boundary tests.
5. Authentication, session expiry and recovery tests.
6. API-key exposure and log-redaction tests.
7. Android exported-component and backup-configuration review.
8. Regression testing after every security fix.
9. Device tests for SAF permissions, file reads, writes and deletes.
10. Self-edit tests for path traversal, diff approval, build failure, rollback and security-policy edits.

Use only systems and accounts owned by the project or for which explicit authorization has been granted. Do not test third-party services without permission.

## Privacy and release gate

Before public release, publish accurate privacy disclosures and terms, document data flows and retention, provide appropriate user data controls, audit SDK tracking, review third-party provider disclosures and obtain qualified legal review for applicable jurisdictions. No checklist can guarantee that a product will never face a complaint, claim or lawsuit.

## Android permission transparency

- The app requests INTERNET for explicitly configured online assistant/provider features. Online AI requests are not required for local workspace features.
- CAMERA is requested at runtime only when the user opens Vision. Camera frames are processed on-device by the current image-labeling feature.
- MediaProjection is requested through Android's system consent dialog for a single user-initiated screenshot. The foreground notification remains visible during capture; the service stops after one frame and stores the image in app-private storage.
- The AccessibilityService is optional and is used only for four user-confirmed global navigation actions (Back, Home, Notifications and Quick Settings). It does not retrieve window content or perform gestures. Its service configuration does not subscribe to accessibility events.
- Do not describe these permissions as hidden, evade Play Protect, obfuscate permission use, or suppress Android consent UI. Before any Play distribution, complete Google's current Accessibility API declaration/review requirements, provide an in-app prominent disclosure before the system settings flow, publish an accurate privacy policy and Data safety form, and remove permissions/features that are not essential to the published app.
- A successful debug build is not a Play policy approval, Play Protect certification or malware-scan guarantee. Review outcomes depend on the final binary, declarations, SDK behavior, store listing and testing.
