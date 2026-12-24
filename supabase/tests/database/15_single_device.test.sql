-- Several phones at once: signing in on one leaves the others alone, any of them can be signed out from another, and
-- one that was signed out stays so until it signs in again.
begin;
create extension if not exists pgtap with schema extensions;

select plan(17);

insert into auth.users (id, email) values
  ('aaaaaaaa-0000-0000-0000-000000000001', 'riya@meyouww.test'),
  ('bbbbbbbb-0000-0000-0000-000000000002', 'sam@meyouww.test');
insert into public.devices (id, user_id, installation_id, manufacturer, last_seen_at) values
  ('a1a1a1a1-0000-0000-0000-000000000001', 'aaaaaaaa-0000-0000-0000-000000000001', 'install-riya-old', 'Oppo', now() - interval '1 day'),
  ('a2a2a2a2-0000-0000-0000-000000000002', 'aaaaaaaa-0000-0000-0000-000000000001', 'install-riya-new', 'Samsung', now()),
  ('b1b1b1b1-0000-0000-0000-000000000001', 'bbbbbbbb-0000-0000-0000-000000000002', 'install-sam', 'Nokia', now());
insert into public.push_tokens (device_id, token) values ('a1a1a1a1-0000-0000-0000-000000000001', 'token-old-riya-phone-0123456789abcdef');

create function pg_temp.as_user(p uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', p, 'role', 'authenticated')::text, true);
$$;

set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is(public.claim_only_device('install-riya-new') ->> 'signed_out', '0', 'signing in on a new phone signs nobody out');
select is((public.device_active('install-riya-old') ->> 'active')::boolean, true, 'the other phone stays active');
select is((public.device_active('install-riya-new') ->> 'active')::boolean, true, 'and so is the new one');
select is(jsonb_array_length(public.my_phones('install-riya-new')), 2, 'both are listed');
select is(public.my_phones('install-riya-new') -> 0 ->> 'name', 'Samsung', 'this phone comes first');
select is(public.my_phones('install-riya-new') -> 0 ->> 'this', 'true', 'and is marked');
select is(public.sign_out_phone('b1b1b1b1-0000-0000-0000-000000000001') ->> 'status', 'not_found', 'nobody can sign out someone else''s phone');
select is(public.sign_out_phone('a1a1a1a1-0000-0000-0000-000000000001') ->> 'status', 'ok', 'a lost phone can be signed out');
select is((public.device_active('install-riya-old') ->> 'replaced')::boolean, true, 'and learns it when it is opened');
reset role;
select is((select count(*) from public.push_tokens where token = 'token-old-riya-phone-0123456789abcdef')::int, 0, 'no notification reaches it any more');
select public.upsert_device('aaaaaaaa-0000-0000-0000-000000000001', 'install-riya-old', null, null, null, '0.16.0', null);
set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select is((public.device_active('install-riya-old') ->> 'active')::boolean, false, 'registering again on start does not bring it back');
select is(public.claim_only_device('install-riya-old') ->> 'status', 'ok', 'signing in on it again does');
select is((public.device_active('install-riya-old') ->> 'active')::boolean, true, 'so it is active again');
select is(public.claim_only_device('install-unknown') ->> 'status', 'not_found', 'an unregistered phone cannot claim');

-- Six at most, and none that nobody has opened for three months.
reset role;
insert into public.devices (user_id, installation_id, last_seen_at)
  select 'aaaaaaaa-0000-0000-0000-000000000001', 'install-riya-more-' || n, now() - n * interval '10 days' from generate_series(1, 6) n;
update public.devices set last_seen_at = now() - interval '91 days' where installation_id = 'install-riya-more-1';
set local role authenticated;
select pg_temp.as_user('aaaaaaaa-0000-0000-0000-000000000001');
select public.claim_only_device('install-riya-new');
select is(jsonb_array_length(public.my_phones('install-riya-new')), 6, 'six phones at most');
select is((public.device_active('install-riya-more-1') ->> 'active')::boolean, false, 'one unused for three months makes room');

select pg_temp.as_user('bbbbbbbb-0000-0000-0000-000000000002');
select is(public.device_active('install-riya-old') ->> 'status', 'not_found', 'nobody can look at someone else''s phones');

select * from finish();
rollback;
