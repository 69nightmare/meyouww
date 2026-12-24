-- The cycle diary: what she writes down for a day, and what she tracks for. Hers alone. A partner she shares her dates
-- with gets none of this: nothing here is read by cycle_get or cycle_shared_with_me.
alter table public.cycle_settings add column goal text not null default 'track' check (goal in ('track', 'conceive', 'contraception', 'pregnant'));
alter table public.cycle_settings add column pregnant_since date;

create table public.cycle_logs (
  user_id uuid not null references auth.users (id) on delete cascade,
  day date not null,
  data jsonb not null,
  updated_at timestamptz not null default clock_timestamp(),
  primary key (user_id, day)
);
alter table public.cycle_logs enable row level security;
revoke all on public.cycle_logs from anon, authenticated;

-- Only known fields, words that look like ours, and sane numbers: nothing else can be left here.
create function private.cycle_log_ok(p jsonb)
returns boolean
language plpgsql
immutable
set search_path = ''
as $$
declare
  k text;
  v jsonb;
begin
  if p is null or jsonb_typeof(p) <> 'object' or octet_length(p::text) > 4000 then return false; end if;
  for k, v in select * from jsonb_each(p) loop
    if k in ('flow', 'discharge', 'ovulation', 'pregnancy') then
      if jsonb_typeof(v) <> 'string' or v #>> '{}' !~ '^[a-z_]{2,24}$' then return false; end if;
    elsif k in ('feelings', 'symptoms', 'sex', 'activity', 'life') then
      if jsonb_typeof(v) <> 'array' or jsonb_array_length(v) not between 1 and 20
         or exists (select 1 from jsonb_array_elements(v) e where jsonb_typeof(e) <> 'string' or e #>> '{}' !~ '^[a-z_]{2,24}$') then return false; end if;
    elsif k = 'pill' then
      if v <> 'true'::jsonb then return false; end if;
    elsif k = 'note' then
      if jsonb_typeof(v) <> 'string' or char_length(v #>> '{}') not between 1 and 500 then return false; end if;
    elsif k in ('water', 'sleep', 'temperature', 'weight') then
      if jsonb_typeof(v) <> 'number' then return false; end if;
      if not (case k when 'water' then (v #>> '{}')::numeric between 1 and 30
                     when 'sleep' then (v #>> '{}')::numeric between 0 and 24
                     when 'temperature' then (v #>> '{}')::numeric between 34 and 42
                     else (v #>> '{}')::numeric between 20 and 400 end) then return false; end if;
    else
      return false;
    end if;
  end loop;
  return true;
end;
$$;

create function public.cycle_diary()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'goal', coalesce((select goal from public.cycle_settings where user_id = private.require_uid()), 'track'),
    'since', (select pregnant_since from public.cycle_settings where user_id = private.require_uid()),
    'logs', coalesce((select jsonb_agg(l.data || jsonb_build_object('day', l.day) order by l.day)
                        from public.cycle_logs l where l.user_id = private.require_uid() and l.day >= current_date - 730), '[]'::jsonb));
$$;

-- One day's page, whole: an empty one takes it away. Bleeding (not spotting) is also marked as a period day.
create function public.cycle_write(p_day date, p_data jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_was text;
begin
  if p_day is null or p_day < current_date - 730 or p_day > current_date + 1 or not private.cycle_log_ok(p_data) then
    return jsonb_build_object('status', 'invalid');
  end if;
  if not private.consume_rate_limit('cycle_write:' || v_uid, 240, interval '1 hour') then
    return jsonb_build_object('status', 'limited');
  end if;
  insert into public.cycle_settings (user_id) values (v_uid) on conflict do nothing;
  select data ->> 'flow' into v_was from public.cycle_logs where user_id = v_uid and day = p_day;
  if p_data = '{}'::jsonb then
    delete from public.cycle_logs where user_id = v_uid and day = p_day;
  else
    insert into public.cycle_logs (user_id, day, data) values (v_uid, p_day, p_data)
    on conflict (user_id, day) do update set data = excluded.data, updated_at = clock_timestamp();
  end if;
  if p_data ->> 'flow' in ('light', 'medium', 'heavy') then
    insert into public.cycle_days (user_id, day, marked_by) values (v_uid, p_day, v_uid) on conflict do nothing;
  elsif v_was in ('light', 'medium', 'heavy') then
    delete from public.cycle_days where user_id = v_uid and day = p_day;
  end if;
  return jsonb_build_object('status', 'ok');
end;
$$;

create function public.cycle_goal(p_goal text, p_since date default null)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  if p_goal is null or p_goal not in ('track', 'conceive', 'contraception', 'pregnant')
     or (p_goal = 'pregnant') <> (p_since is not null) or p_since > current_date or p_since < current_date - 320 then
    return jsonb_build_object('status', 'invalid');
  end if;
  insert into public.cycle_settings (user_id, goal, pregnant_since) values (v_uid, p_goal, p_since)
  on conflict (user_id) do update set goal = excluded.goal, pregnant_since = excluded.pregnant_since;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- Unmarking a period day in the calendar takes the bleeding out of that day's page, so the two never disagree.
create function private.cycle_unmarked()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  update public.cycle_logs set data = data - 'flow', updated_at = clock_timestamp()
   where user_id = old.user_id and day = old.day and data ->> 'flow' in ('light', 'medium', 'heavy');
  delete from public.cycle_logs where user_id = old.user_id and day = old.day and data = '{}'::jsonb;
  return null;
end;
$$;
create trigger cycle_days_unmarked after delete on public.cycle_days for each row execute function private.cycle_unmarked();

create or replace function public.cycle_forget()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  delete from public.cycle_logs where user_id = v_uid;
  delete from public.cycle_days where user_id = v_uid;
  delete from public.cycle_settings where user_id = v_uid;
  return jsonb_build_object('status', 'ok');
end;
$$;

revoke all on function private.cycle_log_ok(jsonb) from public, anon, authenticated;
revoke all on function private.cycle_unmarked() from public, anon, authenticated;
revoke all on function public.cycle_diary() from public, anon;
revoke all on function public.cycle_write(date, jsonb) from public, anon;
revoke all on function public.cycle_goal(text, date) from public, anon;
grant execute on function public.cycle_diary() to authenticated;
grant execute on function public.cycle_write(date, jsonb) to authenticated;
grant execute on function public.cycle_goal(text, date) to authenticated;
