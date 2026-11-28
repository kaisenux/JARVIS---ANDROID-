# JARVIS Plugin Manifest (Early Import Format)

JARVIS imports plugin metadata for inspection. Importing a manifest does not install, enable, execute, connect a plugin or grant any permission.

## Accepted JSON fields

```json
{
  "id": "example.tool",
  "name": "Example Tool",
  "version": "1.0.0",
  "apiVersion": "1",
  "permissions": ["project.read", "network.request"]
}
```

- `id`: 2–80 characters; letters, numbers, dot, underscore and hyphen.
- `name`: required, up to 80 characters.
- `version` and `apiVersion`: required non-empty strings.
- `permissions`: optional array, maximum 30 entries.

## Recognized permission names

- `project.read`
- `project.write`
- `project.delete`
- `terminal.execute`
- `network.request`
- `content.publish`
- `design.read`
- `design.write`

Unknown permissions are rejected. The imported JSON is limited to 128 KB. These checks validate metadata only; they are not a security certification of plugin code or a grant of the listed permissions.

## Runtime status

The Plugin Center now supports per-plugin, per-permission local approval and revocation controls. Granting a permission records the user's choice only; it does not execute plugin code, activate a plugin, or permit arbitrary network/file/terminal actions.

No third-party plugin runtime or compatibility adapter is included yet. Claude tool definitions, MCP servers and ChatGPT integrations require separate reviewed adapters; they are not automatically interchangeable. Historical ChatGPT plugins are not assumed to be directly compatible.

Before runtime support is added, JARVIS must implement publisher/source display, signature or provenance checks, server-backed authorization where required, secure credential storage, network restrictions, execution isolation, audit logs and regression tests. Local permission toggles are not a security boundary. Arbitrary downloaded code must never run inside the main app process.


## Normalized adapter contract (API v1)

The first adapter contract is defined in `PluginRuntime.kt`:

- A `PluginDescriptor` declares identity, API version and requested capabilities.
- A `PluginToolDefinition` describes a tool and its JSON input schema.
- A `JarvisPluginAdapter` is the host-side interface for reviewed integrations.
- `PluginAdapterRegistry` accepts only adapters compiled into the app and matching the current API version.
- `PluginPermissionGate` checks the exact capabilities required by each invocation. Mutating calls additionally require approval for that specific invocation ID.
- `ExternalToolNormalizer` validates a common representation for MCP, Claude-derived, ChatGPT-derived and custom tool descriptions.

This is an adapter foundation only. No remote MCP connection, Claude API adapter, ChatGPT API adapter, third-party code loader, plugin execution UI or credential flow is enabled yet. Normalizing an external tool definition does not connect to its provider, authorize it, or execute it. Third-party code must not be loaded into the main Android process.


## Executable HTTPS API connector manifest (API v1)

A separate declarative manifest can define a small set of HTTPS actions. Example:

```json
{
  "id": "example.notes",
  "name": "Example Notes API",
  "version": "1.0.0",
  "apiVersion": 1,
  "baseUrl": "https://api.example.com/v1",
  "permissions": ["network.request"],
  "actions": [
    {
      "name": "listNotes",
      "description": "List notes",
      "method": "GET",
      "path": "/notes"
    },
    {
      "name": "createNote",
      "description": "Create a note",
      "method": "POST",
      "path": "/notes"
    }
  ]
}
```

The Plugin Center now has an API Plugin Runtime panel. It accepts only HTTPS endpoints, standard HTTPS port, hostnames rather than IP literals, GET/POST actions, same-host relative paths and bounded JSON. Redirects are disabled. API credentials are encrypted at rest with an Android Keystore AES-GCM key and can be removed with the plugin. Supported credential modes are Bearer and X-API-Key; public endpoints may use no credential.

Each request requires the plugin's local `network.request` grant and a separate confirmation showing the endpoint and method. Responses are capped at 64 KB and displayed with a bounded preview. The app does not execute downloaded scripts or arbitrary plugin binaries.

This is a generic HTTPS API connector, not a universal importer for every vendor's plugin format. MCP servers may require stdio, streaming transports, OAuth, or vendor-specific handshakes; Claude and ChatGPT tool definitions still need provider-specific adapters and credentials. Those direct integrations are not included merely by importing a normalized tool schema.


## Remote MCP Streamable HTTP

The Plugin Center includes an MCP connection panel. It supports remote MCP servers using Streamable HTTP over HTTPS. It performs `initialize`, sends `notifications/initialized`, discovers `tools/list`, and can invoke `tools/call`. JSON and SSE response bodies are supported. Session IDs and negotiated protocol versions are retained for each request sequence. Server bearer tokens are encrypted using the Android Keystore credential vault.

Each manual tool call requires a visible approval dialog. The dialog identifies the server, endpoint and tool; the server receives the supplied JSON arguments and may perform external actions. The client caps discovered tools, argument sizes and response sizes. It rejects HTTP, local hostnames, IP-literal endpoints and non-standard ports. Local stdio MCP servers are intentionally unsupported on Android.

## AI provider tool-calling adapters

`ProviderToolAdapters.kt` contains native adapters for:
- OpenAI Chat Completions and compatible HTTPS endpoints using the `tools` / `tool_calls` format.
- Anthropic Claude Messages API using `tools`, `tool_use` and `tool_result` blocks.

Both adapters convert normalized JARVIS tools to the provider's native schema and parse model-requested tool calls. The shared orchestrator limits execution to five rounds and six calls per round, validates tool arguments against the declared JSON schema subset, and requires a caller-supplied approval callback before the supplied executor is invoked. Provider credentials are passed at invocation time and are not embedded in the app.

These are provider protocol/runtime components; they do not automatically configure provider accounts or credentials, and the existing Assistant screen still uses its current OpenAI-compatible chat-only path. Wiring provider selection and the approval callback into the Assistant UI remains a separate integration step. This distinction prevents describing the assistant as already autonomously invoking MCP tools.


## Assistant integration

The Assistant screen now offers an explicit **Allow connected tools** switch. When enabled, JARVIS discovers tools from saved MCP servers and includes only API connectors whose `network.request` permission is granted. Tool names are namespaced to avoid collisions. The user sees a confirmation dialog for each model-requested tool call and can approve once or deny it. Tool arguments are checked against the imported schema subset before execution. The provider tool loop is bounded to five rounds and six tool calls per round.

Provider settings include OpenAI-compatible Chat Completions and the official Anthropic Claude Messages API. Claude requests use the Anthropic API key header and native Messages tool protocol; OpenAI-compatible requests use native Chat Completions function calling. The assistant continues to use the ordinary chat-only request path when connected tools are switched off for OpenAI-compatible providers.

The API connector execution currently supports the configured Bearer, X-API-Key, or no-auth mode. The provider tool loop does not run arbitrary custom code. Custom plugin support is declarative HTTPS API actions only; downloaded executable code is not loaded into the app process.
