begin;
create extension if not exists pgtap with schema extensions;
select no_plan();
create function pg_temp.u(n integer) returns uuid language sql immutable as $$
 select ('ddddeeee-0000-4000-8000-'||lpad(n::text,12,'0'))::uuid
$$;
create function pg_temp.login(n integer, s integer default null) returns void language sql as $$
 select set_config('request.jwt.claims',json_build_object('sub',pg_temp.u(n),'session_id',pg_temp.u(coalesce(s,n+100)),'role','authenticated')::text,true)
$$;
create function pg_temp.browser(n integer, host text default 'fcm.googleapis.com') returns jsonb language sql immutable as $$
 select jsonb_build_object('endpoint','https://'||host||'/send/'||n,'p256dh',repeat('A',87),'auth',repeat('B',22))
$$;
create function pg_temp.rung(room integer, who integer) returns text[] language sql as $$
 select coalesce(array_agg(b->>'endpoint' order by b->>'endpoint'),'{}') from jsonb_array_elements(public.web_call_alert(pg_temp.u(room),pg_temp.u(who))->'browsers') b
$$;
insert into auth.users(id,email) select pg_temp.u(i),'ring'||i||'@example.test' from generate_series(1,3) i;
insert into auth.sessions(id,user_id,created_at,updated_at) select pg_temp.u(i+100),pg_temp.u(i),now(),now() from generate_series(1,3) i;
insert into auth.sessions(id,user_id,created_at,updated_at) values(pg_temp.u(201),pg_temp.u(2),now(),now());
update public.profiles set is_adult=true,username='ring'||right(id::text,1),display_name='Ring '||right(id::text,1) where id in (select pg_temp.u(i) from generate_series(1,3) i);
insert into public.friendships(user_a,user_b,level) values(pg_temp.u(1),pg_temp.u(2),'partner');

set local role authenticated;
select pg_temp.login(2);
select is(public.web_push('save',pg_temp.browser(1))->>'status','ok','a browser asks for call alerts');
select pg_temp.login(2,201);
select is(public.web_push('save',pg_temp.browser(2,'web.push.apple.com'))->>'status','ok','and a second one');
select throws_ok($$select public.web_push('save',pg_temp.browser(3,'example.com'))$$,'23514',null,'only push services are called');
select throws_ok($$select public.web_push('save',pg_temp.browser(3,'fcm.googleapis.com.evil.test'))$$,'23514',null,'nor a look-alike');
select throws_ok($$select public.web_push('save',pg_temp.browser(3)||'{"auth":"x"}')$$,'23514',null,'keys must look like keys');
select throws_ok($$select public.web_push('list')$$,null,null,'nothing can be read back');
select throws_ok($$select public.web_call_alert(pg_temp.u(50),pg_temp.u(2))$$,'42501',null,'people cannot look up browsers');
select throws_ok($$select public.web_push_keys()$$,'42501',null,'nor the signing key');
select throws_ok($$select public.web_push_gone(array['x'])$$,'42501',null,'nor remove one');
select throws_ok($$select * from private.web_push$$,'42501',null,'nor read the table');

-- A call
select pg_temp.login(1);
select is(public.call_command('start',pg_temp.u(50),pg_temp.u(2),'{"video":true}')->>'state','calling','a call starts');
reset role;
set local role service_role;
select is(public.web_call_alert(pg_temp.u(50),pg_temp.u(2)) - 'browsers' - 'left','{"status":"invited","video":true,"group":false,"name":"Ring 1"}'::jsonb,'it says who is calling');
select is(pg_temp.rung(50,2),array['https://fcm.googleapis.com/send/1','https://web.push.apple.com/send/2'],'both browsers ring');
select is(public.web_call_alert(pg_temp.u(50),pg_temp.u(1)),null,'the caller is not rung');
select is(public.web_call_alert(pg_temp.u(50),pg_temp.u(3)),null,'nor anyone else');
select is(public.web_push_keys(),null,'no signing key yet');
select is(public.web_push_keys('one','ONE'),'{"private":"one","public":"ONE"}'::jsonb,'the first key is kept');
select is(public.web_push_keys('two','TWO'),'{"private":"one","public":"ONE"}'::jsonb,'a second never replaces it');

-- Sign-ins that ended
reset role;
select private.end_sessions(pg_temp.u(2),array[pg_temp.u(201)]);
set local role service_role;
select is(pg_temp.rung(50,2),array['https://fcm.googleapis.com/send/1'],'a signed-out browser no longer rings');
reset role;

-- The same browser, another person
set local role authenticated;
select pg_temp.login(3);
select public.web_push('save',pg_temp.browser(1));
reset role;
set local role service_role;
select is(pg_temp.rung(50,2),array[]::text[],'a browser rings only for whoever uses it now');
reset role;
set local role authenticated;
select pg_temp.login(2);
select public.web_push('drop',pg_temp.browser(1));
reset role;
select is((select count(*) from private.web_push where owner_id=pg_temp.u(3)),1::bigint,'no one can turn off another person''s alerts');

-- Only so many, and tidied up
set local role authenticated;
select pg_temp.login(2);
select public.web_push('save',pg_temp.browser(i)) from generate_series(10,20) i;
reset role;
select is((select count(*) from private.web_push where owner_id=pg_temp.u(2)),8::bigint,'at most eight browsers');
select private.tidy_up();
select is((select count(*) from private.web_push where session_id=pg_temp.u(201)),0::bigint,'ended sign-ins are tidied away');
select has_trigger('private','call_legs','call_taken','answering tells the other browsers');
select * from finish();
rollback;
