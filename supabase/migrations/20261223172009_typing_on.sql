-- While someone types, their friend sees whether it is on a phone or in a browser: Whity types on the same thing.
-- The sign-in says which it is (web_rooms.keys knows the browsers'), so no app needs an update to be told apart.
alter table public.presence add column if not exists in_browser boolean not null default false;

create or replace function public.set_presence(p_open_chat uuid default null, p_typing boolean default false)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_chat uuid;
  v_browser boolean;
begin
  if not private.consume_rate_limit('presence:' || v_uid::text, 1500, interval '1 hour') then
    return jsonb_build_object('status', 'rate_limited');
  end if;
  select c.id into v_chat from public.conversations c
   where c.id = p_open_chat and v_uid in (c.user_a, c.user_b);
  v_browser := exists (select from web_rooms.keys k
    where k.owner_id = v_uid and k.android_device is null
      and k.session_id = nullif(auth.jwt()->>'session_id', '')::uuid);
  insert into public.presence as p (user_id, last_active_at, open_chat, typing_in, typing_at, in_browser)
  values (v_uid, now(), v_chat, case when p_typing then v_chat end, case when p_typing and v_chat is not null then now() end, v_browser)
  on conflict (user_id) do update
    set last_active_at = now(),
        open_chat = excluded.open_chat,
        typing_in = excluded.typing_in,
        typing_at = excluded.typing_at,
        in_browser = excluded.in_browser;
  return jsonb_build_object('status', 'ok');
end;
$$;

create or replace function public.peer_presence(p_user uuid)
returns jsonb
language plpgsql
stable security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_p public.presence;
  v_chat uuid;
  v_fresh boolean;
  v_typing boolean;
begin
  if p_user = v_uid or private.friend_level(v_uid, p_user) is null or private.blocked_between(v_uid, p_user) then
    return jsonb_build_object('status', 'not_friends');
  end if;
  select * into v_p from public.presence where user_id = p_user;
  if not found then
    return jsonb_build_object('status', 'ok', 'online', false);
  end if;
  select c.id into v_chat from public.conversations c
   where (c.user_a, c.user_b) = (least(v_uid, p_user), greatest(v_uid, p_user));
  v_fresh := v_p.last_active_at > now() - interval '45 seconds';
  v_typing := coalesce(v_chat is not null and v_p.typing_in = v_chat and v_p.typing_at > now() - interval '6 seconds', false);
  return jsonb_build_object(
    'status', 'ok',
    'online', v_fresh,
    'last_seen', v_p.last_active_at,
    'in_chat', v_fresh and v_chat is not null and v_p.open_chat = v_chat,
    'typing', v_typing)
    -- Only while they type to you. What they use is nobody's business otherwise.
    || case when v_typing then jsonb_build_object('typing_on', case when v_p.in_browser then 'web' else 'phone' end) else '{}'::jsonb end;
end;
$$;
