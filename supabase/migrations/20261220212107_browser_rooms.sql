-- Browser-only encrypted envelopes. Android Signal stores and device ownership stay untouched.
create schema web_rooms;
revoke all on schema web_rooms from public, anon, authenticated;
grant usage on schema web_rooms to authenticated;
create table web_rooms.keys (
  device uuid primary key,
  owner_id uuid not null references auth.users on delete cascade,
  pub text not null check(length(pub) between 360 and 800),
  seen timestamptz not null default now()
);
create index web_owner_keys on web_rooms.keys(owner_id,seen desc);
create table web_rooms.messages (
  id uuid primary key,
  room text not null,
  sender uuid not null references auth.users on delete cascade,
  created timestamptz not null default clock_timestamp(),
  edited timestamptz,
  payload jsonb not null,
  pins uuid[] not null default '{}',
  reactions jsonb not null default '{}',
  votes jsonb not null default '{}',
  hidden uuid[] not null default '{}'
);
create index web_recent on web_rooms.messages(room,created desc,id desc);
alter table web_rooms.messages enable row level security;
alter table web_rooms.keys enable row level security;
revoke all on web_rooms.messages,web_rooms.keys from public,anon,authenticated;
create function web_rooms.command(op text, peer uuid, is_group boolean, arg jsonb)
returns jsonb language plpgsql security definer set search_path='' as $$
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
 begin
 if not exists(select 1 from public.profiles where id=u and is_adult and username is not null) then
   raise exception 'Complete your profile first';
 end if;
 if op='enroll' then
   if not private.consume_rate_limit('mwweb:enroll:'||u,60,interval '1 hour') then raise exception 'Please try again later'; end if;
   target:=(arg->>'device')::uuid;
   if (arg->>'pub') !~ '^[A-Za-z0-9+/=]{360,800}$' then raise exception 'Invalid key'; end if;
   insert into web_rooms.keys(device,owner_id,pub) values(target,u,arg->>'pub')
     on conflict(device) do update set seen=now() where web_rooms.keys.owner_id=u and web_rooms.keys.pub=excluded.pub;
   if not found then raise exception 'Browser identity mismatch';end if;
   return '{"ok":true}';
 elsif op='devices' then
   return coalesce((select jsonb_agg(jsonb_build_object('device',device,'seen',seen) order by seen desc) from web_rooms.keys where owner_id=u),'[]');
 elsif op='unlink' then
   delete from web_rooms.keys where owner_id=u and device=(arg->>'device')::uuid;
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
   return coalesce((select jsonb_agg(jsonb_build_object('device',k.device,'pub',k.pub,'owner',k.owner_id))
   from (select *,row_number() over(partition by owner_id order by seen desc) as n from web_rooms.keys where owner_id=any(people)) k where n<=6),'[]');
 elsif op='read' then
   target:=(arg->>'device')::uuid;
   if not exists(select 1 from web_rooms.keys where owner_id=u and device=target) then raise exception 'Browser unlinked';end if;
   -- Only envelopes addressed to this browser can be returned. Newly added group members cannot read history.
   with eligible as (
     select m.id,m.created,m.edited,m.pins,m.votes,m.reactions,row_number() over(order by m.created desc,m.id desc) as n
       from web_rooms.messages m where m.room=channel and not u=any(m.hidden)
       and m.payload->'keys' ? target::text and (m.sender=u or not private.blocked_between(u,m.sender))
   )
   select md5(coalesce(string_agg(e.id::text||coalesce(e.edited::text,'')||e.pins::text||e.votes::text||e.reactions::text,',' order by e.n),'empty'))
     into stamp from eligible e where e.n<=100 or u=any(e.pins);
   if stamp=arg->>'stamp' then return jsonb_build_object('same',true); end if;
   with visible as (
     select m.*,row_number() over(order by m.created desc,m.id desc) as n from web_rooms.messages m where m.room=channel and not u=any(m.hidden)
       and m.payload->'keys' ? target::text and (m.sender=u or not private.blocked_between(u,m.sender))
   ) select coalesce(jsonb_agg(jsonb_build_object(
       'id',m.id,'by',m.sender,'at',m.created,'edited',m.edited,'pinned',u=any(m.pins),
       'iv',m.payload->>'iv','box',m.payload->>'box','key',m.payload->'keys'->>(target::text),
       'reactions',m.reactions,'votes',m.votes) order by m.created,m.id),'[]') into data
     from visible m where m.n<=100 or u=any(m.pins);
   return jsonb_build_object('rows',data,'stamp',stamp);
 end if;
 mid:=(arg->>'id')::uuid;
 if mid is null or not private.consume_rate_limit('mwweb:post:'||u,180,interval '1 minute') then raise exception 'Please slow down'; end if;
 if op in ('send','edit') then
   payload:=arg->'payload';
   if jsonb_typeof(payload) is distinct from 'object' or jsonb_typeof(payload->'keys') is distinct from 'object'
      or jsonb_typeof(payload->'box') is distinct from 'string' or length(payload->>'box') not between 24 and 1500000
      or length(coalesce(payload->>'iv',''))<>16 or octet_length(payload::text)>1700000 then raise exception 'Invalid or oversized envelope';end if;
   if not exists(select 1 from web_rooms.keys where owner_id=u and payload->'keys' ? device::text)
      or exists(select 1 from jsonb_object_keys(payload->'keys') a(k) where not exists
        (select 1 from web_rooms.keys where owner_id=any(people) and device::text=a.k)) then raise exception 'Refresh the participant list';end if;
   if peer<>u and not exists(select 1 from web_rooms.keys where owner_id<>u and owner_id=any(people) and payload->'keys' ? device::text)
      then raise exception 'No other participant has opened Web yet';end if;
 end if;
 if op='send' then
   if octet_length(payload::text)>64000 and not private.consume_rate_limit('mwweb:file:'||u,60,interval '1 hour') then raise exception 'File limit reached';end if;
   insert into web_rooms.messages(id,room,sender,payload) values(mid,channel,u,payload);
   delete from web_rooms.messages where id in (select id from web_rooms.messages where room=channel order by created desc,id desc offset 100) and cardinality(pins)=0;
   return '{"ok":true}';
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
 elsif op='delete' and item.sender=u then delete from web_rooms.messages where id=mid;
 elsif op='edit' and item.sender=u then update web_rooms.messages set payload=arg->'payload',edited=clock_timestamp() where id=mid;
 else raise exception 'Operation not allowed';end if;
 return '{"ok":true}';
end $$;
revoke all on function web_rooms.command(text,uuid,boolean,jsonb) from public,anon;
grant execute on function web_rooms.command(text,uuid,boolean,jsonb) to authenticated;
create function public.web_chat(op text, peer uuid default null,is_group boolean default false,arg jsonb default '{}')
returns jsonb language sql security invoker set search_path='' as $$
  select web_rooms.command(op,peer,is_group,arg)
$$;
revoke all on function public.web_chat(text,uuid,boolean,jsonb) from public,anon;
grant execute on function public.web_chat(text,uuid,boolean,jsonb) to authenticated;
