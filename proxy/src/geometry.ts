import type { Part, SceneSpec } from "./schema";

/**
 * Geometry checker (add-on 17), mirrored from domain/.../GeometryLint.kt. Both run
 * schema/fixtures/geometry and must report identical issue codes.
 */

export type GeometryCode = "coincident" | "floating" | "inward_explode" | "stuck_step" | "no_separation";

export interface GeometryIssue {
  code: GeometryCode;
  severity: "error" | "warning";
  partIds: string[];
  message: string;
}

export interface QualityReport {
  score: number;
  issues: GeometryIssue[];
}

type V = [number, number, number];

const add = (a: V, b: V): V => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
const sub = (a: V, b: V): V => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const mul = (a: V, s: number): V => [a[0] * s, a[1] * s, a[2] * s];
const len = (a: V): number => Math.hypot(a[0], a[1], a[2]);
const dot = (a: V, b: V): number => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const norm = (a: V): V => {
  const l = len(a);
  return l < 1e-9 ? [0, 0, 0] : [a[0] / l, a[1] / l, a[2] / l];
};
const v3 = (a: number[]): V => [a[0] ?? 0, a[1] ?? 0, a[2] ?? 0];

export function boundingRadius(p: Part): number {
  const q = p.params;
  let r = 0;
  switch (p.primitive) {
    case "box": {
      const s = q.size ?? [0, 0, 0];
      r = 0.5 * Math.hypot(s[0] ?? 0, s[1] ?? 0, s[2] ?? 0);
      break;
    }
    case "cylinder":
    case "cone":
    case "capsule":
      r = Math.hypot(q.radius ?? 0, (q.height ?? 0) / 2);
      break;
    case "sphere":
      r = q.radius ?? 0;
      break;
    case "torus":
      r = q.outerRadius ?? 0;
      break;
    case "gear":
      r = Math.hypot(q.radius ?? 0, (q.thickness ?? 0) / 2);
      break;
  }
  return Number.isFinite(r) ? r : 0;
}

/** Explode offset at full explode, including every ancestor's (same as PoseEngine.offsetOf). */
function fullOffset(p: Part, byId: Map<string, Part>): V {
  let total: V = [0, 0, 0];
  let cursor: Part | undefined = p;
  let hops = 0;
  while (cursor && hops <= byId.size) {
    total = add(total, mul(norm(v3(cursor.explodeAxis)), cursor.explodeDistance));
    cursor = cursor.parentId ? byId.get(cursor.parentId) : undefined;
    hops++;
  }
  return total;
}

function sameShape(a: Part, b: Part): boolean {
  return (
    a.primitive === b.primitive &&
    JSON.stringify(a.params) === JSON.stringify(b.params) &&
    JSON.stringify(a.rotationDeg ?? [0, 0, 0]) === JSON.stringify(b.rotationDeg ?? [0, 0, 0])
  );
}

export function checkGeometry(spec: SceneSpec): QualityReport {
  const parts = spec.parts;
  if (parts.length === 0) return { score: 100, issues: [] };
  const issues: GeometryIssue[] = [];
  const radius = new Map(parts.map((p) => [p.id, boundingRadius(p)] as const));
  const pos = new Map(parts.map((p) => [p.id, v3(p.position)] as const));
  const byId = new Map(parts.map((p) => [p.id, p] as const));
  const r = (id: string) => radius.get(id) ?? 0;
  const at = (id: string) => pos.get(id) ?? ([0, 0, 0] as V);

  let min: V = [Infinity, Infinity, Infinity];
  let max: V = [-Infinity, -Infinity, -Infinity];
  for (const p of parts) {
    const c = at(p.id);
    min = [Math.min(min[0], c[0] - r(p.id)), Math.min(min[1], c[1] - r(p.id)), Math.min(min[2], c[2] - r(p.id))];
    max = [Math.max(max[0], c[0] + r(p.id)), Math.max(max[1], c[1] + r(p.id)), Math.max(max[2], c[2] + r(p.id))];
  }
  const size = sub(max, min);
  const extent = Math.max(size[0], size[1], size[2], 1e-6);
  const center = mul(parts.reduce<V>((acc, p) => add(acc, at(p.id)), [0, 0, 0]), 1 / parts.length);

  for (let i = 0; i < parts.length; i++) {
    for (let j = i + 1; j < parts.length; j++) {
      const a = parts[i]!;
      const b = parts[j]!;
      if (sameShape(a, b) && len(sub(at(a.id), at(b.id))) < 1e-4) {
        issues.push({ code: "coincident", severity: "error", partIds: [a.id, b.id], message: `${a.id} and ${b.id} are identical and in the same place` });
      }
    }
  }

  if (parts.length >= 2) {
    for (const a of parts) {
      let nearest = Infinity;
      for (const b of parts) {
        if (b.id === a.id) continue;
        nearest = Math.min(nearest, len(sub(at(a.id), at(b.id))) - r(a.id) - r(b.id));
      }
      if (nearest > 0.15 * extent) {
        issues.push({ code: "floating", severity: "warning", partIds: [a.id], message: `${a.id} floats away from every other part` });
      }
    }
  }

  for (const p of parts) {
    if (p.explodeDistance <= 0) continue;
    const out = sub(at(p.id), center);
    if (len(out) < 0.1 * extent) continue;
    if (dot(norm(v3(p.explodeAxis)), norm(out)) < -0.5) {
      issues.push({ code: "inward_explode", severity: "warning", partIds: [p.id], message: `${p.id} explodes toward the center` });
    }
  }

  for (const step of spec.steps) {
    for (const id of step.partIds) {
      const p = byId.get(id);
      if (p && len(fullOffset(p, byId)) < 1e-6) {
        issues.push({ code: "stuck_step", severity: "warning", partIds: [p.id], message: `${p.id} is in a step but never moves` });
      }
    }
  }

  const exploded = new Map(parts.map((p) => [p.id, add(at(p.id), fullOffset(p, byId))] as const));
  const ex = (id: string) => exploded.get(id) ?? ([0, 0, 0] as V);
  for (let i = 0; i < parts.length; i++) {
    for (let j = i + 1; j < parts.length; j++) {
      const a = parts[i]!.id;
      const b = parts[j]!.id;
      const rMin = Math.min(r(a), r(b));
      if (rMin <= 0) continue;
      // Mirror the domain check for disjoint axis-aligned boxes.
      const left = parts[i]!, right = parts[j]!;
      const w = left.params.size, h = right.params.size;
      if (left.primitive === "box" && right.primitive === "box" && w && h &&
          !(left.rotationDeg ?? []).some(Boolean) && !(right.rotationDeg ?? []).some(Boolean) &&
          sub(ex(a), ex(b)).some((gap, k) => Math.abs(gap)*2 >= w[k]! + h[k]!)) continue;
      const overlapAssembled = r(a) + r(b) - len(sub(at(a), at(b)));
      const overlapExploded = r(a) + r(b) - len(sub(ex(a), ex(b)));
      const moved = len(sub(ex(a), at(a))) + len(sub(ex(b), at(b)));
      if (overlapAssembled > 0 && moved > 0 && overlapExploded > 0.8 * 2 * rMin) {
        issues.push({ code: "no_separation", severity: "warning", partIds: [a, b], message: `${a} and ${b} still overlap when exploded` });
      }
    }
  }

  const penalty = issues.reduce((sum, i) => sum + (i.severity === "error" ? 25 : 5), 0);
  return { score: Math.max(0, 100 - penalty), issues };
}
