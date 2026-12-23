-- "in_chat" was unknown (null) when a friend had no chat open. It is a plain no now.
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
    'in_chat', coalesce(v_fresh and v_p.open_chat = v_chat, false),
    'typing', v_typing)
    -- Only while they type to you. What they use is nobody's business otherwise.
    || case when v_typing then jsonb_build_object('typing_on', case when v_p.in_browser then 'web' else 'phone' end) else '{}'::jsonb end;
end;
$$;
