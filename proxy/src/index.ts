import { estimateUsd, generateSpec, runTool, type Deps, type ToolCall, type Usage } from "./claude";
import { AskRequest, CompareRequest, RemixRequest, RewriteRequest, ShareRequest, WhatIfRequest } from "./contracts";
import { issueToken, sha256Hex, verifyToken } from "./crypto";
import { ConfigError, loadConfig, type Config, type Env } from "./env";
import { askCall, compareCall, rewriteCall, whatIfCall } from "./features";
import { checkGeometry, type QualityReport } from "./geometry";
import { checkPrompt, screenPrompt } from "./prompt";
import { parseSpecValue, type SceneSpec } from "./schema";
import { CACHE_TTL, IDEMPOTENCY_TTL, Store, StoreBusyError, utcDay, utcHour } from "./store";
import { sse, streamGenerate } from "./stream";

export const VERSION = "1.1.0";
const SMALL_BODY = 4 * 1024;
const CONTEXT_BODY = 32 * 1024;
const SPEC_BODY = 80 * 1024;
/** A repair round sends nothing for a while. A comment line keeps the app's connection from timing out. */
const KEEPALIVE_MS = 15_000;
const SHARE_TTL = 60 * 60 * 24 * 90;
const SHARE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";

type ErrorCode =
  | "bad_request"
  | "unauthorized"
  | "invalid_prompt"
  | "content_refused"
  | "rate_limited"
  | "generation_paused"
  | "generation_failed"
  | "upstream_error"
  | "not_found"
  | "method_not_allowed"
  | "misconfigured";

export interface GenerateResponse {
  spec: SceneSpec;
  cached: boolean;
  repaired: boolean;
  quality: QualityReport;
}

function json(body: unknown, status = 200, extra: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
      ...extra,
    },
  });
}

function error(code: ErrorCode, message: string, status: number, extra: Record<string, string> = {}): Response {
  return json({ error: { code, message } }, status, extra);
}

function log(event: string, fields: Record<string, unknown>): void {
  console.log(JSON.stringify({ event, ts: new Date().toISOString(), ...fields }));
}

function clientIp(req: Request): string {
  return req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ?? "unknown";
}

async function readBody(req: Request, max: number): Promise<{ ok: true; value: Record<string, unknown> } | { ok: false; res: Response }> {
  const declared = Number(req.headers.get("content-length") ?? "0");
  if (declared > max) return { ok: false, res: error("bad_request", "Request body too large.", 413) };
  const text = await req.text();
  if (new TextEncoder().encode(text).length > max) return { ok: false, res: error("bad_request", "Request body too large.", 413) };
  try {
    const value = text.length === 0 ? {} : (JSON.parse(text) as unknown);
    if (typeof value !== "object" || value === null || Array.isArray(value)) {
      return { ok: false, res: error("bad_request", "Body must be a JSON object.", 400) };
    }
    return { ok: true, value: value as Record<string, unknown> };
  } catch {
    return { ok: false, res: error("bad_request", "Body must be valid JSON.", 400) };
  }
}

interface Ctx {
  req: Request;
  config: Config;
  store: Store;
  deps: Deps;
  ipHash: string;
  day: string;
  started: number;
  /** scripts/eval.py with the EVAL_KEY secret: no cache reads, no per-token limits. Spend cap still applies. */
  evalMode: boolean;
}

interface Caller {
  tokenHash: string;
}

async function authorize(ctx: Ctx): Promise<Caller | Response> {
  const auth = ctx.req.headers.get("authorization") ?? "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  const installId = token ? await verifyToken(ctx.config.signingKey, token) : null;
  if (!installId) return error("unauthorized", "Missing or invalid install token.", 401);
  if (!(await ctx.store.hit(`req:ip:${ctx.ipHash}:${ctx.day}`, ctx.config.requestsPerIpPerDay, ctx.store.dayTtl()))) {
    return error("rate_limited", "Daily request limit reached for this network.", 429, { "retry-after": "3600" });
  }
  return { tokenHash: (await sha256Hex(installId)).slice(0, 24) };
}

/** Spend cap, then per-token and per-IP limits for a paid call. Returns an error response or null. */
async function guardPaid(ctx: Ctx, caller: Caller, kind: "generation" | "ai"): Promise<Response | null> {
  const spend = await ctx.store.spend(ctx.day);
  if (spend.usd >= ctx.config.dailyUsdCap) {
    log("generation_paused", { usd: spend.usd, cap: ctx.config.dailyUsdCap });
    return error("generation_paused", "AI features are paused for today. Every Library model still works.", 503, { "retry-after": "3600" });
  }
  if (ctx.evalMode) return null;
  if (kind === "generation") {
    if (!(await ctx.store.hit(`gen:tok:${caller.tokenHash}:${ctx.day}`, ctx.config.generationsPerTokenPerDay, ctx.store.dayTtl()))) {
      return error("rate_limited", "You've reached today's limit for new models. Library models still work.", 429, { "retry-after": "3600" });
    }
    if (!(await ctx.store.hit(`gen:ip:${ctx.ipHash}:${ctx.day}`, ctx.config.generationsPerIpPerDay, ctx.store.dayTtl()))) {
      return error("rate_limited", "Daily limit for new models reached on this network.", 429, { "retry-after": "3600" });
    }
  } else if (!(await ctx.store.hit(`ai:tok:${caller.tokenHash}:${ctx.day}`, ctx.config.aiCallsPerTokenPerDay, ctx.store.dayTtl()))) {
    return error("rate_limited", "You've reached today's limit for AI answers. Everything else still works.", 429, { "retry-after": "3600" });
  }
  return null;
}

async function recordSpend(ctx: Ctx, usage: Usage): Promise<number> {
  const usd = estimateUsd(ctx.config, usage);
  if (usage.inputTokens + usage.outputTokens > 0 && !(await ctx.store.addSpend(ctx.day, usd))) log("spend_not_recorded", { usd });
  return Math.round(usd * 1e6) / 1e6;
}

function upstreamOrFailed(kind: "failed" | "upstream_error"): Response {
  return kind === "failed"
    ? error("generation_failed", "Couldn't get a clean answer for that. Try rephrasing.", 422)
    : error("upstream_error", "The model service is busy. Try again in a minute.", 502, { "retry-after": "60" });
}

// ---- /register ----

async function handleRegister(ctx: Ctx): Promise<Response> {
  const allowed = await ctx.store.hit(`reg:${ctx.ipHash}:${utcHour(ctx.deps.now())}`, ctx.config.registrationsPerIpPerHour, ctx.store.hourTtl());
  if (!allowed) return error("rate_limited", "Too many registrations from this network. Try again later.", 429, { "retry-after": "3600" });
  const body = await readBody(ctx.req, SMALL_BODY);
  if (!body.ok) return body.res;
  const installId = ctx.deps.uuid();
  const token = await issueToken(ctx.config.signingKey, installId, Math.floor(ctx.deps.now() / 1000));
  log("install_registered", { ip: ctx.ipHash.slice(0, 12) });
  return json({ token });
}

// ---- /generate and /generate/stream ----

interface PromptOk {
  caller: Caller;
  clean: string;
  normalized: string;
  idem: string | null;
  cacheKey: string;
  promptHash: string;
}

async function preparePrompt(ctx: Ctx): Promise<PromptOk | Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const body = await readBody(ctx.req, SMALL_BODY);
  if (!body.ok) return body.res;
  const check = checkPrompt(body.value.prompt);
  if (!check.ok) return error(check.code, check.message, 400);
  const screen = screenPrompt(check.clean);
  if (!screen.allowed) {
    log("prompt_refused", { token: caller.tokenHash, stage: "screen" });
    return error("content_refused", screen.message, 400);
  }
  const key = body.value.idempotencyKey;
  const idem = typeof key === "string" && /^[A-Za-z0-9-]{8,64}$/.test(key) ? `idem:${caller.tokenHash}:${key}` : null;
  const cacheKey = `cache:${await sha256Hex(`${check.normalized}|v1|${ctx.config.model}`)}`;
  return { caller, clean: check.clean, normalized: check.normalized, idem, cacheKey, promptHash: cacheKey.slice(6, 18) };
}

async function cachedSpec(ctx: Ctx, p: PromptOk): Promise<GenerateResponse | null> {
  if (ctx.evalMode) return null;
  const cached = await ctx.store.getJson<SceneSpec>(p.cacheKey);
  if (!cached) return null;
  const spec = { ...cached, prompt: p.clean };
  return { spec, cached: true, repaired: false, quality: checkGeometry(spec) };
}

async function handleGenerate(ctx: Ctx): Promise<Response> {
  const p = await preparePrompt(ctx);
  if (p instanceof Response) return p;
  if (p.idem && !ctx.evalMode) {
    const prior = await ctx.store.getJson<GenerateResponse>(p.idem);
    if (prior) return json(prior);
  }
  const hit = await cachedSpec(ctx, p);
  if (hit) {
    if (p.idem) await ctx.store.putJson(p.idem, hit, IDEMPOTENCY_TTL);
    log("generation_succeeded", { token: p.caller.tokenHash, prompt: p.promptHash, cache: "hit", ms: ctx.deps.now() - ctx.started });
    return json(hit);
  }
  const blocked = await guardPaid(ctx, p.caller, "generation");
  if (blocked) return blocked;

  log("generation_requested", { token: p.caller.tokenHash, prompt: p.promptHash, eval: ctx.evalMode });
  const outcome = await generateSpec(ctx.config, ctx.deps, p.clean);
  const usd = await recordSpend(ctx, outcome.usage);
  const base = { token: p.caller.tokenHash, prompt: p.promptHash, cache: "miss", ms: ctx.deps.now() - ctx.started, inputTokens: outcome.usage.inputTokens, outputTokens: outcome.usage.outputTokens, usd };
  switch (outcome.kind) {
    case "spec": {
      await ctx.store.putJson(p.cacheKey, outcome.spec, CACHE_TTL);
      const response: GenerateResponse = { spec: outcome.spec, cached: false, repaired: outcome.repaired, quality: outcome.quality };
      if (p.idem) await ctx.store.putJson(p.idem, response, IDEMPOTENCY_TTL);
      log(outcome.repaired ? "generation_repaired" : "generation_succeeded", { ...base, quality: outcome.quality.score });
      // scripts/eval.py reports cost per prompt; normal clients never see usage.
      return json(ctx.evalMode ? { ...response, usage: { inputTokens: outcome.usage.inputTokens, outputTokens: outcome.usage.outputTokens, usd } } : response);
    }
    case "declined":
      log("prompt_refused", { ...base, stage: "model" });
      return error("content_refused", "EXPLODED explains how everyday machines and tools work. Try another object.", 400);
    case "failed":
      log("generation_failed", { ...base, reason: outcome.reason, issues: outcome.issues.length });
      return error("generation_failed", "Couldn't build a clean model for that. Try rephrasing, or open a Library model.", 422);
    case "upstream_error":
      log("generation_failed", { ...base, reason: "upstream", status: outcome.status });
      return upstreamOrFailed("upstream_error");
  }
}

/** Server-sent events: `part` per completed part, then `done` with the validated spec, or `error`. */
async function handleGenerateStream(ctx: Ctx): Promise<Response> {
  const p = await preparePrompt(ctx);
  if (p instanceof Response) return p;
  const hit = await cachedSpec(ctx, p);
  if (!hit) {
    const blocked = await guardPaid(ctx, p.caller, "generation");
    if (blocked) return blocked;
  }
  const { readable, writable } = new TransformStream<Uint8Array, Uint8Array>();
  const writer = writable.getWriter();
  const enc = new TextEncoder();
  const write = (event: string, data: unknown) => writer.write(enc.encode(sse(event, data)));

  const keepalive = setInterval(() => void writer.write(enc.encode(": ping\n\n")).catch(() => undefined), KEEPALIVE_MS);

  const work = async () => {
    try {
      await write("started", { cached: hit !== null });
      if (hit) {
        for (const part of hit.spec.parts) await write("part", part);
        await write("done", hit);
        return;
      }
      log("generation_requested", { token: p.caller.tokenHash, prompt: p.promptHash, stream: true });
      const result = await streamGenerate(ctx.config, ctx.deps, p.clean, (part) => write("part", part));
      const usd = await recordSpend(ctx, result.usage);
      const base = { token: p.caller.tokenHash, prompt: p.promptHash, stream: true, ms: ctx.deps.now() - ctx.started, usd };
      if (result.kind === "spec") {
        await ctx.store.putJson(p.cacheKey, result.spec, CACHE_TTL);
        const response: GenerateResponse = { spec: result.spec, cached: false, repaired: result.repaired, quality: result.quality };
        if (p.idem) await ctx.store.putJson(p.idem, response, IDEMPOTENCY_TTL);
        log(result.repaired ? "generation_repaired" : "generation_succeeded", { ...base, quality: result.quality.score });
        await write("done", response);
      } else if (result.kind === "declined") {
        log("prompt_refused", { ...base, stage: "model" });
        await write("error", { code: "content_refused", message: "EXPLODED explains how everyday machines and tools work. Try another object." });
      } else if (result.kind === "failed") {
        log("generation_failed", base);
        await write("error", { code: "generation_failed", message: "Couldn't build a clean model for that. Try rephrasing, or open a Library model." });
      } else {
        log("generation_failed", { ...base, reason: "upstream", status: result.status });
        await write("error", { code: "upstream_error", message: "The model service is busy. Try again in a minute." });
      }
    } catch (e) {
      log("unhandled_error", { path: "/generate/stream", name: e instanceof Error ? e.name : "unknown" });
      try {
        await write("error", { code: "upstream_error", message: "Something went wrong. Try again." });
      } catch {
        // Client went away.
      }
    } finally {
      clearInterval(keepalive);
      try {
        await writer.close();
      } catch {
        // Already closed by the client.
      }
    }
  };
  const done = work();
  ctx.deps.waitUntil?.(done);
  return new Response(readable, {
    status: 200,
    headers: { "content-type": "text/event-stream; charset=utf-8", "cache-control": "no-store", "x-content-type-options": "nosniff" },
  });
}

// ---- add-on endpoints: ask, what-if, rewrite, compare ----

async function paidTool<T>(ctx: Ctx, caller: Caller, name: string, cacheBasis: unknown, call: ToolCall<T>): Promise<Response> {
  const cacheKey = `ai:${name}:${await sha256Hex(`${JSON.stringify(cacheBasis)}|${ctx.config.model}`)}`;
  if (!ctx.evalMode) {
    const cached = await ctx.store.getJson<Record<string, unknown>>(cacheKey);
    if (cached) return json({ ...cached, cached: true });
  }
  const blocked = await guardPaid(ctx, caller, "ai");
  if (blocked) return blocked;
  const out = await runTool(ctx.config, ctx.deps, call);
  const usd = await recordSpend(ctx, out.usage);
  log(`${name}_${out.kind}`, { token: caller.tokenHash, usd, ms: ctx.deps.now() - ctx.started });
  if (out.kind === "ok") {
    const value = out.value as Record<string, unknown>;
    await ctx.store.putJson(cacheKey, value, CACHE_TTL);
    return json({ ...value, cached: false });
  }
  if (out.kind === "declined") return error("content_refused", "That's outside what EXPLODED explains.", 400);
  return upstreamOrFailed(out.kind === "failed" ? "failed" : "upstream_error");
}

async function parseWith<T>(ctx: Ctx, max: number, schema: { safeParse: (v: unknown) => { success: true; data: T } | { success: false } }): Promise<T | Response> {
  const body = await readBody(ctx.req, max);
  if (!body.ok) return body.res;
  const r = schema.safeParse(body.value);
  if (!r.success) return error("bad_request", "Request doesn't match the expected shape.", 400);
  return r.data;
}

function screenText(text: string): Response | null {
  const check = checkPrompt(text);
  if (!check.ok) return error(check.code, check.message, 400);
  const screen = screenPrompt(check.clean);
  return screen.allowed ? null : error("content_refused", screen.message, 400);
}

async function handleAsk(ctx: Ctx): Promise<Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const body = await parseWith(ctx, CONTEXT_BODY, AskRequest);
  if (body instanceof Response) return body;
  if (!body.context.parts.some((p) => p.id === body.partId)) return error("bad_request", "Unknown part.", 400);
  const screened = screenText(body.question);
  if (screened) return screened;
  return paidTool(ctx, caller, "ask", body, askCall(body.context, body.partId, body.question));
}

async function handleWhatIf(ctx: Ctx): Promise<Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const body = await parseWith(ctx, CONTEXT_BODY, WhatIfRequest);
  if (body instanceof Response) return body;
  if (!body.context.parts.some((p) => p.id === body.partId)) return error("bad_request", "Unknown part.", 400);
  if (body.scenario) {
    const screened = screenText(body.scenario);
    if (screened) return screened;
  }
  return paidTool(ctx, caller, "whatif", body, whatIfCall(body.context, body.partId, body.scenario));
}

async function handleRewrite(ctx: Ctx): Promise<Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const body = await parseWith(ctx, CONTEXT_BODY, RewriteRequest);
  if (body instanceof Response) return body;
  return paidTool(ctx, caller, "rewrite", body, rewriteCall(body.context, body.quiz, body.depth, body.language));
}

async function handleCompare(ctx: Ctx): Promise<Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const body = await parseWith(ctx, CONTEXT_BODY * 2, CompareRequest);
  if (body instanceof Response) return body;
  return paidTool(ctx, caller, "compare", body, compareCall(body.a, body.b));
}

// ---- remix ----

async function handleRemix(ctx: Ctx): Promise<Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const body = await parseWith(ctx, SPEC_BODY, RemixRequest);
  if (body instanceof Response) return body;
  const parsed = parseSpecValue(body.spec);
  if (parsed.kind !== "ok") return error("bad_request", "The model to remix isn't valid.", 400);
  const screened = screenText(body.instruction);
  if (screened) return screened;
  const cacheKey = `remix:${await sha256Hex(`${JSON.stringify(parsed.spec)}|${body.instruction.trim().toLowerCase()}|${ctx.config.model}`)}`;
  if (!ctx.evalMode) {
    const cached = await ctx.store.getJson<SceneSpec>(cacheKey);
    if (cached) return json({ spec: cached, cached: true, repaired: false, quality: checkGeometry(cached) });
  }
  const blocked = await guardPaid(ctx, caller, "generation");
  if (blocked) return blocked;
  const out = await generateSpec(ctx.config, ctx.deps, parsed.spec.prompt, { spec: parsed.spec, instruction: body.instruction });
  const usd = await recordSpend(ctx, out.usage);
  log(`remix_${out.kind}`, { token: caller.tokenHash, usd });
  if (out.kind === "spec") {
    await ctx.store.putJson(cacheKey, out.spec, CACHE_TTL);
    return json({ spec: out.spec, cached: false, repaired: out.repaired, quality: out.quality });
  }
  if (out.kind === "declined") return error("content_refused", "That change is outside what EXPLODED builds.", 400);
  return upstreamOrFailed(out.kind === "failed" ? "failed" : "upstream_error");
}

// ---- share codes ----

/** Every reader-facing string in a spec, for content screening. */
function specText(spec: SceneSpec): string {
  const parts = spec.parts.flatMap((p) => [p.name, p.function, p.failureEffect]);
  const quiz = spec.quiz.flatMap((q) => [q.question, ...q.options, q.explanation]);
  return [spec.title, spec.summary, ...parts, ...spec.steps.map((x) => x.caption), ...quiz, ...(spec.tour ?? []).map((t) => t.text)]
    .join(" ")
    .toLowerCase();
}

function newCode(rand: string): string {
  let code = "";
  for (let i = 0; i < 6; i++) code += SHARE_ALPHABET[parseInt(rand.slice(i * 2, i * 2 + 2), 16) % SHARE_ALPHABET.length];
  return code;
}

async function handleShareCreate(ctx: Ctx): Promise<Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const body = await parseWith(ctx, SPEC_BODY, ShareRequest);
  if (body instanceof Response) return body;
  const parsed = parseSpecValue(body.spec);
  if (parsed.kind !== "ok") return error("bad_request", "Only valid models can be shared.", 400);
  if (checkGeometry(parsed.spec).issues.some((i) => i.severity === "error")) return error("bad_request", "Only valid models can be shared.", 400);
  // A shared spec is client-supplied text other people will read: screen it like a prompt.
  if (!screenPrompt(specText(parsed.spec)).allowed) return error("content_refused", "That model can't be shared.", 400);
  if (!(await ctx.store.hit(`share:tok:${caller.tokenHash}:${ctx.day}`, ctx.config.sharesPerTokenPerDay, ctx.store.dayTtl()))) {
    return error("rate_limited", "You've shared the most models allowed today.", 429, { "retry-after": "3600" });
  }
  for (let attempt = 0; attempt < 5; attempt++) {
    const code = newCode(await sha256Hex(`${ctx.deps.uuid()}|${attempt}`));
    if ((await ctx.store.getJson(`share:${code}`)) === null) {
      if (!(await ctx.store.putJson(`share:${code}`, parsed.spec, SHARE_TTL))) break;
      log("share_created", { token: caller.tokenHash });
      return json({ code, expiresInDays: 90 });
    }
  }
  return error("upstream_error", "Couldn't make a code. Try again.", 503);
}

async function handleShareGet(ctx: Ctx, raw: string): Promise<Response> {
  const caller = await authorize(ctx);
  if (caller instanceof Response) return caller;
  const code = raw.toUpperCase().replace(/[\s-]/g, "");
  if (!/^[23456789ABCDEFGHJKMNPQRSTVWXYZ]{6}$/.test(code)) return error("not_found", "No model with that code.", 404);
  const spec = await ctx.store.getJson<SceneSpec>(`share:${code}`);
  if (!spec) return error("not_found", "No model with that code. Codes last 90 days.", 404);
  return json({ spec });
}

// ---- router ----

export async function handle(req: Request, env: Env, deps: Deps): Promise<Response> {
  const url = new URL(req.url);
  let config: Config;
  try {
    config = loadConfig(env);
  } catch (e) {
    if (e instanceof ConfigError) {
      log("misconfigured", { message: e.message });
      return error("misconfigured", "Server is not configured.", 500);
    }
    throw e;
  }
  const store = new Store(env.EXPLODED_KV, deps.sleep);
  if (url.pathname === "/health") {
    if (req.method !== "GET") return error("method_not_allowed", "Use GET.", 405, { allow: "GET" });
    return json({ ok: true, version: VERSION, model: config.model, kv: await store.ping() });
  }
  const started = deps.now();
  const evalHeader = req.headers.get("x-eval-key");
  const ctx: Ctx = {
    req,
    config,
    store,
    deps,
    ipHash: await sha256Hex(`ip:${clientIp(req)}`),
    day: utcDay(started),
    started,
    evalMode: config.evalKey !== null && evalHeader === config.evalKey,
  };
  const post: Record<string, (c: Ctx) => Promise<Response>> = {
    "/register": handleRegister,
    "/generate": handleGenerate,
    "/generate/stream": handleGenerateStream,
    "/ask": handleAsk,
    "/whatif": handleWhatIf,
    "/remix": handleRemix,
    "/rewrite": handleRewrite,
    "/compare": handleCompare,
    "/share": handleShareCreate,
  };
  try {
    const shareGet = url.pathname.match(/^\/share\/([^/]{1,16})$/);
    if (shareGet) {
      if (req.method !== "GET") return error("method_not_allowed", "Use GET.", 405, { allow: "GET" });
      return await handleShareGet(ctx, decodeURIComponent(shareGet[1] ?? ""));
    }
    const handler = post[url.pathname];
    if (handler) {
      if (req.method !== "POST") return error("method_not_allowed", "Use POST.", 405, { allow: "POST" });
      return await handler(ctx);
    }
  } catch (e) {
    if (e instanceof StoreBusyError) {
      log("store_busy", { path: url.pathname, counter: e.message });
      return error("upstream_error", "The service is busy. Try again in a minute.", 503, { "retry-after": "60" });
    }
    log("unhandled_error", { path: url.pathname, name: e instanceof Error ? e.name : "unknown" });
    return error("upstream_error", "Something went wrong. Try again.", 500);
  }
  return error("not_found", "Not found.", 404);
}

export const defaultDeps: Deps = {
  fetch: (input, init) => fetch(input, init),
  now: () => Date.now(),
  sleep: (ms) => new Promise((r) => setTimeout(r, ms)),
  uuid: () => crypto.randomUUID(),
};

export default {
  fetch(req: Request, env: Env, ctx?: { waitUntil(p: Promise<unknown>): void }): Promise<Response> {
    return handle(req, env, { ...defaultDeps, waitUntil: ctx ? (p) => ctx.waitUntil(p) : undefined });
  },
};
