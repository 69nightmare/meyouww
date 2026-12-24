import { adminClient, json, readJson, verifiedUserId, logFailure } from "../_shared/supabase.ts";
import { sendDataMessage } from "../_shared/fcm.ts";

import { type Browser, callAlert, newPushKeys, sendToBrowser } from "../_shared/webpush.ts";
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
/** Rings the person's browsers, or tells them the call is over. Never holds up the phone's own ring. */
async function alertBrowsers(db: ReturnType<typeof adminClient>, room: string, person: string, event: string) {
  const {data: call} = await db.rpc("web_call_alert",{p_room:room,p_user:person});
  const alert = callAlert(event,room,call), browsers: Browser[] = call?.browsers ?? [];
  if (!alert || !browsers.length) return 0;
  const {data: keys} = await db.rpc("web_push_keys");
  if (!keys?.private || !keys?.public) return 0;
  const ttl = alert.kind === "invite" ? Math.max(1,Math.ceil(alert.left/1000)) : alert.kind === "missed" ? 86400 : 60;
  const sent = await Promise.all(browsers.map(b => sendToBrowser(b,JSON.stringify(alert),keys,ttl,room.replaceAll("-","")).catch(() => "failed")));
  const gone = browsers.filter((_,i) => sent[i] === "gone").map(b => b.endpoint);
  if (gone.length) await db.rpc("web_push_gone",{p_endpoints:gone});
  return sent.filter(s => s === "ok").length;
}
/** The public key a browser subscribes with. The pair is made the first time anyone asks. */
async function pushKey(db: ReturnType<typeof adminClient>) {
  const {data: kept} = await db.rpc("web_push_keys");
  if (kept?.public) return kept.public;
  const made = await newPushKeys();
  const {data} = await db.rpc("web_push_keys",{p_private:made.private,p_public:made.public});
  return data?.public;
}
const deny = () => answerWith({error:"unavailable"},403);
Deno.serve(async req => {
  if (req.method === "OPTIONS") return new Response(null, {status: req.headers.get("origin") === site ? 204 : 403, headers: web});
  try {
    if (req.method !== "POST") return deny();
    const input = await readJson(req,1024);
    if (input?.push === "key") {
      if (!await verifiedUserId(req)) return deny();
      const key = await pushKey(adminClient());
      return key ? answerWith({key}) : answerWith({error:"unavailable"},503);
    }
    if (!input || typeof input.id !== "string" || !uuid.test(input.id)) return deny();
    const id = input.id;
    const token = req.headers.get("x-meyouww-dispatch");
    if (token) {
      const db = adminClient();
      if (token.length<16 || token.length>200 ||
          (await db.rpc("check_dispatch_token",{p_token:token})).data !== true) return deny();
      if (typeof input.recipient !== "string" || !uuid.test(input.recipient) ||
          typeof input.event !== "string" || !["invite","stop","taken"].includes(input.event)) return deny();
      const rung = alertBrowsers(db,id,input.recipient,input.event).catch(() => 0);
      if (input.event === "taken") return answerWith({web:await rung});
      if (input.event === "stop") await endRelays(db,id).catch(() => {});
      const {data: devices,error} = await db.from("devices").select("id")
        .eq("user_id",input.recipient).is("revoked_at",null);
      if (error) return answerWith({error:"devices"},503);
      if (!devices?.length) return answerWith({sent:0,web:await rung});
      const {data: tokens} = await db.from("push_tokens").select("device_id,token")
        .in("device_id",devices.map((d:{id:string})=>d.id));
      let sent = 0;
      // All of someone's devices at the same time: the second must not wait for the first.
      await Promise.all((tokens ?? []).map(async (row:{device_id:string;token:string}) => {
        const r = await sendDataMessage(row.token,{type:"call",room:id,event:input.event as string},
          "high",input.event==="invite"?"45s":"60s");
        if (r.ok) sent++;
        else if (r.unregistered) await db.from("push_tokens").delete()
          .eq("device_id",row.device_id).eq("token",row.token);
        else logFailure("call-gateway.push",r,{code:r.error});
      }));
      return answerWith({sent,web:await rung});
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
  } catch (e) { logFailure("call-gateway",e); return answerWith({error:"unavailable"},503); }
});
