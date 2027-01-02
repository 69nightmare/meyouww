-- Every table of ours has row level security, and nobody can read or write past it.
begin;
create extension if not exists pgtap with schema extensions;
set search_path = public, extensions;
select plan(6);

create temporary view ours as
  select c.oid, n.nspname || '.' || c.relname as name, c.relrowsecurity as safe
    from pg_class c join pg_namespace n on n.oid = c.relnamespace
   where c.relkind in ('r', 'p') and n.nspname in ('public', 'private', 'web_rooms');

select cmp_ok((select count(*) from ours), '>', 50::bigint, 'our tables are looked at');
select is((select string_agg(name, ', ' order by name) from ours where not safe), null, 'every table has row level security');
select is((select string_agg(name, ', ' order by name) from ours where has_table_privilege('anon', oid, 'select, insert, update, delete')), null, 'nothing is open without signing in');
select is((select string_agg(name, ', ' order by name) from ours o where has_table_privilege('authenticated', oid, 'select, insert, update, delete')
             and not exists (select 1 from pg_policy p where p.polrelid = o.oid)), null, 'what signed-in people may read has a rule');
select is((select string_agg(tablename || ': ' || policyname, ', ') from pg_policies
            where schemaname in ('public', 'private', 'web_rooms') and coalesce(qual, '') || coalesce(with_check, '') !~ 'auth\.uid\(\)'), null, 'every rule asks who it is');

-- Row security doesn't hold back these three.
select is((select string_agg(distinct name, ', ') from ours, unnest(array['anon', 'authenticated']) r where has_table_privilege(r, oid, 'truncate, references, trigger')), null, 'nobody can empty a table');

select * from finish();
rollback;
