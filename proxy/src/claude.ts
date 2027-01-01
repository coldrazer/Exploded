import type { Parsed } from "./contracts";
import type { Config } from "./env";
import { checkGeometry, type QualityReport } from "./geometry";
import { SCENE_SPEC_JSON_SCHEMA, parseSpecValue, type SceneSpec, type SpecIssue } from "./schema";

export interface Deps {
  fetch: typeof fetch;
  now: () => number;
  sleep: (ms: number) => Promise<void>;
  uuid: () => string;
  /** Workers ExecutionContext.waitUntil, so a streaming response can finish its work. */
  waitUntil?: (p: Promise<unknown>) => void;
  /** Longest silence allowed inside a streamed answer. */
  streamIdleMs?: number;
}

export interface Usage {
  inputTokens: number;
  outputTokens: number;
}

export const NO_USAGE: Usage = { inputTokens: 0, outputTokens: 0 };

export type ToolOutcome<T> =
  | { kind: "ok"; value: T; repaired: boolean; usage: Usage }
  | { kind: "declined"; reason: string; usage: Usage }
  | { kind: "failed"; reason: string; issues: SpecIssue[]; usage: Usage }
  | { kind: "upstream_error"; status: number; usage: Usage };

export type GenerateOutcome =
  | { kind: "spec"; spec: SceneSpec; repaired: boolean; usage: Usage; quality: QualityReport }
  | { kind: "declined"; reason: string; usage: Usage }
  | { kind: "failed"; reason: string; issues: SpecIssue[]; usage: Usage }
  | { kind: "upstream_error"; status: number; usage: Usage };

export const SYSTEM_PROMPT = `You are the model builder inside EXPLODED, a mixed-reality app that answers "how does this work?" by building a simplified 3D model of an object that the user can pull apart, step through, run and question.

Call exactly one tool:
- emit_scene_spec: for real-world machines, tools, devices, instruments, vehicles, appliances and natural or engineered mechanisms.
- decline_request: for weapons or weapon parts, explosives, drugs, anything sexual or hateful, real identifiable people, or requests that are not about how a physical object works.

How to build the spec:
- Units are meters in model space. +Y is up, +Z points toward the viewer. Keep the assembled object about 0.3 to 0.6 m across, centered near the origin. Every position component must stay within -0.8..0.8.
- Use 8 to 24 parts. Repeated parts (blades, pistons, bolts) get their own ids: blade_1, blade_2...
- Primitives and params: box {size:[x,y,z], cornerRadius?}; cylinder, cone, capsule {radius, height} built along +Y (capsule height includes both caps, so height >= 2*radius); sphere {radius}; torus {outerRadius, innerRadius} lying in the XZ plane (innerRadius < outerRadius); gear {radius, thickness, teeth 6..40, toothDepth < radius} lying in the XZ plane with its axis along +Y.
- rotationDeg is degrees, applied about X, then Y, then Z. To lay a cylinder along X use [0,0,90]; along Z use [90,0,0].
- explodeAxis points away from the object's center along the direction the part would be removed; explodeDistance is 0.05 to 0.35 m. The core part that everything mounts to usually has explodeDistance 0. Set parentId only when a part must travel with another part (a bearing inside a hub). Never put two identical parts in the same place.
- colorToken: metal, darkMetal, brass, copper, rubber, plastic, glass, ceramic, accent. Use accent for at most two parts that matter most.
- steps: 3 to 8 assembly steps from the core outward. Each part appears in at most one step; parts in no step are treated as the base. Every part in a step should move when exploded.
- realSizeMeters: the largest dimension of the real object in meters (a wristwatch 0.04, a car engine 0.7, a wind turbine 150).
- motion: if the object has moving parts, add {label, drivers}. Driver kinds: spin (turns about its own center), orbit (turns about pivot, like a planet gear or fan blade), swing (rocks by amplitudeDeg, like a lever or balance wheel), slide (moves back and forth by amplitude meters, like a piston). ratio is turns or oscillations per input cycle: use real gear ratios and signs (meshing gears turn opposite ways). Child parts do not inherit motion, so give each moving part its own driver. At most 2 drivers per part. Omit motion for objects with no moving parts.
- Text is for curious adults: plain words, correct physics, no marketing. name <= 40 chars, function and failureEffect <= 280 chars, caption <= 160, summary <= 400.
- quiz: exactly 3 questions, 4 options each, one correct answer (answerIndex 0..3), a short explanation. Vary which index is correct.
- ids: lowercase snake_case starting with a letter, at most 40 characters.
Geometry is a simplified teaching model, but the parts, their order, their motion and their functions must be accurate.`;

function toolSchema(): Record<string, unknown> {
  const { $schema: _s, $id: _i, title: _t, ...rest } = SCENE_SPEC_JSON_SCHEMA as Record<string, unknown>;
  void _s;
  void _i;
  void _t;
  // Tours are built on device; don't spend output tokens on them.
  const props = { ...(rest.properties as Record<string, unknown>) };
  delete props.tour;
  return { ...rest, properties: props };
}

export const DECLINE_TOOL = {
  name: "decline_request",
  description: "Decline a request that is outside what EXPLODED explains.",
  input_schema: {
    type: "object",
    additionalProperties: false,
    required: ["reason"],
    properties: { reason: { type: "string", maxLength: 200 } },
  },
};

export const SPEC_TOOL = {
  name: "emit_scene_spec",
  description: "Return the SceneSpec for the object.",
  input_schema: toolSchema(),
};

interface ContentBlock {
  type: string;
  id?: string;
  name?: string;
  input?: unknown;
  text?: string;
}

interface MessagesResponse {
  content?: ContentBlock[];
  stop_reason?: string;
  usage?: { input_tokens?: number; output_tokens?: number };
}

export const RETRYABLE = new Set([408, 429, 500, 502, 503, 504, 529]);
export const BACKOFF_MS = [500, 1500];
/** A whole answer that isn't streamed. A large spec takes longer than a minute to write. */
const REQUEST_TIMEOUT_MS = 120_000;
/** Opening a stream. Once it is open, only silence ends it (STREAM_IDLE_MS). */
const STREAM_OPEN_MS = 45_000;
export const STREAM_IDLE_MS = 45_000;
/** Room for the model's thinking as well as the spec: both count toward the cap. */
export const MAX_TOKENS = 16_000;

/** Current models reject a forced tool_choice, so the prompt asks for the call and the code checks for it. */
export const TOOL_CHOICE = { type: "auto", disable_parallel_tool_use: true };

/** Thinking can't be turned off on current models; effort is what keeps it short. */
export function effortParam(config: Config): Record<string, unknown> {
  return config.effort ? { output_config: { effort: config.effort } } : {};
}

/** What a request that timed out may have cost. Its real usage never arrives, so count the most it can be. */
function worstCase(body: Record<string, unknown>): Usage {
  return { inputTokens: Math.ceil(JSON.stringify(body).length / 4), outputTokens: Number(body.max_tokens ?? 0) };
}

function isTimeout(e: unknown): boolean {
  return e instanceof Error && (e.name === "TimeoutError" || e.name === "AbortError");
}

/**
 * Opens a Messages API request with up to two retries on transient statuses. A timeout is not
 * retried: the first answer is already being written and paid for.
 */
export async function openMessages(config: Config, deps: Deps, body: Record<string, unknown>): Promise<{ ok: true; res: Response } | { ok: false; status: number; usage: Usage }> {
  let lastStatus = 0;
  for (let attempt = 0; attempt <= BACKOFF_MS.length; attempt++) {
    let res: Response;
    const opening = new AbortController();
    const timer = body.stream ? setTimeout(() => opening.abort(), STREAM_OPEN_MS) : undefined;
    try {
      res = await deps.fetch(`${config.anthropicBaseUrl}/v1/messages`, {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-api-key": config.apiKey,
          "anthropic-version": "2023-06-01",
        },
        body: JSON.stringify(body),
        signal: body.stream ? opening.signal : AbortSignal.timeout(REQUEST_TIMEOUT_MS),
      });
    } catch (e) {
      if (isTimeout(e)) return { ok: false, status: 504, usage: worstCase(body) };
      lastStatus = 504;
      const wait = BACKOFF_MS[attempt];
      if (wait === undefined) break;
      await deps.sleep(wait);
      continue;
    } finally {
      clearTimeout(timer);
    }
    if (res.ok) return { ok: true, res };
    lastStatus = res.status;
    const wait = BACKOFF_MS[attempt];
    if (!RETRYABLE.has(res.status) || wait === undefined) break;
    await deps.sleep(wait);
  }
  return { ok: false, status: lastStatus || 502, usage: NO_USAGE };
}

async function callMessages(config: Config, deps: Deps, body: Record<string, unknown>): Promise<{ ok: true; data: MessagesResponse } | { ok: false; status: number; usage: Usage }> {
  const opened = await openMessages(config, deps, body);
  if (!opened.ok) return opened;
  try {
    return { ok: true, data: (await opened.res.json()) as MessagesResponse };
  } catch {
    return { ok: false, status: 502, usage: worstCase(body) };
  }
}

export function addUsage(total: Usage, u: { input_tokens?: number; output_tokens?: number } | undefined): Usage {
  return { inputTokens: total.inputTokens + (u?.input_tokens ?? 0), outputTokens: total.outputTokens + (u?.output_tokens ?? 0) };
}

export interface ToolCall<T> {
  system: string;
  user: string;
  tool: { name: string; description: string; input_schema: Record<string, unknown> };
  /** Lets the model refuse with decline_request on the first round. */
  allowDecline: boolean;
  check: (input: unknown) => Parsed<T>;
  maxTokens?: number;
}

/** One tool call with validation and at most one repair round. */
export async function runTool<T>(config: Config, deps: Deps, call: ToolCall<T>): Promise<ToolOutcome<T>> {
  const messages: Array<Record<string, unknown>> = [{ role: "user", content: call.user }];
  const tools = call.allowDecline ? [call.tool, DECLINE_TOOL] : [call.tool];
  const system = `${call.system}\n\nAlways answer by calling a tool, never with plain text. Use ${call.tool.name}${call.allowDecline ? `, or ${DECLINE_TOOL.name} when the request is out of scope` : ""}.`;
  let usage: Usage = NO_USAGE;
  for (let round = 0; round < 2; round++) {
    const res = await callMessages(config, deps, {
      model: config.model,
      max_tokens: call.maxTokens ?? MAX_TOKENS,
      ...effortParam(config),
      system,
      tools,
      tool_choice: TOOL_CHOICE,
      messages,
    });
    if (!res.ok) {
      return {
        kind: "upstream_error",
        status: res.status,
        usage: { inputTokens: usage.inputTokens + res.usage.inputTokens, outputTokens: usage.outputTokens + res.usage.outputTokens },
      };
    }
    usage = addUsage(usage, res.data.usage);
    if (res.data.stop_reason === "refusal") return { kind: "declined", reason: "Request declined.", usage };
    const blocks = res.data.content ?? [];
    const decline = blocks.find((b) => b.type === "tool_use" && b.name === DECLINE_TOOL.name);
    if (decline) {
      const reason = (decline.input as { reason?: unknown } | undefined)?.reason;
      return { kind: "declined", reason: typeof reason === "string" ? reason.slice(0, 200) : "Request declined.", usage };
    }
    const used = blocks.find((b) => b.type === "tool_use" && b.name === call.tool.name);
    if (!used || res.data.stop_reason === "max_tokens") {
      const reason = res.data.stop_reason === "max_tokens" ? "model output was cut off" : "model did not call the tool";
      if (round === 1) return { kind: "failed", reason, issues: [], usage };
      // Start over instead of replaying: a cut-off tool call has no result to answer it with.
      messages.splice(0, messages.length, {
        role: "user",
        content: `${call.user}\n\nIn your last attempt the ${reason}. Call ${call.tool.name} with a complete, shorter answer.`,
      });
      continue;
    }
    const checked = call.check(used.input);
    if (checked.ok) return { kind: "ok", value: checked.value, repaired: round > 0, usage };
    if (round === 1) return { kind: "failed", reason: "output failed validation after repair", issues: checked.issues, usage };
    messages.push({ role: "assistant", content: blocks });
    messages.push({ role: "user", content: [repairResult(used.id ?? "", call.tool.name, checked.issues)] });
  }
  return { kind: "failed", reason: "no valid output", issues: [], usage };
}

export function repairResult(toolUseId: string, toolName: string, issues: SpecIssue[]): Record<string, unknown> {
  return {
    type: "tool_result",
    tool_use_id: toolUseId,
    is_error: true,
    content: `That broke these rules. Fix every one and call ${toolName} again with the full corrected output:\n${issues
      .slice(0, 30)
      .map((i) => `- ${i.path}: ${i.message}`)
      .join("\n")}`,
  };
}

function slug(title: string): string {
  const s = title.toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_+|_+$/g, "").slice(0, 36);
  return /^[a-z]/.test(s) ? s : `model_${s}`.slice(0, 40);
}

/** Server-owned fields are set by the proxy, not trusted from the model. */
export function normalizeServerFields(input: unknown, prompt: string): unknown {
  if (typeof input !== "object" || input === null || Array.isArray(input)) return input;
  const spec = { ...(input as Record<string, unknown>) };
  spec.schemaVersion = 1;
  spec.prompt = prompt.slice(0, 200);
  delete spec.tour;
  const title = typeof spec.title === "string" ? spec.title : "model";
  if (typeof spec.id !== "string" || !/^[a-z][a-z0-9_]{0,39}$/.test(spec.id)) spec.id = slug(title) || "model";
  return spec;
}

/** Schema + semantic validation, then geometry errors (add-on 17) count as issues for the repair round. */
export function checkSpec(input: unknown, prompt: string): Parsed<{ spec: SceneSpec; quality: QualityReport }> {
  const outcome = parseSpecValue(normalizeServerFields(input, prompt));
  if (outcome.kind === "malformed") return { ok: false, issues: [{ path: "", message: outcome.reason }] };
  if (outcome.kind === "invalid") return { ok: false, issues: outcome.issues };
  const quality = checkGeometry(outcome.spec);
  const errors = quality.issues.filter((i) => i.severity === "error");
  if (errors.length > 0) {
    return { ok: false, issues: errors.map((e) => ({ path: `parts(${e.partIds.join(",")})`, message: e.message })) };
  }
  return { ok: true, value: { spec: outcome.spec, quality } };
}

/** Generates a validated SceneSpec from a prompt (or edits one, for remix), with one repair round. */
export async function generateSpec(config: Config, deps: Deps, prompt: string, remixOf?: { spec: SceneSpec; instruction: string }): Promise<GenerateOutcome> {
  const user = remixOf
    ? `Here is an existing model as SceneSpec JSON:\n${JSON.stringify(remixOf.spec)}\n\nChange it as follows and return the complete updated spec. Keep part ids that still exist, and keep the geometry consistent: ${remixOf.instruction}`
    : prompt;
  const out = await runTool(config, deps, {
    system: SYSTEM_PROMPT,
    user,
    tool: SPEC_TOOL,
    allowDecline: true,
    check: (input) => checkSpec(input, prompt),
  });
  switch (out.kind) {
    case "ok":
      return { kind: "spec", spec: out.value.spec, quality: out.value.quality, repaired: out.repaired, usage: out.usage };
    case "declined":
      return out;
    case "failed":
      return { kind: "failed", reason: out.reason, issues: out.issues, usage: out.usage };
    case "upstream_error":
      return out;
  }
}

export function estimateUsd(config: Config, usage: Usage): number {
  return (usage.inputTokens * config.inputUsdPerMTok + usage.outputTokens * config.outputUsdPerMTok) / 1_000_000;
}
