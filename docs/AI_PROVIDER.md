# JARVIS AI Provider Connection

## Current capability

The Assistant tab can call a user-configured HTTPS service that implements the OpenAI-compatible `POST /chat/completions` request and response format. The user supplies the base URL, model ID and API key in the app. The app does not bundle a model or provide free model usage.

## Key handling

- API keys are encrypted with an AES-GCM key generated in Android Keystore.
- Keys are not stored in source code, the APK build configuration, or repository files.
- Redirect following is disabled for provider requests.
- Provider endpoints must use HTTPS; local hostnames and common private IPv4 ranges are rejected.
- Removing the provider key clears the stored configuration and deletes the Keystore key.

## Current limits

- One configured provider at a time.
- OpenAI-compatible non-streaming chat completions only.
- Conversation history is kept in memory for the active screen session and is not persisted.
- No tool calling, file attachment, image input, voice, model discovery, account login, billing, or server-side proxy is implemented yet.
- The configured provider may receive conversation content and the API key as part of the authenticated request. Use only a provider you trust and review its privacy policy and age requirements.

## Next work

Add provider-specific adapters, streaming responses, persisted conversations with clear/delete controls, tool-call approval, multimodal input, and a secure owner-authentication backend before enabling Developer Mode.
