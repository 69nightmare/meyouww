-- Time on calls: one's own calls with that person, in all and by month.
begin;
create extension if not exists pgtap with schema extensions;
select plan(9);
insert into auth.users (id, email) select ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'c' || n || '@example.invalid' from generate_series(1, 3) n;
create function pg_temp.u(n int) returns uuid language sql immutable as $$ select ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid $$;
create function pg_temp.be(n int) returns void language sql as $$ select set_config('request.jwt.claims', json_build_object('sub', pg_temp.u(n), 'role', 'authenticated')::text, true) $$;
insert into public.friendships (user_a, user_b) values (pg_temp.u(1), pg_temp.u(2)), (pg_temp.u(1), pg_temp.u(3));
create function pg_temp.call(k text, a int, b int, vid boolean, began timestamptz, secs int, leg text default 'ended') returns void language plpgsql as $$
begin
  insert into private.calls (id, host, target, video, created, answered, connected, ended, reason)
  values (md5(k)::uuid, pg_temp.u(a), pg_temp.u(b), vid, began, began, case when secs > 0 then began end, began + make_interval(secs => secs), 'ended');
  insert into private.call_legs (room, member, status) values (md5(k)::uuid, pg_temp.u(a), 'ended'), (md5(k)::uuid, pg_temp.u(b), leg);
end $$;
select pg_temp.call('1', 1, 2, true, date_trunc('month', now()) + interval '1 hour', 600) is null;
select pg_temp.call('2', 2, 1, false, date_trunc('month', now()) - interval '20 days', 1800) is null;
select pg_temp.call('3', 1, 2, true, date_trunc('month', now()) - interval '400 days', 60) is null;
select pg_temp.call('4', 1, 2, true, now(), 0, 'missed') is null;
select pg_temp.call('5', 1, 3, true, now(), 99) is null;

select pg_temp.be(1) is null;
select is((public.call_times(pg_temp.u(2)) ->> 'seconds')::int, 2460, 'every second with them, and not with others');
select is((public.call_times(pg_temp.u(2)) ->> 'longest')::int, 1800, 'the longest');
select is(array[(public.call_times(pg_temp.u(2)) ->> 'voice')::int, (public.call_times(pg_temp.u(2)) ->> 'video')::int], array[1, 2], 'a missed one is no call');
select is(jsonb_array_length(public.call_times(pg_temp.u(2)) -> 'months'), 6, 'six months');
select is((public.call_times(pg_temp.u(2)) -> 'months' -> 5 ->> 1)::int, 600, 'this month last');
select is((public.call_times(pg_temp.u(2)) -> 'months' -> 4 ->> 1)::int, 1800, 'the one before');
select is((public.call_times(pg_temp.u(2), false, 'No/Where') ->> 'seconds')::int, 2460, 'an unknown time zone does no harm');
select pg_temp.be(3) is null;
select is(public.call_times(pg_temp.u(2)) ->> 'status', 'not_friends', 'not about a stranger');
set local role anon;
select throws_ok('select public.call_times()', '42501', null, 'not without signing in');
select * from finish();
rollback;
