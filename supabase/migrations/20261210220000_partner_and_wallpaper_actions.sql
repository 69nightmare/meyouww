-- Called while holding both profile locks in UUID order. A woman's female partners
-- do not occupy her one other partner slot. Undeclared profiles retain the single-partner rule.
create or replace function private.partner_invite_status(p_asker uuid, p_target uuid, p_label text)
returns text language plpgsql stable set search_path = '' as $$
declare
  a text := (select gender from public.profiles where id = p_asker);
  b text := (select gender from public.profiles where id = p_target);
begin
  if lower(trim(p_label)) = 'girlfriend' and b is distinct from 'female' then return 'girlfriend_requires_female'; end if;
  if a = 'female' and b = 'female' then return 'ok'; end if;
  if exists (select 1 from public.friendships f
    join public.profiles p on p.id = case when f.user_a = p_asker then f.user_b else f.user_a end
    where p_asker in (f.user_a,f.user_b) and f.level = 'partner' and p.id <> p_target
      and (a is distinct from 'female' or p.gender is distinct from 'female')) then return 'already_partnered'; end if;
  if exists (select 1 from public.friendships f
    join public.profiles p on p.id = case when f.user_a = p_target then f.user_b else f.user_a end
    where p_target in (f.user_a,f.user_b) and f.level = 'partner' and p.id <> p_asker
      and (b is distinct from 'female' or p.gender is distinct from 'female')) then return 'unavailable'; end if;
  return 'ok';
end;
$$;
revoke all on function private.partner_invite_status(uuid,uuid,text) from public, anon, authenticated;

create or replace function public.send_relationship_invite(p_user uuid, p_level text, p_label text)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_current text := private.friend_level(v_uid, p_user);
  v_label text := nullif(trim(coalesce(p_label, '')), '');
  v_open public.relationship_requests;
  v_id uuid;
  v_status text;
begin
  if v_current is null or private.blocked_between(v_uid, p_user) then
    return jsonb_build_object('status', 'not_friends');
  end if;
  if p_level not in ('best_friend', 'partner') or private.level_rank(p_level) <= private.level_rank(v_current) then
    return jsonb_build_object('status', 'invalid');
  end if;
  if p_level = 'partner' then
    v_label := coalesce(v_label, 'Partner');
    if char_length(v_label) > 24 then
      return jsonb_build_object('status', 'invalid');
    end if;
  else
    v_label := null;
  end if;
  if p_level = 'partner' then
    perform 1 from public.profiles where id in (v_uid, p_user) order by id for update;
    v_status := private.partner_invite_status(v_uid, p_user, v_label);
    if v_status <> 'ok' then return jsonb_build_object('status', v_status); end if;
    if exists (select 1 from public.relationship_requests r
        join public.profiles asker on asker.id = v_uid
        join public.profiles other on other.id = r.to_user
        join public.profiles target on target.id = p_user
        where r.from_user = v_uid and r.to_user <> p_user and r.level = 'partner'
          and r.status = 'pending' and r.expires_at > now()
          and (asker.gender is distinct from 'female' or
               (other.gender is distinct from 'female' and target.gender is distinct from 'female'))) then
      return jsonb_build_object('status', 'already_asked');
    end if;
  end if;
  if not private.consume_rate_limit('relationship_invite:' || v_uid::text, 10, interval '1 hour') then
    return jsonb_build_object('status', 'rate_limited');
  end if;

  select * into v_open from public.relationship_requests
   where status = 'pending' and expires_at > now()
     and least(from_user, to_user) = least(v_uid, p_user) and greatest(from_user, to_user) = greatest(v_uid, p_user)
   for update;
  if found then
    if v_open.to_user = v_uid and v_open.level = p_level then
      -- They asked for the same thing: that's a yes from both.
      return public.respond_relationship_invite(v_open.id, true);
    end if;
    if v_open.from_user = v_uid then
      return jsonb_build_object('status', 'pending', 'request_id', v_open.id);
    end if;
    return jsonb_build_object('status', 'answer_theirs_first', 'request_id', v_open.id);
  end if;
  -- Close anything expired so the unique index allows a new invite.
  update public.relationship_requests set status = 'cancelled', responded_at = now()
   where status = 'pending'
     and least(from_user, to_user) = least(v_uid, p_user) and greatest(from_user, to_user) = greatest(v_uid, p_user);

  insert into public.relationship_requests (from_user, to_user, level, label)
  values (v_uid, p_user, p_level, v_label) returning id into v_id;
  perform private.add_activity(p_user, v_uid, 'relationship_invite', v_id,
    jsonb_build_object('level', p_level, 'label', v_label));
  return jsonb_build_object('status', 'pending', 'request_id', v_id);
end;
$$;

create or replace function public.respond_relationship_invite(p_request_id uuid, p_accept boolean)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_req public.relationship_requests;
  v_status text;
  v_boyfriend uuid;
begin
  select * into v_req from public.relationship_requests where id = p_request_id and to_user = v_uid;
  if found and v_req.level = 'partner' then
    perform 1 from public.profiles where id in (v_uid, v_req.from_user) order by id for update;
  end if;
  select * into v_req from public.relationship_requests where id = p_request_id and to_user = v_uid for update;
  if not found or v_req.status <> 'pending' then
    return jsonb_build_object('status', 'gone');
  end if;
  if v_req.expires_at <= now() or private.friend_level(v_uid, v_req.from_user) is null then
    perform private.resolve_activity(v_req.id, 'expired');
    return jsonb_build_object('status', 'gone');
  end if;
  if coalesce(p_accept, false) then
    if v_req.level = 'partner' then
      v_status := private.partner_invite_status(v_req.from_user, v_uid, v_req.label);
      if v_status <> 'ok' then return jsonb_build_object('status', v_status); end if;
    end if;
    update public.relationship_requests set status = 'accepted', responded_at = now() where id = v_req.id;
    update public.friendships
       set level = v_req.level,
           partner_label = case when v_req.level = 'partner' then v_req.label else null end,
           level_since = now()
     where user_a = least(v_uid, v_req.from_user) and user_b = greatest(v_uid, v_req.from_user);
    perform private.resolve_activity(v_req.id, 'accepted');
    perform private.add_activity(v_req.from_user, v_uid, 'relationship_accepted', v_req.id,
      jsonb_build_object('level', v_req.level, 'label', v_req.label));
    if v_req.level = 'partner' and
       (select count(*) = 2 from public.profiles where id in (v_uid,v_req.from_user) and gender = 'female') then
      for v_boyfriend in select p.id from public.friendships f
        join public.profiles p on p.id = case when f.user_a = v_req.from_user then f.user_b else f.user_a end
        where v_req.from_user in (f.user_a, f.user_b) and f.level = 'partner' and p.gender = 'male'
          and not private.blocked_between(v_req.from_user, p.id)
      loop
        perform private.add_activity(v_boyfriend, v_req.from_user, 'girlfriend_added', null);
      end loop;
    end if;
    return jsonb_build_object('status', 'accepted');
  end if;
  update public.relationship_requests set status = 'declined', responded_at = now() where id = v_req.id;
  perform private.resolve_activity(v_req.id, 'declined');
  return jsonb_build_object('status', 'declined');
end;
$$;

create or replace function public.set_relationship_level(p_user uuid, p_level text, p_label text default null)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_current text := private.friend_level(v_uid, p_user);
  v_label text := nullif(trim(coalesce(p_label, '')), '');
begin
  if v_current is null then
    return jsonb_build_object('status', 'not_friends');
  end if;
  if p_level = 'partner' and v_current = 'partner' then
    perform 1 from public.profiles where id in (v_uid, p_user) order by id for update;
    if lower(v_label) = 'girlfriend' and not exists (select 1 from public.profiles where id = p_user and gender = 'female') then
      return jsonb_build_object('status', 'girlfriend_requires_female');
    end if;
    -- Renaming the label is the only same-level change.
    if v_label is null or char_length(v_label) > 24 then
      return jsonb_build_object('status', 'invalid');
    end if;
    update public.friendships set partner_label = v_label
     where user_a = least(v_uid, p_user) and user_b = greatest(v_uid, p_user);
    return jsonb_build_object('status', 'ok');
  end if;
  if p_level not in ('friend', 'best_friend') or private.level_rank(p_level) >= private.level_rank(v_current) then
    return jsonb_build_object('status', 'invalid');
  end if;
  update public.friendships set level = p_level, partner_label = null, level_since = now()
   where user_a = least(v_uid, p_user) and user_b = greatest(v_uid, p_user);
  perform private.revoke_above_level(v_uid, p_user, p_level);
  update public.relationship_requests set status = 'cancelled', responded_at = now()
   where status = 'pending'
     and least(from_user, to_user) = least(v_uid, p_user) and greatest(from_user, to_user) = greatest(v_uid, p_user);
  return jsonb_build_object('status', 'ok');
end;
$$;

-- A profile change and a partner acceptance must agree about the single-partner limit.
create or replace function public.set_gender(p_gender text)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  u uuid := private.require_uid();
begin
  if p_gender is not null and p_gender not in ('female', 'male', 'other') then
    return jsonb_build_object('status', 'invalid');
  end if;
  perform 1 from public.profiles where id = u for update;
  if p_gender = 'male' and (select count(*) from public.friendships
      where u in (user_a, user_b) and level = 'partner') > 1 then
    return jsonb_build_object('status', 'multiple_partners');
  end if;
  update public.profiles set gender = p_gender where id = u;
  return jsonb_build_object('status', 'ok');
end;
$$;

-- Chat/history presentation is independent of wallpaper delivery, device settings and Undo.
create table private.wallpaper_feedback (
  command_id uuid primary key references public.wallpaper_commands(id) on delete cascade,
  sender_emoji text,
  recipient_emoji text,
  hide_sender boolean not null default false,
  hide_recipient boolean not null default false
);
alter table private.wallpaper_feedback enable row level security;
revoke all on private.wallpaper_feedback from public, anon, authenticated;

create function public.wallpaper_feedback()
returns jsonb language sql stable security definer set search_path = '' as $$
  select coalesce(jsonb_object_agg(c.id, jsonb_build_object(
    'hidden', case when c.sender_id = auth.uid() then f.hide_sender else f.hide_recipient end,
    'mine', case when c.sender_id = auth.uid() then f.sender_emoji else f.recipient_emoji end,
    'theirs', case when c.sender_id = auth.uid() then f.recipient_emoji else f.sender_emoji end)), '{}')
  from private.wallpaper_feedback f join public.wallpaper_commands c on c.id = f.command_id
  where auth.uid() in (c.sender_id,c.recipient_id);
$$;

create function public.update_wallpaper_feedback(p_id uuid, p_action text, p_emoji text default null)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  u uuid := private.require_uid();
  c public.wallpaper_commands;
  sender boolean;
begin
  select * into c from public.wallpaper_commands
    where id = p_id and u in (sender_id, recipient_id) for update;
  if not found then return jsonb_build_object('status','unavailable'); end if;
  sender := c.sender_id = u;
  if p_action = 'everyone' and not sender then return jsonb_build_object('status','unavailable'); end if;
  if p_action is null or p_action not in ('react','me','everyone') or
     (p_action = 'react' and p_emoji is not null and p_emoji not in ('❤️','😂','😮','😢','👍','🙏')) then
    return jsonb_build_object('status','invalid');
  end if;
  insert into private.wallpaper_feedback(command_id) values(p_id) on conflict do nothing;
  if p_action = 'react' then
    if private.blocked_between(c.sender_id,c.recipient_id) then return jsonb_build_object('status','unavailable'); end if;
    update private.wallpaper_feedback set sender_emoji = case when sender then p_emoji else sender_emoji end,
      recipient_emoji = case when sender then recipient_emoji else p_emoji end
      where command_id = p_id and not(case when sender then hide_sender else hide_recipient end);
    if not found then return jsonb_build_object('status','unavailable'); end if;
  else
    update private.wallpaper_feedback set hide_sender = hide_sender or sender or p_action = 'everyone',
      hide_recipient = hide_recipient or not sender or p_action = 'everyone' where command_id = p_id;
  end if;
  return jsonb_build_object('status','ok');
end;
$$;
revoke all on function public.wallpaper_feedback(), public.update_wallpaper_feedback(uuid,text,text) from public,anon;
grant execute on function public.wallpaper_feedback(), public.update_wallpaper_feedback(uuid,text,text) to authenticated;
