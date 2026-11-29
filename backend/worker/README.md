# JARVIS AI backend (Cloudflare Worker)

This service keeps the OpenAI provider key on the server. The Android app calls the Worker with a separate installation access token; the provider key is never stored in the APK.

## Deploy

Requirements: a Cloudflare account, Node.js, and Wrangler.

1. From this folder run `npm create cloudflare@latest` only if you need a local Wrangler setup, then install Wrangler with `npm install -D wrangler`.
2. Run `npx wrangler login`.
3. Set the provider key as a Worker secret: `npx wrangler secret put OPENAI_API_KEY`.
4. Generate a long random installation token (at least 32 random bytes) and set it: `npx wrangler secret put JARVIS_CLIENT_TOKEN`.
5. Run `npx wrangler deploy`.
6. In JARVIS Assistant settings enter `https://YOUR-WORKER.workers.dev/v1`, model `gpt-4o-mini`, and the installation token. Enable paid AI requests only after reviewing billing.

The Worker uses the fixed OpenAI API host, enforces HTTPS by platform, limits requests to 15 per minute per client IP, bounds message and response sizes, and caps completion output at 256 tokens. The client also has a local daily request limit. Cloudflare Workers and the AI provider may charge according to their plans.

## Important security limitation

This first deployable version uses one installation token. Because any token embedded or entered into a distributed APK can be extracted by a determined user, do not publish this shared-token build as a public multi-user service. Before public release, replace it with Firebase Authentication ID-token verification, per-user authorization, server-side quotas, abuse monitoring and App Check/attestation. Keep the provider key in Worker secrets only. Never commit secrets.

## Endpoints

- `GET /health` — basic health check.
- `POST /v1/chat/completions` — OpenAI-compatible request; requires `Authorization: Bearer <installation-token>`.

The Worker intentionally does not proxy arbitrary URLs, stream responses, accept model overrides, or expose provider errors containing internal details.
