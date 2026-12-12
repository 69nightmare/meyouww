-- A periodic sweep goes through the Storage API, including during quiet periods.
-- Only expired/finished objects selected by the existing service-only RPCs are eligible.
create function private.schedule_media_cleanup() returns void
language plpgsql security definer set search_path = '' as $$
declare
  v_url text;
  v_token text;
begin
  select value into strict v_url from private.settings where key='push_dispatch_url';
  select value into strict v_token from private.settings where key='push_dispatch_token';
  if nullif(v_url,'') is null or length(v_token) < 16 or v_token is null then
    raise exception 'Media cleanup dispatch is not configured';
  end if;
  -- Recover interrupted wallpaper claims only if the file still exists. Each
  -- path is unique and the claim function rechecks the command's eligibility.
  update public.wallpaper_commands c set media_swept_at=null
   where c.media_swept_at < now() - interval '1 hour' and exists (
     select 1 from storage.objects o where o.bucket_id='wallpapers' and o.name=c.storage_path
   );
  perform net.http_post(url := v_url, body := '{"maintenance":"expired_media"}'::jsonb,
    headers := jsonb_build_object('Content-Type','application/json','x-meyouww-dispatch',v_token),
    timeout_milliseconds := 30000);
end;
$$;
revoke all on function private.schedule_media_cleanup() from public, anon, authenticated;
do $$
begin
  if to_regnamespace('cron') is not null then
    perform cron.schedule('meyouww-sweep-expired-media','*/10 * * * *','select private.schedule_media_cleanup()');
  end if;
end;
$$;
