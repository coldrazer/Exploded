/** Small WebCrypto helpers (available in Workers and Node 20+). */

const enc = new TextEncoder();

export async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", enc.encode(value));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function b64url(bytes: Uint8Array): string {
  let s = "";
  bytes.forEach((b) => (s += String.fromCharCode(b)));
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function fromB64url(value: string): Uint8Array | null {
  if (!/^[A-Za-z0-9_-]*$/.test(value)) return null;
  const pad = value.length % 4 === 0 ? "" : "=".repeat(4 - (value.length % 4));
  try {
    const bin = atob(value.replace(/-/g, "+").replace(/_/g, "/") + pad);
    return Uint8Array.from(bin, (c) => c.charCodeAt(0));
  } catch {
    return null;
  }
}

async function hmacKey(secret: string): Promise<CryptoKey> {
  return crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);
}

/** Install token: base64url(payload).base64url(HMAC-SHA256(payload)). Payload = installId.issuedAtSeconds */
export async function issueToken(secret: string, installId: string, issuedAtSeconds: number): Promise<string> {
  const payload = enc.encode(`${installId}.${issuedAtSeconds}`);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", await hmacKey(secret), payload));
  return `${b64url(payload)}.${b64url(sig)}`;
}

/** Returns the install id for a valid token, or null. Constant-time comparison via crypto.subtle.verify. */
export async function verifyToken(secret: string, token: string): Promise<string | null> {
  if (token.length > 256) return null;
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const payload = fromB64url(parts[0] ?? "");
  const sig = fromB64url(parts[1] ?? "");
  if (!payload || !sig || sig.length !== 32) return null;
  const ok = await crypto.subtle.verify("HMAC", await hmacKey(secret), sig, payload);
  if (!ok) return null;
  const text = new TextDecoder().decode(payload);
  const [installId] = text.split(".");
  return installId && /^[a-f0-9-]{36}$/.test(installId) ? installId : null;
}
