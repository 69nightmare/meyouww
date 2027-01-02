-- Time together with every friend: one yes each, nobody asks, and anyone can be left out.
begin;
create extension if not exists pgtap with schema extensions;
select plan(29);
insert into auth.users (id, email) select ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'e' || n || '@example.invalid' from generate_series(1, 4) n;
create function pg_temp.u(n int) returns uuid language sql immutable as $$ select ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid $$;
create function pg_temp.be(n int) returns void language sql as $$ select set_config('request.jwt.claims', json_build_object('sub', pg_temp.u(n), 'role', 'authenticated')::text, true) $$;
insert into public.friendships (user_a, user_b) values (pg_temp.u(1), pg_temp.u(2)), (pg_temp.u(1), pg_temp.u(3));
insert into public.devices (id, user_id, installation_id) select md5('phone' || n)::uuid, pg_temp.u(n), 'install-000' || n from generate_series(1, 4) n;
insert into public.device_keys (device_id, user_id, signal_id, registration_id, identity_key, signed_prekey_id, signed_prekey, signed_prekey_sig, kyber_last_resort_id, kyber_last_resort, kyber_last_resort_sig)
  select md5('phone' || n)::uuid, pg_temp.u(n), 1, 1, 'key-' || n || repeat('k', 40), 1, repeat('s', 44), repeat('g', 88), 1, repeat('y', 2000), repeat('z', 88) from generate_series(1, 4) n;
create function pg_temp.look(n int, other int, spot text, near text[]) returns jsonb language plpgsql as $$
begin
  perform pg_temp.be(n);
  return public.together_ping('install-000' || n, floor(extract(epoch from now()) / 900)::int, extract(epoch from now())::bigint,
    jsonb_build_array(jsonb_build_object('id', pg_temp.u(other), 'tag', rpad(spot, 22, 'x'), 'near', to_jsonb(near))));
end $$;
create function pg_temp.sees(n int) returns text language sql as $$
  select pg_temp.be(n); select coalesce(string_agg(right(f ->> 'id', 1), ',' order by f ->> 'id'), '') from jsonb_array_elements(public.together_friends('install-000' || n) -> 'friends') f;
$$;

select pg_temp.be(1) is null;
select is(public.together_everyone(true, null) ->> 'status', 'needs_phone', 'a browser can''t say yes');
select is(public.together_everyone(true, 'install-0002') ->> 'status', 'needs_phone', 'nor with someone else''s phone');
select is((select count(*)::int from private.together), 0, 'and nothing is on');
select is(public.together_everyone(true, 'install-0001') ->> 'status', 'ok', 'one yes');
select is((select count(*)::int from private.together where a_on is not null and b_on is null), 2, 'covers every friend, on this side alone');
select is((select count(*)::int from public.activity), 0, 'nobody is asked');
select is(public.together_friends('install-0001'), '{"on":true,"friends":[]}'::jsonb, 'the phone keeps waiting for friends who say yes');
select is((public.together_state(pg_temp.u(2), 'install-0001') ->> 'theirs')::boolean, false, 'a friend who hasn''t doesn''t count');
select is((public.together_state(pg_temp.u(2), 'install-0001') ->> 'everyone')::boolean, true, 'and the switch shows');
select is(pg_temp.look(1, 2, 'aaaaaaaaaa', array['aaaaaaaa']) ->> 'together', '0', 'nor is anything kept of a look');
select pg_temp.be(2) is null; select public.together_everyone(true, 'install-0002') is null;
select is(pg_temp.sees(1), '2', 'the second yes is enough');
select is(pg_temp.sees(2), '1', 'for both');
select is(pg_temp.look(1, 2, 'aaaaaaaaaa', array['aaaaaaaa', 'bbbbbbbb']) ->> 'together', '0', 'the first look');
select is(pg_temp.look(2, 1, 'bbbbbbbbbb', array['aaaaaaaa']) ->> 'together', '1', 'the start of a tag is enough');
select is(pg_temp.look(2, 1, 'bbbbbbbbbb', array['aaaaaaa', 'cccccccc', '']) ->> 'together', '0', 'too short a start, or another, is not');
-- A new friend
insert into public.friendships (user_a, user_b) values (pg_temp.u(2), pg_temp.u(4)), (pg_temp.u(3), pg_temp.u(4));
select is((select count(*)::int from private.together where user_b = pg_temp.u(4)), 1, 'a new friend of someone who said yes is covered');
select pg_temp.be(4) is null; select public.together_everyone(true, 'install-0004') is null;
select is(pg_temp.sees(4), '2', 'and counts with the first yes of their own');
-- Leaving one out
select pg_temp.be(1) is null; select public.together_set(pg_temp.u(2), false) is null;
select is(pg_temp.sees(1), '', 'one friend left out');
select is(pg_temp.sees(2), '4', 'the others go on');
select is((select count(*)::int from public.activity), 0, 'and nobody is told');
select pg_temp.be(1) is null; select public.together_everyone(true, 'install-0001') is null;
select is(pg_temp.sees(1), '', 'saying yes again doesn''t bring them back');
select pg_temp.be(1) is null; select public.together_set(pg_temp.u(2), true, 'install-0001') is null;
select is(pg_temp.sees(1), '2', 'switching them on does');
-- The list
insert into private.together_times (user_a, user_b, started_at, ended_at) values (pg_temp.u(1), pg_temp.u(2), now() - interval '5 hours', now() - interval '2 hours'), (pg_temp.u(1), pg_temp.u(2), now() - interval '30 hours', now() - interval '29 hours');
select pg_temp.be(1) is null;
select is((public.together_all('install-0001') -> 'friends' -> 0 ->> 'seconds')::int, 14400, 'all the hours with a friend');
select is(public.together_all('install-0001') -> 'friends' -> 0 ->> 'id', pg_temp.u(2)::text, 'the most first');
select is(jsonb_array_length(public.together_all('install-0001') -> 'friends'), 2, 'only one''s own friends');
-- Stopping
select is(public.together_everyone(false) ->> 'status', 'ok', 'stopping needs no phone');
select is(public.together_friends('install-0001'), '{"on":false,"friends":[]}'::jsonb, 'and stops with everyone');
select is((select count(*)::int from private.together_times), 3, 'what was stays');
set local role anon;
select throws_ok('select public.together_all()', '42501', null, 'not without signing in');
select * from finish();
rollback;
