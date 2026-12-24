import { adminClient, readJson, logFailure } from "../_shared/supabase.ts";

// Only the phone can grant a ticket. The corresponding secret never leaves the
// browser until redemption, and there is no caller-selected email or user ID.
const site = "https://meyouww.vercel.app";
const headers = {
  "Access-Control-Allow-Origin": site,
  "Access-Control-Allow-Headers": "apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
  "Vary": "Origin",
};
const deny = () => new Response('{"message":"Approval expired. Scan a new code."}', {status:403,headers});

Deno.serve(async (req) => {
  if (req.headers.get("origin") !== site) return deny();
  if (req.method === "OPTIONS") return new Response(null, {status:204,headers});
  if (req.method !== "POST") return deny();
  try {
    const body = await readJson(req, 512);
    const proof = body?.proof;
    const ticket = body?.ticket;
    if (typeof proof !== "string" || !/^[0-9a-f]{64}$/.test(proof) ||
        typeof ticket !== "string" || !/^[0-9a-f-]{36}$/.test(ticket)) return deny();
    const digest = await crypto.subtle.digest("SHA-256",new TextEncoder().encode(proof));
    const challenge = Array.from(new Uint8Array(digest), n => n.toString(16).padStart(2,"0")).join("");
    const admin = adminClient();
    const {data: grant, error} = await admin.rpc("consume_web_login",{p_ticket:ticket,p_challenge:challenge});
    if (error || !grant?.email || !grant?.owner) return deny();
    const user = await admin.auth.admin.getUserById(grant.owner);
    if (user.error || user.data.user?.email !== grant.email || !user.data.user.email_confirmed_at) return deny();
    const {data: link,error: failure} = await admin.auth.admin.generateLink({type:"magiclink",email:grant.email});
    if (failure || link?.user?.id !== grant.owner || !link.properties?.hashed_token) return deny();
    // A new session for this browser. Never transfer the Android refresh token
    // and never put a verification link or a credential into a URL.
    const verify = await fetch(Deno.env.get("SUPABASE_URL") + "/auth/v1/verify",{
      method:"POST",redirect:"error",
      headers:{"Content-Type":"application/json","apikey":Deno.env.get("SUPABASE_ANON_KEY")!},
      body:JSON.stringify({type:"email",token_hash:link.properties.hashed_token}),
      signal:AbortSignal.timeout(8000),
    });
    if (!verify.ok) return deny();
    const session = await verify.json();
    if (session.user?.id !== grant.owner || !session.access_token || !session.refresh_token) return deny();
    return new Response(JSON.stringify({
      user:{id:grant.owner},access_token:session.access_token,refresh_token:session.refresh_token,
      expires_in:session.expires_in,expires_at:session.expires_at
    }),{headers});
  } catch (e) { logFailure("web-login",e); return deny(); }
});
