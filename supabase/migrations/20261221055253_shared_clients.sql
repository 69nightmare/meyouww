-- Use the same friend/group conversation IDs on every platform.
alter table web_rooms.keys add column android_device uuid references public.devices(id) on delete cascade;
create unique index web_android_installation on web_rooms.keys(android_device) where android_device is not null;
alter table web_rooms.messages add column seq bigint, add column native_copy boolean not null default false;
create table web_rooms.changes(room text primary key, revision uuid not null default gen_random_uuid());
create table web_rooms.removed(id uuid primary key,room text not null,sender uuid not null,devices jsonb not null,at timestamptz not null default now());
create index web_removed_room on web_rooms.removed(room,at desc);
alter table web_rooms.changes enable row level security;
alter table web_rooms.removed enable row level security;
revoke all on web_rooms.changes,web_rooms.removed from public,anon,authenticated;
insert into web_rooms.changes(room) select distinct room from web_rooms.messages;
insert into public.conversations(user_a,user_b)
select distinct split_part(room,':',2)::uuid,split_part(room,':',3)::uuid from web_rooms.messages
where room like 'p:%' and split_part(room,':',2)<>split_part(room,':',3) on conflict do nothing;

create function web_rooms.changed() returns trigger language plpgsql security definer set search_path='' as $$
begin
 insert into web_rooms.changes(room) values(coalesce(new.room,old.room))
 on conflict(room) do update set revision=gen_random_uuid();
 return null;
end $$;
revoke all on function web_rooms.changed() from public,anon,authenticated;
create trigger update_platform_index after insert or update or delete on web_rooms.messages for each row execute function web_rooms.changed();

create table web_rooms.approvals (
 ticket uuid primary key default gen_random_uuid(), owner_id uuid not null references auth.users(id) on delete cascade,
 challenge text unique not null, session_id uuid not null references auth.sessions(id) on delete cascade,
 expires timestamptz not null default (clock_timestamp()+interval '60 seconds')
);
alter table web_rooms.approvals enable row level security;
revoke all on web_rooms.approvals from public,anon,authenticated;
create function public.approve_web_login(p_challenge text,p_owner uuid) returns jsonb language plpgsql
security definer set search_path='' as $$
declare u uuid:=private.require_uid(); sid uuid:=(auth.jwt()->>'session_id')::uuid; id_new uuid;
begin
 if u is distinct from p_owner or p_challenge is null or length(p_challenge)<>64 or p_challenge !~ '^[a-f0-9]+$'
    or not exists (select from auth.sessions s where s.id=sid and s.user_id=u and (s.not_after is null or s.not_after>now()))
    or not exists(select from public.devices where user_id=u and platform='android' and revoked_at is null)
    or not exists(select from public.profiles where id=u and is_adult and username is not null)
    or exists(select from auth.mfa_factors where user_id=u and status='verified')
    or not private.consume_rate_limit('platform:approve:'||u,12,interval '1 hour')
    then raise exception 'Sign in on the phone first';end if;
 delete from web_rooms.approvals where expires<=clock_timestamp() or owner_id=u;
 insert into web_rooms.approvals(owner_id,challenge,session_id) values(u,p_challenge,sid) returning ticket into id_new;
 return jsonb_build_object('ticket',id_new);
end $$;
revoke all on function public.approve_web_login(text,uuid) from public,anon;
grant execute on function public.approve_web_login(text,uuid) to authenticated;

-- Only the edge function redeems the proof, once, for the same signed-in user.
create function public.consume_web_login(p_ticket uuid,p_challenge text) returns jsonb language plpgsql
security definer set search_path='' as $$
declare approval web_rooms.approvals; address text;
begin
 delete from web_rooms.approvals where ticket=p_ticket and challenge=p_challenge and expires>clock_timestamp() returning * into approval;
 if not found then return null;end if;
 select a.email into address from auth.users a join auth.sessions s on s.user_id=a.id
 where a.id=approval.owner_id and a.email_confirmed_at is not null and a.deleted_at is null
 and (a.banned_until is null or a.banned_until<=now()) and s.id=approval.session_id
 and (s.not_after is null or s.not_after>now()) and not exists(select from auth.mfa_factors where user_id=a.id and status='verified');
 if address is null then return null;end if;
 return jsonb_build_object('owner',approval.owner_id,'email',address);
end $$;
revoke all on function public.consume_web_login(uuid,text) from public,anon,authenticated;
grant execute on function public.consume_web_login(uuid,text) to service_role;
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
 mobile uuid; number_at bigint; cid uuid; recipient uuid; is_phone boolean:=false; removals jsonb;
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
   insert into web_rooms.keys(device,owner_id,pub) values(target,u,arg->>'pub')
     on conflict(device) do update set seen=now() where web_rooms.keys.owner_id=u and web_rooms.keys.pub=excluded.pub;
   if not found then raise exception 'Browser identity mismatch';end if;
   return '{"ok":true}';
 elsif op='devices' then
   return coalesce((select jsonb_agg(jsonb_build_object('device',device,'seen',seen) order by seen desc) from web_rooms.keys where owner_id=u and android_device is null),'[]');
 elsif op='unlink' then
   delete from web_rooms.keys where owner_id=u and android_device is null and device=(arg->>'device')::uuid;
   return '{"ok":true}';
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
