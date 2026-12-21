-- Return one encrypted preview per allowed room, never another device's copy.
create function web_rooms.previews(p_device uuid) returns jsonb language plpgsql stable security definer set search_path='' as $$
declare u uuid:=private.require_uid();
begin
 if not exists(select from web_rooms.keys k where k.owner_id=u and k.device=p_device and k.android_device is null)
 then raise exception 'Browser unlinked';end if;
 return coalesce((with rooms as (
 select case when user_a=u then user_b else user_a end as peer,'p:'||user_a||':'||user_b as channel from public.friendships where u in(user_a,user_b) and not private.blocked_between(user_a,user_b)
 union all select group_id,'g:'||group_id from public.group_members where user_id=u and left_at is null and private.is_group_member(group_id,u)
 union all select u,'p:'||u||':'||u
 )
 select jsonb_agg(jsonb_build_object('peer',rooms.peer,'id',m.id,'by',m.sender,'at',m.created,
 'iv',m.payload->>'iv','key',m.payload->'keys'->>(p_device::text),
 'box',case when length(m.payload->>'box')<8192 then m.payload->>'box' end) order by m.created desc)
 from rooms cross join lateral (select id,sender,created,payload from web_rooms.messages x
 where x.room=rooms.channel and not u=any(x.hidden) and x.payload->'keys' ? p_device::text and
 (x.sender=u or not private.blocked_between(u,x.sender)) order by x.created desc,x.id desc limit 1) m),'[]');
end $$;
revoke all on function web_rooms.previews(uuid) from public,anon;
grant execute on function web_rooms.previews(uuid) to authenticated;
create function public.chat_previews(p_device uuid) returns jsonb language sql stable security invoker set search_path='' as $$ select web_rooms.previews(p_device) $$;
revoke all on function public.chat_previews(uuid) from public,anon;
grant execute on function public.chat_previews(uuid) to authenticated;