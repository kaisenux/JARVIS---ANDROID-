# Composio Connect in JARVIS Android

JARVIS includes an optional built-in connection to Composio Connect at:

`https://connect.composio.dev/mcp`

## User flow

1. Open JARVIS → Plugins → MCP Server Connections.
2. Tap **Add Composio — no API key**.
3. Tap **Connect / refresh tools**.
4. Ask the Assistant to discover or connect the app you need.
5. Review each proposed tool call in JARVIS. Composio may return an OAuth URL; open it in the browser and approve the requested app permissions.
6. Return to JARVIS and continue after the connection is complete.

Composio Connect exposes meta-tools for tool discovery, schema retrieval, multi-tool execution, OAuth connection management and waiting for connection completion. It is not an AI model provider.

## Security and limitations

- JARVIS does not ask users for a Composio API key or store one.
- App credentials are handled by Composio's hosted connection flow.
- JARVIS continues to require explicit approval before it executes an MCP tool call.
- The OAuth link and connected-account state are managed by Composio.
- Composio Connect does not remove the model-provider requirement. The current Assistant still uses a provider configured in JARVIS. A no-user-key AI model requires a separately deployed managed AI backend; do not put a server secret in the APK.
- Composio Connect is a shared hosted MCP endpoint. Composio recommends its SDK/session MCP endpoint for applications that need a fully managed, per-user server-side session. This initial Android integration uses the shared Connect endpoint to avoid shipping a Composio API key in the app.

