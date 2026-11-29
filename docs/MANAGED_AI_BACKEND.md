# JARVIS managed AI backend

The Android app can connect to a server-side OpenAI-compatible proxy so the provider API key stays outside the APK. The deployable Cloudflare Worker implementation is in `backend/worker`.

See [backend/worker/README.md](../backend/worker/README.md) for deployment and configuration. The Android app stores only the backend installation token in Android Keystore. This token is distinct from the provider API key.

The first version is intended for a private test deployment. A shared installation token is not sufficient authentication for a public multi-user release; Firebase ID-token verification, per-user quotas and App Check/attestation must be added before public distribution. Provider billing still applies, and paid AI requests remain opt-in.
