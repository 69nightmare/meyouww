-- Who is reminded to update, and who isn't.
begin;
create extension if not exists pgtap with schema extensions;
select plan(9);
select is(private.version_parts('0.9.2') < private.version_parts('0.44.0'), true, '0.9 is older than 0.44, by number and not by letter');
select is(private.version_parts('0.44.0-debug') < private.version_parts('0.44.0'), false, 'a test build of it is not');
select is(private.version_parts('0.45.1') < private.version_parts('0.44.0'), false, 'nor is a newer one');
select is(private.version_parts('unknown') < private.version_parts('0.44.0'), null, 'an unknown one is left alone');
insert into auth.users (id, email) select ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'p' || n || '@example.invalid' from generate_series(1, 6) n;
create function pg_temp.phone(n int, version text, seen interval, token boolean, gone boolean default false) returns void language sql as $$
  insert into public.devices (id, user_id, installation_id, app_version, last_seen_at, revoked_at)
    values (md5(n || version)::uuid, ('00000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, 'install-' || n || version, version, now() - seen, case when gone then now() end);
  insert into public.push_tokens (device_id, token) select md5(n || version)::uuid, 'token-' || n || version || repeat('x', 100) where token;
$$;
select pg_temp.phone(1, '0.27.2', '1 day', true) is null; select pg_temp.phone(1, '0.45.1', '1 day', true) is null;
select pg_temp.phone(2, '0.15.1', '20 days', true) is null;
select pg_temp.phone(3, '0.45.1', '1 day', true) is null;
select pg_temp.phone(4, '0.27.0', '90 days', true) is null;
select pg_temp.phone(5, '0.27.0', '1 day', false) is null;
select pg_temp.phone(6, '0.27.0', '1 day', true, true) is null;
select is(private.remind_old_phones(), 2, 'one with an old and a new phone, and one with an old phone');
update public.devices set app_version = '0.45.2' where app_version = '0.27.2';
select is(private.remind_old_phones(), 1, 'whoever has updated is not reminded again');
update private.settings set value = '0.45.2' where key = 'oldest_app';
select is(private.remind_old_phones(), 3, 'the line can be moved without a new release');
update private.settings set value = 'soon' where key = 'oldest_app';
select is(private.remind_old_phones(), 0, 'and nonsense there reminds nobody');
set local role authenticated;
select throws_ok('select private.remind_old_phones()', '42501', null, 'people can''t start it');
select * from finish();
rollback;
