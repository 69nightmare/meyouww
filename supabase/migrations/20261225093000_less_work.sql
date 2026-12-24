-- Two calls that did more work than they had to, and the links between tables that had no index.

-- 1. A phone sends its profile often, and its time zone is nearly always the one we already have. Checking a name
-- against the server's whole list of zones reads a few hundred files (about 0.3 s), so only a changed one is checked.
do $do$
declare
  src text := pg_get_functiondef('public.upsert_device_profile(text,jsonb)'::regprocedure);
  was constant text := 'if v_tz is not null and not exists (select 1 from pg_catalog.pg_timezone_names where name = v_tz) then';
begin
  if position(was in src) = 0 then raise exception 'upsert_device_profile is not what this expects'; end if;
  execute replace(src, was,
    'if v_tz is not null
     and v_tz is distinct from (select timezone from public.devices where id = v_device)
     and not exists (select 1 from pg_catalog.pg_timezone_names where name = v_tz) then');
end $do$;

-- 2. The activity list looked its people up again for every row. Now the rows are picked first, then each person once.
create or replace function public.list_activity(p_limit integer default 50, p_before timestamptz default null)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
begin
  return coalesce((
    with rows as materialized (
      select a.*
        from public.activity a
       where a.recipient_id = v_uid
         and (p_before is null or a.created_at < p_before)
         and (a.actor_id is null or not exists (
               select 1 from public.user_blocks b where b.blocker_id = v_uid and b.blocked_id = a.actor_id))
       order by a.created_at desc
       limit least(greatest(coalesce(p_limit, 50), 1), 100)
    ), people as materialized (
      select s.actor_id, private.public_card(s.actor_id) as card
        from (select distinct actor_id from rows where actor_id is not null) s
    )
    select jsonb_agg(jsonb_build_object(
             'id', a.id,
             'kind', a.kind,
             'created_at', a.created_at,
             'read', a.read_at is not null,
             'resolution', a.resolution,
             'subject_id', a.subject_id,
             'data', a.data,
             'actor', p.card,
             'actionable', a.resolved_at is null and private.activity_actionable(a.kind, a.subject_id, v_uid)
           ) order by a.created_at desc)
      from rows a left join people p on p.actor_id = a.actor_id
  ), '[]'::jsonb);
end;
$$;

-- 3. Deleting an account, a chat or a phone has to find what belongs to it. (Not on presence: it changes every few
-- seconds, and an index there would cost more than it saves.)
create index if not exists calls_host_idx on private.calls (host);
create index if not exists calls_target_idx on private.calls (target);
create index if not exists ended_sessions_user_idx on private.ended_sessions (user_id);
create index if not exists chat_groups_created_by_idx on public.chat_groups (created_by);
create index if not exists conversations_user_b_idx on public.conversations (user_b);
create index if not exists cycle_days_marked_by_idx on public.cycle_days (marked_by);
create index if not exists delivery_tests_device_idx on public.delivery_tests (device_id);
create index if not exists encrypted_messages_conversation_idx on public.encrypted_messages (conversation_id);
create index if not exists encrypted_messages_group_idx on public.encrypted_messages (group_id) where group_id is not null;
create index if not exists encrypted_messages_recipient_idx on public.encrypted_messages (recipient_id);
create index if not exists encrypted_messages_sender_idx on public.encrypted_messages (sender_id);
create index if not exists encrypted_messages_sender_device_idx on public.encrypted_messages (sender_device_id);
create index if not exists group_members_added_by_idx on public.group_members (added_by);
create index if not exists relationship_requests_from_idx on public.relationship_requests (from_user);
create index if not exists relationship_requests_to_idx on public.relationship_requests (to_user);
create index if not exists username_holds_owner_idx on public.username_holds (previous_owner);
create index if not exists web_approvals_owner_idx on web_rooms.approvals (owner_id);
create index if not exists web_approvals_session_idx on web_rooms.approvals (session_id);
create index if not exists web_messages_sender_idx on web_rooms.messages (sender);
