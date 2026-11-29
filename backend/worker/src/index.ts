export interface Env {
  OPENAI_API_KEY: string;
  JARVIS_CLIENT_TOKEN: string;
  OPENAI_MODEL?: string;
  RATE_LIMITER: DurableObjectNamespace;
}

const JSON_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
};

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
}

function constantTimeEqual(a: string, b: string): boolean {
  if (!a || !b || a.length !== b.length) return false;
  let mismatch = 0;
  for (let i = 0; i < a.length; i++) mismatch |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return mismatch === 0;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "access-control-allow-origin": "*",
          "access-control-allow-methods": "GET, POST, OPTIONS",
          "access-control-allow-headers": "authorization, content-type",
          "access-control-max-age": "86400",
        },
      });
    }
    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, service: "jarvis-ai-backend" });
    }
    if (request.method !== "POST" || url.pathname !== "/v1/chat/completions") {
      return json({ error: { message: "Not found." } }, 404);
    }
    if (!env.OPENAI_API_KEY || !env.JARVIS_CLIENT_TOKEN) {
      return json({ error: { message: "Backend is not configured." } }, 503);
    }
    const authorization = request.headers.get("authorization") ?? "";
    const supplied = authorization.startsWith("Bearer ") ? authorization.slice(7) : "";
    if (!constantTimeEqual(supplied, env.JARVIS_CLIENT_TOKEN)) {
      return json({ error: { message: "Unauthorized." } }, 401);
    }
    const length = Number(request.headers.get("content-length") ?? "0");
    if (length > 48_000) return json({ error: { message: "Request too large." } }, 413);

    const ip = request.headers.get("cf-connecting-ip") ?? "unknown";
    const limiterId = env.RATE_LIMITER.idFromName(ip);
    const limiter = env.RATE_LIMITER.get(limiterId);
    const rate = await limiter.fetch("https://rate-limit/check", { method: "POST" });
    if (!rate.ok) return json({ error: { message: "Rate limit exceeded. Try again shortly." } }, 429);

    let incoming: any;
    try {
      const raw = await request.text();
      if (raw.length > 48_000) return json({ error: { message: "Request too large." } }, 413);
      incoming = JSON.parse(raw);
    } catch {
      return json({ error: { message: "Invalid JSON." } }, 400);
    }
    if (!Array.isArray(incoming.messages) || incoming.messages.length < 1 || incoming.messages.length > 12) {
      return json({ error: { message: "Provide between 1 and 12 messages." } }, 400);
    }
    const messages: Array<{ role: string; content: string }> = [];
    for (const item of incoming.messages) {
      if (!item || !["system", "user", "assistant"].includes(item.role) ||
          typeof item.content !== "string" || item.content.length > 4_000) {
        return json({ error: { message: "Invalid message format or message too long." } }, 400);
      }
      messages.push({ role: item.role, content: item.content });
    }

    const model = env.OPENAI_MODEL || "gpt-4o-mini";
    const upstream = await fetch("https://api.openai.com/v1/chat/completions", {
      method: "POST",
      headers: {
        authorization: `Bearer ${env.OPENAI_API_KEY}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({
        model,
        messages,
        stream: false,
        max_completion_tokens: 256,
      }),
    });
    const rawResponse = await upstream.text();
    if (rawResponse.length > 1_000_000) {
      return json({ error: { message: "AI provider response exceeded the size limit." } }, 502);
    }
    if (!upstream.ok) {
      return json({ error: { message: "AI provider request failed.", provider_status: upstream.status } }, 502);
    }
    try {
      const result = JSON.parse(rawResponse);
      const answer = result?.choices?.[0]?.message?.content;
      if (typeof answer !== "string") throw new Error("Invalid completion.");
      result.choices[0].message.content = answer.slice(0, 8_000);
      return json(result);
    } catch {
      return json({ error: { message: "AI provider returned an invalid response." } }, 502);
    }
  },
};

export class RateLimiter {
  private state: DurableObjectState;
  constructor(state: DurableObjectState) { this.state = state; }
  async fetch(): Promise<Response> {
    const now = Date.now();
    const windowMs = 60_000;
    const dayKey = "day:" + new Date(now).toISOString().slice(0, 10);
    const dayCount = (await this.state.storage.get<number>(dayKey)) ?? 0;
    if (dayCount >= 10) return new Response("daily limit", { status: 429 });
    const stored = await this.state.storage.get<{ start: number; count: number }>("window");
    const window = !stored || now - stored.start >= windowMs ? { start: now, count: 0 } : stored;
    if (window.count >= 15) return new Response("limited", { status: 429 });
    window.count += 1;
    await this.state.storage.put("window", window);
    await this.state.storage.put(dayKey, dayCount + 1);
    return new Response("ok", { status: 200 });
  }
}
