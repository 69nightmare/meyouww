-- Time together without asking each friend: one yes per person, on the phone they carry, counts with every friend who
-- has said yes too. Nobody's phone starts looking before its own person agreed, and any friend can be left out, which
-- that friend isn't told. Nothing else changes: the server learns when, never where.
alter table private.together_phones add column everyone_at timestamptz;
-- Left out on purpose: saying yes to everyone doesn't bring these back.
alter table private.together add column a_off boolean not null default false, add column b_off boolean not null default false;

-- Their side of every friendship they haven't left out, or of one.
create function private.together_join(p_user uuid, p_a uuid default null, p_b uuid default null)
returns void
language sql
security definer
set search_path = ''
as $$
  insert into private.together as t (user_a, user_b, a_on, b_on)
  select f.user_a, f.user_b, case when f.user_a = p_user then now() end, case when f.user_b = p_user then now() end
    from public.friendships f
   where p_user in (f.user_a, f.user_b) and (p_a is null or (f.user_a = p_a and f.user_b = p_b))
   order by f.user_a, f.user_b
  on conflict (user_a, user_b) do update
    set a_on = case when excluded.a_on is not null and not t.a_off then coalesce(t.a_on, excluded.a_on) else t.a_on end,
        b_on = case when excluded.b_on is not null and not t.b_off then coalesce(t.b_on, excluded.b_on) else t.b_on end;
$$;
revoke all on function private.together_join(uuid, uuid, uuid) from public, anon, authenticated;

-- A new friend counts from the start, for whoever has said yes.
create function private.together_new_friend()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform private.together_join(p.user_id, new.user_a, new.user_b)
     from private.together_phones p
    where p.user_id in (new.user_a, new.user_b) and p.everyone_at is not null;
  return new;
end;
$$;
revoke all on function private.together_new_friend() from public, anon, authenticated;
create trigger together_new_friend after insert on public.friendships for each row execute function private.together_new_friend();

create function public.together_everyone(p_on boolean, p_installation_id text default null)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_phone uuid;
begin
  if p_on is null then raise exception 'Invalid switch'; end if;
  if p_on then
    select id into v_phone from public.devices
     where user_id = v_uid and installation_id = p_installation_id and revoked_at is null and platform = 'android';
    if v_phone is null then return jsonb_build_object('status', 'needs_phone'); end if;
    insert into private.together_phones as t (user_id, device_id, everyone_at) values (v_uid, v_phone, now())
      on conflict (user_id) do update set device_id = excluded.device_id, everyone_at = coalesce(t.everyone_at, excluded.everyone_at);
    perform private.together_join(v_uid);
  else
    update private.together_phones set everyone_at = null where user_id = v_uid;
    -- What was running ends here, with everyone. Who was left out stays left out.
    update private.together
       set a_on = case when user_a = v_uid then null else a_on end, b_on = case when user_b = v_uid then null else b_on end, misses = 2
     where v_uid in (user_a, user_b);
    delete from private.together_pings where user_id = v_uid or friend_id = v_uid;
  end if;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- As before, but nobody is asked any more: no message goes to the friend. Off means left out, until switched on again.
create or replace function public.together_set(p_friend uuid, p_on boolean, p_installation_id text default null)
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
begin
  if p_on is null or private.friend_level(v_uid, p_friend) is null then
    return jsonb_build_object('status', 'not_friends');
  end if;
  if p_on then
    select id into v_phone from public.devices
     where user_id = v_uid and installation_id = p_installation_id and revoked_at is null and platform = 'android';
    if v_phone is null then return jsonb_build_object('status', 'needs_phone'); end if;
    insert into private.together_phones (user_id, device_id) values (v_uid, v_phone) on conflict (user_id) do update set device_id = excluded.device_id;
  end if;
  insert into private.together (user_a, user_b) values (v_a, v_b) on conflict do nothing;
  update private.together
     set a_on = case when v_uid = v_a then case when p_on then coalesce(a_on, now()) end else a_on end,
         b_on = case when v_uid = v_b then case when p_on then coalesce(b_on, now()) end else b_on end,
         a_off = case when v_uid = v_a then not p_on else a_off end,
         b_off = case when v_uid = v_b then not p_on else b_off end,
         -- What was running ends here.
         misses = case when p_on then misses else 2 end
   where user_a = v_a and user_b = v_b;
  if not p_on then
    delete from private.together_pings where (user_id = v_uid and friend_id = p_friend) or (user_id = p_friend and friend_id = v_uid);
  end if;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- Also says whether this person counts with everyone.
create or replace function public.together_state(p_friend uuid, p_installation_id text default null)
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
    'everyone', exists (select 1 from private.together_phones where user_id = v_uid and everyone_at is not null),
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

-- Every friend at a glance: how long in all, the last time, and whether they are together now.
create function public.together_all(p_installation_id text default null)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  with me as (select private.require_uid() as id)
  select jsonb_build_object(
    'status', 'ok',
    'everyone', exists (select 1 from me join private.together_phones p on p.user_id = me.id where p.everyone_at is not null),
    'this_phone', exists (select 1 from me join private.together_phones p on p.user_id = me.id join public.devices d on d.id = p.device_id
                           where d.installation_id = p_installation_id and d.revoked_at is null),
    'friends', coalesce((
      select jsonb_agg(jsonb_build_object('id', x.friend, 'mine', x.mine, 'theirs', x.theirs, 'seconds', x.seconds, 'last', x.last,
                 'now', x.mine and x.theirs and x.misses = 0 and x.last > now() - interval '35 minutes') order by x.seconds desc, x.friend)
        from (select case when t.user_a = me.id then t.user_b else t.user_a end as friend, t.misses,
                     case when t.user_a = me.id then t.a_on else t.b_on end is not null as mine,
                     case when t.user_a = me.id then t.b_on else t.a_on end is not null as theirs,
                     coalesce(s.seconds, 0) as seconds, s.last
                from me join private.together t on me.id in (t.user_a, t.user_b)
                left join lateral (select floor(extract(epoch from sum(w.ended_at - w.started_at)))::bigint as seconds, max(w.ended_at) as last
                                     from private.together_times w where w.user_a = t.user_a and w.user_b = t.user_b and w.ended_at > w.started_at) s on true) x), '[]'::jsonb));
$$;

-- For the phone: it keeps looking for someone who said yes to everyone, though none of their friends has yet.
create or replace function public.together_friends(p_installation_id text)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  with me as (select private.require_uid() as id)
  select jsonb_build_object(
    'on', exists (select 1 from me, private.together t where (t.user_a = me.id and t.a_on is not null) or (t.user_b = me.id and t.b_on is not null))
          or exists (select 1 from me join private.together_phones p on p.user_id = me.id where p.everyone_at is not null),
    'friends', coalesce((
      select jsonb_agg(jsonb_build_object('id', x.id, 'key', x.identity_key))
        from (select f.id, k.identity_key
                from me
                join private.together_phones p on p.user_id = me.id
                join public.devices d on d.id = p.device_id and d.installation_id = p_installation_id and d.revoked_at is null
                join private.together t on (t.user_a = me.id or t.user_b = me.id) and t.a_on is not null and t.b_on is not null
                cross join lateral (select case when t.user_a = me.id then t.user_b else t.user_a end as id) f
                join private.together_phones fp on fp.user_id = f.id
                join public.devices fd on fd.id = fp.device_id and fd.revoked_at is null
                join public.device_keys k on k.device_id = fp.device_id
               -- One look carries a hundred friends at most: those last seen together first.
               order by (select max(w.ended_at) from private.together_times w where w.user_a = t.user_a and w.user_b = t.user_b) desc nulls last, f.id
               limit 100) x), '[]'::jsonb));
$$;

-- One look: for each friend this phone's own tag, and the tags of every spot within 50 metres.
create or replace function public.together_ping(p_installation_id text, p_slot integer, p_still_since bigint, p_friends jsonb)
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
    -- The start of a tag is enough: with many friends, a look stays small. Older apps send them whole.
    if exists (select 1 from unnest(v_near) n where length(n) >= 8 and left(theirs.tag, length(n)) = n) then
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

revoke all on function public.together_everyone(boolean, text) from public, anon;
revoke all on function public.together_all(text) from public, anon;
grant execute on function public.together_everyone(boolean, text) to authenticated;
grant execute on function public.together_all(text) to authenticated;
