-- Calls reach the installed web app when it is closed: Web Push, encrypted for that one browser.

-- One row per browser that asked for call alerts. It ends with the sign-in that made it.
create table private.web_push (
  endpoint text primary key check (char_length(endpoint) <= 1000 and endpoint ~
    '^https://(fcm\.googleapis\.com|jmt17\.google\.com|updates\.push\.services\.mozilla\.com|web\.push\.apple\.com|[a-z0-9-]+\.push\.apple\.com|[a-z0-9-]+\.notify\.windows\.com)/[^[:space:]]+$'),
  owner_id uuid not null references auth.users on delete cascade,
  session_id uuid not null,
  p256dh text not null check (p256dh ~ '^[A-Za-z0-9_-]{87}$'),
  auth text not null check (auth ~ '^[A-Za-z0-9_-]{22}$'),
  seen timestamptz not null default now()
);
create index web_push_owner on private.web_push (owner_id);
alter table private.web_push enable row level security;
revoke all on private.web_push from public, anon, authenticated;

create function public.web_push(op text, arg jsonb default '{}'::jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_session uuid := nullif(auth.jwt() ->> 'session_id', '')::uuid;
begin
  if op = 'save' then
    if v_session is null then raise exception 'Sign in again to get call alerts'; end if;
    if not private.consume_rate_limit('web-push:' || v_uid, 60, interval '1 hour') then
      raise exception 'Please try again later';
    end if;
    -- The same browser may have belonged to someone else's sign-in before.
    insert into private.web_push (endpoint, owner_id, session_id, p256dh, auth)
    values (arg ->> 'endpoint', v_uid, v_session, arg ->> 'p256dh', arg ->> 'auth')
    on conflict (endpoint) do update
      set owner_id = excluded.owner_id, session_id = excluded.session_id,
          p256dh = excluded.p256dh, auth = excluded.auth, seen = now();
    delete from private.web_push w where w.owner_id = v_uid and w.endpoint not in (
      select endpoint from private.web_push where owner_id = v_uid order by seen desc, endpoint limit 8);
  elsif op = 'drop' then
    delete from private.web_push where owner_id = v_uid and endpoint = arg ->> 'endpoint';
  else
    raise exception 'Unknown request';
  end if;
  return '{"status":"ok"}';
end;
$$;
revoke all on function public.web_push(text, jsonb) from public, anon;
grant execute on function public.web_push(text, jsonb) to authenticated;

-- The server's signing pair. call-gateway makes it once; the first one stays.
create function public.web_push_keys(p_private text default null, p_public text default null)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
begin
  if p_private is not null and p_public is not null then
    insert into private.settings (key, value)
    values ('web_push_private', p_private), ('web_push_public', p_public)
    on conflict (key) do nothing;
  end if;
  return (select jsonb_build_object('private', a.value, 'public', b.value)
            from private.settings a, private.settings b
           where a.key = 'web_push_private' and b.key = 'web_push_public');
end;
$$;

-- What to tell a person's browsers about a call, and where. Only sign-ins that still stand.
create function public.web_call_alert(p_room uuid, p_user uuid)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'status', l.status, 'video', c.video, 'group', c.gid is not null,
    'name', (select display_name from public.profiles where id = c.host),
    'left', greatest(0, floor(extract(epoch from c.created + interval '45 seconds' - clock_timestamp()) * 1000)),
    'browsers', coalesce((
      select jsonb_agg(jsonb_build_object('endpoint', w.endpoint, 'p256dh', w.p256dh, 'auth', w.auth))
        from private.web_push w
       where w.owner_id = p_user
         and exists (select 1 from auth.sessions s where s.id = w.session_id and s.user_id = w.owner_id
                      and (s.not_after is null or s.not_after > now()))
         and not exists (select 1 from private.ended_sessions e where e.id = w.session_id)), '[]'::jsonb))
    from private.call_legs l join private.calls c on c.id = l.room
   where l.room = p_room and l.member = p_user and c.host <> p_user;
$$;

create function public.web_push_gone(p_endpoints text[])
returns void
language sql
security definer
set search_path = ''
as $$
  delete from private.web_push where endpoint = any (p_endpoints);
$$;
revoke all on function public.web_push_keys(text, text), public.web_call_alert(uuid, uuid), public.web_push_gone(text[])
  from public, anon, authenticated;
grant execute on function public.web_push_keys(text, text), public.web_call_alert(uuid, uuid), public.web_push_gone(text[])
  to service_role;

-- Answered on one device: the other ones stop ringing. "taken" goes to browsers only.
create or replace function private.call_push() returns trigger language plpgsql set search_path='' as $$
declare
  url text := (select value from private.settings where key='push_dispatch_url');
  secret text := (select value from private.settings where key='push_dispatch_token');
begin
  if url like '%/push-dispatch' and length(secret)>=16 and new.member<>(select host from private.calls where id=new.room) then
    perform net.http_post(url:=regexp_replace(url,'push-dispatch$','call-gateway'),
      headers:=jsonb_build_object('Content-Type','application/json','x-meyouww-dispatch',secret),
      body:=jsonb_build_object('id',new.room,'recipient',new.member,'event',
        case new.status when 'invited' then 'invite' when 'joined' then 'taken' else 'stop' end),
      timeout_milliseconds:=10000);
  end if;
  return new;
end $$;
create trigger call_taken after update on private.call_legs for each row when
  (old.status in ('invited','ringing') and new.status='joined') execute function private.call_push();

create or replace function private.tidy_up()
returns void
language sql
security definer
set search_path = ''
as $$
  delete from private.rate_limit_counters where window_start < now() - interval '2 days';
  delete from private.call_relay where made < now() - interval '1 day';
  delete from private.web_push w where not exists (select 1 from auth.sessions s where s.id = w.session_id);
  -- Kept while a refused session could still be used.
  delete from private.ended_sessions e
   where e.ended < now() - interval '1 day' and not exists (select 1 from auth.sessions s where s.id = e.id);
$$;
