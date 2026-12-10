begin;
create extension if not exists pgtap with schema extensions;
select plan(18);

create function pg_temp.person(n integer) returns uuid language sql immutable as $$
  select ('aaaabbbb-0000-0000-0000-' || lpad(n::text, 12, '0'))::uuid;
$$;
create function pg_temp.login(n integer) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub',pg_temp.person(n),'role','authenticated')::text,true);
$$;
insert into auth.users(id,email)
select pg_temp.person(i), 'person' || i || '@meyouww.test' from generate_series(1,5) i;
update public.profiles set gender = case when id in (pg_temp.person(2),pg_temp.person(5)) then 'male' else 'female' end
 where id between pg_temp.person(1) and pg_temp.person(5);
insert into public.friendships(user_a,user_b,level)
select pg_temp.person(1),pg_temp.person(i),case when i = 2 then 'partner' else 'friend' end from generate_series(2,5) i;
insert into public.friendships(user_a,user_b,level) values(pg_temp.person(2),pg_temp.person(3),'friend');
insert into public.wallpaper_commands(id,sender_id,recipient_id,target,storage_path,mime,width,height,bytes,sha256,mode,sequence,expires_at)
values(pg_temp.person(9),pg_temp.person(1),pg_temp.person(2),'home','test/image.webp','image/webp',100,100,100,repeat('a',64),'ask',1,now()+interval '1 hour');
set local role authenticated;
select pg_temp.login(1);
select is(public.send_relationship_invite(pg_temp.person(5),'partner','Girlfriend')->>'status','girlfriend_requires_female','girlfriend requires a female profile');
select is(public.send_relationship_invite(pg_temp.person(3),'partner','Girlfriend')->>'status','pending','invite while partnered with a man');
select is(public.send_relationship_invite(pg_temp.person(4),'partner','Girlfriend')->>'status','pending','concurrent invites to women');
select pg_temp.login(2);
select is(public.send_relationship_invite(pg_temp.person(3),'partner','Girlfriend')->>'status','already_partnered','male profile has a single partner');
select is((select count(*) from public.activity where kind='girlfriend_added'),0::bigint,'boyfriend receives nothing before acceptance');
select pg_temp.login(3);
select is(public.respond_relationship_invite((select subject_id from public.activity where kind='relationship_invite'),true)->>'status','accepted','first girlfriend accepts');
select pg_temp.login(4);
select is(public.respond_relationship_invite((select subject_id from public.activity where kind='relationship_invite'),true)->>'status','accepted','second girlfriend accepts');
select pg_temp.login(2);
select is((select count(*) from public.activity where kind='girlfriend_added' and actor_id=pg_temp.person(1)),2::bigint,'boyfriend receives one notice for each acceptance');
select pg_temp.login(3);
select is((select count(*) from public.activity where kind='girlfriend_added'),0::bigint,'other girlfriend receives no notice');
select is(public.update_wallpaper_feedback(pg_temp.person(9),'react','👍')->>'status','unavailable','other friend cannot react');
select pg_temp.login(2);
select is(public.update_wallpaper_feedback(pg_temp.person(9),'everyone')->>'status','unavailable','receiver cannot remove wallpaper for both');
select is(public.update_wallpaper_feedback(pg_temp.person(9),'react','👍')->>'status','ok','receiver reacts');
select pg_temp.login(1);
select is(public.wallpaper_feedback()->pg_temp.person(9)::text->>'theirs','👍','sender sees reaction');
select pg_temp.login(2);
select is(public.update_wallpaper_feedback(pg_temp.person(9),'me')->>'status','ok','receiver hides own copy');
select pg_temp.login(1);
select is(public.wallpaper_feedback()->pg_temp.person(9)::text->>'hidden','false','sender keeps a copy');
select is(public.update_wallpaper_feedback(pg_temp.person(9),'everyone')->>'status','ok','sender can remove both copies');
select is(public.wallpaper_feedback()->pg_temp.person(9)::text->>'hidden','true','sender copy now hidden');
select is(public.set_gender('male')->>'status','multiple_partners','profile change also respects the single-partner limit');
select * from finish();
rollback;
