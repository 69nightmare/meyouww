-- meyouww: the period tracker in Space.
--
-- A woman marks her period days; the app predicts the next one from what she said at setup and,
-- after three cycles, from her own marked days. She can share it with her boyfriend (a
-- girlfriend / boyfriend, the 'partner' level). He then sees her days and can mark days for her;
-- every mark says who made it. Sharing stops by itself if they are no longer partners or one
-- blocks the other, and it never comes back on its own.
--
-- Only dates are stored: no notes, symptoms or anything else. Nothing is readable directly;
-- everything goes through the functions below, which check who is asking.

create table public.cycle_settings (
  user_id uuid primary key references auth.users (id) on delete cascade,
  cycle_days smallint not null default 28 check (cycle_days between 18 and 60),
  period_days smallint not null default 5 check (period_days between 1 and 14),
  -- The one partner she shares it with; null = nobody.
  share_with uuid references auth.users (id) on delete set null,
  created_at timestamptz not null default clock_timestamp(),
  updated_at timestamptz not null default now(),
  check (share_with is null or share_with <> user_id)
);
create index cycle_settings_share_idx on public.cycle_settings (share_with) where share_with is not null;

create trigger cycle_settings_touch_updated_at
  before update on public.cycle_settings
  for each row execute function private.touch_updated_at();

create table public.cycle_days (
  user_id uuid not null references auth.users (id) on delete cascade,
  day date not null,
  marked_by uuid not null references auth.users (id) on delete cascade,
  marked_at timestamptz not null default clock_timestamp(),
  primary key (user_id, day)
);

alter table public.cycle_settings enable row level security;
alter table public.cycle_days enable row level security;
revoke all on public.cycle_settings, public.cycle_days from anon, authenticated;
-- No policies: everything goes through the functions below.

-- May p_viewer see (and mark) p_owner's cycle? Her own, or she shares it with him and they are
-- partners and neither has blocked the other.
create or replace function private.cycle_can_see(p_owner uuid, p_viewer uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select p_owner = p_viewer or exists (
    select 1 from public.cycle_settings s
     where s.user_id = p_owner and s.share_with = p_viewer
       and private.friend_level(p_owner, p_viewer) = 'partner'
       and not private.blocked_between(p_owner, p_viewer));
$$;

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

-- My own cycle, or (p_owner) my girlfriend's if she shares it with me.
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
    return jsonb_build_object('status', 'not_shared', 'mine', false, 'owner', private.public_card(v_owner));
  end if;
  return private.cycle_json(v_owner, v_uid);
end;
$$;

-- Everyone who shares their cycle with me (in practice: my girlfriend).
create or replace function public.cycle_shared_with_me()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(jsonb_agg(private.cycle_json(s.user_id, auth.uid()) order by s.user_id), '[]'::jsonb)
    from public.cycle_settings s
   where s.share_with = auth.uid() and private.cycle_can_see(s.user_id, auth.uid());
$$;

-- Starts or changes my own tracker: days from one period to the next, and how long one lasts.
create or replace function public.cycle_setup(p_cycle_days integer, p_period_days integer)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  if p_cycle_days is null or p_cycle_days not between 18 and 60
     or p_period_days is null or p_period_days not between 1 and 14 then
    return jsonb_build_object('status', 'invalid');
  end if;
  insert into public.cycle_settings (user_id, cycle_days, period_days)
  values (v_uid, p_cycle_days, p_period_days)
  on conflict (user_id) do update set cycle_days = excluded.cycle_days, period_days = excluded.period_days;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- Marks (p_on) or unmarks days as period days: mine, or my girlfriend's when she shares hers.
-- Up to 31 days at a time, from two years ago to tomorrow (time zones).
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
  if not private.cycle_can_see(v_owner, v_uid) then
    return jsonb_build_object('status', 'not_shared');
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

-- Shares my cycle with my partner (p_partner), or stops sharing (null).
create or replace function public.cycle_share(p_partner uuid)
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
  insert into public.cycle_settings (user_id, share_with) values (v_uid, p_partner)
  on conflict (user_id) do update set share_with = excluded.share_with;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- Deletes everything about my cycle.
create or replace function public.cycle_forget()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  delete from public.cycle_days where user_id = v_uid;
  delete from public.cycle_settings where user_id = v_uid;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- No longer partners (a step down or no longer friends): sharing stops, and stays off until
-- she turns it on again.
create or replace function private.cycle_stop_sharing()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if tg_op = 'UPDATE' then
    if old.level <> 'partner' or new.level = 'partner' then
      return null;
    end if;
  end if;
  update public.cycle_settings set share_with = null
   where (user_id = old.user_a and share_with = old.user_b)
      or (user_id = old.user_b and share_with = old.user_a);
  return null;
end;
$$;

create trigger friendships_cycle_stop_sharing
  after update of level or delete on public.friendships
  for each row execute function private.cycle_stop_sharing();

-- A block stops it too.
create or replace function private.cycle_stop_sharing_on_block()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  update public.cycle_settings set share_with = null
   where (user_id = new.blocker_id and share_with = new.blocked_id)
      or (user_id = new.blocked_id and share_with = new.blocker_id);
  return null;
end;
$$;

create trigger user_blocks_cycle_stop_sharing
  after insert on public.user_blocks
  for each row execute function private.cycle_stop_sharing_on_block();

revoke all on function private.cycle_can_see(uuid, uuid) from public, anon, authenticated;
revoke all on function private.cycle_json(uuid, uuid) from public, anon, authenticated;
revoke all on function private.cycle_stop_sharing() from public, anon, authenticated;
revoke all on function private.cycle_stop_sharing_on_block() from public, anon, authenticated;
revoke all on function public.cycle_get(uuid) from public, anon, authenticated;
revoke all on function public.cycle_shared_with_me() from public, anon, authenticated;
revoke all on function public.cycle_setup(integer, integer) from public, anon, authenticated;
revoke all on function public.cycle_mark(uuid, date[], boolean) from public, anon, authenticated;
revoke all on function public.cycle_share(uuid) from public, anon, authenticated;
revoke all on function public.cycle_forget() from public, anon, authenticated;
grant execute on function public.cycle_get(uuid) to authenticated;
grant execute on function public.cycle_shared_with_me() to authenticated;
grant execute on function public.cycle_setup(integer, integer) to authenticated;
grant execute on function public.cycle_mark(uuid, date[], boolean) to authenticated;
grant execute on function public.cycle_share(uuid) to authenticated;
grant execute on function public.cycle_forget() to authenticated;
