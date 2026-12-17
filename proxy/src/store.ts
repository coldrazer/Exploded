/**
 * KV-backed counters, cache and spend ledger.
 *
 * Workers KV is eventually consistent and has no atomic increment, so counters can under-count
 * under a burst that spans data centers. That is acceptable for hackathon-scale traffic; the spend
 * cap still bounds cost because the estimate is checked before every paid call. See
 * SECURITY_FINDINGS.md (P1: move counters to a Durable Object).
 */

export function utcDay(nowMs: number): string {
  return new Date(nowMs).toISOString().slice(0, 10);
}

export function utcHour(nowMs: number): string {
  return new Date(nowMs).toISOString().slice(0, 13);
}

const DAY_TTL = 60 * 60 * 48;
const HOUR_TTL = 60 * 60 * 2;
export const CACHE_TTL = 60 * 60 * 24 * 30;
export const IDEMPOTENCY_TTL = 60 * 10;

export class Store {
  constructor(private readonly kv: KVNamespace) {}

  async count(key: string): Promise<number> {
    const v = await this.kv.get(key);
    const n = v === null ? 0 : Number(v);
    return Number.isFinite(n) ? n : 0;
  }

  async increment(key: string, ttlSeconds: number): Promise<number> {
    const next = (await this.count(key)) + 1;
    await this.kv.put(key, String(next), { expirationTtl: ttlSeconds });
    return next;
  }

  /** Increments and reports whether the caller is still within [limit]. */
  async hit(key: string, limit: number, ttlSeconds: number): Promise<boolean> {
    const current = await this.count(key);
    if (current >= limit) return false;
    await this.kv.put(key, String(current + 1), { expirationTtl: ttlSeconds });
    return true;
  }

  dayTtl(): number {
    return DAY_TTL;
  }

  hourTtl(): number {
    return HOUR_TTL;
  }

  async spend(day: string): Promise<{ requests: number; usd: number }> {
    const raw = await this.kv.get(`spend:${day}`);
    if (raw === null) return { requests: 0, usd: 0 };
    try {
      const v = JSON.parse(raw) as { requests?: unknown; usd?: unknown };
      return {
        requests: typeof v.requests === "number" ? v.requests : 0,
        usd: typeof v.usd === "number" ? v.usd : 0,
      };
    } catch {
      return { requests: 0, usd: 0 };
    }
  }

  async addSpend(day: string, usd: number): Promise<{ requests: number; usd: number }> {
    const current = await this.spend(day);
    const next = { requests: current.requests + 1, usd: Math.round((current.usd + usd) * 1e6) / 1e6 };
    await this.kv.put(`spend:${day}`, JSON.stringify(next), { expirationTtl: DAY_TTL * 30 });
    return next;
  }

  async getJson<T>(key: string): Promise<T | null> {
    const raw = await this.kv.get(key);
    if (raw === null) return null;
    try {
      return JSON.parse(raw) as T;
    } catch {
      return null;
    }
  }

  async putJson(key: string, value: unknown, ttlSeconds: number): Promise<void> {
    await this.kv.put(key, JSON.stringify(value), { expirationTtl: ttlSeconds });
  }

  async ping(): Promise<boolean> {
    try {
      await this.kv.get("health:ping");
      return true;
    } catch {
      return false;
    }
  }
}
