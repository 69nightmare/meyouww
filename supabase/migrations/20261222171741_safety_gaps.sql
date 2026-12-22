-- Closes the gaps found in the 22 December security check. Each part says what it fixes.

-- 1. Ending a sign-in takes effect at once ------------------------------------------------
-- An access token lives for up to an hour after its session is gone. Every function that
-- reads or changes an account's data goes through require_uid, so it checks the session too.
create table private.ended_sessions (
  id uuid primary key,
  user_id uuid not null references auth.users on delete cascade,
  ended timestamptz not null default now()
);
alter table private.ended_sessions enable row level security;
revoke all on private.ended_sessions from public, anon, authenticated;

create or replace function private.require_uid()
returns uuid
language plpgsql
stable
set search_path = ''
as $$
declare
  v uuid := auth.uid();
  v_session uuid := nullif(auth.jwt() ->> 'session_id', '')::uuid;
begin
  if v is null then
    raise exception 'not authenticated' using errcode = '28000';
  end if;
  if v_session is not null and (
       exists (select 1 from private.ended_sessions e where e.id = v_session)
       or not exists (select 1 from auth.sessions s where s.id = v_session and s.user_id = v)) then
    raise exception 'session ended' using errcode = '28000';
  end if;
  return v;
end;
$$;

create function private.end_sessions(p_user uuid, p_ids uuid[])
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_count integer;
begin
  insert into private.ended_sessions (id, user_id)
  select s.id, s.user_id from auth.sessions s where s.user_id = p_user and s.id = any (p_ids)
  on conflict (id) do nothing;
  get diagnostics v_count = row_count;
  -- Also stops the refresh token. Where the auth schema refuses this, the list above still counts.
  begin
    delete from auth.sessions where user_id = p_user and id = any (p_ids);
  exception when insufficient_privilege then
    null;
  end;
  return v_count;
end;
$$;
revoke all on function private.end_sessions(uuid, uuid[]) from public, anon, authenticated;

alter table web_rooms.keys add column session_id uuid;

CREATE OR REPLACE FUNCTION web_rooms.command(op text, peer uuid, is_group boolean, arg jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
 u uuid := private.require_uid();
 target uuid;
 channel text;
 people uuid[];
 mid uuid;
 payload jsonb;
 item web_rooms.messages;
 data jsonb;
 stamp text;
 mobile uuid; number_at bigint; cid uuid; recipient uuid; is_phone boolean:=false; removals jsonb; sid uuid; fresh boolean; ended_count integer;
 begin
 if not exists(select 1 from public.profiles where id=u and is_adult and username is not null) then
   raise exception 'Complete your profile first';
 end if;
 if op='android' then
   select id into mobile from public.devices where user_id=u and installation_id=arg->>'installation' and revoked_at is null and platform='android';
   if mobile is null or length(arg->>'pub') not between 360 and 800 or (arg->>'pub') !~ '^[A-Za-z0-9+/=]+$' then raise exception 'Unknown device';end if;
   target:=(arg->>'device')::uuid;
   delete from web_rooms.keys where android_device=mobile and device<>target;
   insert into web_rooms.keys(device,owner_id,pub,android_device) values(target,u,arg->>'pub',mobile)
   on conflict(device) do update set seen=now() where web_rooms.keys.owner_id=u and web_rooms.keys.pub=excluded.pub and web_rooms.keys.android_device=mobile;
   if not found then raise exception 'Device identity mismatch'; end if;
   return '{"ok":true}';
 elsif op='index' then
   target:=(arg->>'device')::uuid;
   if not exists(select from web_rooms.keys k join public.devices d on d.id=k.android_device
      where k.device=target and k.owner_id=u and d.user_id=u and d.revoked_at is null) then raise exception 'Register device first';end if;
   return coalesce((with rooms as (
     select c.id as chat,case when c.user_a=u then c.user_b else c.user_a end as contact,false as grp,'p:'||c.user_a||':'||c.user_b as ref
     from public.conversations c join public.friendships f on f.user_a=c.user_a and f.user_b=c.user_b
     where u in(c.user_a,c.user_b) and not private.blocked_between(c.user_a,c.user_b)
     union all select g.group_id,g.group_id,true,'g:'||g.group_id from public.group_members g
     where g.user_id=u and g.left_at is null and private.is_group_member(g.group_id,u)
   ) select jsonb_agg(jsonb_build_object('chat',x.chat,'peer',x.contact,'group',x.grp,'stamp',z.revision))
     from rooms x join web_rooms.changes z on z.room=x.ref
     where exists(select from web_rooms.messages m where m.room=x.ref and not m.native_copy and m.payload->'keys' ? target::text)
        or exists(select from web_rooms.removed r where r.room=x.ref and r.devices ? target::text and r.at>now()-interval '30 days')),'[]');
 elsif op='enroll' then
   if not private.consume_rate_limit('mwweb:enroll:'||u,60,interval '1 hour') then raise exception 'Please try again later'; end if;
   target:=(arg->>'device')::uuid;
   if (arg->>'pub') !~ '^[A-Za-z0-9+/=]+$' then raise exception 'Invalid key'; end if;
   -- Remember which sign-in this browser uses, so it can be ended from another device.
   sid:=nullif(auth.jwt()->>'session_id','')::uuid;
   fresh:=not exists(select from web_rooms.keys where device=target);
   insert into web_rooms.keys(device,owner_id,pub,session_id) values(target,u,arg->>'pub',sid)
     on conflict(device) do update set seen=now(),session_id=coalesce(excluded.session_id,web_rooms.keys.session_id) where web_rooms.keys.owner_id=u and web_rooms.keys.pub=excluded.pub;
   if not found then raise exception 'Browser identity mismatch';end if;
   -- A new browser can read new messages: always say so on the person's other devices.
   if fresh then perform private.add_activity(u,null,'security_new_browser',null); end if;
   return '{"ok":true}';
 elsif op='devices' then
   return coalesce((select jsonb_agg(jsonb_build_object('device',device,'seen',seen,'can_end',session_id is not null) order by seen desc) from web_rooms.keys where owner_id=u and android_device is null),'[]');
 elsif op='unlink' then
   delete from web_rooms.keys where owner_id=u and android_device is null and device=(arg->>'device')::uuid returning session_id into sid;
   if sid is null or sid is not distinct from nullif(auth.jwt()->>'session_id','')::uuid then return '{"ok":true,"ended":false}'; end if;
   perform private.end_sessions(u,array[sid]);
   return '{"ok":true,"ended":true}';
 elsif op='signout' then
   -- From the phone only: the account has one phone, so every other sign-in is a browser.
   sid:=nullif(auth.jwt()->>'session_id','')::uuid;
   if sid is null or not exists(select from public.devices where user_id=u and installation_id=arg->>'installation'
     and revoked_at is null and platform='android') then raise exception 'Unknown device';end if;
   delete from web_rooms.approvals where owner_id=u;
   delete from web_rooms.keys where owner_id=u and android_device is null;
   ended_count:=private.end_sessions(u,array(select id from auth.sessions where user_id=u and id<>sid));
   return jsonb_build_object('ok',true,'ended',ended_count);
 end if;
 if peer is null or is_group is null then raise exception 'No conversation'; end if;
 if is_group then
   if not private.is_group_member(peer,u) then raise exception 'No group access';end if;
   people:=array(select user_id from public.group_members where group_id=peer and left_at is null and (user_id=u or not private.blocked_between(u,user_id)));
   channel:='g:'||peer;
 else
   if peer<>u and (private.friend_level(u,peer) is null or private.blocked_between(u,peer)) then raise exception 'Friends only';end if;
   people:=array[u,peer];
   channel:='p:'||least(u,peer)||':'||greatest(u,peer);
 end if;
 if op='keys' then
   return coalesce((select jsonb_agg(jsonb_build_object('device',k.device,'pub',k.pub,'owner',k.owner_id,'android',k.android_device is not null))
   from (select *,row_number() over(partition by owner_id,(android_device is null) order by seen desc) as n from web_rooms.keys w where owner_id=any(people)
   and (android_device is null or exists(select from public.devices d where d.id=w.android_device and d.user_id=w.owner_id and d.revoked_at is null))) k where n<=6),'[]');
 elsif op='read' then
   target:=(arg->>'device')::uuid;
   if not exists(select 1 from web_rooms.keys where owner_id=u and device=target) then raise exception 'Browser unlinked';end if;
   select k.android_device is not null into is_phone from web_rooms.keys k where k.device=target;
   if is_phone and not exists(select from web_rooms.keys k join public.devices d on d.id=k.android_device where k.device=target and d.revoked_at is null) then raise exception 'Device unlinked';end if;
   select coalesce(jsonb_agg(jsonb_build_object('id',r.id,'by',r.sender) order by r.id),'[]') into removals from web_rooms.removed r
     where r.room=channel and r.devices ? target::text and r.at>now()-interval '30 days';
   -- Only envelopes addressed to this browser can be returned. Newly added group members cannot read history.
   with eligible as (
     select m.id,m.created,m.edited,m.pins,m.votes,m.reactions,row_number() over(order by m.created desc,m.id desc) as n
       from web_rooms.messages m where m.room=channel and (not is_phone or not m.native_copy) and not u=any(m.hidden)
       and m.payload->'keys' ? target::text and (m.sender=u or not private.blocked_between(u,m.sender))
   )
   select md5(coalesce(string_agg(e.id::text||coalesce(e.edited::text,'')||e.pins::text||e.votes::text||e.reactions::text,',' order by e.n),'empty'))
     into stamp from eligible e where e.n<=100 or u=any(e.pins);
   stamp:=md5(stamp||removals::text);
   if stamp=arg->>'stamp' then return jsonb_build_object('same',true); end if;
   with visible as (
     select m.*,row_number() over(order by m.created desc,m.id desc) as n from web_rooms.messages m where m.room=channel and (not is_phone or not m.native_copy) and not u=any(m.hidden)
       and m.payload->'keys' ? target::text and (m.sender=u or not private.blocked_between(u,m.sender))
   ) select coalesce(jsonb_agg(jsonb_build_object(
       'id',m.id,'by',m.sender,'seq',m.seq,'native',m.native_copy,'at',m.created,'edited',m.edited,'pinned',u=any(m.pins),
       'iv',m.payload->>'iv','box',m.payload->>'box','key',m.payload->'keys'->>(target::text),
       'reactions',m.reactions,'votes',m.votes) order by m.created,m.id),'[]') into data
     from visible m where m.n<=100 or u=any(m.pins);
   return jsonb_build_object('rows',data,'removed',removals,'stamp',stamp);
 end if;
 mid:=(arg->>'id')::uuid;
 if mid is null or not private.consume_rate_limit('mwweb:post:'||u,180,interval '1 minute') then raise exception 'Please slow down'; end if;
 if op in ('send','edit','copy') then
   payload:=arg->'payload';
   if jsonb_typeof(payload) is distinct from 'object' or jsonb_typeof(payload->'keys') is distinct from 'object'
      or jsonb_typeof(payload->'box') is distinct from 'string' or length(payload->>'box') not between 24 and 1500000
      or length(coalesce(payload->>'iv',''))<>16 or octet_length(payload::text)>1700000 then raise exception 'Invalid or oversized envelope';end if;
   if not exists(select 1 from web_rooms.keys where owner_id=u and payload->'keys' ? device::text)
      or exists(select 1 from jsonb_object_keys(payload->'keys') a(k) where not exists
        (select 1 from web_rooms.keys where owner_id=any(people) and device::text=a.k)) then raise exception 'Refresh the participant list';end if;
   if op='copy' and not exists(select 1 from web_rooms.keys k join public.devices d on d.id=k.android_device where k.device=(arg->>'device')::uuid and k.owner_id=u and d.revoked_at is null) then raise exception 'Register Android first';end if;
   if op='send' and peer<>u and not exists(select 1 from web_rooms.keys where owner_id<>u and owner_id=any(people) and payload->'keys' ? device::text)
      then raise exception 'Waiting for another device to finish setup';end if;
 end if;
 if op in ('send','copy') then
   perform pg_advisory_xact_lock(hashtextextended(channel,0));
   if octet_length(payload::text)>64000 and not private.consume_rate_limit('mwweb:file:'||u,60,interval '1 hour') then raise exception 'File limit reached';end if;
   select * into item from web_rooms.messages where id=mid;
   if found then
     if item.sender=u and item.room=channel then return jsonb_build_object('ok',true,'seq',item.seq);end if;
     raise exception 'Duplicate ID';
   end if;
   if exists(select from web_rooms.removed where id=mid) then raise exception 'Message removed';end if;
   if is_group then
     cid:=peer;
     if op='send' then update public.chat_groups set next_seq=next_seq+1 where id=peer returning next_seq-1 into number_at;end if;
   elsif peer<>u then
     cid:=(public.open_conversation(peer)->>'conversation_id')::uuid;
     if op='send' then update public.conversations set next_seq=next_seq+1,last_message_at=now() where id=cid returning next_seq-1 into number_at;end if;
   end if;
   insert into web_rooms.messages(id,room,sender,payload,seq,native_copy) values(mid,channel,u,payload,number_at,op='copy');
   delete from web_rooms.messages where id in (select id from web_rooms.messages where room=channel order by created desc,id desc offset 100) and cardinality(pins)=0;
   if op='send' and cid is not null then
     for recipient in select distinct k.owner_id from web_rooms.keys k join public.devices d on d.id=k.android_device
       where k.owner_id=any(people) and d.revoked_at is null and payload->'keys' ? k.device::text
     loop
       perform private.dispatch_push(recipient,jsonb_build_object('type','message','v','1','message_id',mid,
          case when is_group then 'group_id' else 'conversation_id' end,cid)||
          case when recipient=u then jsonb_build_object('silent','1') else '{}'::jsonb end,'messages_v1');
     end loop;
   end if;
   return jsonb_build_object('ok',true,'seq',number_at);
 end if;
 select * into item from web_rooms.messages where room=channel and id=mid for update;
 if not found or not exists(select 1 from web_rooms.keys where owner_id=u and item.payload->'keys' ? device::text)
   or (item.sender<>u and private.blocked_between(u,item.sender)) then raise exception 'Message unavailable';end if;
 if op='pin' then
   update web_rooms.messages set pins=case when coalesce((arg->>'on')::boolean,false) then array_append(array_remove(pins,u),u) else array_remove(pins,u) end where id=mid;
 elsif op='react' and length(coalesce(arg->>'emoji',''))<=12 then
   update web_rooms.messages set reactions=case when coalesce(arg->>'emoji','')='' then reactions-u::text else reactions||jsonb_build_object(u::text,arg->>'emoji') end where id=mid;
 elsif op='vote' and (arg->>'choice')::int between 0 and 7 then
   update web_rooms.messages set votes=votes||jsonb_build_object(u::text,(arg->>'choice')::int) where id=mid;
 elsif op='hide' then
   update web_rooms.messages set hidden=array_append(array_remove(hidden,u),u),pins=array_remove(pins,u) where id=mid;
 elsif op='delete' and item.sender=u then
   insert into web_rooms.removed(id,room,sender,devices) values(mid,channel,u,(select jsonb_agg(k) from jsonb_object_keys(item.payload->'keys') k));
   delete from web_rooms.messages where id=mid;
   delete from web_rooms.removed where at<now()-interval '30 days';
 elsif op='edit' and item.sender=u then
   if exists(select 1 from jsonb_object_keys(arg->'payload'->'keys') k where not item.payload->'keys' ? k) then raise exception 'Cannot expand access during edit';end if;
   update web_rooms.messages set payload=arg->'payload',edited=clock_timestamp() where id=mid;
 else raise exception 'Operation not allowed';end if;
 return '{"ok":true}';
end $function$;

-- 2. Blocking or unfriending ends everything between two people ---------------------------
-- Accepted alarms, shared plans and waiting wallpapers used to stay.
create function private.end_shared(p_a uuid, p_b uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  r record;
begin
  for r in
    update public.alarms set status = 'cancelled', updated_at = now()
     where status in ('pending', 'accepted')
       and ((sender_id = p_a and recipient_id = p_b) or (sender_id = p_b and recipient_id = p_a))
    returning id, recipient_id
  loop
    perform private.resolve_activity(r.id, 'cancelled');
    perform private.push_alarm_sync(r.recipient_id, r.id); -- the phone drops it from its schedule
  end loop;
  delete from public.event_participants p using public.events e
   where e.id = p.event_id
     and ((e.owner_id = p_a and p.user_id = p_b) or (e.owner_id = p_b and p.user_id = p_a));
  for r in
    update public.wallpaper_commands set status = 'cancelled', resolved_at = now()
     where status in ('sent', 'scheduled', 'held', 'delivered', 'awaiting_approval')
       and ((sender_id = p_a and recipient_id = p_b) or (sender_id = p_b and recipient_id = p_a))
    returning id
  loop
    perform private.resolve_activity(r.id, 'cancelled');
  end loop;
end;
$$;
revoke all on function private.end_shared(uuid, uuid) from public, anon, authenticated;

create or replace function private.unlink(p_a uuid, p_b uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  r record;
begin
  delete from public.friendships where user_a = least(p_a, p_b) and user_b = greatest(p_a, p_b);
  delete from public.relationship_permissions
   where (owner_id = p_a and contact_id = p_b) or (owner_id = p_b and contact_id = p_a);
  for r in
    select id from public.friend_requests
     where status = 'pending' and ((from_user = p_a and to_user = p_b) or (from_user = p_b and to_user = p_a))
  loop
    update public.friend_requests set status = 'cancelled', responded_at = now() where id = r.id;
    perform private.resolve_activity(r.id, 'cancelled');
  end loop;
  for r in
    select id from public.relationship_requests
     where status = 'pending' and ((from_user = p_a and to_user = p_b) or (from_user = p_b and to_user = p_a))
  loop
    update public.relationship_requests set status = 'cancelled', responded_at = now() where id = r.id;
    perform private.resolve_activity(r.id, 'cancelled');
  end loop;
  perform private.end_shared(p_a, p_b);
end;
$$;

-- Nothing from a blocked person reaches the inbox or the phone, whichever feature it comes from.
create or replace function private.add_activity(
  p_recipient uuid, p_actor uuid, p_kind text, p_subject uuid, p_data jsonb default '{}'::jsonb
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_id uuid;
begin
  if p_actor is not null and p_actor <> p_recipient and private.blocked_between(p_recipient, p_actor) then
    return null;
  end if;
  insert into public.activity (recipient_id, actor_id, kind, subject_id, data)
  values (p_recipient, p_actor, p_kind, p_subject, coalesce(p_data, '{}'::jsonb))
  returning id into v_id;
  return v_id;
end;
$$;

-- People who already blocked or removed someone before this update.
do $$
declare
  r record;
begin
  for r in
    select distinct least(x.a, x.b) as a, greatest(x.a, x.b) as b from (
      select sender_id, recipient_id from public.alarms where status in ('pending', 'accepted')
      union select e.owner_id, p.user_id from public.events e join public.event_participants p on p.event_id = e.id
      union select sender_id, recipient_id from public.wallpaper_commands
             where status in ('sent', 'scheduled', 'held', 'delivered', 'awaiting_approval')
    ) x(a, b)
     where x.a <> x.b and (private.friend_level(x.a, x.b) is null or private.blocked_between(x.a, x.b))
  loop
    perform private.end_shared(r.a, r.b);
  end loop;
end;
$$;

-- 3. "Turn off everything" also covers the ringer -----------------------------------------
create or replace function public.revoke_all_permissions()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  update public.relationship_permissions
     set wallpaper_mode = 'never', paused_until = null, alarm_auto = false, alarm_requests = false,
         reminder_auto_categories = '{}', share_screen_specs = false, ringer_allowed = false,
         version = version + 1, updated_at = now()
   where owner_id = v_uid;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- 4. Receipts off means the sender learns nothing about the outcome -----------------------
create or replace function public.list_sent_wallpapers(p_limit integer default 30)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  return coalesce((
    select jsonb_agg(jsonb_build_object(
             'id', c.id, 'recipient', private.public_card(c.recipient_id), 'target', c.target,
             'status', case when c.status = 'cancelled' then 'cancelled'
                            when c.status in ('scheduled', 'held') then 'scheduled'
                            when c.receipts and c.status in ('applied', 'declined', 'expired', 'failed') then c.status
                            else 'sent' end,
             'created_at', c.created_at, 'apply_at', c.apply_at,
             'resolved_at', case when c.receipts or c.status = 'cancelled' then c.resolved_at end)
           order by c.sequence desc)
      from (select * from public.wallpaper_commands where sender_id = v_uid order by sequence desc
             limit least(greatest(coalesce(p_limit, 30), 1), 100)) c
  ), '[]'::jsonb);
end;
$$;

-- The apps use the functions; reading the table directly showed senders the real outcome.
drop policy "wallpaper_commands: sender or recipient can read" on public.wallpaper_commands;
create policy "wallpaper_commands: recipient can read" on public.wallpaper_commands
  for select to authenticated using (recipient_id = (select auth.uid()));

-- 5. A cycle's owner is only named to their friends ---------------------------------------
create or replace function public.cycle_get(p_owner uuid default null)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_owner uuid := coalesce(p_owner, v_uid);
begin
  if not private.cycle_can_see(v_owner, v_uid) then
    return jsonb_build_object('status', 'not_shared', 'mine', false, 'owner',
      case when private.friend_level(v_uid, v_owner) is not null and not private.blocked_between(v_uid, v_owner)
           then private.public_card(v_owner) end);
  end if;
  return private.cycle_json(v_owner, v_uid);
end;
$$;

-- 6. Uploads: only where they belong, and only so many at once ----------------------------
-- Counts what is stored now. Delivered files and week-old chat files are removed, which frees room.
create function public.can_upload(p_bucket text, p_name text)
returns boolean
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_parts text[] := string_to_array(p_name, '/');
  v_files bigint;
  v_bytes numeric;
begin
  if v_parts[1] is distinct from v_uid::text then
    return false;
  end if;
  if p_bucket = 'avatars' then
    if p_name !~ '^[0-9a-f-]{36}/[0-9a-f-]{36}\.(jpg|webp)$' then return false; end if;
  elsif p_bucket = 'wallpapers' then
    if p_name !~ '^[0-9a-f-]{36}/[0-9a-f-]{36}\.(png|webp)$' then return false; end if;
  elsif p_bucket = 'chat-media' then
    if cardinality(v_parts) <> 3 then return false; end if;
    -- Friends who haven't blocked each other, or a group the sender is still in.
    if not exists (
         select 1 from public.conversations c
          where c.id::text = v_parts[2] and v_uid in (c.user_a, c.user_b)
            and private.friend_level(c.user_a, c.user_b) is not null
            and not private.blocked_between(c.user_a, c.user_b))
       and not exists (
         select 1 from public.group_members m
          where m.group_id::text = v_parts[2] and m.user_id = v_uid and m.left_at is null) then
      return false;
    end if;
  else
    return false;
  end if;
  select count(*), coalesce(sum((o.metadata ->> 'size')::numeric), 0) into v_files, v_bytes
    from storage.objects o where o.bucket_id = p_bucket and o.name like v_uid::text || '/%';
  return v_files < case p_bucket when 'avatars' then 40 when 'wallpapers' then 200 else 1500 end
     and v_bytes < 2147483648; -- 2 GB
end;
$$;
revoke all on function public.can_upload(text, text) from public, anon;
grant execute on function public.can_upload(text, text) to authenticated;

-- Pictures nothing points to: an upload that was never sent, or a replaced profile photo.
create index if not exists wallpaper_commands_path_idx on public.wallpaper_commands (storage_path);
create or replace function public.claim_wallpaper_media_sweep(p_limit integer default 25)
returns text[]
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_limit integer := least(greatest(coalesce(p_limit, 25), 1), 100);
  v_paths text[];
begin
  with picked as (
    select c.id
      from public.wallpaper_commands c
     where c.media_swept_at is null
       and (c.status in ('applied', 'declined', 'failed', 'expired', 'cancelled', 'replaced') or c.expires_at < now())
     order by c.created_at
     limit v_limit
     for update skip locked
  ), marked as (
    update public.wallpaper_commands c set media_swept_at = now()
      from picked where c.id = picked.id
    returning c.storage_path
  )
  select coalesce(array_agg(storage_path), '{}') into v_paths from marked;
  if cardinality(v_paths) < v_limit and to_regclass('storage.objects') is not null then
    v_paths := v_paths || array(
      select o.name from storage.objects o
       where o.bucket_id = 'wallpapers' and o.created_at < now() - interval '1 day'
         and not exists (select 1 from public.wallpaper_commands c where c.storage_path = o.name)
       order by o.created_at limit v_limit - cardinality(v_paths));
  end if;
  return v_paths;
end;
$$;

create function public.claim_avatar_sweep(p_limit integer default 25)
returns text[]
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  return array(
    select o.name from storage.objects o
     where o.bucket_id = 'avatars' and o.created_at < now() - interval '1 day'
       and not exists (select 1 from public.profiles p where p.avatar_path = o.name)
     order by o.created_at limit least(greatest(coalesce(p_limit, 25), 1), 100));
end;
$$;
revoke all on function public.claim_avatar_sweep(integer) from public, anon, authenticated;
grant execute on function public.claim_avatar_sweep(integer) to service_role;

do $$
begin
  if to_regclass('storage.objects') is null then
    raise notice 'storage schema not present; upload policies skipped';
    return;
  end if;
  execute $p$drop policy if exists "avatars: people upload to their own folder" on storage.objects$p$;
  execute $p$drop policy if exists "wallpapers: senders upload to their own folder" on storage.objects$p$;
  execute $p$drop policy if exists "chat-media: senders upload into their chats" on storage.objects$p$;
  execute $p$create policy "avatars: people upload to their own folder" on storage.objects
    for insert to authenticated with check (bucket_id = 'avatars' and public.can_upload(bucket_id, name))$p$;
  execute $p$create policy "wallpapers: senders upload to their own folder" on storage.objects
    for insert to authenticated with check (bucket_id = 'wallpapers' and public.can_upload(bucket_id, name))$p$;
  execute $p$create policy "chat-media: senders upload into their chats" on storage.objects
    for insert to authenticated with check (bucket_id = 'chat-media' and public.can_upload(bucket_id, name))$p$;
end;
$$;

-- 7. Relay passes end with the call -------------------------------------------------------
-- call-gateway notes the Cloudflare username it hands out and cancels it when the person is done.
create table private.call_relay (
  username text primary key check (char_length(username) between 1 and 400),
  room uuid not null,
  member uuid not null,
  made timestamptz not null default now()
);
create index call_relay_room on private.call_relay (room);
alter table private.call_relay enable row level security;
revoke all on private.call_relay from public, anon, authenticated;

create function public.note_relay(p_room uuid, p_user uuid, p_names text[])
returns void
language sql
security definer
set search_path = ''
as $$
  insert into private.call_relay (username, room, member)
  select distinct n, p_room, p_user from unnest(p_names[1:4]) n where char_length(n) between 1 and 400
  on conflict (username) do nothing;
$$;

-- Passes in this call whose owner is no longer in it. Each is returned once.
create function public.take_ended_relays(p_room uuid)
returns text[]
language sql
security definer
set search_path = ''
as $$
  with gone as (
    delete from private.call_relay r
     where r.room = p_room and not exists (
       select 1 from private.call_legs l join private.calls c on c.id = l.room
        where l.room = r.room and l.member = r.member and l.status = 'joined' and c.ended is null)
    returning r.username)
  select coalesce(array_agg(username), '{}') from gone;
$$;
revoke all on function public.note_relay(uuid, uuid, text[]), public.take_ended_relays(uuid) from public, anon, authenticated;
grant execute on function public.note_relay(uuid, uuid, text[]), public.take_ended_relays(uuid) to service_role;

-- 8. Daily tidy-up of counters nothing reads any more -------------------------------------
create function private.tidy_up()
returns void
language sql
security definer
set search_path = ''
as $$
  delete from private.rate_limit_counters where window_start < now() - interval '2 days';
  delete from private.call_relay where made < now() - interval '1 day';
  -- Kept while a refused session could still be used.
  delete from private.ended_sessions e
   where e.ended < now() - interval '1 day' and not exists (select 1 from auth.sessions s where s.id = e.id);
$$;
revoke all on function private.tidy_up() from public, anon, authenticated;
do $$
begin
  if to_regnamespace('cron') is not null then
    perform cron.schedule('meyouww-tidy-up', '41 3 * * *', 'select private.tidy_up()');
  end if;
end;
$$;
