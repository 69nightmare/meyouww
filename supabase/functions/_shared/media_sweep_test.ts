import type { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { sweepExpiredMedia } from "./media_sweep.ts";

Deno.test("an empty wallpaper queue never skips expired chat files", async () => {
  const removed: string[] = [];
  const db = {
    rpc: (fn: string) => ({ data: fn === "claim_chat_media_sweep" ? ["old-chat"] : [] }),
    storage: { from: (bucket: string) => ({ remove: (ids: string[]) => { removed.push(bucket + "/" + ids[0]); return {}; } }) },
  };
  if (!await sweepExpiredMedia(db as unknown as SupabaseClient) || removed.join() !== "chat-media/old-chat") {
    throw new Error("Expected chat cleanup");
  }
});

Deno.test("a failed wallpaper removal returns the claim and reports an incomplete sweep", async () => {
  const calls: string[] = [];
  const db = {
    rpc: (fn: string) => { calls.push(fn); return { data: fn === "claim_wallpaper_media_sweep" ? ["old-wallpaper"] : [] }; },
    storage: { from: () => ({ remove: () => { throw new Error("simulated storage failure"); } }) },
  };
  if (await sweepExpiredMedia(db as unknown as SupabaseClient) || !calls.includes("release_wallpaper_media_sweep")) {
    throw new Error("Expected retry and incomplete result");
  }
});
