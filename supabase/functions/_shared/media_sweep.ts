import type { adminClient } from "./supabase.ts";

type SweepClient = ReturnType<typeof adminClient>;

async function sweepBucket(db: SweepClient, bucket: string, claimRpc: string) {
  let paths: string[] = [];
  try {
    const { data, error } = await db.rpc(claimRpc, { p_limit: 25 });
    if (error || !Array.isArray(data)) return false;
    paths = data;
    if (paths.length === 0) return true;
    const deletion = await db.storage.from(bucket).remove(paths);
    if (!deletion.error) return true;
  } catch {
    // The scheduler will retry. Never record object names in diagnostics.
  }
  if (bucket === "wallpapers" && paths.length > 0) {
    await db.rpc("release_wallpaper_media_sweep", { p_paths: paths });
  }
  return false;
}

export async function sweepExpiredMedia(db: SweepClient): Promise<boolean> {
  const outcomes = await Promise.allSettled([
    sweepBucket(db, "wallpapers", "claim_wallpaper_media_sweep"),
    sweepBucket(db, "chat-media", "claim_chat_media_sweep"),
    sweepBucket(db, "avatars", "claim_avatar_sweep"),
  ]);
  return outcomes.every(result => result.status === "fulfilled" && result.value);
}
