import { adminClient, json, readJson, verifiedUserId } from "../_shared/supabase.ts";
import { sendDataMessage } from "../_shared/fcm.ts";

const uuid = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
// Calls on the web need the same short-lived relay access as phones.
const site = "https://meyouww.vercel.app";
const web = {
  "Access-Control-Allow-Origin": site,
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Cache-Control": "no-store",
  "Vary": "Origin",
};
function answerWith(body: unknown, status = 200) {
  const r = json(body, status);
  for (const [k, v] of Object.entries(web)) r.headers.set(k, v);
  return r;
}
const relays = (key: string) => "https://rtc.live.cloudflare.com/v1/turn/keys/" + encodeURIComponent(key) + "/credentials/";
// Relay passes last an hour, so they are cancelled as soon as their owner leaves the call.
async function endRelays(db: ReturnType<typeof adminClient>, room: string) {
  const key = Deno.env.get("TURN_KEY_ID"), secret = Deno.env.get("TURN_KEY_API_TOKEN");
  if (!key || !secret) return;
  const {data: names} = await db.rpc("take_ended_relays",{p_room:room});
  if (!Array.isArray(names)) return;
  await Promise.allSettled(names.map((name: string) => fetch(relays(key)+encodeURIComponent(name)+"/revoke",
    {method:"POST",headers:{Authorization:"Bearer "+secret},signal:AbortSignal.timeout(4500)})));
}
const deny = () => answerWith({error:"unavailable"},403);
Deno.serve(async req => {
  if (req.method === "OPTIONS") return new Response(null, {status: req.headers.get("origin") === site ? 204 : 403, headers: web});
  try {
    if (req.method !== "POST") return deny();
    const input = await readJson(req,1024);
    if (!input || typeof input.id !== "string" || !uuid.test(input.id)) return deny();
    const id = input.id;
    const token = req.headers.get("x-meyouww-dispatch");
    if (token) {
      const db = adminClient();
      if (token.length<16 || token.length>200 ||
          (await db.rpc("check_dispatch_token",{p_token:token})).data !== true) return deny();
      if (typeof input.recipient !== "string" || !uuid.test(input.recipient) ||
          (input.event !== "invite" && input.event !== "stop")) return deny();
      if (input.event === "stop") await endRelays(db,id).catch(() => {});
      const {data: devices,error} = await db.from("devices").select("id")
        .eq("user_id",input.recipient).is("revoked_at",null);
      if (error) return answerWith({error:"devices"},503);
      if (!devices?.length) return answerWith({sent:0});
      const {data: tokens} = await db.from("push_tokens").select("device_id,token")
        .in("device_id",devices.map((d:{id:string})=>d.id));
      let sent = 0;
      for (const row of tokens ?? []) {
        const r = await sendDataMessage(row.token,{type:"call",room:id,event:input.event},
          "high",input.event==="invite"?"45s":"60s");
        if (r.ok) sent++;
        else if (r.unregistered) await db.from("push_tokens").delete()
          .eq("device_id",row.device_id).eq("token",row.token);
      }
      return answerWith({sent});
    }
    // Use the caller JWT, never the admin client, for authorization and rate limiting.
    const user = await verifiedUserId(req);
    if (!user) return deny();
    const gate = await fetch(Deno.env.get("SUPABASE_URL")+"/rest/v1/rpc/call_command",{
      method:"POST", headers:{"Content-Type":"application/json",
        apikey:Deno.env.get("SUPABASE_ANON_KEY")!, Authorization:req.headers.get("Authorization")!},
      body:JSON.stringify({op:"turn",room_id:id}),signal:AbortSignal.timeout(4500)
    });
    if (!gate.ok || (await gate.json()).state!=="ok") return deny();
    const key = Deno.env.get("TURN_KEY_ID"), secret = Deno.env.get("TURN_KEY_API_TOKEN");
    if (!key || !secret || Deno.env.get("TURN_ENABLED") !== "true") return answerWith({iceServers:[]});
    const answer = await fetch(relays(key)+"generate-ice-servers",{
      method:"POST",headers:{Authorization:"Bearer "+secret,"Content-Type":"application/json"},
      body:JSON.stringify({ttl:3600}),signal:AbortSignal.timeout(4500)
    });
    if (!answer.ok) return answerWith({error:"relay"},503);
    const {iceServers} = await answer.json();
    if (!Array.isArray(iceServers)) return answerWith({error:"relay"},503);
    const names = [...new Set(iceServers.map((s: {username?: unknown}) => s?.username).filter(n => typeof n === "string" && n))];
    // Never hold up a call because the note failed: the pass still ends by itself.
    if (names.length) await Promise.resolve(adminClient().rpc("note_relay",{p_room:id,p_user:user,p_names:names})).catch(() => {});
    return answerWith({iceServers});
  } catch { return answerWith({error:"unavailable"},503); }
});
