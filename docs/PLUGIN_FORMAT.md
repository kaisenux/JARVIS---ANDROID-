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
