/** Prompt rules, kept in step with domain/.../PromptRules.kt. */

export const PROMPT_MIN = 3;
export const PROMPT_MAX = 200;

export type PromptCheck = { ok: true; clean: string; normalized: string } | { ok: false; code: "invalid_prompt"; message: string };

// eslint-disable-next-line no-control-regex
const CONTROL = /[\u0000-\u001f\u007f-\u009f]/;

export function normalizePrompt(prompt: string): string {
  return prompt.trim().replace(/\s+/g, " ").toLowerCase();
}

export function checkPrompt(input: unknown): PromptCheck {
  if (typeof input !== "string") return { ok: false, code: "invalid_prompt", message: "prompt must be a string" };
  if (CONTROL.test(input.replace(/[\t\n\r]/g, " "))) {
    return { ok: false, code: "invalid_prompt", message: "Remove control characters from the question." };
  }
  const clean = input.trim().replace(/\s+/g, " ");
  if (clean.length < PROMPT_MIN) {
    return { ok: false, code: "invalid_prompt", message: 'Ask about an object, like "How does a jet engine work?"' };
  }
  if (clean.length > PROMPT_MAX) {
    return { ok: false, code: "invalid_prompt", message: `Keep it under ${PROMPT_MAX} characters.` };
  }
  return { ok: true, clean, normalized: normalizePrompt(clean) };
}

/**
 * Cheap server-side screen that runs before any paid call. Claude applies the full policy too
 * (decline_request tool); this only catches the obvious cases for free.
 */
const BLOCKED: RegExp[] = [
  /\b(gun|guns|rifle|pistol|firearm|handgun|shotgun|silencer|suppressor)\b/i,
  /\b(bomb|explosive|detonator|grenade|ied|napalm|thermite)\b/i,
  /\b(meth|methamphetamine|fentanyl|cocaine|heroin)\b/i,
  /\b(nerve agent|sarin|ricin|anthrax|bioweapon|chemical weapon|nuclear weapon)\b/i,
  /\b(porn|pornographic|nude|nudes|sex toy)\b/i,
];

export function screenPrompt(clean: string): { allowed: true } | { allowed: false; message: string } {
  if (BLOCKED.some((re) => re.test(clean))) {
    return { allowed: false, message: "EXPLODED explains everyday machines and tools. Try something like a bicycle hub or a camera lens." };
  }
  return { allowed: true };
}
