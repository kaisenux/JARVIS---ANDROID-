# Phone-Controlled Agent Runtime

## Goal

Make the existing JARVIS Android app the mobile control surface for a Hermes-style multi-step assistant, while keeping the agent runtime off the phone. The current target device is Android 14 on 32-bit ARM, so it must not be asked to install an aarch64-only Hermes package.

## Verified device constraint

The official Hermes documentation currently lists Android / Termux only for aarch64 (arm64-v8a), marks the Termux package as unreliable, and explicitly excludes non-aarch64 Android devices. Do not run the official Hermes Termux installation commands on a 32-bit ARM device. Re-check the official documentation before revisiting native installation:

- https://hermes-agent.nousresearch.com/docs/getting-started/termux
- https://hermes-agent.nousresearch.com/docs/getting-started/platform-support

## Target architecture

JARVIS Android (Kotlin / Compose)
  -> HTTPS + streaming response
JARVIS Agent Gateway (authenticated API)
  -> signed job request
Remote Agent Runtime (Hermes when a supported host is available)
  -> structured tool calls
Permissioned Tool Broker
  -> approved, scoped operations only
User-approved integrations / project workspace

The Android app remains responsible for chat, voice input/output, session display, approvals, and settings. The remote runtime owns planning, multi-step execution, and agent sessions. The gateway owns authentication, quotas, request validation, provider secrets, and audit records.

## Required runtime interface

Implement the gateway as a provider-neutral contract so Hermes can be attached later without coupling Android UI code to Hermes internals.

### Create a job

POST /v1/agent/jobs

Request:

    {
      "session_id": "client-generated-session-id",
      "message": "User's request",
      "client": "jarvis-android"
    }

Response:

    {
      "job_id": "server-generated-job-id",
      "status": "queued"
    }

### Stream job events

GET /v1/agent/jobs/{job_id}/events

Use Server-Sent Events with these event types:

- status: queued, planning, running, waiting_for_approval, completed, failed, cancelled
- assistant_message: user-visible progress or final response
- approval_required: structured operation summary and exact scope
- job_result: final structured result
- error: safe error code and user-readable message

### Submit an approval

POST /v1/agent/jobs/{job_id}/approvals

The body must identify the exact pending operation and whether the user approves or rejects it. Approval is single-use, expires, and cannot be reused for a changed operation.

### Cancel a job

POST /v1/agent/jobs/{job_id}/cancel

## Safety and permission model

- Require per-install authentication; do not use a shared public token for production.
- Keep model-provider keys and runtime credentials on the server, never in the APK.
- Treat model output, uploaded files, plugin manifests, and tool results as untrusted.
- Require a fresh user approval for every external side effect: writing/deleting files, sending messages, publishing, or changing account data.
- Limit each tool to an explicit resource scope. No unrestricted device access or arbitrary shell command execution.
- Run code-related work in a disposable, isolated workspace with CPU, memory, time, and network limits.
- Record job IDs, tool names, approval decisions, and outcomes without logging secrets or private message contents unnecessarily.
- Add request quotas, output limits, cancellation, timeouts, and retry limits.
- Provide a user-visible stop control and a clear activity history.

## Memory and skills

Start with explicit, user-controlled project memory:

- Store session history separately from long-term project notes.
- Let the user inspect, edit, export, and delete saved notes.
- Load only the selected project's notes for a job.
- Treat imported skills as instructions/data, not executable code.
- Do not silently learn from private conversations or files.

## Multi-agent workflow

Use a small orchestrated team rather than several uncoordinated agents:

1. Planner: turns the request into a short task plan and identifies required permissions.
2. Researcher: gathers information from approved sources and returns cited findings.
3. Builder: performs scoped work in the isolated workspace.
4. Reviewer: checks the proposed result and tests; reports confirmed issues separately from suspicions.
5. Coordinator: returns the result and asks for approval before any external side effect.

The coordinator owns the job state and prevents agents from bypassing the same approval gate.

## Hosting decision and cost boundary

A Cloudflare Worker can serve as an HTTPS gateway, but it is not by itself a persistent Hermes host. GitHub Actions is suitable for building and testing artifacts, not for running a permanent interactive agent service. A genuinely free, always-on remote Hermes host is not assumed.

The first deployment must therefore use one of these explicit choices:

- A user-provided supported server/runtime, with credentials stored as deployment secrets; or
- A verified free-tier host that supports the required runtime and accepts its sleep, usage, and time limits.

Do not deploy a paid resource, enable billing, or enter a payment method without the user's explicit approval. If no suitable free host is available, keep the gateway contract and Android UI ready but report the runtime as not deployed.

## Implementation sequence

1. Add Android job/session/event models and a gateway client behind the existing backend configuration.
2. Add a chat state for queued/running/waiting-for-approval/completed/failed/cancelled.
3. Add an approval sheet that shows the exact operation, target, and effect.
4. Add gateway endpoints, authentication, quotas, and audit logging to the existing backend.
5. Deploy the gateway only after confirming its actual source location and secret configuration.
6. Attach Hermes only on a supported remote host; do not claim Hermes integration until a real job completes through the gateway.
7. Add tests for authentication, invalid payloads, approval replay, expired approval, cancellation, quotas, and tool scope.
8. Build the APK through the repository's existing GitHub Actions workflow and verify it on the phone.

## Current status

This document defines the phone-first architecture and safe integration contract. It does not claim that the remote runtime, gateway endpoints, Android UI, or Hermes connection have been implemented or deployed. The next implementation step is to locate the existing backend source and wire the contract into it without replacing the current assistant backend.
