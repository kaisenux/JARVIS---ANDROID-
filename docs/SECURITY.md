# Security Baseline

This document is an engineering checklist, not a claim of certification or legal compliance.

## Current protections and limits

- Android Storage Access Framework grants access only to a folder explicitly selected by the user; no broad storage permission is requested.
- Workspace tools operate on named files in that selected folder and reject path separators.
- Read, write and delete operations are checked by `AgentPolicy`; write and delete require an explicit approval ID.
- Plugin manifest import validates metadata only. It does not execute code or grant permissions.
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

Owner status must be established by secure account authentication and server-side authorization. A local preference, hidden screen, hardcoded email or client-side flag is not sufficient. Privileged actions must be checked by a trusted service and recorded in an audit log. These controls are not implemented yet.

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

Use only systems and accounts owned by the project or for which explicit authorization has been granted. Do not test third-party services without permission.

## Privacy and release gate

Before public release, publish accurate privacy disclosures and terms, document data flows and retention, provide appropriate user data controls, audit SDK tracking, review third-party provider disclosures and obtain qualified legal review for applicable jurisdictions. No checklist can guarantee that a product will never face a complaint, claim or lawsuit.
