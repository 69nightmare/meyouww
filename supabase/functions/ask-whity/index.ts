import { adminClient, json, logFailure, readJson, verifiedUserId } from "../_shared/supabase.ts";
import { cardOnly, openAiBody, readAsk, replyOf, trouble, warningIn } from "../_shared/ask.ts";

// Ask Whity: a question about her cycle goes to OpenAI without her name or account, and nothing of it is kept or
// logged here. Warning signs are found by fixed rules, before and without the AI.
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
const DAY = 86_400;

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response(null, { status: req.headers.get("origin") === site ? 204 : 403, headers: web });
  if (req.method !== "POST") return answerWith({ error: "unavailable" }, 405);
  try {
    const input = await readJson(req, 40_000);
    const db = adminClient();
    // The server may ask by itself, to see that all is well after a change: no person, no limits of a person.
    const token = req.headers.get("x-meyouww-dispatch");
    let adult = true, me: string | null = null;
    if (token) {
      if (token.length < 16 || token.length > 200 || (await db.rpc("check_dispatch_token", { p_token: token })).data !== true) return answerWith({ error: "unauthorized" }, 401);
    } else {
      me = await verifiedUserId(req);
      if (!me) return answerWith({ error: "unauthorized" }, 401);
      const { data: profile } = await db.from("profiles").select("is_adult").eq("id", me).maybeSingle();
      adult = profile?.is_adult === true;
    }
    const ask = readAsk(input);
    if (!ask) return answerWith({ status: "invalid" }, 400);
    // The card comes whatever happens next: over a limit, without a key, or with the AI out of reach.
    const warning = warningIn(ask.question, ask.facts);
    if (cardOnly(warning)) return answerWith({ status: "ok", warning, mood: "comfort", text: null, next: [] });
    if (me) {
      const may = async (key: string, limit: number, seconds: number) =>
        (await db.rpc("consume_rate_limit", { p_key: key, p_limit: limit, p_window_seconds: seconds })).data === true;
      // Hers first, then everyone's together, so one person can't use up the day or the bill.
      if (!await may("ask_whity_now:" + me, 8, 60) || !await may("ask_whity:" + me, 40, DAY)) return answerWith({ status: "limited", warning });
      if (!await may("ask_whity_all", 600, DAY)) return answerWith({ status: "busy", warning });
    }
    const key = Deno.env.get("OPENAI_API_KEY");
    if (!key) return answerWith({ status: "off", warning });
    try {
      const sent = await fetch("https://api.openai.com/v1/responses", {
        method: "POST",
        headers: { "Content-Type": "application/json", "Authorization": "Bearer " + key.trim() },
        body: JSON.stringify(openAiBody(ask, adult, warning)),
        signal: AbortSignal.timeout(40_000),
      });
      const got = await sent.json().catch(() => null);
      if (!sent.ok) {
        logFailure("ask-whity", { status: sent.status, code: got?.error?.code ?? got?.error?.type });
        // Only the server's own check learns more: OpenAI's word for it, never the key.
        return answerWith({ status: trouble(sent.status, got?.error?.code), warning, ...(token ? { code: got?.error?.code ?? got?.error?.type ?? null, http: sent.status, param: got?.error?.param ?? null } : {}) });
      }
      const reply = replyOf(got);
      if (!reply) logFailure("ask-whity", { code: "no_reply" });
      return answerWith(reply ? { status: "ok", warning, ...reply, ...(token ? { used: got?.usage ?? null } : {}) } : { status: "busy", warning });
    } catch (e) {
      logFailure("ask-whity", e);
      return answerWith({ status: "busy", warning });
    }
  } catch (e) {
    logFailure("ask-whity", e);
    return answerWith({ error: "unavailable" }, 500);
  }
});
