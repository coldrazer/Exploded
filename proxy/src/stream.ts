import { addUsage, checkSpec, DECLINE_TOOL, effortParam, MAX_TOKENS, NO_USAGE, openMessages, runTool, SPEC_TOOL, STREAM_IDLE_MS, SYSTEM_PROMPT, TOOL_CHOICE, type Deps, type Usage } from "./claude";
import type { Config } from "./env";
import type { QualityReport } from "./geometry";
import { PartShape, type SceneSpec } from "./schema";

/**
 * Streaming build (add-on 6): finds complete objects in the "parts" array of a SceneSpec whose
 * JSON is still arriving. Feed it chunks in order; it returns each part object as soon as its
 * closing brace arrives. It tracks strings and escapes, so braces inside text don't confuse it.
 */
export class PartExtractor {
  private buffer = "";
  private pos = 0;
  private depth = 0;
  private inString = false;
  private escape = false;
  private stringStart = -1;
  private lastKeyAtDepth1: string | null = null;
  private pendingString: string | null = null;
  private inParts = false;
  private objectStart = -1;

  push(chunk: string): unknown[] {
    this.buffer += chunk;
    const out: unknown[] = [];
    for (; this.pos < this.buffer.length; this.pos++) {
      const c = this.buffer[this.pos];
      if (this.inString) {
        if (this.escape) this.escape = false;
        else if (c === "\\") this.escape = true;
        else if (c === '"') {
          this.inString = false;
          if (this.depth === 1) this.pendingString = this.buffer.slice(this.stringStart + 1, this.pos);
        }
        continue;
      }
      switch (c) {
        case '"':
          this.inString = true;
          this.stringStart = this.pos;
          break;
        case ":":
          if (this.depth === 1 && this.pendingString !== null) this.lastKeyAtDepth1 = this.pendingString;
          this.pendingString = null;
          break;
        case "{":
        case "[":
          this.depth++;
          if (c === "[" && this.depth === 2 && this.lastKeyAtDepth1 === "parts") this.inParts = true;
          if (c === "{" && this.inParts && this.depth === 3) this.objectStart = this.pos;
          break;
        case "}":
        case "]":
          if (c === "}" && this.inParts && this.depth === 3 && this.objectStart >= 0) {
            try {
              out.push(JSON.parse(this.buffer.slice(this.objectStart, this.pos + 1)));
            } catch {
              // An unparseable fragment is skipped; the final full validation decides.
            }
            this.objectStart = -1;
          }
          if (c === "]" && this.inParts && this.depth === 2) this.inParts = false;
          this.depth--;
          break;
        case ",":
          if (this.depth === 1) this.pendingString = null;
          break;
      }
    }
    return out;
  }

  get text(): string {
    return this.buffer;
  }
}

/** Splits a text/event-stream into (event, data) pairs across arbitrary chunk boundaries. */
export class SseParser {
  private rest = "";

  push(chunk: string): Array<{ event: string; data: string }> {
    this.rest += chunk;
    const out: Array<{ event: string; data: string }> = [];
    let idx: number;
    while ((idx = this.rest.search(/\r?\n\r?\n/)) >= 0) {
      const raw = this.rest.slice(0, idx);
      this.rest = this.rest.slice(idx).replace(/^\r?\n\r?\n/, "");
      let event = "message";
      const data: string[] = [];
      for (const line of raw.split(/\r?\n/)) {
        if (line.startsWith("event:")) event = line.slice(6).trim();
        else if (line.startsWith("data:")) data.push(line.slice(5).replace(/^ /, ""));
      }
      if (data.length > 0) out.push({ event, data: data.join("\n") });
    }
    return out;
  }
}

export function sse(event: string, data: unknown): string {
  return `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`;
}

export type StreamResult =
  | { kind: "spec"; spec: SceneSpec; quality: QualityReport; repaired: boolean; usage: Usage }
  | { kind: "declined"; usage: Usage }
  | { kind: "failed"; usage: Usage }
  | { kind: "upstream_error"; status: number; usage: Usage };

/** One read that gives up after [ms] of silence, so a stalled stream can't hold the request open. */
async function readOrStall(reader: ReadableStreamDefaultReader<Uint8Array>, ms: number): Promise<ReadableStreamReadResult<Uint8Array>> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const stalled = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(new Error("stream stalled")), ms);
  });
  try {
    return await Promise.race([reader.read(), stalled]);
  } finally {
    clearTimeout(timer);
  }
}

/**
 * Streams a generation from Claude, calling [onPart] for each part as it completes. Ends with a
 * validated spec (repairing once without streaming if needed) or a failure. When [onPart] throws,
 * nobody is listening any more: the stream is stopped and its usage so far is returned.
 */
export async function streamGenerate(
  config: Config,
  deps: Deps,
  prompt: string,
  onPart: (part: unknown) => Promise<void>,
): Promise<StreamResult> {
  const opened = await openMessages(config, deps, {
    model: config.model,
    max_tokens: MAX_TOKENS,
    ...effortParam(config),
    system: `${SYSTEM_PROMPT}\n\nAlways answer by calling a tool, never with plain text.`,
    // Without eager streaming the whole parts array arrives at once. The full spec is validated below.
    tools: [{ ...SPEC_TOOL, eager_input_streaming: true }, DECLINE_TOOL],
    tool_choice: TOOL_CHOICE,
    stream: true,
    messages: [{ role: "user", content: prompt }],
  });
  if (!opened.ok) return { kind: "upstream_error", status: opened.status, usage: opened.usage };
  const body = opened.res.body;
  if (!body) return { kind: "upstream_error", status: 502, usage: NO_USAGE };

  let usage: Usage = NO_USAGE;
  const blocks = new Map<number, { name: string; id: string; extractor: PartExtractor }>();
  let stopReason: string | null = null;
  const sseParser = new SseParser();
  const decoder = new TextDecoder();
  const reader = body.getReader();
  let declined = false;
  let received = 0;
  // Output usage only arrives at the end of a stream. Estimate it for one that breaks off.
  const soFar = (): Usage => ({ ...usage, outputTokens: Math.max(usage.outputTokens, Math.ceil(received / 3)) });

  for (;;) {
    let next: ReadableStreamReadResult<Uint8Array>;
    try {
      next = await readOrStall(reader, deps.streamIdleMs ?? STREAM_IDLE_MS);
    } catch {
      reader.cancel().catch(() => undefined);
      return { kind: "upstream_error", status: 504, usage: soFar() };
    }
    const { value, done } = next;
    if (done) break;
    for (const ev of sseParser.push(decoder.decode(value, { stream: true }))) {
      let data: Record<string, unknown>;
      try {
        data = JSON.parse(ev.data) as Record<string, unknown>;
      } catch {
        continue;
      }
      const type = data.type;
      if (type === "message_start") {
        usage = addUsage(usage, (data.message as { usage?: { input_tokens?: number } } | undefined)?.usage);
      } else if (type === "content_block_start") {
        const block = data.content_block as { type?: string; name?: string; id?: string } | undefined;
        if (block?.type === "tool_use") {
          blocks.set(Number(data.index), { name: block.name ?? "", id: block.id ?? "", extractor: new PartExtractor() });
          if (block.name === DECLINE_TOOL.name) declined = true;
        }
      } else if (type === "content_block_delta") {
        const delta = data.delta as { type?: string; partial_json?: string } | undefined;
        const b = blocks.get(Number(data.index));
        received += delta?.partial_json?.length ?? 0;
        if (b && delta?.type === "input_json_delta" && typeof delta.partial_json === "string") {
          for (const part of b.extractor.push(delta.partial_json)) {
            if (b.name !== SPEC_TOOL.name || !PartShape.safeParse(part).success) continue;
            try {
              await onPart(part);
            } catch {
              // The app closed the connection. Stop the answer, and count what it cost so far.
              reader.cancel().catch(() => undefined);
              return { kind: "upstream_error", status: 499, usage: soFar() };
            }
          }
        }
      } else if (type === "message_delta") {
        usage = addUsage(usage, (data.usage as { output_tokens?: number } | undefined) ?? undefined);
        const d = data.delta as { stop_reason?: string } | undefined;
        if (d?.stop_reason) stopReason = d.stop_reason;
      }
    }
  }

  if (declined || stopReason === "refusal") return { kind: "declined", usage };
  const specBlock = [...blocks.values()].find((b) => b.name === SPEC_TOOL.name);
  let input: unknown = null;
  try {
    input = JSON.parse(specBlock?.extractor.text ?? "");
  } catch {
    input = null;
  }
  const checked = input !== null && stopReason !== "max_tokens" ? checkSpec(input, prompt) : null;
  if (checked?.ok) return { kind: "spec", spec: checked.value.spec, quality: checked.value.quality, repaired: false, usage };

  // One repair round, not streamed: send the issues back with the partial output.
  const issues = checked && !checked.ok ? checked.issues : [{ path: "", message: stopReason === "max_tokens" ? "output was cut off; use at most 20 parts" : specBlock ? "not valid JSON" : "the tool was not called" }];
  const repaired = await runTool(config, deps, {
    system: SYSTEM_PROMPT,
    user: `${prompt}\n\nYour previous answer broke these rules:\n${issues
      .slice(0, 30)
      .map((i) => `- ${i.path}: ${i.message}`)
      .join("\n")}\nCall emit_scene_spec with the full corrected spec.`,
    tool: SPEC_TOOL,
    allowDecline: false,
    check: (value) => checkSpec(value, prompt),
  });
  usage = { inputTokens: usage.inputTokens + repaired.usage.inputTokens, outputTokens: usage.outputTokens + repaired.usage.outputTokens };
  if (repaired.kind === "ok") return { kind: "spec", spec: repaired.value.spec, quality: repaired.value.quality, repaired: true, usage };
  if (repaired.kind === "upstream_error") return { kind: "upstream_error", status: repaired.status, usage };
  return { kind: "failed", usage };
}
