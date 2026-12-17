import { z } from "zod";
import jsonSchema from "../../schema/scenespec.v1.json";

/**
 * Zod mirror of schema/scenespec.v1.json plus the semantic rules from
 * domain/.../SpecValidator.kt. Both sides run the shared fixtures in schema/fixtures.
 */

export const SCENE_SPEC_JSON_SCHEMA = jsonSchema;

export const LIMITS = {
  minParts: 4,
  maxParts: 40,
  minSteps: 2,
  maxSteps: 12,
  quizItems: 3,
  quizOptions: 4,
  maxCoord: 1,
  minDimension: 0.001,
  maxDimension: 2,
  maxExplode: 1,
  minTeeth: 6,
  maxTeeth: 40,
  maxSpecBytes: 64 * 1024,
} as const;

export const ID_PATTERN = /^[a-z][a-z0-9_]{0,39}$/;

const finite = z.number().refine(Number.isFinite, "must be a finite number");
const vec3 = z.array(finite);

const params = z
  .object({
    size: vec3.optional(),
    cornerRadius: finite.optional(),
    radius: finite.optional(),
    height: finite.optional(),
    outerRadius: finite.optional(),
    innerRadius: finite.optional(),
    thickness: finite.optional(),
    teeth: z.number().int().optional(),
    toothDepth: finite.optional(),
  })
  .strict();

const part = z
  .object({
    id: z.string(),
    name: z.string(),
    primitive: z.enum(["box", "cylinder", "cone", "sphere", "torus", "capsule", "gear"]),
    params,
    position: vec3,
    rotationDeg: vec3.optional(),
    colorToken: z.enum(["metal", "darkMetal", "brass", "copper", "rubber", "plastic", "glass", "ceramic", "accent"]),
    parentId: z.string().nullable().optional(),
    explodeAxis: vec3,
    explodeDistance: finite,
    function: z.string(),
    failureEffect: z.string(),
  })
  .strict();

const step = z.object({ partIds: z.array(z.string()), caption: z.string() }).strict();

const driver = z
  .object({
    partId: z.string(),
    kind: z.enum(["spin", "orbit", "swing", "slide"]),
    axis: vec3,
    ratio: finite,
    pivot: vec3.optional(),
    amplitude: finite.optional(),
    amplitudeDeg: finite.optional(),
    phaseDeg: finite.optional(),
  })
  .strict();

const motion = z.object({ label: z.string(), drivers: z.array(driver) }).strict();

const tourStop = z
  .object({
    text: z.string(),
    stepIndex: z.number().int().nullable().optional(),
    partIds: z.array(z.string()).optional(),
    explode: finite.nullable().optional(),
  })
  .strict();

const quizItem = z
  .object({
    question: z.string(),
    options: z.array(z.string()),
    answerIndex: z.number().int(),
    explanation: z.string(),
  })
  .strict();

/** Shape check: mirrors kotlinx.serialization decoding in SpecParser.kt. */
export const SceneSpecShape = z
  .object({
    schemaVersion: z.number().int(),
    id: z.string(),
    title: z.string(),
    prompt: z.string(),
    summary: z.string(),
    parts: z.array(part),
    steps: z.array(step),
    quiz: z.array(quizItem),
    realSizeMeters: finite.optional(),
    motion: motion.optional(),
    tour: z.array(tourStop).optional(),
  })
  .strict();

export const PartShape = part;

export type SceneSpec = z.infer<typeof SceneSpecShape>;
export type Part = z.infer<typeof part>;

export interface SpecIssue {
  path: string;
  message: string;
}

export type ParseOutcome =
  | { kind: "ok"; spec: SceneSpec }
  | { kind: "malformed"; reason: string }
  | { kind: "invalid"; issues: SpecIssue[] };

/** Parses raw JSON text. JSON.parse already rejects NaN and Infinity literals. */
export function parseSpecText(raw: string): ParseOutcome {
  if (new TextEncoder().encode(raw).length > LIMITS.maxSpecBytes) {
    return { kind: "malformed", reason: "spec is larger than 64 KB" };
  }
  let value: unknown;
  try {
    value = JSON.parse(raw);
  } catch {
    return { kind: "malformed", reason: "not valid JSON" };
  }
  return parseSpecValue(value);
}

export function parseSpecValue(value: unknown): ParseOutcome {
  const shaped = SceneSpecShape.safeParse(value);
  if (!shaped.success) {
    const first = shaped.error.issues[0];
    return { kind: "malformed", reason: first ? `${first.path.join(".")}: ${first.message}` : "not a SceneSpec" };
  }
  const issues = validateSemantics(shaped.data);
  return issues.length === 0 ? { kind: "ok", spec: shaped.data } : { kind: "invalid", issues };
}

function text(value: string, path: string, max: number, issues: SpecIssue[]): void {
  if (value.trim().length < 1) issues.push({ path, message: "must not be blank" });
  if (value.length > max) issues.push({ path, message: `must be at most ${max} characters, was ${value.length}` });
}

function vec(values: number[], path: string, issues: SpecIssue[], rule: (v: number) => string | null): void {
  if (values.length !== 3) {
    issues.push({ path, message: `must have exactly 3 numbers, has ${values.length}` });
    return;
  }
  values.forEach((v, i) => {
    const problem = rule(v);
    if (problem) issues.push({ path: `${path}[${i}]`, message: problem });
  });
}

function dimensionProblem(v: number): string | null {
  if (v < LIMITS.minDimension) return `must be at least ${LIMITS.minDimension} m`;
  if (v > LIMITS.maxDimension) return `must be at most ${LIMITS.maxDimension} m`;
  return null;
}

function dim(v: number | undefined, path: string, primitive: string, issues: SpecIssue[]): void {
  if (v === undefined) {
    issues.push({ path, message: `required for ${primitive}` });
    return;
  }
  const p = dimensionProblem(v);
  if (p) issues.push({ path, message: p });
}

function validateParams(p: Part, path: string, issues: SpecIssue[]): void {
  const q = p.params;
  switch (p.primitive) {
    case "box": {
      if (!q.size) issues.push({ path: `${path}.size`, message: "required for box" });
      else vec(q.size, `${path}.size`, issues, dimensionProblem);
      if (q.cornerRadius !== undefined) {
        const minHalf = q.size && q.size.length > 0 ? Math.min(...q.size) / 2 : 0;
        if (q.cornerRadius < 0 || q.cornerRadius > minHalf) {
          issues.push({ path: `${path}.cornerRadius`, message: "must be in 0..half the smallest side" });
        }
      }
      break;
    }
    case "cylinder":
    case "cone":
    case "capsule":
      dim(q.radius, `${path}.radius`, p.primitive, issues);
      dim(q.height, `${path}.height`, p.primitive, issues);
      if (p.primitive === "capsule" && q.radius !== undefined && q.height !== undefined && q.height < 2 * q.radius) {
        issues.push({ path: `${path}.height`, message: "capsule height includes both caps; must be >= 2 * radius" });
      }
      break;
    case "sphere":
      dim(q.radius, `${path}.radius`, p.primitive, issues);
      break;
    case "torus":
      dim(q.outerRadius, `${path}.outerRadius`, p.primitive, issues);
      dim(q.innerRadius, `${path}.innerRadius`, p.primitive, issues);
      if (q.outerRadius !== undefined && q.innerRadius !== undefined && q.innerRadius >= q.outerRadius) {
        issues.push({ path: `${path}.innerRadius`, message: "must be smaller than outerRadius" });
      }
      break;
    case "gear":
      dim(q.radius, `${path}.radius`, p.primitive, issues);
      dim(q.thickness, `${path}.thickness`, p.primitive, issues);
      dim(q.toothDepth, `${path}.toothDepth`, p.primitive, issues);
      if (q.teeth === undefined) issues.push({ path: `${path}.teeth`, message: "required for gear" });
      else if (q.teeth < LIMITS.minTeeth || q.teeth > LIMITS.maxTeeth) {
        issues.push({ path: `${path}.teeth`, message: `must be ${LIMITS.minTeeth}..${LIMITS.maxTeeth}` });
      }
      if (q.radius !== undefined && q.toothDepth !== undefined && q.toothDepth >= q.radius) {
        issues.push({ path: `${path}.toothDepth`, message: "must be smaller than radius" });
      }
      break;
  }
}

export function validateSemantics(spec: SceneSpec): SpecIssue[] {
  const issues: SpecIssue[] = [];
  if (spec.schemaVersion !== 1) issues.push({ path: "schemaVersion", message: `must be 1, was ${spec.schemaVersion}` });
  if (!ID_PATTERN.test(spec.id)) issues.push({ path: "id", message: `must match ${ID_PATTERN.source}` });
  text(spec.title, "title", 60, issues);
  text(spec.prompt, "prompt", 200, issues);
  text(spec.summary, "summary", 400, issues);

  if (spec.parts.length < LIMITS.minParts || spec.parts.length > LIMITS.maxParts) {
    issues.push({ path: "parts", message: `needs ${LIMITS.minParts} to ${LIMITS.maxParts} parts, has ${spec.parts.length}` });
  }
  const seen = new Set<string>();
  spec.parts.forEach((p, i) => {
    const path = `parts[${i}]`;
    if (!ID_PATTERN.test(p.id)) issues.push({ path: `${path}.id`, message: `must match ${ID_PATTERN.source}` });
    if (seen.has(p.id)) issues.push({ path: `${path}.id`, message: `duplicate id '${p.id}'` });
    seen.add(p.id);
    text(p.name, `${path}.name`, 40, issues);
    text(p.function, `${path}.function`, 280, issues);
    text(p.failureEffect, `${path}.failureEffect`, 280, issues);
    vec(p.position, `${path}.position`, issues, (v) => (Math.abs(v) > LIMITS.maxCoord ? `must be within +-${LIMITS.maxCoord} m` : null));
    vec(p.rotationDeg ?? [0, 0, 0], `${path}.rotationDeg`, issues, (v) => (Math.abs(v) > 360 ? "must be within +-360 degrees" : null));
    vec(p.explodeAxis, `${path}.explodeAxis`, issues, () => null);
    if (p.explodeAxis.length === 3) {
      const len = Math.hypot(p.explodeAxis[0] ?? 0, p.explodeAxis[1] ?? 0, p.explodeAxis[2] ?? 0);
      if (len < 1e-6 && p.explodeDistance > 0) {
        issues.push({ path: `${path}.explodeAxis`, message: "must be non-zero when explodeDistance > 0" });
      }
    }
    if (p.explodeDistance < 0 || p.explodeDistance > LIMITS.maxExplode) {
      issues.push({ path: `${path}.explodeDistance`, message: `must be in 0..${LIMITS.maxExplode}` });
    }
    validateParams(p, `${path}.params`, issues);
  });

  const byId = new Map(spec.parts.map((p) => [p.id, p] as const));
  spec.parts.forEach((p, i) => {
    const parent = p.parentId ?? null;
    if (parent === null) return;
    const path = `parts[${i}].parentId`;
    if (parent === p.id) {
      issues.push({ path, message: "a part cannot be its own parent" });
      return;
    }
    if (!byId.has(parent)) {
      issues.push({ path, message: `unknown part '${parent}'` });
      return;
    }
    let cursor: string | null = parent;
    let hops = 0;
    while (cursor !== null && hops <= spec.parts.length) {
      if (cursor === p.id) {
        issues.push({ path, message: "parent chain forms a cycle" });
        break;
      }
      cursor = byId.get(cursor)?.parentId ?? null;
      hops++;
    }
  });

  if (spec.steps.length < LIMITS.minSteps || spec.steps.length > LIMITS.maxSteps) {
    issues.push({ path: "steps", message: `needs ${LIMITS.minSteps} to ${LIMITS.maxSteps} steps, has ${spec.steps.length}` });
  }
  const placed = new Map<string, number>();
  spec.steps.forEach((s, i) => {
    text(s.caption, `steps[${i}].caption`, 160, issues);
    if (s.partIds.length === 0) issues.push({ path: `steps[${i}].partIds`, message: "must name at least one part" });
    s.partIds.forEach((id, j) => {
      if (!byId.has(id)) issues.push({ path: `steps[${i}].partIds[${j}]`, message: `unknown part '${id}'` });
      const earlier = placed.get(id);
      if (earlier !== undefined) {
        issues.push({ path: `steps[${i}].partIds[${j}]`, message: `part '${id}' already placed in step ${earlier}` });
      }
      placed.set(id, i);
    });
  });

  if (spec.quiz.length !== LIMITS.quizItems) {
    issues.push({ path: "quiz", message: `needs exactly ${LIMITS.quizItems} items, has ${spec.quiz.length}` });
  }
  validateExtras(spec, issues);
  spec.quiz.forEach((q, i) => {
    const path = `quiz[${i}]`;
    text(q.question, `${path}.question`, 200, issues);
    text(q.explanation, `${path}.explanation`, 280, issues);
    if (q.options.length !== LIMITS.quizOptions) {
      issues.push({ path: `${path}.options`, message: `needs exactly ${LIMITS.quizOptions} options` });
    }
    q.options.forEach((o, j) => text(o, `${path}.options[${j}]`, 100, issues));
    if (q.answerIndex < 0 || q.answerIndex >= LIMITS.quizOptions) {
      issues.push({ path: `${path}.answerIndex`, message: `must be 0..${LIMITS.quizOptions - 1}` });
    }
  });
  return issues;
}

function validateExtras(spec: SceneSpec, issues: SpecIssue[]): void {
  if (spec.realSizeMeters !== undefined && (spec.realSizeMeters < 0.005 || spec.realSizeMeters > 500)) {
    issues.push({ path: "realSizeMeters", message: "must be 0.005..500 m" });
  }
  const ids = new Set(spec.parts.map((p) => p.id));
  if (spec.motion) {
    const m = spec.motion;
    text(m.label, "motion.label", 40, issues);
    if (m.drivers.length < 1 || m.drivers.length > 60) issues.push({ path: "motion.drivers", message: "needs 1 to 60 drivers" });
    const perPart = new Map<string, number>();
    m.drivers.forEach((d, i) => {
      const p = `motion.drivers[${i}]`;
      if (!ids.has(d.partId)) issues.push({ path: `${p}.partId`, message: `unknown part '${d.partId}'` });
      const count = (perPart.get(d.partId) ?? 0) + 1;
      perPart.set(d.partId, count);
      if (count > 2) issues.push({ path: `${p}.partId`, message: "at most 2 drivers per part" });
      vec(d.axis, `${p}.axis`, issues, () => null);
      if (d.axis.length === 3 && Math.hypot(d.axis[0] ?? 0, d.axis[1] ?? 0, d.axis[2] ?? 0) < 1e-6) {
        issues.push({ path: `${p}.axis`, message: "must be non-zero" });
      }
      if (Math.abs(d.ratio) > 20 || Math.abs(d.ratio) < 0.01) issues.push({ path: `${p}.ratio`, message: "must be 0.01..20 in size" });
      if (d.phaseDeg !== undefined && Math.abs(d.phaseDeg) > 360) issues.push({ path: `${p}.phaseDeg`, message: "must be within +-360" });
      const pivotRule = (v: number) => (Math.abs(v) > LIMITS.maxCoord ? `must be within +-${LIMITS.maxCoord} m` : null);
      if (d.kind === "orbit") {
        if (!d.pivot) issues.push({ path: `${p}.pivot`, message: "required for orbit" });
        else vec(d.pivot, `${p}.pivot`, issues, pivotRule);
      }
      if (d.kind === "swing") {
        if (d.amplitudeDeg === undefined || d.amplitudeDeg <= 0 || d.amplitudeDeg > 180) {
          issues.push({ path: `${p}.amplitudeDeg`, message: "required for swing, 0..180" });
        }
        if (d.pivot) vec(d.pivot, `${p}.pivot`, issues, pivotRule);
      }
      if (d.kind === "slide" && (d.amplitude === undefined || d.amplitude <= 0 || d.amplitude > 0.5)) {
        issues.push({ path: `${p}.amplitude`, message: "required for slide, 0..0.5 m" });
      }
    });
  }
  if (spec.tour) {
    if (spec.tour.length < 3 || spec.tour.length > 12) issues.push({ path: "tour", message: "needs 3 to 12 stops" });
    spec.tour.forEach((stop, i) => {
      const p = `tour[${i}]`;
      text(stop.text, `${p}.text`, 240, issues);
      if (stop.stepIndex !== undefined && stop.stepIndex !== null && (stop.stepIndex < 0 || stop.stepIndex >= spec.steps.length)) {
        issues.push({ path: `${p}.stepIndex`, message: `no step ${stop.stepIndex}` });
      }
      const partIds = stop.partIds ?? [];
      if (partIds.length > 8) issues.push({ path: `${p}.partIds`, message: "at most 8 parts" });
      partIds.forEach((id, j) => {
        if (!ids.has(id)) issues.push({ path: `${p}.partIds[${j}]`, message: `unknown part '${id}'` });
      });
      if (stop.explode !== undefined && stop.explode !== null && (stop.explode < 0 || stop.explode > 1)) {
        issues.push({ path: `${p}.explode`, message: "must be 0..1" });
      }
    });
  }
}
