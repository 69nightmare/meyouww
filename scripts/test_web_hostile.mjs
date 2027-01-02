// Names, messages and everything else other people write are words, never page code. Every text that reaches the
// website here tries to become an element, an attribute or a script; none may.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const bad=w=>w+'"\'><img src=x data-pwn onerror="window.pwned=1"><script data-pwn>window.pwned=1</script>${1}</textarea></style>'
const me={id:id(1),display_name:bad('Me'),username:'sample',is_adult:true,gender:'female',avatar_path:null,nickname:bad('Nick')}
const mira={id:id(2),display_name:bad('Mira'),username:bad('mirai'),level:'partner',label:bad('girlfriend'),since:'2026-01-01T00:00:00Z',bio:bad('bio'),nickname:bad('My')},jay={id:id(3),display_name:bad('Jay'),username:bad('jay'),level:'friend',label:null,since:'2026-01-01T00:00:00Z'}
const errors=[],seen=new Set();let ident;const rows={[mira.id]:[],[jay.id]:[]},at='2027-01-02T09:00:00Z'
try{
 const c=await b.newContext({serviceWorkers:'block',locale:'en-US',timezoneId:'Asia/Kolkata',viewport:{width:1280,height:900}}),p=await c.newPage();p.setDefaultTimeout(8000)
 p.on('pageerror',e=>errors.push(e.message));p.on('dialog',d=>d.dismiss());await p.clock.setFixedTime(new Date('2027-01-02T10:00:00Z'))
 await p.addInitScript(()=>{localStorage['mw-motion']='off';localStorage['mw-sky']='day';const look=()=>{for(const e of document.querySelectorAll('[data-pwn],[onerror],a[href^="javascript:" i],iframe[srcdoc]'))(window.found||=[]).push(e.outerHTML.slice(0,160))};new MutationObserver(look).observe(document,{childList:true,subtree:true,attributes:true})})
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}));await p.route('https://api.github.com/**',r=>r.fulfill({json:{tag_name:bad('v9.9.9'),body:bad('notes'),assets:[]}}))
 await p.route('https://*.supabase.co/**',async r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};seen.add(name);let json=[]
  if(name==='profiles')json=[me];if(name==='list_friends')json=[mira,jay];if(name==='web_timezone')json='Asia/Kolkata';if(['web_inbox','wallpaper_feedback'].includes(name))json={};if(name==='unread_activity_count')json=3;if(name==='set_presence')json={status:'ok'}
  const other=(n,w)=>({id:id(n),display_name:bad(w),username:bad(w),level:'friend',label:bad(w),avatar_path:null})
  if(name==='list_friend_requests')json={incoming:[{id:id(6),user:other(4,'Asker'),note:bad('hello'),created_at:at}],outgoing:[{id:id(7),user:other(5,'Asked'),created_at:at}]};if(name==='list_blocked')json=[other(4,'Blocked')]
  if(/group/.test(name))json=[{id:id(4),group_id:id(4),conversation_id:id(4),name:bad('Group'),title:bad('Group'),role:'admin',emoji:bad('x'),members:[{user_id:mira.id,name:bad('Member'),display_name:bad('Member'),role:bad('member')}]}]
  if(name==='list_activity')json=['friend_request','friend_accepted','relationship_invite','wallpaper_request','alarm_request','event_invite',bad('something_new')].map((kind,i)=>({id:id(i+1),kind,actor:other(4,'Actor'),payload:{title:bad('title'),label:bad('label'),note:bad('note')},created_at:at,read:i>3}))
  if(name==='list_events')json=[0,1].map(i=>({id:id(i+5),title:bad('Dinner'),place:bad('place'),location:bad('place'),note:bad('note'),notes:bad('note'),description:bad('note'),emoji:bad('x'),color:bad('red'),tone:bad('pink'),kind:bad('plan'),starts_at:'2027-01-02T1'+i+':00:00Z',ends_at:'2027-01-02T1'+i+':30:00Z',date:'2027-01-02',all_day:false,owner_id:mira.id,owner:other(2,'Owner'),my_status:'going',remind_minutes:null,participants:[{...other(3,'Guest'),user_id:jay.id,status:'going'}]}))
  if(name==='list_my_alarms'||name==='list_sent_alarms')json=['accepted','pending'].map((status,i)=>({id:id(i+8),title:bad('Wake up'),message:bad('message'),ring_at:'2027-01-03T01:30:00Z',repeat_days:3,status,to_me:name==='list_my_alarms',mine:false,from:other(2,'Mira'),sender:other(2,'Mira'),recipient:other(3,'Jay'),person:other(3,'Jay'),zone:'Asia/Kolkata'}))
  if(name==='peer_presence')json={status:'ok',online:true,mood:bad('mood')};if(name==='call_command')json={state:'ok',items:[{id:id(9),created:at,outgoing:false,video:true,state:bad('ended'),seconds:61}]}
  const cycle={owner_id:jay.id,owner:other(3,'Jay'),display_name:bad('Jay'),name:bad('Jay'),cycle_days:28,period_days:5,days:['2026-12-20','2026-12-21','2026-11-22','2026-11-23'].map(day=>({day,marked_by:mira.id}))}
  if(name==='cycle_get')json={mine:!a.p_owner,...cycle};if(name==='cycle_shared_with_me')json=[cycle];if(name==='cycle_diary')json={goal:'cycle',since:null,extras:{},logs:[{day:'2026-12-30',flow:bad('light'),symptoms:[bad('tired'),'tired'],moods:[bad('happy')],sex:[bad('none')],note:bad('Diary'),temperature:36.6,weight:60}]}
  if(name==='get_contact_permissions')json={status:'ok',permissions:{version:3,wallpaper_mode:bad('ask'),wallpaper_lock:true,wallpaper_home:true,doodle_wallpapers:true,receipts:true,alarm_requests:true,alarm_auto:true,ringer_allowed:false,wallpaper_daily_limit:5}}
  if(name==='call_times')json={status:'ok',seconds:5000,longest:4000,voice:2,video:bad('1'),months:[['2026-12',100],['2027-01',4900]]}
  if(name==='together_state')json={status:'ok',mine:true,theirs:true,everyone:true,my_phone_ok:false,their_phone_ok:true,now:false,times:[['2027-01-01T10:00:00Z','2027-01-01T12:00:00Z']]};if(name==='together_all')json={status:'ok',everyone:true,friends:[{id:jay.id,mine:true,theirs:true,seconds:500,last:at},{id:mira.id,mine:true,theirs:true,seconds:7200,last:at}]}
  if(name==='web_chat'){if(a.op==='enroll'){ident={...a.arg,owner:me.id};json={ok:true}}if(a.op==='keys')json=[ident,{...ident,owner:mira.id,device:'d2'}];if(a.op==='read'){const list=rows[a.peer]||[];json=a.arg.stamp===String(list.length)?{same:true}:{rows:list,stamp:String(list.length)}}if(a.op==='send')json={ok:true}}
  r.fulfill({json,headers}).catch(()=>{})
 })
 const site='http://127.0.0.1:4173/';await p.goto(site+'privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
 await p.goto(site);await p.waitForSelector('.morning');for(let i=0;i<60&&!ident;i++)await p.waitForTimeout(100);assert.ok(ident,'the browser has its keys')
 const mark=anchor=>({marks:[{anchor,sticker:bad('whity:hi'),color:bad('#f00'),x:bad('1'),y:.5,size:bad('2'),points:[[0,0],[9,9]]},{anchor,color:'#ff0000',width:3,points:[0,0,40,40]}]})
 const all=[{text:bad('Hello')},{text:'https://example.com/"onmouseover="window.pwned=1 javascript:window.pwned=1 http://a.b/\'><img/src=x/data-pwn>'},{text:bad('Answer'),reply:bad('Before'),replyId:bad('x')},{poll:bad('Which?'),options:[bad('One'),bad('Two')]},{sticker:bad('whity:hi')},{sticker:'whity:hi',text:bad('with words')},
  {photo:bad('data:image/png;base64,'),text:bad('photo')},{art:bad('data:image/png;base64,AAAA'),anchor:bad('00000000')},{art:'data:image/png;base64,AAAA"><img src=x data-pwn>'},{audio:bad('data:audio/ogg;base64,'),seconds:bad('3')},{media:'video',name:bad('film.mp4')},{media:bad('file'),name:bad('doc.pdf')},
  {drawing:mark('m:'+bad('x'))},{drawing:{marks:bad('marks')}},{drawing:mark('end'),side:bad('left')},{text:{toString:bad('odd')}},{text:42},{text:['a',{}]},{text:null,reply:{a:1},replyId:7},{sticker:{}},{sticker:[['whity:hi']]},{poll:{},options:{length:9}},{poll:bad('Odd'),options:[{},null,7]},{photo:{startsWith:1}},{audio:[]},{art:{}},{drawing:null},{drawing:7},{drawing:{marks:[null,7,[],{anchor:{}},{anchor:'end',points:'no',sticker:{}}]}},{media:{},name:{}},{kind:bad('call'),call:bad('call')}]
 let n=0;for(const who of [mira,jay])for(const content of all){const m='00000000-1111-4111-8111-'+String(++n).padStart(12,'0'),pay=await p.evaluate(async([c,m,by,t])=>(await import('/boxes.mjs')).seal(c,m,by,[t]),[content,m,who.id,{device:ident.device,pub:ident.pub}]);rows[who.id].push({id:m,iv:pay.iv,box:pay.box,key:pay.keys[ident.device],by:who.id,at:new Date(Date.parse(at)+n*3e4).toISOString(),votes:{[mira.id]:0},reactions:{[mira.id]:bad('❤️')},pinned:n===1})}
 const visited=[],clean=async where=>{await p.waitForTimeout(250);visited.push(where);assert.deepEqual(await p.evaluate(()=>[window.pwned||0,...new Set(window.found||[])]),[0],where)}
 const inside=q=>p.locator(q).first(),go=async(q,where,wait)=>{await inside(q).click({force:true});if(wait)await p.waitForSelector(wait);await clean(where)}
 await clean('home')
 await go('[data-act="people"],[data-act="tab:people"],[data-act="go:people"]','people');await go('#page [data-act="open:'+mira.id+'"]','a friend','#sheet[open]')
 await go('#sheet [data-act=together]','time together','.tg-hero');
 const shut=()=>p.evaluate(()=>{for(const d of document.querySelectorAll('dialog[open]'))d.close()})
 for(const who of [mira,jay]){await shut();await go('[data-act="home"]','home');await go('[data-act="chat"]','chats');const row=p.locator('[data-act="room:'+who.id+'"]').first();await row.waitFor();await row.click({force:true});await p.waitForSelector('.timeline .bubble');await clean('chat')
  assert.match(await p.locator('.timeline').innerText(),/Hello"'><img src=x data-pwn/,'words stay words');await go('.timeline .bubble [data-act^=actions]','a message','#sheet[open]');await shut()}
 // The pages a script opens more simply than a finger.
 for(const where of ['their calls','their bond']){
  await shut();await p.evaluate(async([w,f,n])=>{const m=await import('/contact.mjs');return w==='their calls'?m.callsWith(f,f.display_name):m.bond(f,{go(){},refresh(){},startCall(){}})},[where,mira]);await clean(where)}
 for(const where of ['calendar','cycle','draw','calls','stickers','alarms','inbox','settings','people','home']){await shut();await go('[data-act="'+where+'"]',where);assert.equal((await p.locator('#page').innerText()).match(/.*(Cannot read|undefined|is not a|not iterable).*/)?.[0],undefined,where+' opens')}
 assert.deepEqual(errors,[]);console.log('Hostile words stay words: '+[...new Set(visited)].join(', '))
}finally{await b.close()}
