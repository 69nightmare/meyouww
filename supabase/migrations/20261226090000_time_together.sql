-- Time together: when two friends' phones were within about 50 metres of each other, and never where.
-- Both have to switch it on, for each other. Each phone turns its place into tags with a key that only the two phones
-- can work out (from their chat keys), a new set every 15 minutes. The server sees whether tags are the same, so it can
-- tell "together", but not a place, nor whether it is the same place as before.
create table private.together (
  user_a uuid not null,
  user_b uuid not null,
  a_on timestamptz,
  b_on timestamptz,
  misses integer not null default 0,
  primary key (user_a, user_b),
  -- Ending the friendship, blocking or deleting an account takes everything with it.
  foreign key (user_a, user_b) references public.friendships (user_a, user_b) on delete cascade
);
create index together_user_b_idx on private.together (user_b);
create table private.together_times (
  id bigint generated always as identity primary key,
  user_a uuid not null,
  user_b uuid not null,
  started_at timestamptz not null default now(),
  ended_at timestamptz not null default now(),
  foreign key (user_a, user_b) references private.together (user_a, user_b) on delete cascade,
  check (ended_at >= started_at)
);
create index together_times_idx on private.together_times (user_a, user_b, started_at desc);
-- The one phone a person carries. A second one at home would say otherwise.
create table private.together_phones (
  user_id uuid primary key references auth.users on delete cascade,
  device_id uuid not null references public.devices on delete cascade
);
create index together_phones_device_idx on private.together_phones (device_id);
-- Only the last one, and only for a short while.
create table private.together_pings (
  user_id uuid not null references auth.users on delete cascade,
  friend_id uuid not null references auth.users on delete cascade,
  slot integer not null,
  tag text not null,
  -- Since when that phone has been in the same spot, by its own account.
  still_since timestamptz not null,
  at timestamptz not null default now(),
  primary key (user_id, friend_id)
);
create index together_pings_friend_idx on private.together_pings (friend_id);
create index together_pings_at_idx on private.together_pings (at);
alter table private.together enable row level security;
alter table private.together_times enable row level security;
alter table private.together_phones enable row level security;
alter table private.together_pings enable row level security;
revoke all on private.together, private.together_times, private.together_phones, private.together_pings from public, anon, authenticated;

create function public.together_set(p_friend uuid, p_on boolean, p_installation_id text default null)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_a uuid := least(v_uid, p_friend);
  v_b uuid := greatest(v_uid, p_friend);
  v_phone uuid;
  v_theirs boolean;
  r private.together;
begin
  if p_on is null or private.friend_level(v_uid, p_friend) is null then
    return jsonb_build_object('status', 'not_friends');
  end if;
  if p_on then
    select id into v_phone from public.devices
     where user_id = v_uid and installation_id = p_installation_id and revoked_at is null and platform = 'android';
    if v_phone is null then return jsonb_build_object('status', 'needs_phone'); end if;
    insert into private.together_phones values (v_uid, v_phone) on conflict (user_id) do update set device_id = excluded.device_id;
    insert into private.together (user_a, user_b) values (v_a, v_b) on conflict do nothing;
  end if;
  select * into r from private.together where user_a = v_a and user_b = v_b for update;
  if not found then return jsonb_build_object('status', 'ok'); end if;
  v_theirs := (case when v_uid = v_a then r.b_on else r.a_on end) is not null;
  if p_on and (case when v_uid = v_a then r.a_on else r.b_on end) is null
     -- Switching back and forth doesn't ring their phone each time.
     and not exists (select 1 from public.activity where recipient_id = p_friend and actor_id = v_uid
                       and kind in ('together_invite', 'together_on') and created_at > now() - interval '1 day') then
    perform private.add_activity(p_friend, v_uid, case when v_theirs then 'together_on' else 'together_invite' end, null);
  end if;
  update private.together
     set a_on = case when v_uid = v_a then case when p_on then coalesce(a_on, now()) end else a_on end,
         b_on = case when v_uid = v_b then case when p_on then coalesce(b_on, now()) end else b_on end,
         -- What was running ends here.
         misses = case when p_on then misses else 2 end
   where user_a = v_a and user_b = v_b;
  if not p_on then
    delete from private.together_pings where (user_id = v_uid and friend_id = p_friend) or (user_id = p_friend and friend_id = v_uid);
  end if;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- What the two of them see: the same for both.
create function public.together_state(p_friend uuid, p_installation_id text default null)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_a uuid := least(v_uid, p_friend);
  v_b uuid := greatest(v_uid, p_friend);
  r private.together;
  v_mine timestamptz;
  v_theirs timestamptz;
begin
  if private.friend_level(v_uid, p_friend) is null then return jsonb_build_object('status', 'not_friends'); end if;
  select * into r from private.together where user_a = v_a and user_b = v_b;
  v_mine := case when v_uid = v_a then r.a_on else r.b_on end;
  v_theirs := case when v_uid = v_a then r.b_on else r.a_on end;
  return jsonb_build_object(
    'status', 'ok',
    'mine', v_mine is not null,
    'theirs', v_theirs is not null,
    'this_phone', exists (select 1 from private.together_phones t join public.devices d on d.id = t.device_id
                           where t.user_id = v_uid and d.installation_id = p_installation_id and d.revoked_at is null),
    'since', case when v_mine is not null and v_theirs is not null then greatest(v_mine, v_theirs) end,
    -- Whether each phone has looked lately, not when.
    'my_phone_ok', exists (select 1 from private.together_pings where user_id = v_uid and friend_id = p_friend and at > now() - interval '3 hours'),
    'their_phone_ok', exists (select 1 from private.together_pings where user_id = p_friend and friend_id = v_uid and at > now() - interval '3 hours'),
    'now', v_mine is not null and v_theirs is not null and r.misses = 0
           and exists (select 1 from private.together_times t where t.user_a = v_a and t.user_b = v_b and t.ended_at > now() - interval '35 minutes'),
    'times', coalesce((
      select jsonb_agg(jsonb_build_array(t.started_at, t.ended_at) order by t.started_at desc)
        from (select started_at, ended_at from private.together_times
               where user_a = v_a and user_b = v_b and ended_at > started_at
               order by started_at desc limit 3000) t), '[]'::jsonb)
  );
end;
$$;

-- For the phone in someone's pocket: the friends it has to look out for, and the public key of each one's phone.
create function public.together_friends(p_installation_id text)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  with me as (select private.require_uid() as id)
  select jsonb_build_object(
    'on', exists (select 1 from me, private.together t where (t.user_a = me.id and t.a_on is not null) or (t.user_b = me.id and t.b_on is not null)),
    'friends', coalesce((
      select jsonb_agg(jsonb_build_object('id', f.id, 'key', k.identity_key))
        from me
        join private.together_phones p on p.user_id = me.id
        join public.devices d on d.id = p.device_id and d.installation_id = p_installation_id and d.revoked_at is null
        join private.together t on (t.user_a = me.id or t.user_b = me.id) and t.a_on is not null and t.b_on is not null
        cross join lateral (select case when t.user_a = me.id then t.user_b else t.user_a end as id) f
        join private.together_phones fp on fp.user_id = f.id
        join public.devices fd on fd.id = fp.device_id and fd.revoked_at is null
        join public.device_keys k on k.device_id = fp.device_id), '[]'::jsonb));
$$;

-- One look: for each friend this phone's own tag, and the tags of every spot within 50 metres.
create function public.together_ping(p_installation_id text, p_slot integer, p_still_since bigint, p_friends jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_slot integer := floor(extract(epoch from now()) / 900);
  v_still timestamptz := least(to_timestamp(p_still_since), now());
  v_friend uuid;
  v_a uuid;
  v_b uuid;
  v_near text[];
  v_together integer := 0;
  v_gap interval;
  v_last record;
  item jsonb;
  r private.together;
  theirs private.together_pings;
begin
  if not exists (select 1 from private.together_phones t join public.devices d on d.id = t.device_id
                  where t.user_id = v_uid and d.installation_id = p_installation_id and d.revoked_at is null) then
    return jsonb_build_object('status', 'other_phone');
  end if;
  if not private.consume_rate_limit('together:' || v_uid, 20, interval '10 minutes') then
    return jsonb_build_object('status', 'rate_limited');
  end if;
  if p_slot is null or p_slot not between v_slot - 1 and v_slot + 1 or v_still is null
     or jsonb_typeof(p_friends) is distinct from 'array' or jsonb_array_length(p_friends) > 100 then
    raise exception 'Invalid look';
  end if;
  -- Always in the same order, so two phones can't wait for each other.
  for item in select e from jsonb_array_elements(p_friends) e order by e ->> 'id' loop
    if (item ->> 'id') is null or coalesce(item ->> 'tag', '') !~ '^[A-Za-z0-9+/_-]{22}$'
       or jsonb_typeof(item -> 'near') is distinct from 'array' or jsonb_array_length(item -> 'near') > 1200 then
      raise exception 'Invalid look';
    end if;
    v_friend := (item ->> 'id')::uuid;
    v_a := least(v_uid, v_friend);
    v_b := greatest(v_uid, v_friend);
    select * into r from private.together where user_a = v_a and user_b = v_b and a_on is not null and b_on is not null for update;
    continue when not found;
    insert into private.together_pings (user_id, friend_id, slot, tag, still_since)
    values (v_uid, v_friend, p_slot, item ->> 'tag', v_still)
    on conflict (user_id, friend_id) do update set slot = excluded.slot, tag = excluded.tag, still_since = excluded.still_since, at = now();
    select * into theirs from private.together_pings where user_id = v_friend and friend_id = v_uid and at > now() - interval '32 minutes';
    -- Their phone hasn't looked lately, or in a slot this one has no tags for: nothing to learn either way.
    continue when not found or theirs.slot not between p_slot - 1 and p_slot;
    select array(select jsonb_array_elements_text(item -> 'near')) into v_near;
    if theirs.tag = any (v_near) then
      v_together := v_together + 1;
      select id, ended_at into v_last from private.together_times where user_a = v_a and user_b = v_b order by started_at desc limit 1;
      v_gap := now() - v_last.ended_at;
      if v_last.id is not null and r.misses < 2 and (
           v_gap <= interval '75 minutes'
           -- Phones that lie still sleep, and look only now and then. Neither has moved since they were last together.
           or (v_gap <= interval '14 hours' and greatest(theirs.still_since, v_still) <= v_last.ended_at)) then
        update private.together_times set ended_at = now() where id = v_last.id;
      else
        insert into private.together_times (user_a, user_b) values (v_a, v_b);
      end if;
      update private.together set misses = 0 where user_a = v_a and user_b = v_b;
    elsif r.misses < 2 then
      -- One look apart can be a poor fix indoors. Two in a row is apart.
      update private.together set misses = misses + 1 where user_a = v_a and user_b = v_b;
    end if;
  end loop;
  return jsonb_build_object('status', 'ok', 'together', v_together);
end;
$$;

-- Clears the history, for both.
create function public.together_forget(p_friend uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  delete from private.together_times where user_a = least(v_uid, p_friend) and user_b = greatest(v_uid, p_friend);
  return jsonb_build_object('status', 'ok');
end;
$$;

revoke all on function public.together_set(uuid, boolean, text) from public, anon;
revoke all on function public.together_state(uuid, text) from public, anon;
revoke all on function public.together_friends(text) from public, anon;
revoke all on function public.together_ping(text, integer, bigint, jsonb) from public, anon;
revoke all on function public.together_forget(uuid) from public, anon;
grant execute on function public.together_set(uuid, boolean, text) to authenticated;
grant execute on function public.together_state(uuid, text) to authenticated;
grant execute on function public.together_friends(text) to authenticated;
grant execute on function public.together_ping(text, integer, bigint, jsonb) to authenticated;
grant execute on function public.together_forget(uuid) to authenticated;

do $$
begin
  if to_regnamespace('cron') is not null then
    perform cron.schedule('meyouww-together-pings', '*/30 * * * *', $c$delete from private.together_pings where at < now() - interval '4 hours'$c$);
  end if;
end;
$$;
