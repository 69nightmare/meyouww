-- Several phones and browsers per account, all at once, and delivery marks for the web.
--
-- Until now a sign-in on one phone retired the others. Friends already encrypt one copy for every active phone and
-- calls ring on all of them, so what was missing is: phones that stay active, and what you sent from one of them
-- reaching the others. That travels as the copy already sealed for the person's own devices.

create or replace function public.claim_only_device(p_installation_id text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_me uuid;
  v_count integer;
begin
  -- The name is from when it signed the others out. App versions up to v0.44 still call it.
  update public.devices
     set revoked_at = null, replaced_at = null, last_seen_at = now()
   where user_id = v_uid and installation_id = p_installation_id
  returning id into v_me;
  if v_me is null then
    return jsonb_build_object('status', 'not_found');
  end if;
  -- Six phones are plenty: the one not used for longest makes room, and so does one not opened for 90 days.
  with others as (
    select id, last_seen_at, row_number() over (order by last_seen_at desc nulls last, id) as n
      from public.devices where user_id = v_uid and id <> v_me and revoked_at is null
  )
  update public.devices d set revoked_at = now(), replaced_at = now()
    from others o where o.id = d.id and (o.n > 5 or o.last_seen_at < now() - interval '90 days');
  get diagnostics v_count = row_count;
  delete from public.push_tokens t using public.devices d
   where t.device_id = d.id and d.user_id = v_uid and d.revoked_at is not null;
  return jsonb_build_object('status', 'ok', 'signed_out', v_count);
end;
$$;

-- The person's phones, for Settings.
create or replace function public.my_phones(p_installation_id text)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', d.id, 'name', coalesce(nullif(d.manufacturer, ''), 'Android phone'),
           'version', d.app_version, 'seen', d.last_seen_at, 'this', d.installation_id = p_installation_id)
           order by d.installation_id = p_installation_id desc, d.last_seen_at desc nulls last), '[]'::jsonb)
    from public.devices d
   where d.user_id = private.require_uid() and d.revoked_at is null and d.platform = 'android';
$$;

-- A lost phone, or one given away: it gets nothing more from now on, and signs itself out when it is opened.
create or replace function public.sign_out_phone(p_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  update public.devices set revoked_at = now(), replaced_at = now()
   where id = p_id and user_id = v_uid and revoked_at is null;
  if not found then
    return jsonb_build_object('status', 'not_found');
  end if;
  delete from public.push_tokens where device_id = p_id;
  perform private.end_sessions(v_uid, array(select session_id from web_rooms.keys
    where android_device = p_id and session_id is not null and session_id is distinct from nullif(auth.jwt() ->> 'session_id', '')::uuid));
  delete from web_rooms.keys where android_device = p_id;
  return jsonb_build_object('status', 'ok');
end;
$$;

revoke all on function public.my_phones(text) from public, anon;
revoke all on function public.sign_out_phone(uuid) from public, anon;
grant execute on function public.my_phones(text) to authenticated;
grant execute on function public.sign_out_phone(uuid) to authenticated;

-- How far each member's devices have received and read a room: times only, nothing about the messages.
create table web_rooms.marks (
  room text not null,
  member uuid not null references auth.users on delete cascade,
  delivered timestamptz not null default now(),
  read timestamptz,
  primary key (room, member)
);
alter table web_rooms.marks enable row level security;
revoke all on web_rooms.marks from public, anon, authenticated;
-- People who keep to themselves what they have read. Their phone's setting and the website's are one.
create table web_rooms.quiet (member uuid primary key references auth.users on delete cascade);
alter table web_rooms.quiet enable row level security;
revoke all on web_rooms.quiet from public, anon, authenticated;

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
 mobile uuid; number_at bigint; cid uuid; recipient uuid; is_phone boolean:=false; own boolean:=coalesce((arg->>'own')::boolean,false); removals jsonb; sid uuid; fresh boolean; ended_count integer;
 begin
 if not exists(select 1 from public.profiles where id=u and is_adult and username is not null) then
   raise exception 'Complete your profile first';
 end if;
 if op='android' then
   select id into mobile from public.devices where user_id=u and installation_id=arg->>'installation' and revoked_at is null and platform='android';
   if mobile is null or length(arg->>'pub') not between 360 and 800 or (arg->>'pub') !~ '^[A-Za-z0-9+/=]+$' then raise exception 'Unknown device';end if;
   target:=(arg->>'device')::uuid;
   delete from web_rooms.keys where android_device=mobile and device<>target;
   insert into web_rooms.keys(device,owner_id,pub,android_device,session_id) values(target,u,arg->>'pub',mobile,nullif(auth.jwt()->>'session_id','')::uuid)
   on conflict(device) do update set seen=now(),session_id=coalesce(excluded.session_id,web_rooms.keys.session_id) where web_rooms.keys.owner_id=u and web_rooms.keys.pub=excluded.pub and web_rooms.keys.android_device=mobile;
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
     where exists(select from web_rooms.messages m where m.room=x.ref and (not m.native_copy or own and m.sender=u) and m.payload->'keys' ? target::text)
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
 elsif op='receipts' then
   if arg ? 'on' then
     if (arg->>'on')::boolean then delete from web_rooms.quiet where member=u;
     else insert into web_rooms.quiet values(u) on conflict do nothing; update web_rooms.marks set read=null where member=u; end if;
   end if;
   return jsonb_build_object('on',not exists(select from web_rooms.quiet where member=u));
 elsif op='devices' then
   return coalesce((select jsonb_agg(jsonb_build_object('device',device,'seen',seen,'can_end',session_id is not null) order by seen desc) from web_rooms.keys where owner_id=u and android_device is null),'[]');
 elsif op='unlink' then
   delete from web_rooms.keys where owner_id=u and android_device is null and device=(arg->>'device')::uuid returning session_id into sid;
   if sid is null or sid is not distinct from nullif(auth.jwt()->>'session_id','')::uuid then return '{"ok":true,"ended":false}'; end if;
   perform private.end_sessions(u,array[sid]);
   return '{"ok":true,"ended":true}';
 elsif op='signout' then
   -- From a phone only. Whatever isn't one of the person's phones is a browser.
   sid:=nullif(auth.jwt()->>'session_id','')::uuid;
   if sid is null or not exists(select from public.devices where user_id=u and installation_id=arg->>'installation'
     and revoked_at is null and platform='android') then raise exception 'Unknown device';end if;
   delete from web_rooms.approvals where owner_id=u;
   delete from web_rooms.keys where owner_id=u and android_device is null;
   ended_count:=private.end_sessions(u,array(select s.id from auth.sessions s where s.user_id=u and s.id<>sid and not exists(select from web_rooms.keys k join public.devices d on d.id=k.android_device
     where k.owner_id=u and k.session_id=s.id and d.revoked_at is null)));
   return jsonb_build_object('ok',true,'ended',ended_count);
 end if;
 if op='marks' and peer is null then
   return coalesce((select jsonb_agg(jsonb_build_object('by',m.member,'delivered',m.delivered,'read',m.read)) from public.friendships f
     join web_rooms.marks m on m.room='p:'||f.user_a||':'||f.user_b and m.member<>u
     where u in (f.user_a,f.user_b) and not private.blocked_between(f.user_a,f.user_b)),'[]');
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
 if op='mark' then
   -- How far this person's devices have received and read this room. It only moves forward.
   insert into web_rooms.marks(room,member,delivered,read) values(channel,u,clock_timestamp(),case when coalesce((arg->>'read')::boolean,false)
     and not exists(select from web_rooms.quiet where member=u) then clock_timestamp() end)
   on conflict(room,member) do update set delivered=excluded.delivered,read=coalesce(excluded.read,web_rooms.marks.read);
   return '{"ok":true}';
 elsif op='marks' then
   -- `of`: how many others there are, so a group's message counts once everyone has it.
   return coalesce((select jsonb_agg(jsonb_build_object('by',m.member,'delivered',m.delivered,'read',m.read,'of',cardinality(people)-1)) from web_rooms.marks m
     where m.room=channel and m.member<>u and m.member=any(people)),'[]');
 elsif op='keys' then
   return coalesce((select jsonb_agg(jsonb_build_object('device',k.device,'pub',k.pub,'owner',k.owner_id,'android',k.android_device is not null))
   from (select *,row_number() over(partition by owner_id,(android_device is null) order by seen desc) as n from web_rooms.keys w where owner_id=any(people)
   and (android_device is null or exists(select from public.devices d where d.id=w.android_device and d.user_id=w.owner_id and d.revoked_at is null))) k where n<=6),'[]');
 elsif op='read' then
   target:=(arg->>'device')::uuid;
   if not exists(select 1 from web_rooms.keys where owner_id=u and device=target) then raise exception 'Browser unlinked';end if;
   select k.android_device is not null into is_phone from web_rooms.keys k where k.device=target;
   if is_phone and not exists(select from web_rooms.keys k join public.devices d on d.id=k.android_device where k.device=target and d.revoked_at is null) then raise exception 'Device unlinked';end if;
   if exists(select from web_rooms.messages m where m.room=channel and m.sender<>u and m.payload->'keys' ? target::text
      and m.created>coalesce((select delivered from web_rooms.marks where room=channel and member=u),'-infinity')) then
     insert into web_rooms.marks(room,member,delivered) values(channel,u,clock_timestamp()) on conflict(room,member) do update set delivered=excluded.delivered;
   end if;
   select coalesce(jsonb_agg(jsonb_build_object('id',r.id,'by',r.sender) order by r.id),'[]') into removals from web_rooms.removed r
     where r.room=channel and r.devices ? target::text and r.at>now()-interval '30 days';
   -- Only envelopes addressed to this browser can be returned. Newly added group members cannot read history.
   with eligible as (
     select m.id,m.created,m.edited,m.pins,m.votes,m.reactions,row_number() over(order by m.created desc,m.id desc) as n
       from web_rooms.messages m where m.room=channel and (not is_phone or not m.native_copy or own and m.sender=u) and not u=any(m.hidden)
       and m.payload->'keys' ? target::text and (m.sender=u or not private.blocked_between(u,m.sender))
   )
   select md5(coalesce(string_agg(e.id::text||coalesce(e.edited::text,'')||e.pins::text||e.votes::text||e.reactions::text,',' order by e.n),'empty'))
     into stamp from eligible e where e.n<=100 or u=any(e.pins);
   stamp:=md5(stamp||removals::text);
   if stamp=arg->>'stamp' then return jsonb_build_object('same',true); end if;
   with visible as (
     select m.*,row_number() over(order by m.created desc,m.id desc) as n from web_rooms.messages m where m.room=channel and (not is_phone or not m.native_copy or own and m.sender=u) and not u=any(m.hidden)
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
   if op='copy' and cid is not null and exists(select from web_rooms.keys k join public.devices d on d.id=k.android_device
       where k.owner_id=u and d.revoked_at is null and k.device<>(arg->>'device')::uuid and payload->'keys' ? k.device::text) then
     perform private.dispatch_push(u,jsonb_build_object('type','message','v','1','message_id',mid,
        case when is_group then 'group_id' else 'conversation_id' end,cid,'silent','1'),'messages_v1');
   end if;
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
