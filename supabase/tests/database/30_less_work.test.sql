-- The activity list says the same as before with one look at each person, and a profile only checks a new time zone.
begin;
create extension if not exists pgtap with schema extensions;
select plan(11);
insert into auth.users (id, email) values ('aaaaaaaa-0000-0000-0000-000000000001', 'riya@meyouww.test'), ('bbbbbbbb-0000-0000-0000-000000000002', 'sam@meyouww.test');
update public.profiles set username = 'sam_' || left(id::text, 4), display_name = 'Sam' where id = 'bbbbbbbb-0000-0000-0000-000000000002';
create function pg_temp.as_user(p uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', p, 'role', 'authenticated')::text, true);
$$;
insert into public.activity (recipient_id, actor_id, kind, created_at) select 'aaaaaaaa-0000-0000-0000-000000000001', case when n % 3 = 0 then null else 'bbbbbbbb-0000-0000-0000-000000000002'::uuid end, 'friend_accepted', now() - n * interval '1 minute' from generate_series(1, 60) n;
insert into public.devices (user_id, installation_id, platform, timezone) values ('aaaaaaaa-0000-0000-0000-000000000001', 'install-riya-0001', 'android', 'Asia/Kolkata');
set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(jsonb_array_length(public.list_activity()), 50, 'fifty at a time');
select is(jsonb_array_length(public.list_activity(5)), 5, 'or as many as asked');
select is(public.list_activity(3) -> 0 -> 'actor' ->> 'display_name', 'Sam', 'with who it was');
select is(public.list_activity(3) -> 2 -> 'actor', 'null'::jsonb, 'or nobody');
select ok((public.list_activity(3) -> 0 ->> 'created_at')::timestamptz > (public.list_activity(3) -> 1 ->> 'created_at')::timestamptz, 'newest first');
select is(jsonb_array_length(public.list_activity(100, now() - interval '50 minutes 30 seconds')), 10, 'and the next page after the last');
create function pg_temp.tz(z text) returns text language plpgsql as $$ begin
  perform public.upsert_device_profile('install-riya-0001', jsonb_build_object('width_px', 1080, 'height_px', 2400, 'density_dpi', 420, 'sdk_int', 34, 'timezone', z));
  return public.web_timezone(); end $$;
select is(public.upsert_device_profile('install-riya-0001', '{"width_px":1080,"height_px":2400,"density_dpi":420,"sdk_int":34,"timezone":"Asia/Kolkata"}') ->> 'status', 'ok', 'the same zone is taken as it is');
select is(pg_temp.tz('Europe/Berlin'), 'Europe/Berlin', 'a new one is checked and kept');
select is(pg_temp.tz('Mars/Olympus'), 'Europe/Berlin', 'one that doesn''t exist isn''t');
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.list_activity(), '[]'::jsonb, 'nobody sees someone else''s');
reset role;
select is((select count(*)::int from pg_catalog.pg_indexes where indexname in ('encrypted_messages_recipient_idx', 'calls_host_idx', 'web_messages_sender_idx')), 3, 'the links are indexed');
select * from finish();
rollback;
