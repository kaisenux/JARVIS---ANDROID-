# JARVIS Assistant

The Assistant uses an OpenAI-compatible JARVIS backend endpoint. The provider API key is configured only as a server-side secret; the Android app stores a separate backend installation token encrypted with Android Keystore and sends it only to the configured HTTPS backend.

The deployable Cloudflare Worker is in `backend/worker`. It proxies only to the fixed OpenAI chat-completions host, enforces request-size and message limits, applies per-IP rate limits, caps output to 256 tokens, and does not log prompt content or credentials.

Android speech recognition can insert dictated text into the composer using the device's available recognition service. Text-to-speech can read assistant replies aloud. Recognition availability and language support depend on installed Android services.

Current limitations:
- One managed OpenAI-compatible backend at a time.
- Non-streaming text chat only; the managed backend does not currently proxy tool calls, image/file input, or multimodal requests.
- Conversation history is stored locally on the device.
- Provider usage may incur charges. Paid API usage is opt-in and subject to local and backend rate limits.
- The first backend version uses a shared installation token and is suitable only for a private test deployment. Before public multi-user release, add Firebase ID-token verification, per-user quotas, App Check/attestation and abuse monitoring.
- The backend must be deployed and configured by the project owner. No provider secret is included in this repository or APK.

## Voice Studio

Voice Studio lists voices already installed in Android Text-to-Speech, lets the user select one, and saves that selection locally. Assistant read-aloud uses the selected installed voice when available.

The audio-sample picker stores only a local document URI reference. It does not upload, train on, or clone the sample. Custom voice generation is intentionally not active: it requires a compatible provider, a secure server-side integration, explicit proof of consent/rights, and compliance with that provider's age requirements.
