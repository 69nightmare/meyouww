-- How long two people (or a group) have talked: in all, the longest call, and by month. Only for the person asking,
-- only calls they were in themselves, as in their call history.
create function public.call_times(p_peer uuid default null, p_group boolean default false, p_zone text default 'UTC')
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_uid uuid := private.require_uid();
  v_zone text := 'UTC';
  v_month date;
begin
  if coalesce(p_group, false) then
    if p_peer is null or not private.is_group_member(p_peer, v_uid) then return jsonb_build_object('status', 'not_friends'); end if;
  elsif p_peer is not null and (private.friend_level(v_uid, p_peer) is null or private.blocked_between(v_uid, p_peer)) then
    return jsonb_build_object('status', 'not_friends');
  end if;
  begin
    perform now() at time zone p_zone;
    v_zone := coalesce(p_zone, 'UTC');
  exception when others then null; -- an unknown name: months by UTC
  end;
  v_month := date_trunc('month', now() at time zone v_zone)::date;
  return (
    with h as (
      select x.video, (x.created at time zone v_zone) as at, floor(extract(epoch from x.ended - x.connected))::bigint as seconds
        from private.calls x join private.call_legs l on l.room = x.id and l.member = v_uid and l.status not in ('missed', 'declined', 'busy')
       where x.ended is not null and x.connected is not null and x.ended > x.connected
         and (p_peer is null or (coalesce(p_group, false) and x.gid = p_peer) or (not coalesce(p_group, false) and x.gid is null and p_peer in (x.host, x.target)))
    )
    select jsonb_build_object(
      'status', 'ok',
      'seconds', coalesce((select sum(seconds) from h), 0),
      'longest', coalesce((select max(seconds) from h), 0),
      'voice', (select count(*) from h where not video),
      'video', (select count(*) from h where video),
      'months', (select jsonb_agg(jsonb_build_array(to_char(m.first, 'YYYY-MM'),
                   coalesce((select sum(h.seconds) from h where h.at >= m.first and h.at < m.first + interval '1 month'), 0)) order by m.first)
                   from (select (v_month - make_interval(months => n))::date as first from generate_series(0, 5) n) m))
  );
end;
$$;
revoke all on function public.call_times(uuid, boolean, text) from public, anon;
grant execute on function public.call_times(uuid, boolean, text) to authenticated;
