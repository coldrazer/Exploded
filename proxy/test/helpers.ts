import { readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import type { Deps } from "../src/claude";
import type { Env } from "../src/env";

export const repoRoot = resolve(dirname(fileURLToPath(import.meta.url)), "..", "..");

export function fixture(name: string): string {
  return readFileSync(resolve(repoRoot, "schema", "fixtures", name), "utf8");
}

export function fixtureJson(name: string): Record<string, unknown> {
  return JSON.parse(fixture(name)) as Record<string, unknown>;
}

/** In-memory stand-in for Workers KV with TTL support driven by the injected clock. */
export class FakeKV {
  store = new Map<string, { value: string; expiresAt: number | null }>();
  constructor(private readonly now: () => number) {}

  async get(key: string): Promise<string | null> {
    const hit = this.store.get(key);
    if (!hit) return null;
    if (hit.expiresAt !== null && hit.expiresAt <= this.now()) {
      this.store.delete(key);
      return null;
    }
    return hit.value;
  }

  async put(key: string, value: string, opts?: { expirationTtl?: number }): Promise<void> {
    this.store.set(key, { value, expiresAt: opts?.expirationTtl ? this.now() + opts.expirationTtl * 1000 : null });
  }
}

export interface Harness {
  env: Env;
  deps: Deps;
  kv: FakeKV;
  calls: Array<{ url: string; body: Record<string, unknown> }>;
  clock: { t: number };
  /** Queue of responses the fake Anthropic API returns, in order. */
  replies: Array<{ status: number; body?: unknown; raw?: string }>;
}

export function harness(overrides: Partial<Env> = {}): Harness {
  const clock = { t: Date.parse("2026-12-10T12:00:00Z") };
  const kv = new FakeKV(() => clock.t);
  const calls: Harness["calls"] = [];
  const replies: Harness["replies"] = [];
  let n = 0;
  const deps: Deps = {
    now: () => clock.t,
    sleep: async (ms) => {
      clock.t += ms;
    },
    uuid: () => {
      n++;
      return `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`;
    },
    fetch: async (input, init) => {
      const url = typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
      const body = JSON.parse(String(init?.body ?? "{}")) as Record<string, unknown>;
      calls.push({ url, body });
      const next = replies.shift();
      if (!next) throw new Error("fake Anthropic API: no reply queued");
      if (next.raw !== undefined) {
        return new Response(next.raw, { status: next.status, headers: { "content-type": "text/event-stream" } });
      }
      return new Response(next.body === undefined ? "" : JSON.stringify(next.body), {
        status: next.status,
        headers: { "content-type": "application/json" },
      });
    },
  };
  const env: Env = {
    EXPLODED_KV: kv as unknown as KVNamespace,
    ANTHROPIC_API_KEY: "test-key",
    TOKEN_SIGNING_KEY: "0123456789abcdef0123456789abcdef-test",
    MODEL: "claude-test",
    DAILY_USD_CAP: "5",
    INPUT_USD_PER_MTOK: "3",
    OUTPUT_USD_PER_MTOK: "15",
    ...overrides,
  };
  return { env, deps, kv, calls, clock, replies };
}

export function toolReply(name: string, input: unknown, usage = { input_tokens: 2000, output_tokens: 3000 }) {
  return {
    status: 200,
    body: {
      id: "msg_test",
      type: "message",
      role: "assistant",
      stop_reason: "tool_use",
      content: [{ type: "tool_use", id: "toolu_1", name, input }],
      usage,
    },
  };
}

export function req(path: string, init: RequestInit & { ip?: string } = {}): Request {
  const headers = new Headers(init.headers);
  headers.set("cf-connecting-ip", init.ip ?? "203.0.113.7");
  return new Request(`https://proxy.test${path}`, { ...init, headers });
}

export function postJson(path: string, body: unknown, token?: string, ip?: string): Request {
  const headers: Record<string, string> = { "content-type": "application/json" };
  if (token) headers.authorization = `Bearer ${token}`;
  return req(path, { method: "POST", body: JSON.stringify(body), headers, ...(ip ? { ip } : {}) });
}

/** An Anthropic streaming response that calls [name] with [input], split into small JSON deltas. */
export function streamReply(name: string, input: unknown, opts: { chunk?: number; stopReason?: string } = {}) {
  const text = JSON.stringify(input);
  const size = opts.chunk ?? 37;
  const events: Array<[string, unknown]> = [
    ["message_start", { type: "message_start", message: { usage: { input_tokens: 2000 } } }],
    ["content_block_start", { type: "content_block_start", index: 0, content_block: { type: "tool_use", id: "toolu_s", name, input: {} } }],
  ];
  for (let i = 0; i < text.length; i += size) {
    events.push(["content_block_delta", { type: "content_block_delta", index: 0, delta: { type: "input_json_delta", partial_json: text.slice(i, i + size) } }]);
  }
  events.push(["content_block_stop", { type: "content_block_stop", index: 0 }]);
  events.push(["message_delta", { type: "message_delta", delta: { stop_reason: opts.stopReason ?? "tool_use" }, usage: { output_tokens: 3000 } }]);
  events.push(["message_stop", { type: "message_stop" }]);
  return { status: 200, raw: events.map(([e, d]) => `event: ${e}\ndata: ${JSON.stringify(d)}\n\n`).join("") };
}

/** Reads a server-sent-events response into its events. */
export async function readSse(res: Response): Promise<Array<{ event: string; data: Record<string, unknown> }>> {
  const text = await res.text();
  return text
    .split("\n\n")
    .filter((b) => b.trim().length > 0)
    .map((block) => {
      const event = block.match(/^event: (.*)$/m)?.[1] ?? "message";
      const data = JSON.parse(block.match(/^data: (.*)$/m)?.[1] ?? "{}") as Record<string, unknown>;
      return { event, data };
    });
}
