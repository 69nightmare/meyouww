-- A message pinned at the top of a chat for everyone in it, at most three, and only for people who may see the chat.
begin;
create extension if not exists pgtap with schema extensions;
select plan(15);
create temp table t(k text primary key, v uuid default gen_random_uuid());
insert into t(k) values ('a'), ('b'), ('c'), ('sa'), ('sb'), ('da'), ('db'), ('db2'), ('ka'), ('kb'), ('m1'), ('m2'), ('m3'), ('m4'), ('x'), ('reply');
grant select on t to authenticated;
create function pg_temp.id(p text) returns uuid language sql stable as $$ select v from pg_temp.t where k = p $$;
create function pg_temp.be(p text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', pg_temp.id(p), 'session_id', pg_temp.id('s' || p), 'role', 'authenticated')::text, true);
$$;
insert into auth.users (id, email, email_confirmed_at) select v, v || '@example.invalid', now() from t where k in ('a', 'b', 'c');
update public.profiles p set username = 'u_' || left(replace(p.id::text, '-', ''), 12), is_adult = true from t where t.v = p.id and t.k in ('a', 'b', 'c');
insert into auth.sessions (id, user_id, created_at) values (pg_temp.id('sa'), pg_temp.id('a'), now()), (pg_temp.id('sb'), pg_temp.id('b'), now());
insert into public.friendships (user_a, user_b, level) values (least(pg_temp.id('a'), pg_temp.id('b')), greatest(pg_temp.id('a'), pg_temp.id('b')), 'friend');
insert into public.conversations (id, user_a, user_b) values (pg_temp.id('c'), least(pg_temp.id('a'), pg_temp.id('b')), greatest(pg_temp.id('a'), pg_temp.id('b')));
insert into public.devices (id, user_id, installation_id, created_at, last_seen_at) values
  (pg_temp.id('da'), pg_temp.id('a'), 'install-a', now() - interval '30 days', now()),
  (pg_temp.id('db'), pg_temp.id('b'), 'install-b', now() - interval '30 days', now() - interval '9 hours');
create function pg_temp.room() returns text language sql stable as $$ select 'p:' || least(pg_temp.id('a'), pg_temp.id('b')) || ':' || greatest(pg_temp.id('a'), pg_temp.id('b')) $$;
insert into web_rooms.keys (device, owner_id, pub) values (pg_temp.id('ka'), pg_temp.id('a'), repeat('A', 392)), (pg_temp.id('kb'), pg_temp.id('b'), repeat('A', 392));
create function pg_temp.say(m text, who text, ago interval, phone boolean) returns void language sql as $$
  insert into web_rooms.messages (id, room, sender, payload, native_copy, created) values (pg_temp.id(m), pg_temp.room(), pg_temp.id(who),
    jsonb_build_object('iv', repeat('A', 16), 'box', repeat('A', 24), 'keys', jsonb_build_object(pg_temp.id('ka')::text, 'x', pg_temp.id('kb')::text, 'x')), phone, now() - ago);
$$;
create function pg_temp.pins() returns text[] language sql as $$
  select coalesce(array_agg(k order by n), '{}') from (select t.k, n from jsonb_array_elements(public.message_pins(pg_temp.id('b'), false)) with ordinality e(p, n) join pg_temp.t on t.v = (p ->> 'id')::uuid) x $$;

select pg_temp.be('a') is null;
select is(public.message_pins(pg_temp.id('b'), false), '[]'::jsonb, 'nothing is pinned at first');
select pg_temp.say('m1', 'a', interval '2 hours', false) is null;
select is(jsonb_array_length(public.message_pins(pg_temp.id('b'), false, pg_temp.id('m1'), true)), 1, 'I pin one');
select is(public.message_pins(pg_temp.id('b'), false) -> 0 ->> 'by', pg_temp.id('a')::text, 'and it says who did');
select is((select cardinality(pins) from web_rooms.messages where id = pg_temp.id('m1')), 2, 'browsers of both show it');
-- One that only the phones have: the server keeps its number and nothing else.
select is(jsonb_array_length(public.message_pins(pg_temp.id('b'), false, pg_temp.id('m2'), true)), 2, 'a message the server never saw can be pinned too');
select public.message_pins(pg_temp.id('b'), false, pg_temp.id('m3'), true) is null;
select is(jsonb_array_length(public.message_pins(pg_temp.id('b'), false, pg_temp.id('m4'), true)), 3, 'three at most');
select is(pg_temp.pins(), array['m4', 'm3', 'm2'], 'the newest first, and the oldest let go');
select is((select cardinality(pins) from web_rooms.messages where id = pg_temp.id('m1')), 0, 'in browsers too');
-- The other person sees the same ones and may take one down.
select pg_temp.be('b') is null;
select is(jsonb_array_length(public.message_pins(pg_temp.id('a'), false)), 3, 'they see the same three');
select is(jsonb_array_length(public.message_pins(pg_temp.id('a'), false, pg_temp.id('m3'), false)), 2, 'and can take one down');
-- Deleted for everyone.
insert into web_rooms.removed (id, room, sender, devices) values (pg_temp.id('m4'), pg_temp.room(), pg_temp.id('a'), '[]');
select is(jsonb_array_length(public.message_pins(pg_temp.id('a'), false)), 1, 'a deleted message takes its pin along');
-- A stranger.
select pg_temp.be('c') is null;
select throws_ok(format('select public.message_pins(%L, false)', pg_temp.id('a')), 'Friends only', 'not for a stranger');
select throws_ok(format('select public.message_pins(%L, true)', gen_random_uuid()), 'No group access', 'nor for someone outside the group');
select is(has_function_privilege('anon', 'public.message_pins(uuid, boolean, uuid, boolean)', 'execute'), false, 'nor without signing in');
select is(has_table_privilege('authenticated', 'web_rooms.pins', 'select'), false, 'and the table itself is closed');

select * from finish();
rollback;
