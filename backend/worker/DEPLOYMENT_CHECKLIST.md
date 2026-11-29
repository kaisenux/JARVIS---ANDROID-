# Private test deployment checklist

- [ ] Create or select a Cloudflare account.
- [ ] Install Node.js 20 or later.
- [ ] Run `npm install` in this directory.
- [ ] Authenticate Wrangler with `npx wrangler login`.
- [ ] Add `OPENAI_API_KEY` with `npx wrangler secret put OPENAI_API_KEY`.
- [ ] Generate a unique token using `openssl rand -hex 32`.
- [ ] Store that token as `JARVIS_CLIENT_TOKEN` with `npx wrangler secret put JARVIS_CLIENT_TOKEN`.
- [ ] Review the model and rate limits in `wrangler.toml` and `src/index.ts`.
- [ ] Deploy with `npx wrangler deploy`.
- [ ] Confirm `https://YOUR-WORKER.workers.dev/health` returns `{"ok":true,"service":"jarvis-ai-backend"}`.
- [ ] In JARVIS, open Assistant settings and enter the Worker URL ending in `/v1` and the installation token.
- [ ] Keep paid AI requests off until billing and provider terms have been reviewed.
- [ ] Do not distribute this shared-token build publicly. Implement per-user authentication before public release.
