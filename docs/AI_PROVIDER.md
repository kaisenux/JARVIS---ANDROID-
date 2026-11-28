# JARVIS Assistant

The Assistant supports a single user-configured HTTPS endpoint implementing OpenAI-compatible chat completions. API keys are encrypted with Android Keystore. Conversation history is stored locally on the device and can be cleared from the Assistant screen.

Android speech recognition can insert dictated text into the composer using the device's available recognition service. Text-to-speech can read assistant replies aloud. Recognition availability and language support depend on installed Android services.

Current limitations:
- One provider at a time; no provider discovery or model switching.
- Non-streaming text chat only.
- No image/file input, tool calling, autonomous agent loop or cloud sync.
- One local conversation history, not multiple named conversations.
- Provider requests send message content and the key to the endpoint the user configured. The user must trust that provider and review its privacy terms.
- Provider usage may incur charges and provider age requirements apply.
