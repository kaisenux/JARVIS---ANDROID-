# Validation notes

## Android

GitHub Actions runs `gradle --no-daemon testDebugUnitTest assembleDebug` and uploads `JARVIS-debug-apk` when successful.

## Worker

Before deployment, run:

```bash
npm install
npm run typecheck
npm run dev
```

Smoke-test `GET /health`, missing/invalid bearer-token rejection, malformed JSON, oversized request rejection, per-IP rate limits, and a valid chat-completions request against a test provider account. Do not use real paid credentials in automated tests or commit them to the repository.
