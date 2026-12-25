-- Lights for messages a phone sent and for old ones, and "read" carried between a person's own devices.
begin;
create extension if not exists pgtap with schema extensions;
select plan(18);
create temp table t(k text primary key, v uuid default gen_random_uuid());
insert into t(k) values ('a'), ('b'), ('c'), ('sa'), ('sb'), ('da'), ('db'), ('db2'), ('ka'), ('kb'), ('m1'), ('m2'), ('m3'), ('reply');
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
insert into public.device_keys (device_id, user_id, signal_id, registration_id, identity_key, signed_prekey_id, signed_prekey, signed_prekey_sig, kyber_last_resort_id, kyber_last_resort, kyber_last_resort_sig)
  select v, pg_temp.id(right(k, 1)), 1, 1, repeat('A', 44), 1, repeat('A', 44), repeat('A', 88), 1, repeat('A', 2092), repeat('A', 88) from t where k in ('da', 'db');
create function pg_temp.room() returns text language sql stable as $$ select 'p:' || least(pg_temp.id('a'), pg_temp.id('b')) || ':' || greatest(pg_temp.id('a'), pg_temp.id('b')) $$;
insert into web_rooms.keys (device, owner_id, pub) values (pg_temp.id('ka'), pg_temp.id('a'), repeat('A', 392)), (pg_temp.id('kb'), pg_temp.id('b'), repeat('A', 392));
create function pg_temp.say(m text, who text, ago interval, phone boolean) returns void language sql as $$
  insert into web_rooms.messages (id, room, sender, payload, native_copy, created) values (pg_temp.id(m), pg_temp.room(), pg_temp.id(who),
    jsonb_build_object('iv', repeat('A', 16), 'box', repeat('A', 24), 'keys', jsonb_build_object(pg_temp.id('ka')::text, 'x', pg_temp.id('kb')::text, 'x')), phone, now() - ago);
$$;
create function pg_temp.light(f text) returns timestamptz language sql as $$ select (public.web_chat('marks', pg_temp.id('b'), false, '{}') -> 0 ->> f)::timestamptz $$;

select pg_temp.be('a') is null;
select is(public.web_chat('marks', pg_temp.id('b'), false, '{}'), '[]'::jsonb, 'nothing sent, nothing to say');
-- From my phone, still waiting for theirs.
select pg_temp.say('m1', 'a', interval '2 hours', true) is null;
insert into public.encrypted_messages (message_id, conversation_id, sender_id, sender_device_id, recipient_id, recipient_device_id, seq, envelope_type, body, created_at)
  values (pg_temp.id('m1'), pg_temp.id('c'), pg_temp.id('a'), pg_temp.id('da'), pg_temp.id('b'), pg_temp.id('db'), 1, 2, 'x', now() - interval '2 hours');
select is(pg_temp.light('delivered'), null, 'red while it waits for their phone');
delete from public.encrypted_messages;
select is(pg_temp.light('delivered'), now() - interval '2 hours', 'yellow once their phone has it');
select is(pg_temp.light('read'), null, 'and nobody claims it was read');
select is((public.web_chat('marks', null, null, '{}') -> 0 ->> 'delivered')::timestamptz, now() - interval '2 hours', 'the list says the same');
-- From a browser: theirs was last opened before it.
select pg_temp.say('m2', 'a', interval '1 hour', false) is null;
select is(pg_temp.light('delivered'), now() - interval '2 hours', 'one sent from a browser since is still red');
update public.devices set last_seen_at = now() - interval '5 minutes' where id = pg_temp.id('db');
select is(pg_temp.light('delivered'), now() - interval '1 hour', 'until they open the app, and the time given is the message''s, not theirs');
update public.devices set revoked_at = now() where id = pg_temp.id('db');
select is(public.web_chat('marks', pg_temp.id('b'), false, '{}'), '[]'::jsonb, 'a phone that was signed out receives nothing');
update public.devices set revoked_at = null where id = pg_temp.id('db');
-- They read it.
select pg_temp.be('b') is null;
select is(public.web_inbox(pg_temp.id('kb')) -> pg_temp.id('a')::text ->> 'seen', 'false', 'new for them');
select public.web_chat('mark', pg_temp.id('a'), false, '{"read":true}') is null;
select is(public.web_inbox(pg_temp.id('kb')) -> pg_temp.id('a')::text ->> 'seen', 'true', 'read on one device is read on the others');
select pg_temp.be('a') is null;
select ok(pg_temp.light('read') >= now() - interval '1 hour', 'green for me');
select is(public.web_chat('marks', null, null, '{}') -> 0 ->> 'seen', null, 'when they last looked is theirs alone');
-- Someone who doesn't show it.
delete from web_rooms.marks;
select pg_temp.be('b') is null;
select public.web_chat('receipts', pg_temp.id('b'), false, '{"on":false}') is null;
select public.web_chat('mark', pg_temp.id('a'), false, '{"read":true,"seen":true}') is null;
select is(public.web_inbox(pg_temp.id('kb')) -> pg_temp.id('a')::text ->> 'seen', 'true', 'their own devices still know');
select ok(public.web_chat('marks', null, null, '{}') -> 0 ->> 'seen' is not null, 'also in the app');
select pg_temp.be('a') is null;
select is(pg_temp.light('read'), null, 'but I am not told');
-- Answering from another device counts as having read.
select pg_temp.say('reply', 'b', interval '1 minute', false) is null;
select is(public.web_inbox(pg_temp.id('ka')) -> pg_temp.id('b')::text ->> 'seen', 'false', 'their answer is new for me');
select pg_temp.say('m3', 'a', interval '0', true) is null;
select is(public.web_inbox(pg_temp.id('ka')) -> pg_temp.id('b')::text ->> 'seen', 'true', 'until I write back, from anywhere');
set local role authenticated;
select throws_ok('select web_rooms.reached(gen_random_uuid(), gen_random_uuid(), ''x'')', '42501', null, 'nobody can ask about others');
select * from finish();
rollback;
