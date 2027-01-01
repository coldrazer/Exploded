/** Bindings and vars the Worker receives. Secrets come from `wrangler secret put`. */
export interface Env {
  EXPLODED_KV: KVNamespace;
  ANTHROPIC_API_KEY?: string;
  TOKEN_SIGNING_KEY?: string;
  MODEL?: string;
  /** output_config.effort for every call. Set it empty for a model without effort levels. */
  EFFORT?: string;
  DAILY_USD_CAP?: string;
  INPUT_USD_PER_MTOK?: string;
  OUTPUT_USD_PER_MTOK?: string;
  GENERATIONS_PER_TOKEN_PER_DAY?: string;
  GENERATIONS_PER_IP_PER_DAY?: string;
  REQUESTS_PER_IP_PER_DAY?: string;
  REGISTRATIONS_PER_IP_PER_HOUR?: string;
  AI_CALLS_PER_TOKEN_PER_DAY?: string;
  SHARES_PER_TOKEN_PER_DAY?: string;
  /** Optional secret for scripts/eval.py: bypasses cache reads and per-token limits, never the spend cap. */
  EVAL_KEY?: string;
  /** Test-only override for the Anthropic endpoint. */
  ANTHROPIC_BASE_URL?: string;
}

export interface Config {
  apiKey: string;
  signingKey: string;
  model: string;
  effort: string | null;
  dailyUsdCap: number;
  inputUsdPerMTok: number;
  outputUsdPerMTok: number;
  generationsPerTokenPerDay: number;
  generationsPerIpPerDay: number;
  requestsPerIpPerDay: number;
  registrationsPerIpPerHour: number;
  aiCallsPerTokenPerDay: number;
  sharesPerTokenPerDay: number;
  evalKey: string | null;
  anthropicBaseUrl: string;
}

export class ConfigError extends Error {}

function num(value: string | undefined, name: string, fallback: number): number {
  if (value === undefined || value === "") return fallback;
  const n = Number(value);
  if (!Number.isFinite(n) || n < 0) throw new ConfigError(`${name} must be a non-negative number`);
  return n;
}

/** Validates configuration on every request; a missing secret fails loudly instead of half-working. */
export function loadConfig(env: Env): Config {
  if (!env.EXPLODED_KV) throw new ConfigError("EXPLODED_KV binding is missing");
  if (!env.ANTHROPIC_API_KEY) throw new ConfigError("ANTHROPIC_API_KEY secret is missing");
  if (!env.TOKEN_SIGNING_KEY || env.TOKEN_SIGNING_KEY.length < 32) {
    throw new ConfigError("TOKEN_SIGNING_KEY secret is missing or shorter than 32 characters");
  }
  return {
    apiKey: env.ANTHROPIC_API_KEY,
    signingKey: env.TOKEN_SIGNING_KEY,
    model: env.MODEL && env.MODEL.length > 0 ? env.MODEL : "claude-sonnet-5-5",
    effort: env.EFFORT === undefined ? "low" : env.EFFORT.trim() || null,
    dailyUsdCap: num(env.DAILY_USD_CAP, "DAILY_USD_CAP", 5),
    inputUsdPerMTok: num(env.INPUT_USD_PER_MTOK, "INPUT_USD_PER_MTOK", 2),
    outputUsdPerMTok: num(env.OUTPUT_USD_PER_MTOK, "OUTPUT_USD_PER_MTOK", 10),
    generationsPerTokenPerDay: num(env.GENERATIONS_PER_TOKEN_PER_DAY, "GENERATIONS_PER_TOKEN_PER_DAY", 20),
    generationsPerIpPerDay: num(env.GENERATIONS_PER_IP_PER_DAY, "GENERATIONS_PER_IP_PER_DAY", 60),
    requestsPerIpPerDay: num(env.REQUESTS_PER_IP_PER_DAY, "REQUESTS_PER_IP_PER_DAY", 300),
    registrationsPerIpPerHour: num(env.REGISTRATIONS_PER_IP_PER_HOUR, "REGISTRATIONS_PER_IP_PER_HOUR", 5),
    aiCallsPerTokenPerDay: num(env.AI_CALLS_PER_TOKEN_PER_DAY, "AI_CALLS_PER_TOKEN_PER_DAY", 60),
    sharesPerTokenPerDay: num(env.SHARES_PER_TOKEN_PER_DAY, "SHARES_PER_TOKEN_PER_DAY", 10),
    evalKey: env.EVAL_KEY && env.EVAL_KEY.length >= 24 ? env.EVAL_KEY : null,
    anthropicBaseUrl: env.ANTHROPIC_BASE_URL ?? "https://api.anthropic.com",
  };
}
