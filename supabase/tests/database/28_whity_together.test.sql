-- Whity's days in a row and outfits, put together from several devices.
begin;
create extension if not exists pgtap with schema extensions;
select plan(12);
insert into auth.users (id, email) values ('aaaaaaaa-0000-0000-0000-000000000001', 'riya@meyouww.test'), ('bbbbbbbb-0000-0000-0000-000000000002', 'sam@meyouww.test');
create function pg_temp.d(n integer) returns integer language sql as $$ select (now() at time zone 'UTC')::date - date '1970-01-01' + n $$;
create function pg_temp.as_user(p uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', p, 'role', 'authenticated')::text, true);
$$;
set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.sync_whity(pg_temp.d(-1), 5, 9, 'bow') ->> 'streak', '5', 'the first phone brings five days');
select is(public.sync_whity(pg_temp.d(0), 1, 1) ->> 'streak', '6', 'a new phone the day after goes on from there');
select is(public.sync_whity(pg_temp.d(0), 1, 1) ->> 'streak', '6', 'and only once a day');
select is(public.sync_whity(pg_temp.d(0), 1, 1) ->> 'best', '9', 'the longest one is kept, and its outfits');
select is(public.sync_whity(pg_temp.d(0), 1, 1) ->> 'outfit', 'bow', 'a phone that joins doesn''t undress her');
select is(public.sync_whity(pg_temp.d(0), 6, 9, 'party_hat', true) ->> 'outfit', 'party_hat', 'what is put on last stays on');
select is(public.sync_whity(pg_temp.d(0), 6, 9, 'bow') ->> 'outfit', 'party_hat', 'whatever another device still shows');
select is(public.sync_whity(pg_temp.d(0), 6, 9, '', true) ->> 'outfit', '', 'and taking it off counts too');
select is(public.sync_whity(pg_temp.d(-1), 30, 30) ->> 'streak', '31', 'a device that was here yesterday with more days adds today');
select throws_ok('select public.sync_whity(' || pg_temp.d(9) || ', 1, 1)', 'Invalid state', 'no visits from the future');
select throws_ok('select public.sync_whity(' || pg_temp.d(0) || ', 1, 1, ''santa_hat'')', 'Invalid state', 'festival clothes aren''t for choosing');
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.sync_whity(pg_temp.d(0), 1, 1) ->> 'best', '1', 'everyone has their own');
select * from finish();
rollback;
