-- Time together: both must want it, it says when and never where, and it goes when either says so.
begin;
create extension if not exists pgtap with schema extensions;
select plan(37);
insert into auth.users (id, email) select ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 't' || n || '@example.invalid' from generate_series(1, 3) n;
create function pg_temp.u(n int) returns uuid language sql immutable as $$ select ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid $$;
create function pg_temp.be(n int) returns void language sql as $$ select set_config('request.jwt.claims', json_build_object('sub', pg_temp.u(n), 'role', 'authenticated')::text, true) $$;
insert into public.friendships (user_a, user_b) values (pg_temp.u(1), pg_temp.u(2));
insert into public.devices (id, user_id, installation_id) select md5('phone' || n)::uuid, pg_temp.u(n), 'install-000' || n from generate_series(1, 3) n;
insert into public.devices (id, user_id, installation_id) values (md5('home')::uuid, pg_temp.u(1), 'install-home');
insert into public.device_keys (device_id, user_id, signal_id, registration_id, identity_key, signed_prekey_id, signed_prekey, signed_prekey_sig, kyber_last_resort_id, kyber_last_resort, kyber_last_resort_sig)
  select md5('phone' || n)::uuid, pg_temp.u(n), 1, 1, 'key-' || n || repeat('k', 40), 1, repeat('s', 44), repeat('g', 88), 1, repeat('y', 2000), repeat('z', 88) from generate_series(1, 2) n;
create function pg_temp.tag(p text) returns text language sql immutable as $$ select rpad(p, 22, 'x') $$;
create function pg_temp.look(n int, other int, spot text, near text[], still interval default '0', installation text default null) returns jsonb language plpgsql as $$
begin
  perform pg_temp.be(n);
  return public.together_ping(coalesce(installation, 'install-000' || n), floor(extract(epoch from now()) / 900)::int, extract(epoch from now() - still)::bigint,
    jsonb_build_array(jsonb_build_object('id', pg_temp.u(other), 'tag', pg_temp.tag(spot), 'near', (select jsonb_agg(pg_temp.tag(x)) from unnest(near) x))));
end $$;
-- The clock can't move inside a test: what is kept moves back instead.
create function pg_temp.later(p interval) returns void language sql as $$
  update private.together_times set started_at = started_at - p, ended_at = ended_at - p;
  update private.together_pings set at = at - p, still_since = still_since - p;
$$;
create function pg_temp.sum() returns interval language sql as $$ select coalesce(sum(ended_at - started_at), '0') from private.together_times $$;

select pg_temp.be(1) is null;
select is(public.together_set(pg_temp.u(3), true, 'install-0001') ->> 'status', 'not_friends', 'only with a friend');
select is(public.together_set(pg_temp.u(2), true, null) ->> 'status', 'needs_phone', 'a browser can''t switch it on');
select is(public.together_set(pg_temp.u(2), true, 'install-0002') ->> 'status', 'needs_phone', 'nor can it name someone else''s phone');
select is(public.together_set(pg_temp.u(2), true, 'install-0001') ->> 'status', 'ok', 'one switches it on');
select is((select kind from public.activity where recipient_id = pg_temp.u(2)), 'together_invite', 'the other is asked');
select is(public.together_state(pg_temp.u(2), 'install-0001') - 'times' - 'since', '{"status":"ok","mine":true,"theirs":false,"this_phone":true,"my_phone_ok":false,"their_phone_ok":false,"now":false}'::jsonb, 'and nothing runs yet');
select is(public.together_friends('install-0001'), '{"on":true,"friends":[]}'::jsonb, 'the phone has nobody to look out for');
select is(pg_temp.look(1, 2, 'a', array['a']) ->> 'together', '0', 'a look before the other agreed counts for nothing');
select is((select count(*)::int from private.together_pings), 0, 'and isn''t kept');
select pg_temp.be(1) is null; select public.together_set(pg_temp.u(2), false) is null; select public.together_set(pg_temp.u(2), true, 'install-0001') is null;
select is((select count(*)::int from public.activity where recipient_id = pg_temp.u(2)), 1, 'switching back and forth asks once');
select pg_temp.be(2) is null;
select is(public.together_set(pg_temp.u(1), true, 'install-0002') ->> 'status', 'ok', 'the other agrees');
select is((select kind from public.activity where recipient_id = pg_temp.u(1)), 'together_on', 'and the first one hears of it');
select is(public.together_friends('install-0002') -> 'friends' -> 0 ->> 'key', 'key-1' || repeat('k', 40), 'each phone gets the other''s public key');

select is(pg_temp.look(1, 2, 'a', array['a', 'b']) ->> 'together', '0', 'the first look finds nobody');
select is(pg_temp.look(2, 1, 'b', array['a', 'b']) ->> 'together', '1', 'close to each other');
select is(public.together_state(pg_temp.u(1)) -> 'times', '[]'::jsonb, 'one moment is not yet time');
select pg_temp.later('15 minutes') is null;
select is(pg_temp.look(1, 2, 'a', array['a', 'b']) ->> 'together', '1', 'still together');
select is(pg_temp.sum(), '15 minutes'::interval, 'a quarter of an hour');
select is((public.together_state(pg_temp.u(2)) ->> 'now')::boolean, true, 'right now');
select pg_temp.later('15 minutes') is null;
select is(pg_temp.look(2, 1, 'z', array['z']) ->> 'together', '0', 'one poor fix');
select pg_temp.later('10 minutes') is null;
select is(pg_temp.look(2, 1, 'b', array['a', 'b']) ->> 'together', '1', 'doesn''t end it');
select is(pg_temp.sum(), '40 minutes'::interval, 'and the time runs on');
select pg_temp.later('8 hours') is null;
select is(pg_temp.look(1, 2, 'a', array['a', 'b'], '9 hours') ->> 'together', '0', 'after a night, one phone wakes');
select is(pg_temp.look(2, 1, 'b', array['a', 'b'], '9 hours') ->> 'together', '1', 'and the other');
select is(pg_temp.sum(), '8 hours 40 minutes'::interval, 'neither moved: the night counts');
select pg_temp.later('3 hours') is null;
select pg_temp.look(1, 2, 'a', array['a', 'b'], '1 hour') is null; select pg_temp.look(2, 1, 'b', array['a', 'b'], '20 hours') is null;
select is((select count(*)::int from private.together_times), 2, 'one was away meanwhile: a new time begins');
select is(pg_temp.sum(), '8 hours 40 minutes'::interval, 'and the hours apart don''t count');
select pg_temp.later('10 minutes') is null;
select pg_temp.look(1, 2, 'q', array['q']) is null; select pg_temp.look(1, 2, 'r', array['r']) is null;
select pg_temp.look(1, 2, 'a', array['a', 'b']) is null;
select is((select count(*)::int from private.together_times), 3, 'two looks apart end it');
select is(pg_temp.look(1, 2, 'a', array['a', 'b'], '0', 'install-home') ->> 'status', 'other_phone', 'a second phone left at home doesn''t count');
select throws_ok($$select public.together_ping('install-0001', 5, 0, '[]')$$, 'P0001', 'Invalid look', 'a look from another time is refused');

select is((select array_agg(column_name::text order by column_name) from information_schema.columns where table_schema = 'private' and table_name in ('together_times')),
  array['ended_at', 'id', 'started_at', 'user_a', 'user_b'], 'what is kept has no place in it');
select pg_temp.be(2) is null;
select is(public.together_set(pg_temp.u(1), false) ->> 'status', 'ok', 'either can switch it off, without the phone');
select is((select count(*)::int from private.together_pings), 0, 'and the last looks are gone');
select is(jsonb_array_length(public.together_state(pg_temp.u(1)) -> 'times'), 1, 'what was stays');
select public.together_forget(pg_temp.u(1)) is null;
select is((select count(*)::int from private.together_times), 0, 'until one clears it');
insert into private.together_times (user_a, user_b) values (pg_temp.u(1), pg_temp.u(2));
delete from public.friendships;
select is((select count(*)::int from private.together_times) + (select count(*)::int from private.together), 0, 'ending the friendship leaves nothing');
set local role authenticated;
select throws_ok('select * from private.together_times', '42501', null, 'nobody reads the tables themselves');
select * from finish();
rollback;
