-- What you send from one phone reaches your other phones, delivery marks, and signing browsers out without the phones.
begin;
create extension if not exists pgtap with schema extensions;
select plan(20);

create temp table t (k text primary key, v uuid default gen_random_uuid());
insert into t(k) values ('a'), ('b'), ('phone1'), ('phone2'), ('browser'), ('friend'), ('s1'), ('s2'), ('s3'), ('s4'), ('m1'), ('m2'), ('stranger');
grant select on t to authenticated;
create function pg_temp.id(x text) returns uuid language sql as $$ select v from t where k = x $$;
create function pg_temp.be(who text, session text default null) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', pg_temp.id(who), 'role', 'authenticated', 'session_id', pg_temp.id(session))::text, true);
$$;
create function pg_temp.sealed(variadic who text[]) returns jsonb language sql as $$
  select jsonb_build_object('iv', repeat('a', 16), 'box', repeat('b', 48), 'keys', (select jsonb_object_agg(pg_temp.id(w), 'k') from unnest(who) w));
$$;
insert into auth.users (id, email, email_confirmed_at) select v, v || '@example.invalid', now() from t where k in ('a', 'b', 'stranger');
update public.profiles set username = 'test' || left(id::text, 8), display_name = 'Test', is_adult = true, birth_year = 1990, age_confirmed_at = now()
  where id in (select v from t);
insert into auth.sessions (id, user_id, created_at) select v, pg_temp.id('a'), now() from t where k in ('s1', 's2', 's3');
insert into public.friendships (user_a, user_b, level) values (least(pg_temp.id('a'), pg_temp.id('b')), greatest(pg_temp.id('a'), pg_temp.id('b')), 'friend');
insert into public.devices (id, user_id, installation_id) values
  (gen_random_uuid(), pg_temp.id('a'), 'install-one'), (gen_random_uuid(), pg_temp.id('a'), 'install-two'), (gen_random_uuid(), pg_temp.id('b'), 'install-theirs');

select pg_temp.be('a', 's1');
select public.web_chat('android', pg_temp.id('a'), false, jsonb_build_object('device', pg_temp.id('phone1'), 'pub', repeat('A', 392), 'installation', 'install-one'));
select pg_temp.be('a', 's2');
select public.web_chat('android', pg_temp.id('a'), false, jsonb_build_object('device', pg_temp.id('phone2'), 'pub', repeat('B', 392), 'installation', 'install-two'));
select pg_temp.be('a', 's3');
select public.web_chat('enroll', null, false, jsonb_build_object('device', pg_temp.id('browser'), 'pub', repeat('C', 392)));
select pg_temp.be('b');
select public.web_chat('android', pg_temp.id('b'), false, jsonb_build_object('device', pg_temp.id('friend'), 'pub', repeat('D', 392), 'installation', 'install-theirs'));

-- Phone one sends with Signal, and keeps a copy for the account's own devices.
select pg_temp.be('a', 's1');
select ok((public.web_chat('copy', pg_temp.id('b'), false, jsonb_build_object('device', pg_temp.id('phone1'), 'id', pg_temp.id('m1'),
  'payload', pg_temp.sealed('phone1', 'phone2', 'browser', 'friend'))) ->> 'ok')::boolean, 'a copy is kept');
select pg_temp.be('a', 's2');
select is(jsonb_array_length(public.web_chat('index', pg_temp.id('a'), false, jsonb_build_object('device', pg_temp.id('phone2'), 'own', true))), 1, 'the other phone finds the room');
select is(public.web_chat('read', pg_temp.id('b'), false, jsonb_build_object('device', pg_temp.id('phone2'), 'own', true)) #>> '{rows,0,id}', pg_temp.id('m1')::text, 'and reads what was sent from the first');
select is(jsonb_array_length(public.web_chat('index', pg_temp.id('a'), false, jsonb_build_object('device', pg_temp.id('phone2')))), 0, 'app versions that don''t know this see no change');
select pg_temp.be('b');
select is(jsonb_array_length(public.web_chat('read', pg_temp.id('a'), false, jsonb_build_object('device', pg_temp.id('friend'), 'own', true)) -> 'rows'), 0, 'the friend, who has it already, doesn''t get it twice');

-- Marks.
select is(public.web_chat('mark', pg_temp.id('a'), false, '{}') ->> 'ok', 'true', 'the friend''s device says it arrived');
select pg_temp.be('a', 's3');
select ok((public.web_chat('marks', pg_temp.id('b')) #>> '{0,delivered}') is not null, 'the sender sees that');
select ok((public.web_chat('marks', pg_temp.id('b')) #>> '{0,read}') is null, 'and that it isn''t read yet');
select pg_temp.be('b');
select public.web_chat('mark', pg_temp.id('a'), false, '{"read":true}');
select public.web_chat('mark', pg_temp.id('a'), false, '{}');
select pg_temp.be('a', 's3');
select ok((public.web_chat('marks', pg_temp.id('b')) #>> '{0,read}') is not null, 'read stays read');
select is(jsonb_array_length(public.web_chat('marks', pg_temp.id('b'))), 1, 'one''s own marks aren''t in the way');
select pg_temp.be('b');
select is(public.web_chat('receipts', null, false, '{"on":false}') ->> 'on', 'false', 'read receipts can be turned off');
select public.web_chat('mark', pg_temp.id('a'), false, '{"read":true}');
select pg_temp.be('a', 's3');
select ok((public.web_chat('marks', pg_temp.id('b')) #>> '{0,read}') is null and (public.web_chat('marks', pg_temp.id('b')) #>> '{0,delivered}') is not null, 'then only the arrival shows');
select is(public.web_chat('receipts') ->> 'on', 'true', 'they are on for everyone else');
select pg_temp.be('stranger');
select throws_ok(format('select public.web_chat(''marks'', %L)', pg_temp.id('b')), 'Friends only', 'nobody else can look');
select throws_ok(format('select public.web_chat(''mark'', %L)', pg_temp.id('b')), 'Friends only', 'or mark');

-- Fetching a room is receiving what is in it: phones with an older app count too.
reset role;
delete from web_rooms.marks;
select pg_temp.be('a', 's3');
select public.web_chat('send', pg_temp.id('b'), false, jsonb_build_object('id', pg_temp.id('m2'), 'payload', pg_temp.sealed('browser', 'phone1', 'friend')));
select is(public.web_chat('marks', pg_temp.id('b')), '[]'::jsonb, 'just sent: nobody has it');
select pg_temp.be('b');
select public.web_chat('read', pg_temp.id('a'), false, jsonb_build_object('device', pg_temp.id('friend')));
select pg_temp.be('a', 's3');
select is(public.web_chat('marks') #>> '{0,by}', pg_temp.id('b')::text, 'fetched: it arrived, and the list of chats knows');
select is(public.web_chat('marks', pg_temp.id('b')) #>> '{0,of}', '1', 'one other person');

-- Signing the browsers out from phone one.
select pg_temp.be('a', 's1');
select is(public.web_chat('signout', null, false, '{"installation":"install-one"}') ->> 'ended', '1', 'one browser ends');
select is((select array_agg(id order by id) from private.ended_sessions where user_id = pg_temp.id('a')), array[pg_temp.id('s3')], 'and neither phone does');

select * from finish();
rollback;
