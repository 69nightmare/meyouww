-- Report only new message IDs for this browser and current contacts.
-- Message bodies and secret keys stay out of the inbox index.
create or replace function web_rooms.inbox(p_device uuid) returns jsonb
language plpgsql stable security definer set search_path='' as $$
declare u uuid:=private.require_uid();
begin
 if not exists(select from web_rooms.keys where device=p_device and owner_id=u)
 or not exists(select from public.profiles where id=u and is_adult and username is not null) then
   raise exception 'Sign in to this browser again';
 end if;
 return coalesce((
   with rooms as (
    select case when user_a=u then user_b else user_a end as peer,
      'p:'||user_a||':'||user_b as channel
    from public.friendships
    where u in (user_a,user_b) and not private.blocked_between(user_a,user_b)
    union all select group_id,'g:'||group_id from public.group_members
    where user_id=u and left_at is null and private.is_group_member(group_id,u)
   )
   select jsonb_object_agg(rooms.peer::text,jsonb_build_object('id',recent.id,'at',recent.created))
   from rooms cross join lateral (
    select m.id,m.created from web_rooms.messages m
    where m.room=rooms.channel and m.sender<>u and not u=any(m.hidden)
      and m.payload->'keys' ? p_device::text and not private.blocked_between(u,m.sender)
    order by m.created desc,m.id desc limit 1
   ) recent
 ),'{}');
end $$;
revoke all on function web_rooms.inbox(uuid) from public,anon;
grant execute on function web_rooms.inbox(uuid) to authenticated;
create function public.web_inbox(p_device uuid) returns jsonb language sql stable security invoker
 set search_path='' as $$ select web_rooms.inbox(p_device) $$;
revoke all on function public.web_inbox(uuid) from public,anon;
grant execute on function public.web_inbox(uuid) to authenticated;
