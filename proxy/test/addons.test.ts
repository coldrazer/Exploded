import { readFileSync, readdirSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { checkGeometry } from "../src/geometry";
import { handle } from "../src/index";
import { parseSpecText, type SceneSpec } from "../src/schema";
import { PartExtractor, SseParser } from "../src/stream";
import { fixtureJson, harness, postJson, readSse, repoRoot, req, streamReply, toolReply, type Harness } from "./helpers";

async function register(h: Harness): Promise<string> {
  const res = await handle(postJson("/register", {}), h.env, h.deps);
  return ((await res.json()) as { token: string }).token;
}

async function call(h: Harness, path: string, body: unknown, token: string, headers: Record<string, string> = {}) {
  const r = postJson(path, body, token);
  for (const [k, v] of Object.entries(headers)) r.headers.set(k, v);
  const res = await handle(r, h.env, h.deps);
  return { status: res.status, body: (await res.json()) as Record<string, unknown> };
}

const spec = () => fixtureJson("valid_base.json") as unknown as SceneSpec;

function context(s: SceneSpec = spec(), focus?: string) {
  return {
    title: s.title,
    summary: s.summary,
    parts: s.parts.map((p) => ({
      id: p.id,
      name: p.name,
      primitive: p.primitive,
      function: p.function,
      ...(p.id === focus ? { failureEffect: p.failureEffect } : {}),
      ...(p.parentId ? { parentId: p.parentId } : {}),
    })),
    steps: s.steps.map((x) => x.caption),
    ...(focus ? { focusPartId: focus } : {}),
  };
}

describe("geometry checker parity with the Kotlin domain", () => {
  const dir = resolve(repoRoot, "schema", "fixtures", "geometry");
  const cases = JSON.parse(readFileSync(resolve(dir, "manifest.json"), "utf8")) as Array<{ file: string; codes: string[] }>;
  for (const c of cases) {
    it(c.file, () => {
      const parsed = parseSpecText(readFileSync(resolve(dir, c.file), "utf8"));
      if (parsed.kind !== "ok") throw new Error(`${c.file} invalid`);
      const codes = [...new Set(checkGeometry(parsed.spec).issues.map((i) => i.code))].sort();
      expect(codes).toEqual(c.codes);
    });
  }
  it("curated models have no geometry errors", () => {
    const cdir = resolve(repoRoot, "app", "src", "main", "assets", "curated");
    for (const f of readdirSync(cdir).filter((x) => x.endsWith(".json") && x !== "index.json")) {
      const parsed = parseSpecText(readFileSync(resolve(cdir, f), "utf8"));
      if (parsed.kind !== "ok") throw new Error(f);
      const report = checkGeometry(parsed.spec);
      expect(report.issues.filter((i) => i.severity === "error"), f).toEqual([]);
      expect(report.score, f).toBeGreaterThanOrEqual(60);
    }
  });
});

describe("generate with quality", () => {
  it("returns a quality report and repairs geometry errors", async () => {
    const h = harness();
    const t = await register(h);
    const dup = spec();
    dup.parts.push({ ...dup.parts[1]!, id: "battery_c", name: "Battery C" });
    h.replies.push(toolReply("emit_scene_spec", dup));
    h.replies.push(toolReply("emit_scene_spec", spec()));
    const r = await call(h, "/generate", { prompt: "flashlight" }, t);
    expect(r.status).toBe(200);
    expect(r.body.repaired).toBe(true);
    expect((r.body.quality as { score: number }).score).toBe(100);
    const repair = JSON.stringify(h.calls[1]!.body.messages);
    expect(repair).toContain("identical and in the same place");
  });

  it("eval key bypasses cache reads and token limits but not the spend cap", async () => {
    const evalKey = "e".repeat(32);
    const h = harness({ EVAL_KEY: evalKey, GENERATIONS_PER_TOKEN_PER_DAY: "1" });
    const t = await register(h);
    for (let i = 0; i < 3; i++) h.replies.push(toolReply("emit_scene_spec", spec(), { input_tokens: 1, output_tokens: 1 }));
    const first = await call(h, "/generate", { prompt: "flashlight" }, t, { "x-eval-key": evalKey });
    expect(first.body.cached).toBe(false);
    expect(first.body.usage).toEqual({ inputTokens: 1, outputTokens: 1, usd: expect.any(Number) });
    expect((await call(h, "/generate", { prompt: "flashlight" }, t, { "x-eval-key": evalKey })).body.cached).toBe(false);
    expect((await call(h, "/generate", { prompt: "lantern" }, t, { "x-eval-key": evalKey })).status).toBe(200);
    expect(h.calls).toHaveLength(3);
    // Eval calls didn't use the token budget (1): one normal call still fits, then a wrong key gets 429.
    h.replies.push(toolReply("emit_scene_spec", spec(), { input_tokens: 1, output_tokens: 1 }));
    const normal = await call(h, "/generate", { prompt: "toaster" }, t);
    expect(normal.status).toBe(200);
    expect(normal.body.usage).toBeUndefined();
    expect((await call(h, "/generate", { prompt: "kettle" }, t, { "x-eval-key": "wrong" })).status).toBe(429);
    const capped = harness({ EVAL_KEY: evalKey, DAILY_USD_CAP: "0" });
    const t2 = await register(capped);
    expect((await call(capped, "/generate", { prompt: "flashlight" }, t2, { "x-eval-key": evalKey })).status).toBe(503);
  });
});

describe("ask the part", () => {
  it("answers, filters unknown mentions, and caches", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("answer_question", { answer: "It reflects light.", mentionedPartIds: ["led", "ghost", "led"] }, { input_tokens: 10, output_tokens: 10 }));
    const body = { context: context(spec(), "reflector"), partId: "reflector", question: "Why is it shiny?" };
    const a = await call(h, "/ask", body, t);
    expect(a.status).toBe(200);
    expect(a.body).toEqual({ answer: "It reflects light.", mentionedPartIds: ["led"], cached: false });
    const b = await call(h, "/ask", body, t);
    expect(b.body.cached).toBe(true);
    expect(h.calls).toHaveLength(1);
    expect(h.calls[0]!.body.tool_choice).toEqual({ type: "auto", disable_parallel_tool_use: true });
    expect(h.calls[0]!.body.system).toContain("answer_question");
  });

  it("rejects unknown parts, bad shapes and blocked topics before paying", async () => {
    const h = harness();
    const t = await register(h);
    expect((await call(h, "/ask", { context: context(), partId: "ghost", question: "why?" }, t)).status).toBe(400);
    expect((await call(h, "/ask", { context: { title: "x" }, partId: "led", question: "why?" }, t)).status).toBe(400);
    expect((await call(h, "/ask", { context: context(), partId: "led", question: "is this like a gun" }, t)).status).toBe(400);
    expect(h.calls).toHaveLength(0);
  });

  it("enforces the per-token AI call budget", async () => {
    const h = harness({ AI_CALLS_PER_TOKEN_PER_DAY: "2" });
    const t = await register(h);
    for (let i = 0; i < 2; i++) h.replies.push(toolReply("answer_question", { answer: `a${i}` }, { input_tokens: 1, output_tokens: 1 }));
    const statuses: number[] = [];
    for (let i = 0; i < 3; i++) statuses.push((await call(h, "/ask", { context: context(), partId: "led", question: `question ${i}` }, t)).status);
    expect(statuses).toEqual([200, 200, 429]);
  });
});

describe("what-if failure chain", () => {
  it("repairs a chain that doesn't start with the failed part and drops unknown ids", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("emit_failure_chain", { summary: "Dark.", links: [{ partId: "led", effect: "No light." }] }));
    h.replies.push(
      toolReply("emit_failure_chain", {
        summary: "Dark.",
        links: [
          { partId: "battery_a", effect: "Voltage drops." },
          { partId: "ghost", effect: "?" },
          { partId: "led", effect: "No light." },
        ],
      }),
    );
    const r = await call(h, "/whatif", { context: context(), partId: "battery_a" }, t);
    expect(r.status).toBe(200);
    expect((r.body.links as Array<{ partId: string }>).map((l) => l.partId)).toEqual(["battery_a", "led"]);
    expect(JSON.stringify(h.calls[1]!.body.messages)).toContain("must be 'battery_a'");
  });
});

describe("rewrite for depth and language", () => {
  const s = spec();
  const quiz = s.quiz.map((q) => ({ question: q.question, options: q.options, explanation: q.explanation }));
  const texts = (ids = s.parts.map((p) => p.id)) => ({
    title: "Linterna",
    summary: "Una linterna.",
    parts: ids.map((id) => ({ id, name: `n ${id}`, function: "f", failureEffect: "x" })),
    steps: s.steps.map(() => "paso"),
    quiz: quiz.map(() => ({ question: "¿q?", options: ["a", "b", "c", "d"], explanation: "e" })),
  });

  it("repairs a rewrite that drops a part, then returns it", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("emit_texts", texts(s.parts.slice(1).map((p) => p.id))));
    h.replies.push(toolReply("emit_texts", texts()));
    const r = await call(h, "/rewrite", { context: context(), quiz, depth: "kid", language: "es" }, t);
    expect(r.status).toBe(200);
    expect(r.body.title).toBe("Linterna");
    expect(JSON.stringify(h.calls[0]!.body.system)).toContain("Spanish");
  });

  it("rejects unknown languages", async () => {
    const h = harness();
    const t = await register(h);
    expect((await call(h, "/rewrite", { context: context(), quiz, depth: "kid", language: "xx" }, t)).status).toBe(400);
  });
});

describe("compare", () => {
  it("returns a comparison", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(toolReply("emit_comparison", { summary: "Both make light.", similarities: ["Batteries"], differences: ["One is bigger."] }));
    const r = await call(h, "/compare", { a: context(), b: context() }, t);
    expect(r.status).toBe(200);
    expect(r.body.differences).toEqual(["One is bigger."]);
  });
});

describe("remix", () => {
  it("rejects invalid models and returns the edited spec, cached on repeat", async () => {
    const h = harness();
    const t = await register(h);
    expect((await call(h, "/remix", { spec: { nope: true }, instruction: "make it bigger" }, t)).status).toBe(400);
    const edited = { ...spec(), title: "Big flashlight" };
    h.replies.push(toolReply("emit_scene_spec", edited));
    const a = await call(h, "/remix", { spec: spec(), instruction: "Make it bigger" }, t);
    expect(a.status).toBe(200);
    expect((a.body.spec as SceneSpec).title).toBe("Big flashlight");
    expect((a.body.spec as SceneSpec).prompt).toBe(spec().prompt);
    expect(JSON.stringify(h.calls[0]!.body.messages)).toContain("Make it bigger");
    const b = await call(h, "/remix", { spec: spec(), instruction: "make it BIGGER " }, t);
    expect(b.body.cached).toBe(true);
    expect(h.calls).toHaveLength(1);
  });
});

describe("share codes", () => {
  it("creates a 6-character code and opens it again", async () => {
    const h = harness();
    const t = await register(h);
    const r = await call(h, "/share", { spec: spec() }, t);
    expect(r.status).toBe(200);
    const code = r.body.code as string;
    expect(code).toMatch(/^[23456789ABCDEFGHJKMNPQRSTVWXYZ]{6}$/);
    const get = await handle(req(`/share/${code.toLowerCase().slice(0, 3)}-${code.slice(3)}`, { headers: { authorization: `Bearer ${t}` } }), h.env, h.deps);
    expect(get.status).toBe(200);
    expect(((await get.json()) as { spec: SceneSpec }).spec.title).toBe("Flashlight");
    expect(h.calls).toHaveLength(0);
  });

  it("404s unknown codes, rejects invalid models and limits shares", async () => {
    const h = harness({ SHARES_PER_TOKEN_PER_DAY: "1" });
    const t = await register(h);
    const auth = { headers: { authorization: `Bearer ${t}` } };
    expect((await handle(req("/share/ZZZZZZ", auth), h.env, h.deps)).status).toBe(404);
    expect((await handle(req("/share/O0O0O0", auth), h.env, h.deps)).status).toBe(404);
    expect((await call(h, "/share", { spec: { title: "x" } }, t)).status).toBe(400);
    const tampered = spec();
    tampered.parts[0]!.function = "Holds the parts of a gun together.";
    expect((await call(h, "/share", { spec: tampered }, t)).body).toEqual({ error: { code: "content_refused", message: expect.any(String) } });
    expect((await call(h, "/share", { spec: spec() }, t)).status).toBe(200);
    expect((await call(h, "/share", { spec: spec() }, t)).status).toBe(429);
    expect((await handle(req("/share/ZZZZZZ"), h.env, h.deps)).status).toBe(401);
  });
});

describe("streaming build", () => {
  it("extracts parts across tiny chunks, ignoring braces inside strings", () => {
    const s = spec();
    s.parts[0]!.function = 'Tricky {"braces"} and [brackets] \\" inside';
    const text = JSON.stringify(s);
    const x = new PartExtractor();
    const found: unknown[] = [];
    for (let i = 0; i < text.length; i += 3) found.push(...x.push(text.slice(i, i + 3)));
    expect(found).toHaveLength(s.parts.length);
    expect((found[0] as { function: string }).function).toBe(s.parts[0]!.function);
    expect(JSON.parse(x.text)).toEqual(s);
  });

  it("ignores objects outside the top-level parts array", () => {
    const x = new PartExtractor();
    const out = x.push(JSON.stringify({ motion: { drivers: [{ partId: "a" }] }, parts: [{ id: "p1" }], steps: [{ partIds: ["p1"] }] }));
    expect(out).toEqual([{ id: "p1" }]);
  });

  it("parses server-sent events split anywhere", () => {
    const p = new SseParser();
    const raw = "event: a\ndata: {\"x\":1}\n\nevent: b\r\ndata: 2\r\n\r\n";
    const out: Array<{ event: string; data: string }> = [];
    for (const ch of raw) out.push(...p.push(ch));
    expect(out).toEqual([{ event: "a", data: '{"x":1}' }, { event: "b", data: "2" }]);
  });

  it("streams parts, then a validated done event, and caches it", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(streamReply("emit_scene_spec", spec(), { chunk: 11 }));
    const res = await handle(postJson("/generate/stream", { prompt: "flashlight" }, t), h.env, h.deps);
    expect(res.headers.get("content-type")).toContain("text/event-stream");
    const events = await readSse(res);
    expect(events[0]!.event).toBe("started");
    expect(events.filter((e) => e.event === "part")).toHaveLength(5);
    const done = events.at(-1)!;
    expect(done.event).toBe("done");
    expect((done.data.spec as SceneSpec).parts).toHaveLength(5);
    expect(h.calls[0]!.body.stream).toBe(true);
    const spend = JSON.parse((await h.kv.get("spend:2026-12-10"))!) as { usd: number };
    expect(spend.usd).toBeGreaterThan(0);
    // Second time: cache, parts replayed, no paid call.
    const again = await readSse(await handle(postJson("/generate/stream", { prompt: "Flashlight" }, t), h.env, h.deps));
    expect(again.filter((e) => e.event === "part")).toHaveLength(5);
    expect((again.at(-1)!.data as { cached: boolean }).cached).toBe(true);
    expect(h.calls).toHaveLength(1);
  });

  it("repairs an invalid streamed spec without streaming", async () => {
    const h = harness();
    const t = await register(h);
    const broken = spec();
    broken.quiz = [];
    h.replies.push(streamReply("emit_scene_spec", broken));
    h.replies.push(toolReply("emit_scene_spec", spec()));
    const events = await readSse(await handle(postJson("/generate/stream", { prompt: "flashlight" }, t), h.env, h.deps));
    const done = events.at(-1)!;
    expect(done.event).toBe("done");
    expect(done.data.repaired).toBe(true);
    expect(h.calls[1]!.body.stream).toBeUndefined();
  });

  it("streams parts eagerly and repairs a streamed answer that never called the tool", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push({ status: 200, raw: 'event: message_delta\ndata: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":5}}\n\n' });
    h.replies.push(toolReply("emit_scene_spec", spec()));
    const events = await readSse(await handle(postJson("/generate/stream", { prompt: "flashlight" }, t), h.env, h.deps));
    expect(events.at(-1)!.event).toBe("done");
    expect((h.calls[0]!.body.tools as Array<Record<string, unknown>>)[0]!.eager_input_streaming).toBe(true);
  });

  it("ends a stalled stream and counts the tokens it already wrote", async () => {
    const h = harness();
    const t = await register(h);
    h.deps.streamIdleMs = 20;
    const half = streamReply("emit_scene_spec", spec()).raw.split("event: content_block_stop")[0]!;
    h.deps.fetch = (async () =>
      new Response(new ReadableStream({ start: (c) => c.enqueue(new TextEncoder().encode(half)) }))) as typeof fetch;
    const events = await readSse(await handle(postJson("/generate/stream", { prompt: "flashlight" }, t), h.env, h.deps));
    expect(events.some((e) => e.event === "part")).toBe(true);
    expect((events.at(-1)!.data as { code: string }).code).toBe("upstream_error");
    const spend = JSON.parse((await h.kv.get("spend:2026-12-10"))!) as { usd: number };
    expect(spend.usd).toBeGreaterThan(0.01);
  });

  it("stops and counts a stream when the app disconnects", async () => {
    const h = harness();
    const t = await register(h);
    let stopped = false;
    const reply = new TextEncoder().encode(streamReply("emit_scene_spec", spec()).raw);
    h.deps.fetch = (async () =>
      new Response(new ReadableStream({ start: (c) => c.enqueue(reply), cancel: () => void (stopped = true) }))) as typeof fetch;
    let work: Promise<unknown> = Promise.resolve();
    h.deps.waitUntil = (p) => void (work = p);
    const res = await handle(postJson("/generate/stream", { prompt: "flashlight" }, t), h.env, h.deps);
    const reader = res.body!.getReader();
    await reader.read();
    await reader.cancel();
    await work;
    expect(stopped).toBe(true);
    const spend = JSON.parse((await h.kv.get("spend:2026-12-10"))!) as { usd: number };
    expect(spend.usd).toBeGreaterThan(0);
  });

  it("reports declines and upstream failures as error events", async () => {
    const h = harness();
    const t = await register(h);
    h.replies.push(streamReply("decline_request", { reason: "no" }));
    const declined = await readSse(await handle(postJson("/generate/stream", { prompt: "write a poem" }, t), h.env, h.deps));
    expect(declined.at(-1)).toEqual({ event: "error", data: { code: "content_refused", message: expect.any(String) } });
    for (let i = 0; i < 3; i++) h.replies.push({ status: 529, body: {} });
    const busy = await readSse(await handle(postJson("/generate/stream", { prompt: "toaster" }, t), h.env, h.deps));
    expect((busy.at(-1)!.data as { code: string }).code).toBe("upstream_error");
  });

  it("still applies auth and limits before opening a stream", async () => {
    const h = harness({ DAILY_USD_CAP: "0" });
    const t = await register(h);
    expect((await handle(postJson("/generate/stream", { prompt: "flashlight" }), h.env, h.deps)).status).toBe(401);
    expect((await handle(postJson("/generate/stream", { prompt: "flashlight" }, t), h.env, h.deps)).status).toBe(503);
  });
});
