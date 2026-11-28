# JARVIS Plugin Manifest Draft

Plugin formats from different ecosystems are not automatically interchangeable. JARVIS will use adapters and clearly label the compatibility level of each integration.

A future JARVIS-native plugin manifest may contain:

```json
{
  "schemaVersion": 1,
  "id": "example.tool",
  "name": "Example Tool",
  "version": "1.0.0",
  "description": "A short explanation of the tool.",
  "entrypoint": {
    "kind": "remote-api",
    "baseUrl": "https://example.invalid"
  },
  "permissions": [
    "network:example.invalid"
  ]
}
```

This is a schema sketch only. The example hostname is reserved and does not identify a working service.

## Required validation

- Validate schema version, identifiers, URLs and permission names.
- Reject unknown permissions and unsafe URL schemes.
- Display publisher, version, source and requested permissions.
- Require user approval before enabling a plugin.
- Keep credentials in a secure secret store, never in the manifest.
- Apply network allowlists, timeouts and payload limits.
- Support disable, revoke, update and uninstall.
- Record plugin failures without leaking secrets.
- Never execute arbitrary downloaded code in the Android app process.

## Compatibility labels

- Native: designed for the JARVIS manifest and runtime.
- Adapted: supported through a reviewed compatibility adapter.
- API integration: connects to a documented provider API; not a plugin import.
- Unsupported: cannot be safely or reliably loaded.

Legacy ChatGPT plugin packages and Claude tool configurations must not be advertised as directly compatible unless a specific adapter has been implemented and tested.
