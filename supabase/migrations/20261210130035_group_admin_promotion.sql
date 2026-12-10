-- Serialize membership changes so concurrent departures elect one successor.
create or replace function public.add_group_members(p_group uuid, p_members uuid[])
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_member uuid;
  v_old jsonb;
  v_members uuid[] := (select coalesce(array_agg(distinct m), '{}') from unnest(coalesce(p_members, '{}')) m where m <> v_uid);
begin
  perform 1 from public.chat_groups where id = p_group for update;
  if not exists (select 1 from public.group_members where group_id = p_group and user_id = v_uid and left_at is null and role = 'admin') then
    return jsonb_build_object('status', 'not_admin');
  end if;
  if cardinality(v_members) = 0 then
    return jsonb_build_object('status', 'invalid');
  end if;
  if exists (select 1 from unnest(v_members) m
              where private.friend_level(v_uid, m) is null or private.blocked_between(v_uid, m)) then
    return jsonb_build_object('status', 'not_friends');
  end if;
  if (select count(*) from public.group_members where group_id = p_group and left_at is null)
     + (select count(*) from unnest(v_members) m where not private.is_group_member(p_group, m)) > 32 then
    return jsonb_build_object('status', 'full');
  end if;
  v_old := private.needs_group_update(v_members);
  if jsonb_array_length(v_old) > 0 then
    return jsonb_build_object('status', 'needs_update', 'users', v_old);
  end if;
  foreach v_member in array v_members loop
    insert into public.group_members as g (group_id, user_id, role, added_by) values (p_group, v_member, 'member', v_uid)
    on conflict (group_id, user_id) do update set left_at = null, joined_at = now(), role = 'member', added_by = v_uid
      where g.left_at is not null;
  end loop;
  perform private.notify_group(p_group);
  return jsonb_build_object('status', 'ok');
end;
$$;

-- An admin removes someone, or anyone leaves (p_user = themselves).
create or replace function public.remove_group_member(p_group uuid, p_user uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  perform 1 from public.chat_groups where id = p_group for update;
  if not private.is_group_member(p_group, v_uid) then
    return jsonb_build_object('status', 'not_member');
  end if;
  if p_user <> v_uid and not exists (select 1 from public.group_members
                                      where group_id = p_group and user_id = v_uid and left_at is null and role = 'admin') then
    return jsonb_build_object('status', 'not_admin');
  end if;
  update public.group_members set left_at = now(), role = 'member'
   where group_id = p_group and user_id = p_user and left_at is null;
  if not found then
    return jsonb_build_object('status', 'not_member');
  end if;
  -- Keep an admin: the longest-standing member takes over.
  if not exists (select 1 from public.group_members where group_id = p_group and left_at is null and role = 'admin') then
    update public.group_members set role = 'admin'
     where group_id = p_group and left_at is null
       and user_id = (select user_id from public.group_members where group_id = p_group and left_at is null order by joined_at, user_id limit 1);
  end if;
  perform private.notify_group(p_group, p_user);
  return jsonb_build_object('status', 'ok');
end;
$$;

create or replace function public.promote_group_member(p_group uuid, p_user uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  perform 1 from public.chat_groups where id = p_group for update;
  if not exists (select 1 from public.group_members where group_id = p_group and user_id = v_uid and left_at is null and role = 'admin') then
    return jsonb_build_object('status', 'not_admin');
  end if;
  if not private.is_group_member(p_group, p_user) then
    return jsonb_build_object('status', 'not_member');
  end if;
  update public.group_members set role = 'admin'
   where group_id = p_group and user_id = p_user and left_at is null and role <> 'admin';
  if found then
    perform private.notify_group(p_group);
  end if;
  return jsonb_build_object('status', 'ok');
end;
$$;
revoke all on function public.promote_group_member(uuid, uuid) from public, anon;
grant execute on function public.promote_group_member(uuid, uuid) to authenticated;
