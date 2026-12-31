-- The cycle diary: private, checked, and in step with the period days.
begin;
create extension if not exists pgtap with schema extensions;
select plan(25);
insert into auth.users (id, email) values ('aaaaaaaa-0000-0000-0000-000000000001', 'riya@meyouww.test'), ('bbbbbbbb-0000-0000-0000-000000000002', 'sam@meyouww.test');
insert into public.friendships (user_a, user_b, level) values ('aaaaaaaa-0000-0000-0000-000000000001', 'bbbbbbbb-0000-0000-0000-000000000002', 'partner');
create function pg_temp.as_user(p uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', p, 'role', 'authenticated')::text, true);
$$;
create function pg_temp.write(ago integer, data jsonb) returns text language sql as $$ select public.cycle_write(current_date - ago, data) ->> 'status' $$;
create function pg_temp.marked(ago integer) returns boolean language sql as $$
  select exists (select 1 from jsonb_array_elements(public.cycle_get() -> 'days') d where (d ->> 'day')::date = current_date - ago) $$;
set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.cycle_diary(), '{"goal":"track","since":null,"extras":{},"logs":[]}'::jsonb, 'an empty diary');
select is(pg_temp.write(3, '{"flow":"heavy","symptoms":["cramps","tired"],"feelings":["sad"],"sex":["protected"],"temperature":36.61,"water":6,"pill":true,"note":"Stayed in bed 🐶"}'), 'ok', 'a full page');
select ok(pg_temp.marked(3), 'bleeding is a period day');
select is(pg_temp.write(9, '{"flow":"spotting"}'), 'ok', 'spotting can be written down');
select ok(not pg_temp.marked(9), 'but isn''t a period day');
select is(public.cycle_diary() #>> '{logs,1,note}', 'Stayed in bed 🐶', 'and it comes back');
select is(jsonb_array_length(public.cycle_diary() -> 'logs'), 2, 'both pages');
select is(pg_temp.write(3, '{"symptoms":["cramps"]}'), 'ok', 'the page can change');
select ok(not pg_temp.marked(3), 'without bleeding it is no period day');
select is(pg_temp.write(3, '{"flow":"light"}'), 'ok', 'and with it again');
select is(public.cycle_mark(null, array[current_date - 3], false) ->> 'status', 'ok', 'unmarked in the calendar');
select is(jsonb_array_length(public.cycle_diary() -> 'logs'), 1, 'the page follows, and an empty one goes');
select is(pg_temp.write(9, '{}'), 'ok', 'a page can be emptied');
select is(public.cycle_diary() -> 'logs', '[]'::jsonb, 'then it is gone');
select is(pg_temp.write(-5, '{"flow":"light"}'), 'invalid', 'no writing ahead');
select is(pg_temp.write(1, '{"photo":"x"}'), 'invalid', 'only what the diary knows');
select is(pg_temp.write(1, '{"symptoms":["<b>"]}'), 'invalid', 'only plain words');
select is(pg_temp.write(1, '{"temperature":99}'), 'invalid', 'only sane numbers');
select is(public.cycle_goal('pregnant') ->> 'status', 'invalid', 'a pregnancy needs its first day');
select is(public.cycle_goal('pregnant', current_date - 60) ->> 'status', 'ok', 'with it, it counts');
select is(public.cycle_diary() ->> 'since', (current_date - 60)::text, 'from that day');

-- Her partner sees the dates she shares, and nothing of the diary.
select pg_temp.write(2, '{"flow":"medium","sex":["unprotected"],"note":"secret"}') = 'ok';
select public.cycle_share_access('bbbbbbbb-0000-0000-0000-000000000002', true);
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select ok(public.cycle_shared_with_me()::text !~ 'secret|unprotected|medium|pregnant|goal', 'the shared cycle holds no diary');
select is(public.cycle_diary() -> 'logs', '[]'::jsonb, 'and his own is empty');
select throws_ok('select * from public.cycle_logs', '42501', null, 'the table itself is closed');
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select public.cycle_forget();
select is(public.cycle_diary(), '{"goal":"track","since":null,"extras":{},"logs":[]}'::jsonb, 'deleting the cycle deletes the diary');
select * from finish();
rollback;
