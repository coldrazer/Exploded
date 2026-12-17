import { z } from "zod";
import type { SceneSpec, SpecIssue } from "./schema";

/** Request and tool-output contracts for the add-on endpoints. Mirrors domain/.../Texts.kt. */

const id = z.string().regex(/^[a-z][a-z0-9_]{0,39}$/);
const short = (max: number) => z.string().trim().min(1).max(max);

export const ModelContext = z
  .object({
    title: short(60),
    summary: short(400),
    parts: z
      .array(
        z
          .object({
            id,
            name: short(40),
            primitive: z.enum(["box", "cylinder", "cone", "sphere", "torus", "capsule", "gear"]),
            function: short(280),
            failureEffect: short(280).optional(),
            parentId: id.optional(),
            step: z.number().int().min(0).max(11).optional(),
          })
          .strict(),
      )
      .min(1)
      .max(40),
    steps: z.array(short(160)).max(12),
    focusPartId: id.optional(),
  })
  .strict();
export type ModelContext = z.infer<typeof ModelContext>;

const question = short(200);
export const DEPTHS = ["kid", "student", "engineer"] as const;
export const LANGUAGES = { en: "English", es: "Spanish", fr: "French", de: "German", ja: "Japanese", zh: "Simplified Chinese" } as const;

export const AskRequest = z.object({ context: ModelContext, partId: id, question }).strict();
export const WhatIfRequest = z.object({ context: ModelContext, partId: id, scenario: short(200).optional() }).strict();
export const RemixRequest = z.object({ spec: z.unknown(), instruction: question }).strict();
export const RewriteRequest = z
  .object({
    context: ModelContext,
    quiz: z.array(z.object({ question: short(200), options: z.array(short(100)).length(4), explanation: short(280) }).strict()).length(3),
    depth: z.enum(DEPTHS),
    language: z.enum(Object.keys(LANGUAGES) as [keyof typeof LANGUAGES, ...Array<keyof typeof LANGUAGES>]),
  })
  .strict();
export const CompareRequest = z.object({ a: ModelContext, b: ModelContext }).strict();
export const ShareRequest = z.object({ spec: z.unknown() }).strict();

// ---- tool outputs ----

export const AnswerOut = z.object({ answer: short(600), mentionedPartIds: z.array(z.string()).max(8).optional() }).strict();
export const ChainOut = z
  .object({
    summary: short(280),
    links: z.array(z.object({ partId: z.string(), effect: short(200) }).strict()).min(1).max(12),
  })
  .strict();
export const CompareOut = z
  .object({
    summary: short(400),
    similarities: z.array(short(160)).max(5),
    differences: z.array(short(160)).min(1).max(6),
  })
  .strict();
export const TextsOut = z
  .object({
    title: short(60),
    summary: short(400),
    parts: z.array(z.object({ id: z.string(), name: short(40), function: short(280), failureEffect: short(280) }).strict()),
    steps: z.array(short(160)),
    quiz: z.array(z.object({ question: short(200), options: z.array(short(100)).length(4), explanation: short(280) }).strict()),
  })
  .strict();

export type Parsed<T> = { ok: true; value: T } | { ok: false; issues: SpecIssue[] };

export function zodIssues(error: z.ZodError): SpecIssue[] {
  return error.issues.slice(0, 20).map((i) => ({ path: i.path.join("."), message: i.message }));
}

/** Validates rewritten texts against the model they rewrite: same parts, same counts. */
export function checkTexts(
  value: unknown,
  context: ModelContext,
): Parsed<z.infer<typeof TextsOut>> {
  const r = TextsOut.safeParse(value);
  if (!r.success) return { ok: false, issues: zodIssues(r.error) };
  const issues: SpecIssue[] = [];
  const want = new Set(context.parts.map((p) => p.id));
  const got = new Set(r.data.parts.map((p) => p.id));
  if (want.size !== got.size || [...want].some((x) => !got.has(x))) issues.push({ path: "parts", message: "must cover exactly the model's part ids" });
  if (r.data.steps.length !== context.steps.length) issues.push({ path: "steps", message: `must have ${context.steps.length} captions` });
  if (r.data.quiz.length !== 3) issues.push({ path: "quiz", message: "must have 3 items" });
  return issues.length ? { ok: false, issues } : { ok: true, value: r.data };
}

/** Keeps only links and mentions that name real parts; the first link must be the failed part. */
export function checkChain(value: unknown, context: ModelContext, partId: string): Parsed<z.infer<typeof ChainOut>> {
  const r = ChainOut.safeParse(value);
  if (!r.success) return { ok: false, issues: zodIssues(r.error) };
  const ids = new Set(context.parts.map((p) => p.id));
  const links = r.data.links.filter((l) => ids.has(l.partId));
  if (links.length === 0) return { ok: false, issues: [{ path: "links", message: "no link names a real part id" }] };
  if (links[0]?.partId !== partId) return { ok: false, issues: [{ path: "links[0].partId", message: `must be '${partId}', the part that fails` }] };
  return { ok: true, value: { ...r.data, links } };
}

export function checkAnswer(value: unknown, context: ModelContext): Parsed<{ answer: string; mentionedPartIds: string[] }> {
  const r = AnswerOut.safeParse(value);
  if (!r.success) return { ok: false, issues: zodIssues(r.error) };
  const ids = new Set(context.parts.map((p) => p.id));
  return { ok: true, value: { answer: r.data.answer, mentionedPartIds: [...new Set(r.data.mentionedPartIds ?? [])].filter((x) => ids.has(x)) } };
}

export function checkComparison(value: unknown): Parsed<z.infer<typeof CompareOut>> {
  const r = CompareOut.safeParse(value);
  return r.success ? { ok: true, value: r.data } : { ok: false, issues: zodIssues(r.error) };
}

export type { SceneSpec };
