-- Delivery lights for every message, also the ones a phone sent and those from before there were lights; and what was
-- read on one device is read on the others.

-- When this person last read the room, on any device. Only they are told. (`read` is what others may know.)
alter table web_rooms.marks add column seen timestamptz;

-- The newest message from one person in a room that has arrived on a phone of the other: Signal keeps a message for
-- each phone until that phone has it, and a phone that was opened since has fetched the rest. The answer is the time of
-- the message, never when the phone was last used.
create function web_rooms.reached(p_from uuid, p_to uuid, p_room text)
returns timestamptz
language sql
stable
security definer
set search_path = ''
as $$
  select max(m.created)
    from (select x.id, x.created, x.native_copy from web_rooms.messages x
           where x.room = p_room and x.sender = p_from order by x.created desc limit 40) m
   where exists (
     select 1 from public.devices d
      where d.user_id = p_to and d.revoked_at is null and d.platform = 'android'
        and (d.last_seen_at >= m.created
             or m.native_copy and d.created_at < m.created and m.created > now() - interval '6 days'
                and exists (select 1 from public.device_keys k where k.device_id = d.id))
        and not exists (select 1 from public.encrypted_messages e where e.message_id = m.id and e.recipient_device_id = d.id));
$$;
revoke all on function web_rooms.reached(uuid, uuid, text) from public, anon, authenticated;

do $do$
declare
  f text := pg_get_functiondef('web_rooms.command(text,uuid,boolean,jsonb)'::regprocedure);
  g text;
  procedure_changed constant text := 'web_rooms.command is not what this expects';
begin
  -- The list: every friend, how far my messages came, and how far I have read theirs.
  g := replace(f, $a$select jsonb_agg(jsonb_build_object('by',m.member,'delivered',m.delivered,'read',m.read)) from public.friendships f
     join web_rooms.marks m on m.room='p:'||f.user_a||':'||f.user_b and m.member<>u
     where u in (f.user_a,f.user_b) and not private.blocked_between(f.user_a,f.user_b)),'[]');$a$,
  $b$select jsonb_agg(jsonb_build_object('by',x.who,'delivered',x.got,'read',x.read,'seen',x.seen)) from (
     select w.who,greatest(m.delivered,web_rooms.reached(u,w.who,w.ref)) as got,m.read,mine.seen from (
       select case when f.user_a=u then f.user_b else f.user_a end as who,'p:'||f.user_a||':'||f.user_b as ref from public.friendships f
       where u in (f.user_a,f.user_b) and not private.blocked_between(f.user_a,f.user_b)) w
     left join web_rooms.marks m on m.room=w.ref and m.member=w.who
     left join web_rooms.marks mine on mine.room=w.ref and mine.member=u) x
     where coalesce(x.got,x.read,x.seen) is not null),'[]');$b$);
  if g = f then raise exception '%', procedure_changed; end if;
  f := g;
  -- One chat.
  g := replace(f, $a$select jsonb_agg(jsonb_build_object('by',m.member,'delivered',m.delivered,'read',m.read,'of',cardinality(people)-1)) from web_rooms.marks m
     where m.room=channel and m.member<>u and m.member=any(people)),'[]');$a$,
  $b$select jsonb_agg(jsonb_build_object('by',x.who,'delivered',x.got,'read',x.read,'of',cardinality(people)-1)) from (
     select w.who,greatest(m.delivered,web_rooms.reached(u,w.who,channel)) as got,m.read from unnest(people) w(who)
     left join web_rooms.marks m on m.room=channel and m.member=w.who where w.who<>u) x where coalesce(x.got,x.read) is not null),'[]');$b$);
  if g = f then raise exception '%', procedure_changed; end if;
  f := g;
  g := replace(f, $a$insert into web_rooms.marks(room,member,delivered,read) values(channel,u,clock_timestamp(),case when coalesce((arg->>'read')::boolean,false)
     and not exists(select from web_rooms.quiet where member=u) then clock_timestamp() end)
   on conflict(room,member) do update set delivered=excluded.delivered,read=coalesce(excluded.read,web_rooms.marks.read);$a$,
  $b$insert into web_rooms.marks(room,member,delivered,read,seen) values(channel,u,clock_timestamp(),case when coalesce((arg->>'read')::boolean,false)
     and not exists(select from web_rooms.quiet where member=u) then clock_timestamp() end,
     case when coalesce((arg->>'read')::boolean,false) or coalesce((arg->>'seen')::boolean,false) then clock_timestamp() end)
   on conflict(room,member) do update set delivered=excluded.delivered,read=coalesce(excluded.read,web_rooms.marks.read),seen=coalesce(excluded.seen,web_rooms.marks.seen);$b$);
  if g = f then raise exception '%', procedure_changed; end if;
  execute g;
  -- The browser's inbox: a message isn't new if it was read, or answered, on another device.
  f := pg_get_functiondef('web_rooms.inbox(uuid)'::regprocedure);
  g := replace(f, $a$jsonb_build_object('id',recent.id,'at',recent.created))$a$,
  $b$jsonb_build_object('id',recent.id,'at',recent.created,'seen',
     exists(select from web_rooms.marks k where k.room=rooms.channel and k.member=u and k.seen>=recent.created)
     or exists(select from web_rooms.messages mine where mine.room=rooms.channel and mine.sender=u and mine.created>recent.created)))$b$);
  if g = f then raise exception 'web_rooms.inbox is not what this expects'; end if;
  execute g;
end $do$;

-- For what is waiting for a person across all of their phones (the older index of this name is by phone).
create index if not exists encrypted_messages_to_person_idx on public.encrypted_messages (recipient_id);
