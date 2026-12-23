-- Presence: friends see online / last seen / typing / chat open; strangers see nothing;
-- nobody can claim to be in someone else's chat.
begin;
create extension if not exists pgtap with schema extensions;

select plan(14);

insert into auth.users (id, email) values
  ('aaaaaaaa-0000-0000-0000-000000000001', 'riya@meyouww.test'),
  ('bbbbbbbb-0000-0000-0000-000000000002', 'sam@meyouww.test'),
  ('cccccccc-0000-0000-0000-000000000003', 'tara@meyouww.test');
insert into public.friendships (user_a, user_b) values ('aaaaaaaa-0000-0000-0000-000000000001', 'bbbbbbbb-0000-0000-0000-000000000002');
insert into public.conversations (id, user_a, user_b) values
  ('dddddddd-0000-0000-0000-00000000000d', 'aaaaaaaa-0000-0000-0000-000000000001', 'bbbbbbbb-0000-0000-0000-000000000002');

-- Riya also has a browser signed in, and Sam knows neither.
insert into auth.sessions (id, user_id) values
  ('99999999-0000-0000-0000-000000000009', 'aaaaaaaa-0000-0000-0000-000000000001'),
  ('88888888-0000-0000-0000-000000000008', 'aaaaaaaa-0000-0000-0000-000000000001');
insert into web_rooms.keys (device, owner_id, pub, session_id) values
  ('eeeeeeee-0000-0000-0000-00000000000e', 'aaaaaaaa-0000-0000-0000-000000000001', repeat('A', 392), '99999999-0000-0000-0000-000000000009');

create function pg_temp.in_browser(p uuid, s uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', p, 'role', 'authenticated', 'session_id', s)::text, true);
$$;
create function pg_temp.as_user(p uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', p, 'role', 'authenticated')::text, true);
$$;

set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.set_presence('dddddddd-0000-0000-0000-00000000000d', true) ->> 'status', 'ok', 'Riya reports she is typing in her chat with Sam');

select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is((public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'online')::boolean, true, 'Sam sees Riya online');
select is((public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'in_chat')::boolean, true, 'with their chat open');
select is((public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'typing')::boolean, true, 'and typing');
select ok(public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ? 'last_seen', 'last seen is there too');

select is(public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'typing_on', 'phone', 'typing on her phone');

-- The same account in the browser: the sign-in tells them apart.
select pg_temp.in_browser('aaaaaaaa-0000-0000-0000-000000000001', '99999999-0000-0000-0000-000000000009');
select public.set_presence('dddddddd-0000-0000-0000-00000000000d', true);
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'typing_on', 'web', 'typing on the web');
select pg_temp.in_browser('aaaaaaaa-0000-0000-0000-000000000001', '99999999-0000-0000-0000-000000000009');
select public.set_presence('dddddddd-0000-0000-0000-00000000000d', false);
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select ok(not public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ? 'typing_on', 'what she uses is not told while she does not type');
select is((public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'in_chat')::boolean, true, 'only that the chat is open');
select pg_temp.in_browser('aaaaaaaa-0000-0000-0000-000000000001', '88888888-0000-0000-0000-000000000008');
select public.set_presence('dddddddd-0000-0000-0000-00000000000d', true);
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'typing_on', 'phone', 'a sign-in that is no browser is the phone');
select pg_temp.in_browser('aaaaaaaa-0000-0000-0000-000000000001', '88888888-0000-0000-0000-000000000008');
select public.set_presence(null, true);
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is((public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'in_chat')::boolean, false, 'another chat, or none: not here');

select pg_temp.as_user('cccccccc-0000-0000-0000-000000000003');
select is(public.peer_presence('aaaaaaaa-0000-0000-0000-000000000001') ->> 'status', 'not_friends', 'a stranger learns nothing');
select public.set_presence('dddddddd-0000-0000-0000-00000000000d', true);
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.peer_presence('cccccccc-0000-0000-0000-000000000003') ->> 'status', 'not_friends', 'and is not shown to Riya either');

select throws_ok($$ select * from public.presence $$, '42501', null, 'the table is not readable directly');

select * from finish();
rollback;
