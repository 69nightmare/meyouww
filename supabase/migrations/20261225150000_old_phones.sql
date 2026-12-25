-- Reminds people whose app is too old, at 11 in the morning and 7 in the evening in India, until they have updated.
-- The oldest version that is fine is a setting: raise it later without a new release.
insert into private.settings (key, value) values ('oldest_app', '0.44.0') on conflict (key) do nothing;

create function private.version_parts(p text)
returns integer[]
language sql
immutable
set search_path = ''
as $$
  select case when p ~ '^v?\d{1,6}(\.\d{1,6}){0,3}(-|$)' then string_to_array(split_part(ltrim(p, 'v'), '-', 1), '.')::integer[] end;
$$;

create function private.remind_old_phones()
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_oldest text;
  v_user uuid;
  v_count integer := 0;
begin
  select value into v_oldest from private.settings where key = 'oldest_app';
  if private.version_parts(v_oldest) is null then return 0; end if;
  -- One push per person; push-dispatch sends it only to their phones that are too old. A phone nobody has opened for
  -- two months is left in peace.
  for v_user in
    select distinct d.user_id from public.devices d join public.push_tokens t on t.device_id = d.id
     where d.revoked_at is null and d.platform = 'android' and d.last_seen_at > now() - interval '60 days'
       and private.version_parts(d.app_version) < private.version_parts(v_oldest)
  loop
    perform private.dispatch_push(v_user, jsonb_build_object('type', 'update', 'below', v_oldest), 'friends_v1');
    v_count := v_count + 1;
  end loop;
  return v_count;
end;
$$;
revoke all on function private.version_parts(text) from public, anon, authenticated;
revoke all on function private.remind_old_phones() from public, anon, authenticated;

do $$
begin
  if to_regnamespace('cron') is not null then
    perform cron.schedule('meyouww-old-phones', '30 5,13 * * *', 'select private.remind_old_phones()');
  end if;
end;
$$;
