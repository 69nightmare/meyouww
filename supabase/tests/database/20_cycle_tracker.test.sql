-- The period tracker: only she sees it, unless she shares it with her boyfriend (partner level).
begin;
create extension if not exists pgtap with schema extensions;

select plan(26);

insert into auth.users (id, email) values
  ('aaaaaaaa-0000-0000-0000-000000000001', 'riya@meyouww.test'),
  ('bbbbbbbb-0000-0000-0000-000000000002', 'kabir@meyouww.test'),
  ('cccccccc-0000-0000-0000-000000000003', 'tara@meyouww.test');
update public.profiles set is_adult = true, birth_year = 1998, username = 'riya', display_name = 'Riya' where id = 'aaaaaaaa-0000-0000-0000-000000000001';
update public.profiles set is_adult = true, birth_year = 1997, username = 'kabir', display_name = 'Kabir' where id = 'bbbbbbbb-0000-0000-0000-000000000002';
update public.profiles set is_adult = true, birth_year = 1996, username = 'tara', display_name = 'Tara' where id = 'cccccccc-0000-0000-0000-000000000003';
-- Riya and Kabir are partners; Riya and Tara are friends.
insert into public.friendships (user_a, user_b, level, partner_label) values
  ('aaaaaaaa-0000-0000-0000-000000000001', 'bbbbbbbb-0000-0000-0000-000000000002', 'partner', 'Girlfriend');
insert into public.friendships (user_a, user_b) values
  ('aaaaaaaa-0000-0000-0000-000000000001', 'cccccccc-0000-0000-0000-000000000003');

create function pg_temp.as_user(p uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', p, 'role', 'authenticated')::text, true);
$$;

set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');

select is(public.cycle_get() ->> 'status', 'not_set_up', 'nothing yet');
select is(public.cycle_setup(29, 5) ->> 'status', 'ok', 'Riya starts tracking');
select is(public.cycle_setup(10, 5) ->> 'status', 'invalid', 'a 10-day cycle is refused');
select is(public.cycle_mark(null, array[current_date - 10, current_date - 9, current_date - 8, current_date - 7, current_date - 6], true) ->> 'status',
  'ok', 'she marks her period');
select is(jsonb_array_length(public.cycle_get() -> 'days'), 5, 'five days marked');
select is((public.cycle_get() ->> 'cycle_days')::int, 29, 'her gap is kept');
select is(public.cycle_mark(null, array[current_date + 5], true) ->> 'status', 'invalid', 'no marking days ahead');
select throws_ok($$ select count(*) from public.cycle_days $$, '42501', null, 'days are not readable directly');
select throws_ok($$ select count(*) from public.cycle_settings $$, '42501', null, 'settings are not readable directly');

select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.cycle_get('aaaaaaaa-0000-0000-0000-000000000001') ->> 'status', 'not_shared', 'Kabir sees nothing before she shares');
select is(public.cycle_mark('aaaaaaaa-0000-0000-0000-000000000001', array[current_date], true) ->> 'status', 'not_shared', 'and can''t mark');
select is(jsonb_array_length(public.cycle_shared_with_me()), 0, 'nobody shares with him yet');

select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.cycle_share('cccccccc-0000-0000-0000-000000000003') ->> 'status', 'not_partner', 'a friend who isn''t her partner can''t be chosen');
select is(public.cycle_share('bbbbbbbb-0000-0000-0000-000000000002') ->> 'status', 'ok', 'Riya shares with Kabir');
select is(public.cycle_get() -> 'shared_with' ->> 'display_name', 'Kabir', 'her tracker says who sees it');

select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(jsonb_array_length(public.cycle_shared_with_me()), 1, 'now he has hers');
select is(public.cycle_get('aaaaaaaa-0000-0000-0000-000000000001') ->> 'status', 'ok', 'and can open it');
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.cycle_share_access('bbbbbbbb-0000-0000-0000-000000000002',false)->>'status','ok','owner changes to read only');
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.cycle_mark('aaaaaaaa-0000-0000-0000-000000000001',array[current_date],false)->>'status','read_only','view-only partner cannot erase a mark');
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select public.cycle_share_access('bbbbbbbb-0000-0000-0000-000000000002',true);
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.cycle_mark('aaaaaaaa-0000-0000-0000-000000000001', array[current_date - 5], true) ->> 'status', 'ok', 'he marks a day for her');

select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is((select d -> 'marked_by' ->> 'display_name' from jsonb_array_elements(public.cycle_get() -> 'days') d where d ->> 'day' = (current_date - 5)::text),
  'Kabir', 'she sees that Kabir marked it');

select pg_temp.as_user('cccccccc-0000-0000-0000-000000000003');
select is(public.cycle_get('aaaaaaaa-0000-0000-0000-000000000001') ->> 'status', 'not_shared', 'Tara sees nothing');

-- No longer partners: sharing stops and stays off.
reset role;
update public.friendships set level = 'best_friend', partner_label = null
 where user_a = 'aaaaaaaa-0000-0000-0000-000000000001' and user_b = 'bbbbbbbb-0000-0000-0000-000000000002';
set local role authenticated;
select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(jsonb_array_length(public.cycle_shared_with_me()), 0, 'a step down stops sharing');
select is(public.cycle_get('aaaaaaaa-0000-0000-0000-000000000001') ->> 'status', 'not_shared', 'he can''t open it any more');

select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.cycle_forget() ->> 'status', 'ok', 'she deletes it all');
select is(public.cycle_get() ->> 'status', 'not_set_up', 'and it''s gone');

select * from finish();
rollback;
