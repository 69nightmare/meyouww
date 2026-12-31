-- What the new cycle pages keep besides the diary: her pill, ring or patch, her answers in the self-checks, what she has
-- read and saved, and how far she is in a course. Hers alone, like the diary: cycle_get and cycle_shared_with_me don't read it.
alter table public.cycle_settings add column extras jsonb not null default '{}'::jsonb;

-- Only known fields with values that look like ours: nothing else can be left here.
create function private.cycle_extra_ok(p_key text, p jsonb)
returns boolean
language plpgsql
immutable
set search_path = ''
as $$
begin
  if p is null or octet_length(p::text) > 8000 then return false; end if;
  if jsonb_typeof(p) <> (case when p_key in ('saved', 'hidden') then 'array' else 'object' end) then return false; end if;
  if p_key = 'method' then
    return (select count(*) from jsonb_object_keys(p)) = 3
       and coalesce(p ->> 'type', '') in ('pill21', 'pill24', 'pill28', 'pill91', 'mini_pill', 'ring', 'patch', 'injection')
       and coalesce(p ->> 'start', '') ~ '^20\d\d-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$' and coalesce(p ->> 'at', '') ~ '^([01]\d|2[0-3]):[0-5]\d$';
  elsif p_key = 'checks' then
    return (select count(*) from jsonb_object_keys(p)) <= 40
       and not exists (select 1 from jsonb_each(p) e where e.key !~ '^[a-z_]{2,24}$' or e.value not in ('"yes"'::jsonb, '"no"'::jsonb, '"unsure"'::jsonb));
  elsif p_key = 'read' then
    return (select count(*) from jsonb_object_keys(p)) <= 150
       and not exists (select 1 from jsonb_each(p) e where e.key !~ '^[a-z_]{2,24}$' or jsonb_typeof(e.value) <> 'string' or e.value #>> '{}' !~ '^20\d\d-\d\d-\d\d$');
  elsif p_key in ('saved', 'hidden') then
    return jsonb_array_length(p) <= 150
       and not exists (select 1 from jsonb_array_elements(p) e where jsonb_typeof(e) <> 'string' or e #>> '{}' !~ '^[a-z_]{2,24}$');
  elsif p_key = 'journeys' then
    return (select count(*) from jsonb_object_keys(p)) <= 20
       and not exists (
         select 1 from jsonb_each(p) e
          where e.key !~ '^[a-z_]{2,24}$' or jsonb_typeof(e.value) <> 'array' or jsonb_array_length(e.value) > 14
             or exists (select 1 from jsonb_array_elements(case when jsonb_typeof(e.value) = 'array' then e.value else '[]'::jsonb end) d
                         where jsonb_typeof(d) <> 'string' or d #>> '{}' !~ '^20\d\d-\d\d-\d\dT\d\d:\d\d$'));
  end if;
  return false;
end;
$$;

-- Keeps one of them, whole; null takes it away.
create function public.cycle_keep(p_key text, p_value jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_gone boolean := p_value is null or p_value = 'null'::jsonb;
begin
  if p_key is null or p_key not in ('method', 'checks', 'read', 'saved', 'hidden', 'journeys') or not (v_gone or private.cycle_extra_ok(p_key, p_value)) then
    return jsonb_build_object('status', 'invalid');
  end if;
  if not private.consume_rate_limit('cycle_keep:' || v_uid, 400, interval '1 hour') then
    return jsonb_build_object('status', 'limited');
  end if;
  insert into public.cycle_settings (user_id) values (v_uid) on conflict do nothing;
  update public.cycle_settings set extras = case when v_gone then extras - p_key else extras || jsonb_build_object(p_key, p_value) end where user_id = v_uid;
  return jsonb_build_object('status', 'ok');
end;
$$;

create or replace function public.cycle_diary()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'goal', coalesce((select goal from public.cycle_settings where user_id = private.require_uid()), 'track'),
    'since', (select pregnant_since from public.cycle_settings where user_id = private.require_uid()),
    'extras', coalesce((select extras from public.cycle_settings where user_id = private.require_uid()), '{}'::jsonb),
    'logs', coalesce((select jsonb_agg(l.data || jsonb_build_object('day', l.day) order by l.day)
                        from public.cycle_logs l where l.user_id = private.require_uid() and l.day >= current_date - 730), '[]'::jsonb));
$$;

revoke all on function private.cycle_extra_ok(text, jsonb) from public, anon, authenticated;
revoke all on function public.cycle_keep(text, jsonb) from public, anon;
grant execute on function public.cycle_keep(text, jsonb) to authenticated;
