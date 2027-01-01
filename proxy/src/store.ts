/**
 * KV-backed counters, cache and spend ledger.
 *
 * Workers KV is eventually consistent and has no atomic increment, so counters can under-count
 * under a burst that spans data centers. That is acceptable for hackathon-scale traffic; the spend
 * cap still bounds cost because the estimate is checked before every paid call. Busier traffic
 * needs the counters in a Durable Object.
 *
 * KV also takes one write per second per key and throws on the next one. Two people finishing at
 * the same moment share the spend key, so writes are retried after that second has passed.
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

const WRITE_ATTEMPTS = 3;
const WRITE_RETRY_MS = 1_100;

/** A counter couldn't be written. Thrown before any paid call, so the limits still hold. */
export class StoreBusyError extends Error {}

export class Store {
  constructor(
    private readonly kv: KVNamespace,
    private readonly sleep: (ms: number) => Promise<void>,
  ) {}

  /** Writes [value], computed again for each attempt. False when every attempt failed. */
  private async write(key: string, value: () => Promise<string>, ttlSeconds: number): Promise<boolean> {
    for (let attempt = 1; ; attempt++) {
      try {
        await this.kv.put(key, await value(), { expirationTtl: ttlSeconds });
        return true;
      } catch {
        if (attempt === WRITE_ATTEMPTS) return false;
        await this.sleep(WRITE_RETRY_MS);
      }
    }
  }

  async count(key: string): Promise<number> {
    const v = await this.kv.get(key);
    const n = v === null ? 0 : Number(v);
    return Number.isFinite(n) ? n : 0;
  }

  /** Increments and reports whether the caller is still within [limit]. */
  async hit(key: string, limit: number, ttlSeconds: number): Promise<boolean> {
    if ((await this.count(key)) >= limit) return false;
    if (!(await this.write(key, async () => String((await this.count(key)) + 1), ttlSeconds))) throw new StoreBusyError(key.split(":")[0]);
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

  /** False when the spend couldn't be recorded. The caller has paid by now, so it must not throw. */
  async addSpend(day: string, usd: number): Promise<boolean> {
    return this.write(
      `spend:${day}`,
      async () => {
        const current = await this.spend(day);
        return JSON.stringify({ requests: current.requests + 1, usd: Math.round((current.usd + usd) * 1e6) / 1e6 });
      },
      DAY_TTL * 30,
    );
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

  /** False when it couldn't be stored. A cache that misses a write only costs a later call. */
  async putJson(key: string, value: unknown, ttlSeconds: number): Promise<boolean> {
    return this.write(key, async () => JSON.stringify(value), ttlSeconds);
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
