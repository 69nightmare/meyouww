-- A message pinned to the top of a chat, for everyone in it. Only its number is kept here: the words stay
-- encrypted on the phones and browsers that have them. At most three in a chat; a fourth lets the oldest go.
create table web_rooms.pins (
  room text not null,
  message uuid not null,
  by uuid not null references auth.users(id) on delete cascade,
  at timestamptz not null default clock_timestamp(),
  primary key (room, message)
);
alter table web_rooms.pins enable row level security;
revoke all on web_rooms.pins from public, anon, authenticated;

create function public.message_pins(p_peer uuid, p_group boolean, p_message uuid default null, p_on boolean default null)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  u uuid := auth.uid();
  channel text;
  people uuid[];
  gone uuid[];
begin
  if u is null then raise exception 'Sign in first' using errcode = '28000'; end if;
  if p_peer is null or p_group is null then raise exception 'No conversation'; end if;
  if p_group then
    if not private.is_group_member(p_peer, u) then raise exception 'No group access'; end if;
    people := array(select user_id from public.group_members where group_id = p_peer and left_at is null);
    channel := 'g:' || p_peer;
  else
    if p_peer <> u and (private.friend_level(u, p_peer) is null or private.blocked_between(u, p_peer)) then raise exception 'Friends only'; end if;
    people := array[u, p_peer];
    channel := 'p:' || least(u, p_peer) || ':' || greatest(u, p_peer);
  end if;
  if p_message is not null then
    if not private.consume_rate_limit('pins:' || u, 30, interval '1 minute') then raise exception 'Please slow down'; end if;
    perform pg_advisory_xact_lock(hashtextextended('pins:' || channel, 0));
    if coalesce(p_on, false) then
      insert into web_rooms.pins(room, message, by) values (channel, p_message, u)
        on conflict (room, message) do update set by = excluded.by, at = excluded.at;
      gone := array(select message from web_rooms.pins where room = channel order by at desc, message offset 3);
      -- Browsers show what is pinned from the message itself, and a pinned one is not cleared away.
      update web_rooms.messages set pins = people where id = p_message and room = channel;
    else
      gone := array(select message from web_rooms.pins where room = channel and message = p_message);
      update web_rooms.messages set pins = array_remove(pins, u) where id = p_message and room = channel;
    end if;
    update web_rooms.messages set pins = '{}' where id = any(gone) and room = channel;
    delete from web_rooms.pins where room = channel and message = any(gone);
  end if;
  return coalesce((select jsonb_agg(jsonb_build_object('id', p.message, 'by', p.by, 'at', p.at) order by p.at desc) from web_rooms.pins p where p.room = channel), '[]');
end
$$;
revoke all on function public.message_pins(uuid, boolean, uuid, boolean) from public, anon, authenticated;
grant execute on function public.message_pins(uuid, boolean, uuid, boolean) to authenticated;

-- A message deleted for everyone takes its pin with it.
create function web_rooms.forget_pin() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  delete from web_rooms.pins where message = new.id and room = new.room;
  return new;
end
$$;
revoke all on function web_rooms.forget_pin() from public, anon, authenticated;
create trigger forget_pin after insert on web_rooms.removed for each row execute function web_rooms.forget_pin();
