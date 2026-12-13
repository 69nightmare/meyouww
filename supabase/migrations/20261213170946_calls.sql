-- One history row per call, one private leg per participant. The UUID is not a capability.
create schema call_api;
revoke all on schema call_api from public,anon,authenticated;
grant usage on schema call_api to authenticated;
create table private.calls (
 id uuid primary key, host uuid not null references auth.users on delete cascade,
 target uuid references auth.users on delete cascade, gid uuid references public.chat_groups on delete cascade,
 video boolean not null, created timestamptz not null default now(), answered timestamptz,
 connected timestamptz, ended timestamptz, reason text,
 check((target is null)<>(gid is null)), check(host<>target)
);
create unique index one_group_call on private.calls(gid) where ended is null;
create table private.call_legs (
 room uuid references private.calls on delete cascade, member uuid references auth.users on delete cascade,
 status text not null check(status in ('invited','ringing','joined','busy','declined','missed','cancelled','ended','failed')),
 expires timestamptz not null default now()+interval '45 seconds', primary key(room,member)
);
create unique index one_call_per_phone on private.call_legs(member) where status in ('joined','ringing','invited');
create table private.call_signal (
 seq bigint generated always as identity primary key,
 room uuid not null references private.calls on delete cascade, sender uuid not null, recipient uuid not null,
 nonce uuid not null, sent timestamptz not null default now(), body jsonb not null,
 unique(room,sender,nonce)
);
create index signal_inbox on private.call_signal(room,recipient,seq);
alter table private.calls enable row level security;
alter table private.call_legs enable row level security;
alter table private.call_signal enable row level security;
revoke all on private.calls,private.call_legs,private.call_signal from public,anon,authenticated;

create function private.call_push() returns trigger language plpgsql set search_path='' as $$
declare
  url text := (select value from private.settings where key='push_dispatch_url');
  secret text := (select value from private.settings where key='push_dispatch_token');
begin
  if url like '%/push-dispatch' and length(secret)>=16 and new.member<>(select host from private.calls where id=new.room) then
    perform net.http_post(url:=regexp_replace(url,'push-dispatch$','call-gateway'),
      headers:=jsonb_build_object('Content-Type','application/json','x-meyouww-dispatch',secret),
      body:=jsonb_build_object('id',new.room,'recipient',new.member,'event',case when new.status='invited' then 'invite' else 'stop' end),
      timeout_milliseconds:=10000);
  end if;
  return new;
end $$;
create trigger call_invite after insert on private.call_legs for each row when (new.status='invited') execute function private.call_push();
create trigger call_stop after update on private.call_legs for each row when
  (old.status in ('invited','ringing','joined') and new.status not in ('invited','ringing','joined')) execute function private.call_push();

create function private.call_cleanup() returns void language plpgsql security definer set search_path='' as $$
begin
  update private.call_legs l set status=case when l.status='joined' then 'failed' else 'missed' end
    from private.calls c where c.id=l.room and c.ended is null and l.status in ('joined','ringing','invited')
    and (l.expires<=now() or
      (c.gid is null and (private.friend_level(c.host,c.target) is null or private.blocked_between(c.host,c.target))) or
      (c.gid is not null and (not private.is_group_member(c.gid,l.member) or
        (c.host<>l.member and private.blocked_between(c.host,l.member)))));
  update private.calls c set ended=now(),reason=case
    when c.answered is null and exists(select from private.call_legs where room=c.id and status='cancelled') then 'cancelled'
    when c.answered is null and exists(select from private.call_legs where room=c.id and status='missed') then 'missed'
    when exists(select from private.call_legs where room=c.id and status='failed') then 'failed'
    when c.answered is null then 'declined' else 'ended' end
    where c.ended is null and ((select count(*) from private.call_legs where room=c.id and status in ('joined','ringing','invited'))<2
      or not exists(select from private.call_legs where room=c.id and status='joined'));
  update private.call_legs l set status=case when l.status='joined' then 'ended' else 'cancelled' end
    from private.calls c where c.id=l.room and c.ended is not null and l.status in ('joined','invited','ringing');
  delete from private.call_signal s where sent<now()-interval '2 minutes'
    or exists(select from private.calls c where c.id=s.room and c.ended is not null);
end $$;
revoke all on function private.call_cleanup(),private.call_push() from public,anon,authenticated;
do $$begin
 if to_regnamespace('cron') is not null then
   perform cron.schedule('calls-expire','* * * * *','select private.call_cleanup()');
 end if;
end$$;

create function call_api.call_command(op text, room_id uuid, peer uuid, arg jsonb)
returns jsonb language plpgsql security definer set search_path='' as $$
declare
  me uuid:=private.require_uid();
  is_group boolean:=coalesce((arg->>'group')::boolean,false);
  c private.calls;
  mine private.call_legs;
  denied constant jsonb:='{"state":"unavailable"}';
  cursor_id bigint:=coalesce((arg->>'cursor')::bigint,0);
  dest uuid:=(arg->>'to')::uuid;
  kind text:=arg->'body'->>'kind';
  outcome text;
begin
  if not exists(select from auth.sessions where id=(auth.jwt()->>'session_id')::uuid and user_id=me
      and (not_after is null or not_after>now())) then return denied; end if;
  if op='start' then
    if peer is null or room_id is null or me=peer then return denied; end if;
    if is_group then
      if not private.is_group_member(peer,me) then return denied; end if;
    elsif private.friend_level(me,peer) is null or private.blocked_between(me,peer) then return denied;
    end if;
    if not private.consume_rate_limit('call:'||me,8,interval '5 minutes') then return '{"state":"limited"}'; end if;
    -- Serialize simultaneous dials before checking both users and the group.
    perform pg_advisory_xact_lock(475833822);
    perform private.call_cleanup();
    if exists(select from private.calls where id=room_id) then return denied; end if;
    if exists(select from private.call_legs where status in ('joined','invited','ringing')
        and (member=me or (not is_group and member=peer))) or
       (is_group and exists(select from private.calls where gid=peer and ended is null)) then return '{"state":"busy"}'; end if;
    insert into private.calls(id,host,target,gid,video) values(room_id,me,case when not is_group then peer end,
      case when is_group then peer end,coalesce((arg->>'video')::boolean,false));
    insert into private.call_legs(room,member,status,expires) values(room_id,me,'joined',now()+interval '65 seconds');
    if is_group then
      insert into private.call_legs(room,member,status)
      select room_id,user_id,case when exists(select from private.call_legs where member=user_id and status in ('joined','ringing','invited'))
        then 'busy' else 'invited' end from public.group_members
      where group_id=peer and left_at is null and user_id<>me and not private.blocked_between(me,user_id);
      if not exists(select from private.call_legs where room=room_id and status='invited') then
        update private.calls set ended=now(),reason='busy' where id=room_id;
        update private.call_legs set status='busy' where room=room_id;
        return '{"state":"busy"}';
      end if;
    else
      insert into private.call_legs(room,member,status) values(room_id,peer,'invited');
    end if;
  end if;
  if op='history' then
    if is_group and not private.is_group_member(peer,me) then return denied; end if;
    if not is_group and peer is not null and (private.friend_level(me,peer) is null or private.blocked_between(me,peer)) then return denied; end if;
    return (with h as (
      select id,host=me as outgoing,video,case when l.status in ('missed','declined','busy') then l.status else reason end as state,
        created,answered,ended,coalesce(floor(extract(epoch from ended-connected)),0) as seconds
      from private.calls x join private.call_legs l on l.room=x.id and l.member=me
      where ended is not null and (peer is null or (is_group and gid=peer) or
        (not is_group and gid is null and peer in (host,target))))
      select jsonb_build_object('state','ok','items',coalesce((select jsonb_agg(row_to_json(hh) order by created desc)
        from (select * from h order by created desc limit 100) hh),'[]'::jsonb),
        'stats',jsonb_build_object('seconds',coalesce(sum(seconds),0),'longest',coalesce(max(seconds),0),
          'voice',count(*) filter(where not video and seconds>0),'video',count(*) filter(where video and seconds>0),
          'today',coalesce(sum(seconds) filter(where created at time zone 'Asia/Kolkata'>=date_trunc('day',now() at time zone 'Asia/Kolkata')),0),
          'week',coalesce(sum(seconds) filter(where created at time zone 'Asia/Kolkata'>=date_trunc('week',now() at time zone 'Asia/Kolkata')),0))) from h);
  end if;
  if op='current' then
    select room into room_id from private.call_legs where member=me and status in ('invited','ringing');
  end if;
  if not exists(select from private.call_legs where room=room_id and member=me) then return denied; end if;
  perform 1 from private.calls where id=room_id for update;
  if op<>'send' then perform private.call_cleanup(); end if;
  select * into c from private.calls where id=room_id;
  select * into mine from private.call_legs where room=room_id and member=me;
  if c.gid is not null and not private.is_group_member(c.gid,me) then return denied; end if;
  if c.gid is null and (private.friend_level(c.host,c.target) is null or private.blocked_between(c.host,c.target)) then return denied; end if;
  if c.ended is not null or mine.status not in ('joined','invited','ringing') then
    return jsonb_build_object('state',case when mine.status in ('declined','missed','busy') then mine.status else coalesce(c.reason,mine.status) end);
  end if;
  if mine.expires<=clock_timestamp() then return denied; end if;
  if op='ring' and mine.status in ('invited','ringing') then
    update private.call_legs set status='ringing' where room=room_id and member=me;
  elsif op='accept' and mine.status in ('invited','ringing') then
    update private.call_legs set status='joined',expires=now()+interval '65 seconds' where room=room_id and member=me;
    update private.calls set answered=coalesce(answered,now()) where id=room_id;
    mine.status:='joined';
  elsif op in ('end','fail') then
    outcome:=case when op='fail' then 'failed' when mine.status<>'joined' then 'declined'
      when c.answered is null then 'cancelled' else 'ended' end;
    update private.call_legs set status=outcome where room=room_id and member=me;
    perform private.call_cleanup();
    return jsonb_build_object('state',outcome);
  elsif op='turn' and mine.status='joined' and c.answered is not null then
    if not private.consume_rate_limit('turn:'||me,18,interval '1 hour') then return denied; end if;
    return '{"state":"ok"}';
  elsif op='send' and mine.status='joined' and c.answered is not null then
    if dest is null or dest=me or private.blocked_between(me,dest) or
      not exists(select from private.call_legs where room=room_id and member=dest and status='joined' and expires>now()) or
      (c.gid is not null and not private.is_group_member(c.gid,dest)) or
      octet_length(arg::text)>64000 or coalesce(kind,'') not in ('offer','answer','ice','restart') or
      (kind='offer' and me>dest) or (kind in ('answer','restart') and me<dest) or
      not private.consume_rate_limit('signal:'||me,case when c.gid is null then 180 else 1500 end,interval '1 minute')
      then return denied; end if;
    insert into private.call_signal(room,sender,recipient,nonce,body) values(room_id,me,dest,(arg->>'nonce')::uuid,arg->'body')
       on conflict do nothing;
    return '{"state":"ok"}';
  elsif op='connected' and mine.status='joined' and c.answered is not null then
    update private.calls set connected=coalesce(connected,now()) where id=room_id;
  elsif op not in ('start','poll','current','peek') or op is null then return denied;
  end if;
  if mine.status='joined' and op='poll' and mine.expires<now()+interval '53 seconds' then
    update private.call_legs set expires=now()+interval '65 seconds' where room=room_id and member=me;
  end if;
  select * into c from private.calls where id=room_id;
  return jsonb_build_object('state',case
      when mine.status<>'joined' then 'incoming'
      when c.answered is not null then 'accepted'
      when exists(select from private.call_legs where room=c.id and status='ringing') then 'ringing' else 'calling' end,
    'id',c.id,'outgoing',c.host=me,'peer',coalesce(c.gid,case when c.host=me then c.target else c.host end),
    'name',(select display_name from public.profiles where id=case when c.host=me then c.target else c.host end),
    'group',c.gid is not null,'video',c.video,
    'left',greatest(0,floor(extract(epoch from c.created+interval '45 seconds'-clock_timestamp())*1000)),
    'peers',case when mine.status='joined' then (select jsonb_agg(jsonb_build_object('id',member,'name',display_name))
      from private.call_legs join public.profiles on id=member
      where room=c.id and status='joined' and member<>me and not private.blocked_between(me,member)) end,
    'signals',coalesce((select jsonb_agg(jsonb_build_object('seq',seq,'from',sender,'body',body) order by seq)
       from private.call_signal where room=c.id and recipient=me and seq>cursor_id and not private.blocked_between(me,sender)),'[]'::jsonb));
end $$;
revoke all on function call_api.call_command(text,uuid,uuid,jsonb) from public,anon,authenticated;
grant execute on function call_api.call_command(text,uuid,uuid,jsonb) to authenticated;
create function public.call_command(op text, room_id uuid default null, peer uuid default null, arg jsonb default '{}')
returns jsonb language sql security invoker set search_path='' as $$
  select call_api.call_command(op,room_id,peer,arg)
$$;
revoke all on function public.call_command(text,uuid,uuid,jsonb) from public,anon;
grant execute on function public.call_command(text,uuid,uuid,jsonb) to authenticated;
