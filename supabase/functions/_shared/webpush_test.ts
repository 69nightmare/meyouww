import { assertEquals } from "jsr:@std/assert@1";
import { callAlert, encryptFor, newPushKeys, pushAuthorization, sendToBrowser } from "./webpush.ts";

const un64 = (t: string) => Uint8Array.from(atob(t.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0)) as Uint8Array<ArrayBuffer>;
const b64 = (b: Uint8Array) => btoa(String.fromCharCode(...b)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

Deno.test("encrypts exactly like the example in RFC 8291", async () => {
  const pub = "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
  const raw = un64(pub);
  const jwk = { kty: "EC", crv: "P-256", x: b64(raw.slice(1, 33)), y: b64(raw.slice(33)), ext: true };
  const curve = { name: "ECDH", namedCurve: "P-256" };
  const keys = {
    publicKey: await crypto.subtle.importKey("raw", raw, curve, true, []),
    privateKey: await crypto.subtle.importKey("jwk", { ...jwk, d: "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw" }, curve, false, ["deriveBits"]),
  };
  const out = await encryptFor(
    { endpoint: "", p256dh: "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4", auth: "BTBZMqHH6r4Tts7J_aSIgg" },
    "When I grow up, I want to be a watermelon",
    { salt: un64("DGv6ra1nlYgDCS1FRnbzlw"), keys },
  );
  assertEquals(
    b64(out),
    "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
  );
});

Deno.test("signs for the push service it sends to", async () => {
  const keys = await newPushKeys();
  const header = await pushAuthorization("https://web.push.apple.com/abc", keys, 0);
  const [head, claims, signature] = /^vapid t=([^,]+), k=/.exec(header)![1].split(".");
  assertEquals(JSON.parse(atob(claims.replace(/-/g, "+").replace(/_/g, "/"))), { aud: "https://web.push.apple.com", exp: 21600, sub: "https://meyouww.vercel.app" });
  const key = await crypto.subtle.importKey("raw", un64(keys.public), { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
  assertEquals(await crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, key, un64(signature), new TextEncoder().encode(head + "." + claims)), true);
});

Deno.test("never sends anywhere but a push service", async () => {
  const keys = await newPushKeys();
  for (const endpoint of ["http://fcm.googleapis.com/x", "https://example.com/x", "https://fcm.googleapis.com.evil.test/x", "https://fcm.googleapis.com:8443/x"]) {
    assertEquals(await sendToBrowser({ endpoint, p256dh: "", auth: "" }, "", keys, 45, "t"), "gone");
  }
});

Deno.test("says the right thing about a call", () => {
  const call = { status: "invited", name: "Mira", video: true, group: false, left: 40000 };
  assertEquals(callAlert("invite", "r", call)?.kind, "invite");
  assertEquals(callAlert("invite", "r", { ...call, left: 0 }), null);
  assertEquals(callAlert("invite", "r", { ...call, status: "joined" }), null);
  assertEquals(callAlert("stop", "r", { ...call, status: "missed" })?.kind, "missed");
  assertEquals(callAlert("stop", "r", { ...call, status: "cancelled" })?.kind, "missed");
  assertEquals(callAlert("stop", "r", { ...call, status: "declined" })?.kind, "taken");
  assertEquals(callAlert("stop", "r", { ...call, status: "ended" }), null);
  assertEquals(callAlert("taken", "r", { ...call, status: "joined" })?.kind, "taken");
  assertEquals(callAlert("invite", "r", null), null);
});
