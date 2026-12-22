begin;
create extension if not exists pgtap with schema extensions;
select no_plan();
create function pg_temp.u(n integer) returns uuid language sql immutable as $$
 select ('ccccdddd-0000-4000-8000-'||lpad(n::text,12,'0'))::uuid
$$;
create function pg_temp.login(n integer, s integer default null) returns void language sql as $$
 select set_config('request.jwt.claims',json_build_object('sub',pg_temp.u(n),'session_id',pg_temp.u(coalesce(s,n+100)),'role','authenticated')::text,true)
$$;
insert into auth.users(id,email) select pg_temp.u(i),'gap'||i||'@example.test' from generate_series(1,6) i;
insert into auth.sessions(id,user_id,created_at,updated_at) select pg_temp.u(i+100),pg_temp.u(i),now(),now() from generate_series(1,6) i;
-- Person 1 also uses two browsers.
insert into auth.sessions(id,user_id,created_at,updated_at) select pg_temp.u(i),pg_temp.u(1),now(),now() from generate_series(201,203) i;
update public.profiles set is_adult=true,username='gap'||right(id::text,1),display_name='Gap' where id in (select pg_temp.u(i) from generate_series(1,6) i);
insert into public.devices(id,user_id,installation_id) values(pg_temp.u(301),pg_temp.u(1),'gap-phone-installation-1');
insert into public.friendships(user_a,user_b,level) values(pg_temp.u(1),pg_temp.u(2),'partner'),(pg_temp.u(1),pg_temp.u(3),'friend');
insert into public.chat_groups(id,created_by) values(pg_temp.u(60),pg_temp.u(1));
insert into public.group_members(group_id,user_id,role,added_by) values(pg_temp.u(60),pg_temp.u(1),'admin',pg_temp.u(1)),(pg_temp.u(60),pg_temp.u(3),'member',pg_temp.u(1));
set local role authenticated;

-- Turn off everything
select pg_temp.login(1);
select public.update_contact_permissions(pg_temp.u(2),'{"ringer_allowed":true,"alarm_requests":true,"alarm_auto":true,"receipts":false}',null);
select pg_temp.login(2);
select is(public.set_ringer(pg_temp.u(1),'mute')->>'status','ok','an allowed partner can mute');
select pg_temp.login(1);
select public.revoke_all_permissions();
select pg_temp.login(2);
select is(public.set_ringer(pg_temp.u(1),'mute')->>'status','unavailable','turning off everything stops the ringer');

-- Receipts off
select pg_temp.login(1);
select public.update_contact_permissions(pg_temp.u(2),'{"wallpaper_mode":"ask","alarm_requests":true,"alarm_auto":true}',null);
select pg_temp.login(2);
select is(public.create_wallpaper_command(pg_temp.u(1),'lock',pg_temp.u(2)||'/'||pg_temp.u(i)||'.png','image/png',900,1440,1000,repeat('a',64),false)->>'status','sent','wallpaper sent') from generate_series(401,402) i;
select pg_temp.login(1);
select public.report_wallpaper_result((public.list_received_wallpapers()->0->>'id')::uuid,'declined');
select pg_temp.login(2);
select is((select array_agg(distinct w->>'status') from jsonb_array_elements(public.list_sent_wallpapers()) w),array['sent'],'the sender is not told');
select is((select count(*) from jsonb_array_elements(public.list_sent_wallpapers()) w where w->>'resolved_at' is not null),0::bigint,'nor when');
select is((select count(*) from public.wallpaper_commands),0::bigint,'nor through the table');
select pg_temp.login(1);
select is((select count(*) from public.wallpaper_commands),2::bigint,'the recipient still reads their own');

-- Uploads
select public.open_conversation(pg_temp.u(2))->>'conversation_id' as c2 \gset
select public.open_conversation(pg_temp.u(3))->>'conversation_id' as c3 \gset
select ok(public.can_upload('chat-media',pg_temp.u(1)||'/'||:'c2'||'/'||pg_temp.u(500)),'a friend can send files');
select ok(public.can_upload('chat-media',pg_temp.u(1)||'/'||pg_temp.u(60)||'/'||pg_temp.u(500)),'and to their group');
select ok(not public.can_upload('chat-media',pg_temp.u(2)||'/'||:'c2'||'/'||pg_temp.u(500)),'not in someone else''s folder');
select ok(not public.can_upload('wallpapers',pg_temp.u(1)||'/junk'),'not under a made-up name');
select ok(public.can_upload('wallpapers',pg_temp.u(1)||'/'||pg_temp.u(500)||'.webp'),'a wallpaper is fine');
select ok(public.can_upload('avatars',pg_temp.u(1)||'/'||pg_temp.u(500)||'.jpg'),'a photo is fine');
insert into storage.objects(bucket_id,name) select 'avatars',pg_temp.u(1)||'/'||pg_temp.u(i)||'.jpg' from generate_series(501,540) i;
select throws_ok(format($q$insert into storage.objects(bucket_id,name) values('avatars',%L)$q$,pg_temp.u(1)||'/'||pg_temp.u(541)||'.jpg'),'42501',null,'a limit on stored files');

-- Blocking ends what was shared
select pg_temp.login(2);
select is(public.create_alarm(pg_temp.u(1),'Wake','',(now()+interval '1 day')::timestamp,127)->>'status','added','a partner sets a daily alarm');
select public.create_event('Dinner',(now()+interval '2 day')::timestamp,false,null,'x',10,array[pg_temp.u(1)])->>'event_id' as dinner \gset
select pg_temp.login(1);
select public.create_event('Mine',(now()+interval '2 day')::timestamp,false,null,'x',10,array[pg_temp.u(2)]);
select is(jsonb_array_length(public.list_my_alarms()),1,'the alarm is on the phone');
select is(public.block_user(pg_temp.u(2))->>'status','ok','blocked');
select is(jsonb_array_length(public.list_my_alarms()),0,'the alarm goes');
select is(jsonb_array_length(public.list_events(current_date,current_date+5)),1,'only their own plan stays');
select ok(not public.can_upload('chat-media',pg_temp.u(1)||'/'||:'c2'||'/'||pg_temp.u(500)),'no files after a block');
select pg_temp.login(2);
select is(jsonb_array_length(public.list_events(current_date,current_date+5)),1,'and for the other person');
select ok(not public.can_upload('chat-media',pg_temp.u(2)||'/'||:'c2'||'/'||pg_temp.u(500)),'no files from a blocked person');
select is(public.cancel_event(:'dinner')->>'status','ok','their plan is still theirs');
select is(public.cycle_get(pg_temp.u(1))->'owner','null'::jsonb,'a blocked person is not told who that is');
select is(public.cycle_get(pg_temp.u(6))->'owner','null'::jsonb,'nor is a stranger');
reset role;
select is((select count(*) from public.activity where recipient_id=pg_temp.u(1) and actor_id=pg_temp.u(2)),0::bigint,'nothing reaches the inbox');
select is(private.add_activity(pg_temp.u(1),pg_temp.u(2),'event_cancelled',null),null,'whatever feature it comes from');
set local role authenticated;

-- Unfriending does the same
select pg_temp.login(3);
select public.create_event('Trip',(now()+interval '2 day')::timestamp,false,null,'x',10,array[pg_temp.u(1)]);
select pg_temp.login(1);
select is(jsonb_array_length(public.list_events(current_date,current_date+5)),2,'an invitation from a friend');
select public.remove_friend(pg_temp.u(3));
select is(jsonb_array_length(public.list_events(current_date,current_date+5)),1,'gone with the friendship');

-- Browsers
select pg_temp.login(1,201);
select public.web_chat('enroll',null,false,jsonb_build_object('device',pg_temp.u(601),'pub',repeat('A',400)));
select public.web_chat('enroll',null,false,jsonb_build_object('device',pg_temp.u(601),'pub',repeat('A',400)));
select pg_temp.login(1,202);
select public.web_chat('enroll',null,false,jsonb_build_object('device',pg_temp.u(602),'pub',repeat('B',400)));
select is((select count(*) from public.activity where kind='security_new_browser'),2::bigint,'each new browser is announced once');
select is(public.web_chat('unlink',null,false,jsonb_build_object('device',pg_temp.u(601)))->>'ended','true','another browser is signed out');
select pg_temp.login(1,201);
select throws_ok('select public.list_friends()','28000','session ended','at once');
select throws_ok('select public.backup_key()','28000','session ended','including the backup key');
select throws_ok(format('select public.web_chat(%L,null,false,%L)','enroll',jsonb_build_object('device',pg_temp.u(601),'pub',repeat('A',400))),'28000','session ended','and it cannot link again');
select pg_temp.login(1,202);
select throws_ok(format('select public.web_chat(%L,null,false,%L)','signout','{"installation":"guess"}'),'Unknown device','a browser cannot sign out the phone');
select pg_temp.login(1);
select is(public.web_chat('signout',null,false,'{"installation":"gap-phone-installation-1"}')->>'ended','2','the phone signs out every browser');
select is(jsonb_array_length(public.web_chat('devices')),0,'and forgets their keys');
select ok(public.list_friends() is not null,'the phone stays signed in');
select pg_temp.login(1,202);
select throws_ok('select public.list_friends()','28000','session ended','the browsers are out');
select pg_temp.login(4);
select ok(public.list_friends() is not null,'other people are unaffected');

-- Relay passes
reset role;
select ok(not has_function_privilege('authenticated','public.take_ended_relays(uuid)','execute') and not has_function_privilege('authenticated','public.note_relay(uuid,uuid,text[])','execute')
 and not has_function_privilege('authenticated','public.claim_avatar_sweep(integer)','execute'),'server only');
insert into public.friendships(user_a,user_b,level) values(pg_temp.u(4),pg_temp.u(5),'friend');
set local role authenticated;
select pg_temp.login(4); select public.call_command('start',pg_temp.u(700),pg_temp.u(5));
select pg_temp.login(5); select public.call_command('accept',pg_temp.u(700));
reset role;
select public.note_relay(pg_temp.u(700),pg_temp.u(4),array['pass-4']); select public.note_relay(pg_temp.u(700),pg_temp.u(5),array['pass-5']);
select is(public.take_ended_relays(pg_temp.u(700)),'{}'::text[],'passes last while the call does');
set local role authenticated; select pg_temp.login(5); select public.call_command('end',pg_temp.u(700)); reset role;
select is(cardinality(public.take_ended_relays(pg_temp.u(700))),2,'and are handed back when it ends');
select is(public.take_ended_relays(pg_temp.u(700)),'{}'::text[],'once');

-- Tidy-up
update storage.objects set created_at=now()-interval '2 days' where bucket_id='avatars' and name like pg_temp.u(1)||'/%';
update public.profiles set avatar_path=pg_temp.u(1)||'/'||pg_temp.u(501)||'.jpg' where id=pg_temp.u(1);
select ok(not (public.claim_avatar_sweep(100) @> array[pg_temp.u(1)||'/'||pg_temp.u(501)||'.jpg']),'the photo in use is kept');
select ok(public.claim_avatar_sweep(100) @> array[pg_temp.u(1)||'/'||pg_temp.u(502)||'.jpg'],'old ones are not');
insert into storage.objects(bucket_id,name,created_at) values('wallpapers',pg_temp.u(1)||'/'||pg_temp.u(900)||'.png',now()-interval '2 days'),('wallpapers',pg_temp.u(1)||'/'||pg_temp.u(901)||'.png',now());
select ok(public.claim_wallpaper_media_sweep(100) @> array[pg_temp.u(1)||'/'||pg_temp.u(900)||'.png'],'a wallpaper never sent is removed');
select ok(not (public.claim_wallpaper_media_sweep(100) @> array[pg_temp.u(1)||'/'||pg_temp.u(901)||'.png']),'a fresh upload is not');
insert into private.rate_limit_counters(key,window_start,hits) values('old',now()-interval '3 days',1);
select private.tidy_up();
select is((select count(*) from private.rate_limit_counters where key='old'),0::bigint,'old counters go');
select * from finish();
rollback;
