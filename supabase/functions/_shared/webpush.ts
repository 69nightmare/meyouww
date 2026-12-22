// Web Push for calls (RFC 8291 encryption, RFC 8292 signing), with nothing but Web Crypto.
// The push service (Google, Apple, Mozilla, Microsoft) only sees that something was sent.

export interface Browser {
  endpoint: string;
  p256dh: string;
  auth: string;
}

const utf8 = new TextEncoder();
type Bytes = Uint8Array<ArrayBuffer>;
const P256 = { name: "ECDH", namedCurve: "P-256" };
const PUSH_HOST =
  /^(fcm\.googleapis\.com|jmt17\.google\.com|updates\.push\.services\.mozilla\.com|[a-z0-9-]+\.push\.apple\.com|[a-z0-9-]+\.notify\.windows\.com)$/;

function toUrl64(bytes: Bytes): string {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function fromUrl64(text: string): Bytes {
  const binary = atob(text.replace(/-/g, "+").replace(/_/g, "/"));
  const out = new Uint8Array(new ArrayBuffer(binary.length));
  for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i);
  return out;
}

function join(...parts: Uint8Array[]): Bytes {
  const out = new Uint8Array(new ArrayBuffer(parts.reduce((n, p) => n + p.length, 0)));
  let at = 0;
  for (const p of parts) {
    out.set(p, at);
    at += p.length;
  }
  return out;
}

/** The server's signing pair: a private JWK as text, and the public key browsers subscribe with. */
export async function newPushKeys(): Promise<{ private: string; public: string }> {
  const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]) as CryptoKeyPair;
  return {
    private: JSON.stringify(await crypto.subtle.exportKey("jwk", pair.privateKey)),
    public: toUrl64(new Uint8Array(await crypto.subtle.exportKey("raw", pair.publicKey))),
  };
}

async function hkdf(salt: Bytes, secret: Bytes, info: Bytes, length: number): Promise<Bytes> {
  const key = await crypto.subtle.importKey("raw", secret, "HKDF", false, ["deriveBits"]);
  return new Uint8Array(await crypto.subtle.deriveBits({ name: "HKDF", hash: "SHA-256", salt, info }, key, length * 8));
}

/** One aes128gcm record that only this browser can open. [fixed] is for the RFC's own example. */
export async function encryptFor(
  browser: Browser,
  text: string,
  fixed?: { salt: Bytes; keys: CryptoKeyPair },
): Promise<Bytes> {
  const theirs = fromUrl64(browser.p256dh);
  const keys = fixed?.keys ?? await crypto.subtle.generateKey(P256, true, ["deriveBits"]) as CryptoKeyPair;
  const ours = new Uint8Array(await crypto.subtle.exportKey("raw", keys.publicKey));
  const peer = await crypto.subtle.importKey("raw", theirs, P256, false, []);
  const shared = new Uint8Array(await crypto.subtle.deriveBits({ name: "ECDH", public: peer }, keys.privateKey, 256));
  const secret = await hkdf(fromUrl64(browser.auth), shared, join(utf8.encode("WebPush: info\0"), theirs, ours), 32);
  const salt = fixed?.salt ?? crypto.getRandomValues(new Uint8Array(new ArrayBuffer(16)));
  const cek = await hkdf(salt, secret, join(utf8.encode("Content-Encoding: aes128gcm\0")), 16);
  const nonce = await hkdf(salt, secret, join(utf8.encode("Content-Encoding: nonce\0")), 12);
  const key = await crypto.subtle.importKey("raw", cek, "AES-GCM", false, ["encrypt"]);
  const sealed = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv: nonce }, key, join(utf8.encode(text), Uint8Array.of(2))));
  return join(salt, Uint8Array.of(0, 0, 16, 0, ours.length), ours, sealed);
}

/** Says who is sending, for this push service only. */
export async function pushAuthorization(endpoint: string, keys: { private: string; public: string }, now = Date.now()): Promise<string> {
  const part = (o: unknown) => toUrl64(join(utf8.encode(JSON.stringify(o))));
  const claims = part({ typ: "JWT", alg: "ES256" }) + "." +
    part({ aud: new URL(endpoint).origin, exp: Math.floor(now / 1000) + 6 * 3600, sub: "https://meyouww.vercel.app" });
  const key = await crypto.subtle.importKey("jwk", JSON.parse(keys.private), { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
  const signature = await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, utf8.encode(claims));
  return `vapid t=${claims}.${toUrl64(new Uint8Array(signature))}, k=${keys.public}`;
}

/** "gone": this browser no longer takes messages and can be forgotten. */
export async function sendToBrowser(
  browser: Browser,
  text: string,
  keys: { private: string; public: string },
  ttl: number,
  topic: string,
): Promise<"ok" | "gone" | "failed"> {
  const url = new URL(browser.endpoint);
  if (url.protocol !== "https:" || url.port || !PUSH_HOST.test(url.hostname)) return "gone";
  const response = await fetch(url, {
    method: "POST",
    redirect: "error",
    headers: {
      Authorization: await pushAuthorization(browser.endpoint, keys),
      "Content-Encoding": "aes128gcm",
      "Content-Type": "application/octet-stream",
      TTL: String(ttl),
      Urgency: "high",
      // A newer message about the same call replaces one that hasn't arrived yet.
      Topic: topic,
    },
    body: await encryptFor(browser, text),
    signal: AbortSignal.timeout(6000),
  });
  await response.body?.cancel();
  return response.ok ? "ok" : response.status === 404 || response.status === 410 ? "gone" : "failed";
}

export type CallAlert = { kind: "invite" | "missed" | "taken"; room: string; name: string; video: boolean; group: boolean; left: number };

/** What a browser hears about a call, or null when it has nothing to do with it. */
export function callAlert(
  event: string,
  room: string,
  call: { status?: string; name?: string | null; video?: boolean; group?: boolean; left?: number } | null,
): CallAlert | null {
  if (!call) return null;
  const waiting = call.status === "invited" || call.status === "ringing";
  const kind = event === "invite" && waiting && (call.left ?? 0) > 1000
    ? "invite"
    : event === "taken" || (event === "stop" && call.status === "declined")
    ? "taken"
    : event === "stop" && (call.status === "missed" || call.status === "cancelled")
    ? "missed"
    : null;
  if (!kind) return null;
  return { kind, room, name: String(call.name ?? "").slice(0, 60) || "Meyouww", video: !!call.video, group: !!call.group, left: Math.round(call.left ?? 0) };
}
