import { adminClient, json, readJson, verifiedUserId } from "../_shared/supabase.ts";
import { sendDataMessage } from "../_shared/fcm.ts";

const uuid = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
const deny = () => json({error:"unavailable"},403);
Deno.serve(async req => {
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
      const {data: devices,error} = await db.from("devices").select("id")
        .eq("user_id",input.recipient).is("revoked_at",null);
      if (error) return json({error:"devices"},503);
      if (!devices?.length) return json({sent:0});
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
      return json({sent});
    }
    // Use the caller JWT, never the admin client, for authorization and rate limiting.
    if (!await verifiedUserId(req)) return deny();
    const gate = await fetch(Deno.env.get("SUPABASE_URL")+"/rest/v1/rpc/call_command",{
      method:"POST", headers:{"Content-Type":"application/json",
        apikey:Deno.env.get("SUPABASE_ANON_KEY")!, Authorization:req.headers.get("Authorization")!},
      body:JSON.stringify({op:"turn",room_id:id}),signal:AbortSignal.timeout(4500)
    });
    if (!gate.ok || (await gate.json()).state!=="ok") return deny();
    const key = Deno.env.get("TURN_KEY_ID"), secret = Deno.env.get("TURN_KEY_API_TOKEN");
    if (!key || !secret || Deno.env.get("TURN_ENABLED") !== "true") return json({iceServers:[]});
    const answer = await fetch("https://rtc.live.cloudflare.com/v1/turn/keys/"+encodeURIComponent(key)+"/credentials/generate-ice-servers",{
      method:"POST",headers:{Authorization:"Bearer "+secret,"Content-Type":"application/json"},
      body:JSON.stringify({ttl:3600}),signal:AbortSignal.timeout(4500)
    });
    if (!answer.ok) return json({error:"relay"},503);
    const {iceServers} = await answer.json();
    if (!Array.isArray(iceServers)) return json({error:"relay"},503);
    return Response.json({iceServers},{headers:{"Cache-Control":"no-store"}});
  } catch { return json({error:"unavailable"},503); }
});
