# JARVIS Coding Agent Runtime

## Current implementation

The first runtime layer is in `AgentRuntime.kt`. It accepts a typed plan containing workspace file actions and validates it before execution.

Supported actions:

- Read a file inside the folder explicitly selected by the user.
- Propose a file write. The executor requires explicit approval for the action ID.
- Propose a file deletion. The executor requires explicit approval for the action ID.

Safety and resource limits:

- Maximum 8 actions per plan.
- Unique, bounded action IDs.
- Workspace-relative paths only; absolute paths and traversal segments are rejected.
- Maximum 64,000 characters per proposed file write.
- Read and delete actions cannot smuggle file content.
- Actions run one at a time. An approval request does not advance the plan.
- No arbitrary shell execution, background process execution, unrestricted network access, or publishing is exposed by this runtime.

## Not yet implemented

This is the tool-execution foundation, not a complete autonomous coding agent. The model-driven planner, strict provider response parser, conversation/tool loop, approval-and-diff screen, cancellation UI, build/test runner, and verified APK handoff still need implementation. The current Assistant chat does not yet invoke this runtime automatically.

Before a write or delete is approved, the future UI must show the exact workspace path and proposed change. Approval must be a deliberate user action, not inferred from the user's original task request.
