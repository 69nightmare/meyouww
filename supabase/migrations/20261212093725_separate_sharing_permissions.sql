-- Existing shared trackers explicitly advertised read and edit. New shares in the
-- production app are read-only until the owner grants editing.
alter table public.cycle_settings add column partner_edits boolean not null default false;
update public.cycle_settings set partner_edits=true where share_with is not null;

create or replace function private.cycle_json(p_owner uuid, p_viewer uuid)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'status', case when s.user_id is null then 'not_set_up' else 'ok' end,
    'mine', p_owner = p_viewer,
    'partner_edits', coalesce(s.share_with is not null and s.partner_edits, false),
    'owner', private.public_card(p_owner),
    'set_up', s.user_id is not null,
    'cycle_days', coalesce(s.cycle_days, 28),
    'period_days', coalesce(s.period_days, 5),
    'shared_with', case when p_owner = p_viewer and s.share_with is not null
                            and private.friend_level(p_owner, s.share_with) = 'partner'
                       then private.public_card(s.share_with) end,
    -- About the last two years is plenty to learn from.
    'days', coalesce((
      select jsonb_agg(jsonb_build_object(
               'day', d.day,
               'by_owner', d.marked_by = d.user_id,
               'marked_by', case when d.marked_by = d.user_id then null else private.public_card(d.marked_by) end)
             order by d.day)
        from public.cycle_days d
       where d.user_id = p_owner and d.day >= current_date - 730), '[]'::jsonb))
    from (select p_owner as owner) o
    left join public.cycle_settings s on s.user_id = o.owner;
$$;

create or replace function public.cycle_mark(p_owner uuid, p_days date[], p_on boolean)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_owner uuid := coalesce(p_owner, v_uid);
begin
  if p_days is null or cardinality(p_days) = 0 or cardinality(p_days) > 31 or p_on is null then
    return jsonb_build_object('status', 'invalid');
  end if;
  if exists (select 1 from unnest(p_days) d where d is null or d < current_date - 730 or d > current_date + 1) then
    return jsonb_build_object('status', 'invalid');
  end if;
  perform 1 from public.cycle_settings where user_id = v_owner for update;
  if not private.cycle_can_see(v_owner, v_uid) then
    return jsonb_build_object('status', 'not_shared');
  end if;
  if v_owner <> v_uid and not exists (
      select 1 from public.cycle_settings where user_id = v_owner and share_with = v_uid and partner_edits
  ) then
    return jsonb_build_object('status', 'read_only');
  end if;
  if not exists (select 1 from public.cycle_settings s where s.user_id = v_owner) then
    if v_owner <> v_uid then
      return jsonb_build_object('status', 'not_set_up');
    end if;
    insert into public.cycle_settings (user_id) values (v_uid) on conflict do nothing;
  end if;
  if p_on then
    insert into public.cycle_days (user_id, day, marked_by)
    select v_owner, d, v_uid from unnest(p_days) d
    on conflict (user_id, day) do nothing;
  else
    delete from public.cycle_days where user_id = v_owner and day = any (p_days);
  end if;
  return jsonb_build_object('status', 'ok');
end;
$$;

create or replace function public.cycle_share_access(p_partner uuid, p_allow_edit boolean)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  if p_partner is not null and (
       p_partner = v_uid
       or private.friend_level(v_uid, p_partner) is distinct from 'partner'
       or private.blocked_between(v_uid, p_partner)) then
    return jsonb_build_object('status', 'not_partner');
  end if;
  insert into public.cycle_settings (user_id, share_with, partner_edits) values (v_uid, p_partner, p_partner is not null and coalesce(p_allow_edit,false))
  on conflict (user_id) do update set share_with = excluded.share_with, partner_edits = excluded.partner_edits;
  return jsonb_build_object('status', 'ok');
end;
$$;
revoke all on function public.cycle_share_access(uuid,boolean) from public, anon;
grant execute on function public.cycle_share_access(uuid,boolean) to authenticated;
-- Older clients explicitly describe the combined reading and editing grant.
create or replace function public.cycle_share(p_partner uuid)
returns jsonb language sql security invoker set search_path = '' as $$
  select public.cycle_share_access(p_partner, true);
$$;

-- Historically true was also the default, so records cannot distinguish an
-- explicit grant from an inherited one. Require a fresh owner choice.
alter table public.relationship_permissions alter column ringer_allowed set default false;
update public.relationship_permissions set ringer_allowed=false, version=version+1 where ringer_allowed;

create or replace function public.set_ringer(p_recipient uuid, p_mode text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_perm public.relationship_permissions;
begin
  if p_mode is null or p_mode not in ('ring', 'vibrate', 'mute') then
    return jsonb_build_object('status', 'invalid');
  end if;
  if p_recipient = v_uid or private.friend_level(v_uid, p_recipient) is distinct from 'partner'
     or private.blocked_between(v_uid, p_recipient) then
    return jsonb_build_object('status', 'needs_closer_level');
  end if;
  if exists (select 1 from public.user_settings s where s.user_id = p_recipient and s.remote_paused) then
    return jsonb_build_object('status', 'unavailable');
  end if;
  select * into v_perm from public.relationship_permissions where owner_id = p_recipient and contact_id = v_uid;
  if not found or not v_perm.ringer_allowed then
    return jsonb_build_object('status', 'unavailable');
  end if;
  if not private.consume_rate_limit('ringer:' || v_uid::text, 30, interval '1 hour') then
    return jsonb_build_object('status', 'rate_limited');
  end if;
  perform private.dispatch_push(p_recipient,
    jsonb_build_object('type', 'ringer', 'mode', p_mode, 'sender', v_uid, 'v', '1'), 'friends_v1');
  return jsonb_build_object('status', 'ok');
end;
$$;
