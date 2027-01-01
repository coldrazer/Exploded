import { describe, expect, it } from "vitest";
import { issueToken, verifyToken } from "../src/crypto";
import { handle } from "../src/index";
import { fixtureJson, harness, postJson, req, toolReply, type Harness } from "./helpers";

async function register(h: Harness, ip?: string): Promise<string> {
  const res = await handle(postJson("/register", {}, undefined, ip), h.env, h.deps);
  expect(res.status).toBe(200);
  return ((await res.json()) as { token: string }).token;
}

async function generate(h: Harness, token: string, prompt: string, extra: Record<string, unknown> = {}, ip?: string) {
  const res = await handle(postJson("/generate", { prompt, ...extra }, token, ip), h.env, h.deps);
  const body = (await res.json()) as Record<string, unknown>;
  return { status: res.status, body, headers: res.headers };
}

const validSpec = () => fixtureJson("valid_base.json");

describe("health", () => {
  it("reports version, model and KV reachability", async () => {
    const h = harness();
    const res = await handle(req("/health"), h.env, h.deps);
    expect(res.status).toBe(200);
    expect(await res.json()).toEqual({ ok: true, version: "1.1.0", model: "claude-test", kv: true });
  });

  it("fails closed when a secret is missing", async () => {
    const h = harness({ ANTHROPIC_API_KEY: "" });
    const res = await handle(req("/health"), h.env, h.deps);
    expect(res.status).toBe(500);
    expect(((await res.json()) as { error: { code: string } }).error.code).toBe("misconfigured");
  });

  it("rejects a short signing key", async () => {
    const h = harness({ TOKEN_SIGNING_KEY: "short" });
    expect((await handle(req("/health"), h.env, h.deps)).status).toBe(500);
  });
});

describe("routing", () => {
  it("404s unknown paths and 405s wrong methods", async () => {
    const h = harness();
    expect((await handle(req("/nope"), h.env, h.deps)).status).toBe(404);
    expect((await handle(req("/generate"), h.env, h.deps)).status).toBe(405);
    expect((await handle(req("/register"), h.env, h.deps)).status).toBe(405);
  });
});

describe("tokens", () => {
  it("round trips and rejects tampering", async () => {
    const secret = "0123456789abcdef0123456789abcdef";
    const id = "00000000-0000-4000-8000-000000000001";
    const token = await issueToken(secret, id, 1700000000);
    expect(await verifyToken(secret, token)).toBe(id);
    expect(await verifyToken(`${secret}x`, token)).toBeNull();
    const [payload, sig] = token.split(".");
    expect(await verifyToken(secret, `${payload}x.${sig}`)).toBeNull();
    expect(await verifyToken(secret, "garbage")).toBeNull();
    expect(await verifyToken(secret, "a".repeat(400))).toBeNull();
  });

  it("limits registrations to 5 per IP per hour", async () => {
    const h = harness();
    for (let i = 0; i < 5; i++) await register(h);
    const res = await handle(postJson("/register", {}), h.env, h.deps);
    expect(res.status).toBe(429);
    h.clock.t += 2 * 60 * 60 * 1000;
    await register(h);
  });

  it("rejects /generate without a valid token", async () => {
    const h = harness();
    expect((await generate(h, "", "jet engine")).status).toBe(401);
    expect((await generate(h, "not.a-token", "jet engine")).status).toBe(401);
    expect(h.calls).toHaveLength(0);
  });
});

describe("generate", () => {
  it("validates the prompt before any paid call", async () => {
    const h = harness();
    const t = await register(h);
    expect((await generate(h, t, "ab")).status).toBe(400);
    expect((await generate(h, t, "a".repeat(201))).status).toBe(400);
    expect((await generate(h, t, "jet\u0000engine")).status).toBe(400);
    const notString = await handle(postJson("/generate", { prompt: 42 }, t), h.env, h.deps);
    expect(notString.status).toBe(400);
    expect(h.calls).toHaveLength(0);
  });

  it("refuses blocked topics without calling the model", async () => {
    const h = harness();
    const t = await register(h);
    const r = await generate(h, t, "how does a pistol work");
    expect(r.status).toBe(400);
    expect((r.body.error as { code: string }).code).toBe("content_refused");
    expect(h.calls).toHaveLength(0);
  });

  it("rejects oversized and non-JSON bodies", async () => {
    const h = harness();
    const t = await register(h);
    const big = await handle(postJson("/generate", { prompt: "x".repeat(5000) }, t), h.env, h.deps);
    expect(big.status).toBe(413);
    const bad = await handle(
      req("/generate", { method: "POST", body: "{nope", headers: { authorization: `Bearer ${t}` } }),
      h.env,
      h.deps,
    );
    expect(bad.status).toBe(400);
  });

  it("returns a spec, forces a tool call, and sets server-owned fields", async () => {
    const h = harness();
    const t = await register(h);
    const spec = { ...validSpec(), id: "Not-Valid", prompt: "model-written prompt" };
    h.replies.push(toolReply("emit_scene_spec", spec));
    const r = await generate(h, t, "  How does a   flashlight work? ");
    expect(r.status).toBe(200);
    expect(r.body.cached).toBe(false);
    expect(r.body.repaired).toBe(false);
    const out = r.body.spec as Record<string, unknown>;
    expect(out.prompt).toBe("How does a flashlight work?");
    expect(out.id).toBe("flashlight");
    const call = h.calls[0]!;
    expect(call.url).toBe("https://api.anthropic.com/v1/messages");
    expect(call.body.model).toBe("claude-test");
    // Claude Sonnet 5.5 and later answer a forced tool_choice ("any" or "tool") with a 400.
    expect(call.body.tool_choice).toEqual({ type: "auto", disable_parallel_tool_use: true });
    expect(call.body.output_config).toEqual({ effort: "low" });
    expect((call.body.tools as Array<{ name: string }>).map((x) => x.name)).toEqual(["emit_scene_spec", "decline_request"]);
  });

  it("serves the second identical prompt from cache without a paid call", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    await generate(h, t, "How does a flashlight work?");
    const second = await generate(h, t, "how does a FLASHLIGHT   work?");
    expect(second.status).toBe(200);
    expect(second.body.cached).toBe(true);
    expect(h.calls).toHaveLength(1);
    const spend = JSON.parse((await h.kv.get("spend:2026-12-10"))!) as { requests: number };
    expect(spend.requests).toBe(1);
  });

  it("repairs a spec that breaks a rule, once", async () => {
    const h = harness();
    const t = await register(h);
    const broken = validSpec();
    (broken.parts as Array<Record<string, unknown>>)[1]!.explodeDistance = 3;
    h.replies.push(toolReply("emit_scene_spec", broken));
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    const r = await generate(h, t, "flashlight");
    expect(r.status).toBe(200);
    expect(r.body.repaired).toBe(true);
    expect(h.calls).toHaveLength(2);
    const repairMessages = h.calls[1]!.body.messages as Array<{ role: string; content: unknown }>;
    const last = repairMessages.at(-1)!;
    expect(JSON.stringify(last.content)).toContain("parts[1].explodeDistance");
    expect(h.calls[1]!.body.tool_choice).toEqual({ type: "auto", disable_parallel_tool_use: true });
  });

  it("fails with 422 when the repair is still invalid, and does not cache it", async () => {
    const h = harness();
    const t = await register(h);
    const broken = validSpec();
    broken.quiz = [];
    h.replies.push(toolReply("emit_scene_spec", broken));
    h.replies.push(toolReply("emit_scene_spec", broken));
    const r = await generate(h, t, "flashlight");
    expect(r.status).toBe(422);
    expect((r.body.error as { code: string }).code).toBe("generation_failed");
    expect([...h.kv.store.keys()].some((k) => k.startsWith("cache:"))).toBe(false);
  });

  it("maps a model decline to content_refused", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("decline_request", { reason: "Not an object." }));
    const r = await generate(h, t, "write me a poem");
    expect(r.status).toBe(400);
    expect((r.body.error as { code: string }).code).toBe("content_refused");
  });

  it("retries overloaded responses with backoff, then succeeds", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push({ status: 529, body: { type: "error" } });
    h.replies.push({ status: 503, body: { type: "error" } });
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    const r = await generate(h, t, "flashlight");
    expect(r.status).toBe(200);
    expect(h.calls).toHaveLength(3);
  });

  it("gives up after two retries with a 502", async () => {
    const h = harness();
    const t = await register(h);
    for (let i = 0; i < 3; i++) h.replies.push({ status: 529, body: { type: "error" } });
    const r = await generate(h, t, "flashlight");
    expect(r.status).toBe(502);
    expect(h.calls).toHaveLength(3);
  });

  it("does not retry a 400 from the API", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push({ status: 400, body: { type: "error" } });
    const r = await generate(h, t, "flashlight");
    expect(r.status).toBe(502);
    expect(h.calls).toHaveLength(1);
  });

  it("does not repeat a request that timed out, and counts what it may have cost", async () => {
    const h = harness();
    const t = await register(h);
    let calls = 0;
    h.deps.fetch = (async () => {
      calls++;
      throw new DOMException("timed out", "TimeoutError");
    }) as typeof fetch;
    expect((await generate(h, t, "flashlight")).status).toBe(502);
    expect(calls).toBe(1);
    const spend = JSON.parse((await h.kv.get("spend:2026-12-10"))!) as { usd: number };
    expect(spend.usd).toBeGreaterThan(0.2);
  });

  it("asks again when output is cut off at max_tokens", async () => {
    const h = harness();
    const t = await register(h);
    const cut = toolReply("emit_scene_spec", { title: "partial" });
    cut.body.stop_reason = "max_tokens";
    h.replies.push(cut);
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    const r = await generate(h, t, "flashlight");
    expect(r.status).toBe(200);
    expect(h.calls).toHaveLength(2);
    // A tool call replayed without a result is rejected, so the second attempt starts over.
    const retry = h.calls[1]!.body.messages as Array<{ role: string; content: unknown }>;
    expect(retry).toHaveLength(1);
    expect(String(retry[0]!.content)).toContain("cut off");
  });

  it("asks again when the model answers in text, and treats a refusal as declined", async () => {
    const h = harness();
    const t = await register(h);
    const text = toolReply("emit_scene_spec", {});
    text.body.stop_reason = "end_turn";
    h.replies.push({ status: 200, body: { ...text.body, content: [{ type: "text", text: "Here is a flashlight." }] } });
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    expect((await generate(h, t, "flashlight")).status).toBe(200);
    h.replies.push({ status: 200, body: { ...text.body, stop_reason: "refusal", content: [] } });
    const refused = await generate(h, t, "toaster");
    expect(refused.status).toBe(400);
    expect((refused.body.error as { code: string }).code).toBe("content_refused");
  });

  it("returns the same response for a repeated idempotency key without a second call", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    const a = await generate(h, t, "flashlight", { idempotencyKey: "abc12345-0001" });
    const b = await generate(h, t, "flashlight", { idempotencyKey: "abc12345-0001" });
    expect(b.body).toEqual(a.body);
    expect(h.calls).toHaveLength(1);
  });
});

describe("limits and spend cap", () => {
  /** KV refuses writes to keys that start with [prefix], [times] times. */
  function refuseWrites(h: Harness, prefix: string, times: number) {
    const put = h.kv.put.bind(h.kv);
    h.kv.put = async (key, value, opts) => {
      if (key.startsWith(prefix) && times-- > 0) throw new Error("KV PUT failed: 429 Too Many Requests");
      return put(key, value, opts);
    };
  }

  it("delivers a paid answer and records its cost when KV refuses the first write", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    refuseWrites(h, "spend:", 1);
    expect((await generate(h, t, "flashlight")).status).toBe(200);
    expect(JSON.parse((await h.kv.get("spend:2026-12-10"))!)).toMatchObject({ requests: 1 });
  });

  it("delivers a paid answer even when its cost and cache entry can't be stored", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    refuseWrites(h, "spend:", 99);
    refuseWrites(h, "cache:", 99);
    expect((await generate(h, t, "flashlight")).status).toBe(200);
  });

  it("makes no paid call when a limit can't be counted", async () => {
    const h = harness();
    const t = await register(h);
    refuseWrites(h, "gen:", 99);
    expect((await generate(h, t, "flashlight")).status).toBe(503);
    expect(h.calls).toHaveLength(0);
  });

  it("a burst of 200 prompts from one token gets 429 after 20, with no extra API calls", async () => {
    const h = harness();
    const t = await register(h);
    for (let i = 0; i < 20; i++) h.replies.push(toolReply("emit_scene_spec", validSpec(), { input_tokens: 10, output_tokens: 10 }));
    const statuses: number[] = [];
    for (let i = 0; i < 200; i++) statuses.push((await generate(h, t, `object number ${i}`)).status);
    expect(statuses.filter((s) => s === 200)).toHaveLength(20);
    expect(statuses.filter((s) => s === 429)).toHaveLength(180);
    expect(h.calls).toHaveLength(20);
  });

  it("limits generations per IP across tokens", async () => {
    const h = harness({ GENERATIONS_PER_IP_PER_DAY: "3", GENERATIONS_PER_TOKEN_PER_DAY: "100" });
    const t1 = await register(h);
    const t2 = await register(h);
    for (let i = 0; i < 3; i++) h.replies.push(toolReply("emit_scene_spec", validSpec(), { input_tokens: 1, output_tokens: 1 }));
    expect((await generate(h, t1, "object a")).status).toBe(200);
    expect((await generate(h, t2, "object b")).status).toBe(200);
    expect((await generate(h, t1, "object c")).status).toBe(200);
    expect((await generate(h, t2, "object d")).status).toBe(429);
    expect(h.calls).toHaveLength(3);
  });

  it("trips the spend cap, returns generation_paused, and still serves cache hits", async () => {
    // 2000 in + 3000 out at 3/15 USD per MTok = 0.051 USD per call; cap 0.1 trips after 2 calls.
    const h = harness({ DAILY_USD_CAP: "0.1" });
    const t = await register(h);
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    expect((await generate(h, t, "flashlight")).status).toBe(200);
    expect((await generate(h, t, "lantern")).status).toBe(200);
    const paused = await generate(h, t, "camera lens");
    expect(paused.status).toBe(503);
    expect((paused.body.error as { code: string }).code).toBe("generation_paused");
    expect(paused.headers.get("retry-after")).toBe("3600");
    expect((await generate(h, t, "flashlight")).body.cached).toBe(true);
    expect(h.calls).toHaveLength(2);
    // Next UTC day the budget resets.
    h.clock.t += 24 * 60 * 60 * 1000;
    h.replies.push(toolReply("emit_scene_spec", validSpec()));
    expect((await generate(h, t, "camera lens")).status).toBe(200);
  });
});
