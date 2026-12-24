-- Whity is the same on all of a person's devices: days in a row, the outfits that unlocked, what she wears.
-- Each device sends what it has and gets back the two put together, so nothing earned anywhere is lost.
create table private.whity (
  owner_id uuid primary key references auth.users on delete cascade,
  day integer not null,
  streak integer not null,
  best integer not null,
  outfit text not null default '',
  outfit_at timestamptz not null default '-infinity'
);
revoke all on private.whity from public, anon, authenticated;

create function public.sync_whity(p_day integer, p_streak integer, p_best integer, p_outfit text default null, p_chosen boolean default false)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_today integer := (now() at time zone 'UTC')::date - date '1970-01-01';
  w private.whity;
  -- Nobody has been here longer than the app has existed, and no clock is more than a day ahead.
  v_streak integer := least(greatest(coalesce(p_streak, 0), 0), 3650);
  v_best integer := least(greatest(coalesce(p_best, 0), v_streak, 0), 3650);
begin
  if p_day is null or p_day not between v_today - 4000 and v_today + 1
     or coalesce(p_outfit, '') not in ('', 'bow', 'party_hat', 'flower_crown', 'cool_shades', 'beanie') then
    raise exception 'Invalid state';
  end if;
  insert into private.whity (owner_id, day, streak, best, outfit, outfit_at)
  values (v_uid, p_day, v_streak, v_best, coalesce(p_outfit, ''), case when p_chosen then now() else '-infinity' end)
  on conflict (owner_id) do nothing;
  select * into w from private.whity where owner_id = v_uid for update;
  -- A visit on either device counts, and one missed day is forgiven, as on each device.
  if p_day = w.day then
    w.streak := greatest(w.streak, v_streak);
  elsif p_day > w.day then
    w.streak := case when p_day - w.day <= 2 then greatest(v_streak, w.streak + 1) else v_streak end;
    w.day := p_day;
  elsif w.day - p_day <= 2 then
    w.streak := greatest(w.streak, v_streak + 1);
  end if;
  w.best := greatest(w.best, v_best, w.streak);
  -- What was put on last stays on. A device that only joined in doesn't undress her.
  if p_chosen or (w.outfit = '' and w.outfit_at = '-infinity' and coalesce(p_outfit, '') <> '') then
    w.outfit := coalesce(p_outfit, '');
    w.outfit_at := case when p_chosen then now() else w.outfit_at end;
  end if;
  update private.whity set day = w.day, streak = w.streak, best = w.best, outfit = w.outfit, outfit_at = w.outfit_at where owner_id = v_uid;
  return jsonb_build_object('day', w.day, 'streak', w.streak, 'best', w.best, 'outfit', w.outfit);
end;
$$;
revoke all on function public.sync_whity(integer, integer, integer, text, boolean) from public, anon;
grant execute on function public.sync_whity(integer, integer, integer, text, boolean) to authenticated;
