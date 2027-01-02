// Whity to pet, and the two loading screens, against fixtures. No account is used.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),site='http://127.0.0.1:4173',id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},mira={id:id(2),display_name:'Mira',username:'mira',level:'partner'}
let there={online:true,in_chat:true,typing:false}
const errors=[],day=new Date('2026-12-10T12:00:00Z')
async function open({width=1280,height=860,at=day,sky='day',motion='',load,touch}={}){
 const context=await b.newContext({viewport:{width,height},locale:'en-US',timezoneId:'UTC',hasTouch:!!touch}),p=await context.newPage();p.setDefaultTimeout(8000);p.on('pageerror',e=>errors.push(e.message))
 await p.clock.setFixedTime(at)
 await p.addInitScript(([sky,motion,load])=>{localStorage['mw-sky']=sky;if(motion)localStorage['mw-motion']=motion;const random=Math.random;let first=load!=null;Math.random=()=>first?(first=false,load):random()},[sky,motion,load])
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await p.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}
  if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};let json=[]
  if(name==='profiles')json=[me]
  if(name==='list_friends')json=[mira]
  if(name==='web_timezone')json='UTC'
  if(['web_inbox','wallpaper_feedback'].includes(name))json={}
  if(name==='unread_activity_count')json=0
  if(name==='set_presence'||/^create_/.test(name))json={status:'ok'}
  if(name==='peer_presence')json={status:'ok',...there}
  if(name==='open_conversation')json={conversation_id:id(7)}
  if(name==='web_chat')json=a.op==='enroll'?{ok:true}:a.op==='read'?{rows:[],stamp:1,removed:[]}:[]
  if(name==='call_command')json={state:'unavailable',items:[]}
  r.fulfill({json,headers}).catch(()=>{})
 })
 const signIn=async()=>{await p.goto(site+'/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id);await p.goto(site);await p.waitForSelector('.morning .pet');await p.waitForSelector('#splash',{state:'detached'})}
 const state=()=>p.evaluate(u=>JSON.parse(localStorage['mw-pet:'+u]),me.id),doing=(name,q='.pet')=>p.waitForSelector(q+'[data-doing='+name+']')
 return {p,context,signIn,state,doing,go:tab=>p.evaluate(t=>document.querySelector('#rail [data-act='+t+']').click(),tab)}
}
try{
 // One of two loading screens, at random.
 for(const [load,shown,hidden] of [[.1,'.pile','.word'],[.9,'.word','.pile']]){
  const {p,context}=await open({load,sky:'gold'});let go;const held=new Promise(ok=>go=ok);await context.route('**/world.mjs',async r=>{await held;r.continue().catch(()=>{})})
  await p.goto(site,{waitUntil:'commit'});await p.waitForSelector('#splash '+shown);assert.equal(await p.locator('#splash '+hidden).isVisible(),false)
  if(shown==='.word'){
   assert.equal(await p.locator('#splash .letters').textContent(),'meyouww');assert.equal(await p.locator('#splash .busy').isVisible(),false)
   await p.waitForFunction(()=>document.querySelector('#splash .word img').naturalWidth&&document.querySelector('#splash .letters i').getAnimations().length)
   if(shots){await p.waitForTimeout(700);await p.screenshot({path:shots+'/load-word.png'})}
   // On a slow connection it says so, on this one too.
   await p.waitForSelector('#splash .busy',{timeout:9000});assert.match(await p.locator('#splash .busy').textContent(),/slow/);if(shots)await p.screenshot({path:shots+'/load-word-slow.png'})
  }
  go();await p.waitForSelector('#splash',{state:'detached'});await p.waitForSelector('#auth [type=email]');await context.close()
 }
 console.log('Both loading screens passed')
 // On Christmas Day Whity greets everyone for three seconds, moving or still, and the day after it is as before.
 const waits=[]
 for(const [at,motion] of [['2026-12-25T09:00:00Z',''],['2026-12-25T21:00:00Z','off'],['2026-12-26T09:00:00Z','']]){
  const {p,context}=await open({at:new Date(at),motion,load:.1,...(motion?{}:{width:393,height:852})}),xmas=at.includes('-25')
  await p.goto(site,{waitUntil:'commit'});await p.waitForSelector('#splash');const t=Date.now()
  assert.equal(await p.locator('#splash .wish').isVisible(),xmas);assert.equal(await p.locator('#splash .pile').isVisible(),!xmas)
  if(xmas){assert.match(await p.locator('#splash .wish').textContent(),/Happy Kusurimas!/);await p.waitForTimeout(1500);assert.equal(await p.evaluate(()=>getComputedStyle(document.querySelector('.santa')).opacity),'1');if(shots)await p.screenshot({path:shots+'/wish-'+(motion||'phone')+'.png'})}
  await p.waitForSelector('#splash'+(motion?'':'.gone'),{state:motion?'detached':'attached'});waits.push(Date.now()-t);await p.waitForSelector('#splash',{state:'detached'});await p.waitForSelector('#auth [type=email]');await context.close()
 }
 // Snow over every page in its season: in front, never in the way, gone with motion on Calm and out of season.
 for(const [at,motion,want] of [['2026-12-01T09:00:00Z','',true],['2027-02-28T09:00:00Z','',true],['2026-12-27T09:00:00Z','calm',false],['2027-03-01T09:00:00Z','',false],['2026-11-30T09:00:00Z','',false]]){
  const {p,context,signIn}=await open({at:new Date(at),motion,width:393,height:852});await signIn()
  const s=await p.evaluate(async()=>{const w=document.querySelector('#snow');if(!w)return null;const f=[...w.children],y=()=>f.map(i=>i.getBoundingClientRect().top),a=y();await new Promise(ok=>setTimeout(ok,400));const b=y();return {shown:w.getBoundingClientRect().height>0,fell:b.filter((v,i)=>v>a[i]).length,seen:b.filter(v=>v>0&&v<innerHeight).length,under:!!document.elementFromPoint(196,420).closest('#snow'),wide:document.documentElement.scrollWidth}})
  if(want)assert.ok(s.shown&&s.fell>=36&&s.seen>=34&&!s.under&&s.wide===393,JSON.stringify(s));else assert.ok(!s?.shown,at)
  if(shots&&want)await p.screenshot({path:shots+'/snow-'+at.slice(5,10)+'.png'})
  await context.close()
 }
 console.log('Snow passed')
 // It lies on cards, rooms and bars. A swipe sweeps it off there and nowhere else, buttons work under it, and it gathers again.
 {
  const {p,context,signIn,go}=await open({at:new Date('2026-12-25T09:00:00Z'),width:393,height:852,touch:true});await signIn();await p.waitForSelector('#page section>.snowpile')
  const cards=()=>p.evaluate(()=>[...document.querySelectorAll('#page :is(section,.tile)')].filter(s=>s.querySelector(':scope>.snowpile')).map(s=>{const c=s.querySelector(':scope>.snowpile'),r=c.getBoundingClientRect(),h=s.getBoundingClientRect(),d=c.getContext('2d').getImageData(0,0,c.width,c.height).data,cols=[0,0,0,0];for(let i=3;i<d.length;i+=4)if(d[i]>200)cols[Math.min(3,Math.floor((i>>2)%c.width/c.width*4))]++;return {cols,x:h.left,y:h.top,w:h.width,on:Math.abs(r.left-h.left)<2&&r.top<h.top&&r.bottom>h.top}}))
  const was=await cards();assert.ok(was.length>=3&&was.every(c=>c.on&&c.cols.every(n=>n>60)),JSON.stringify(was));if(shots)await p.screenshot({path:shots+'/pile-web-1.png'})
  const c=await context.newCDPSession(p),q=was[0],touch=(type,x,y)=>c.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[{x,y}]})
  await touch('touchStart',q.x+6,q.y+4);for(let i=1;i<=14;i++){await touch('touchMove',q.x+6+i*q.w*.45/14,q.y+4);await p.waitForTimeout(12)}
  assert.ok(await p.locator('#snow .puff').count(),'some of it flies');if(shots)await p.screenshot({path:shots+'/pile-web-2.png'});await touch('touchEnd')
  const now=await cards();assert.ok(now[0].cols[0]<was[0].cols[0]*.15&&now[0].cols[3]>was[0].cols[3]*.9&&now[1].cols.every((n,i)=>n>was[1].cols[i]*.9),JSON.stringify([was,now]))
  // The grey shapes shown while a page loads carry none.
  assert.equal(await p.evaluate(async()=>{const {ghosts}=await import('/ui.mjs'),page=document.querySelector('#page');page.insertAdjacentHTML('beforeend',ghosts);await new Promise(ok=>setTimeout(ok,150));const n=page.querySelectorAll('.ghosts .snowpile').length;page.querySelector('.ghosts').remove();return n}),0,'no snow on placeholders')
  // Drawn again, the page remembers what was swept.
  await go('calendar');await p.waitForSelector('.morning',{state:'detached'});await go('home');await p.waitForSelector('#page section>.snowpile');assert.ok((await cards())[0].cols[0]<was[0].cols[0]*.3,'swept stays swept')
  await p.waitForFunction(()=>!document.querySelector('.puff'));let grown=false;for(let i=0;i<16&&!grown;i++){await p.waitForTimeout(1000);grown=(await cards())[0].cols[0]>now[0].cols[0]}assert.ok(grown,'it gathers again')
  await go('chat');await p.waitForSelector('.closest-one>.snowpile,.roomlist>.contact');if(shots)await p.screenshot({path:shots+'/pile-web-3.png'})
  assert.ok(await p.evaluate(()=>{const r=document.querySelector('#rail').getBoundingClientRect();return [...document.querySelectorAll('#snow>.snowpile')].some(c=>{const b=c.getBoundingClientRect();return Math.abs(b.left-r.left)<2&&b.top<r.top&&b.bottom>r.top})}),'on the menu bar')
  await p.locator('.roomlist>.contact').last().tap();await p.waitForSelector('.thread .composer');await p.waitForFunction(()=>document.querySelectorAll('#snow>.snowpile:not([hidden])').length>=1);await p.waitForTimeout(700);assert.ok(await p.evaluate(()=>['.thread .compose-field'].every(q=>{const r=document.querySelector(q).getBoundingClientRect();return [...document.querySelectorAll('#snow>.snowpile:not([hidden])')].some(c=>{const b=c.getBoundingClientRect();return Math.abs(b.left-r.left)<1.5&&Math.abs(b.top+13-r.top)<1.5})})),'snow lies on the message box');if(shots)await p.screenshot({path:shots+'/pile-web-4.png'})
  await p.locator('.composer textarea').tap();assert.equal(await p.evaluate(()=>document.activeElement.tagName),'TEXTAREA')
  await p.evaluate(()=>{document.documentElement.dataset.motion='off'});assert.equal(await p.locator('.snowpile:visible').count(),0);await context.close()
 }
 {
  // The swept snow rolls into a ball under the finger. Let go, it stays on the snowy edge below, and three of them make a snowman there.
  const {p,context,signIn,go}=await open({at:new Date('2027-01-20T09:00:00Z'),width:393,height:852,touch:true});await signIn();await p.waitForSelector('#page section>.snowpile')
  const c=await context.newCDPSession(p),touch=(type,x,y)=>c.send('Input.dispatchTouchEvent',{type,touchPoints:type==='touchEnd'?[]:[{x,y}]}),kept=()=>p.evaluate(()=>JSON.parse(localStorage['mw-snowmen']||'[]').map(m=>[m.place,m.balls.length,m.hat,m.scarf]))
  const cards=()=>p.evaluate(()=>[...document.querySelectorAll('#page :is(section,.tile)')].filter(e=>e.querySelector(':scope>.snowpile')).map(e=>{const r=e.getBoundingClientRect();return [r.left,r.top,r.width]}).filter(r=>r[1]>60&&r[1]<700&&r[2]>300)),pic=async n=>{if(shots)await p.screenshot({path:shots+'/'+n+'.png'})}
  const walk=async points=>{for(const [i,[x,y]] of points.entries()){await touch(i?'touchMove':'touchStart',x,y);if(i)await p.waitForTimeout(12)}},line=(a,b,n)=>Array.from({length:n+1},(_,i)=>[a[0]+(b[0]-a[0])*i/n,a[1]+(b[1]-a[1])*i/n]),quiet=async()=>assert.equal(await p.locator('.snowman .says:visible').count(),0)
  const e=await cards();assert.ok(e.length>=2);const url=p.url(),edge=k=>[e[k][0],e[k][1]],mid=k=>e[k][0]+e[k][2]/2
  await walk([...line([e[0][0]+24,e[0][1]-3],[e[0][0]+e[0][2]-36,e[0][1]-3],22),...line([e[0][0]+e[0][2]-36,e[0][1]-3],[mid(0),e[0][1]-3],10)]);assert.equal(await p.locator('#snow .snowball').count(),1,'a ball under the finger');await pic('man-web-1');await touch('touchEnd')
  // An easter egg: the first ball says nothing, and a tap only shakes it. Sweeping sideways never turns the browser back.
  await p.waitForSelector('#page section>.snowman.lone button');await p.waitForTimeout(500);assert.equal(p.url(),url);const first=await kept();assert.deepEqual(first.map(m=>m[1]),[1]);await quiet()
  const on=await p.evaluate(()=>{const s=document.querySelector('.snowman'),b=s.querySelector('button').getBoundingClientRect(),r=s.parentElement.getBoundingClientRect();return [b.bottom-r.top,b.left+b.width/2-r.left-r.width/2,!!document.elementFromPoint(b.left-6,b.top+8)?.closest('.snowman')]});assert.ok(Math.abs(on[0])<6&&Math.abs(on[1])<6&&!on[2],JSON.stringify(on));await pic('man-web-2')
  await p.getByRole('button',{name:'A snowball'}).tap();await p.waitForTimeout(300);assert.equal(await p.locator('.manpage').count(),0);assert.deepEqual(await kept(),first);await quiet()
  // Pushed on, it goes to another card.
  await walk(line([mid(0),e[0][1]-14],[mid(1)-60,e[1][1]-8],18));await pic('man-web-2b');await touch('touchEnd');await p.waitForFunction(()=>JSON.parse(localStorage['mw-snowmen']).length===1);await p.waitForSelector('.snowman.lone button');const second=await kept();assert.equal(second.length,1);assert.notEqual(second[0][0],first[0][0]);await p.waitForTimeout(300);await quiet()
  // After a restart it is still there. More snow from that card is his belly, and now he speaks.
  await p.reload();await p.waitForSelector('#page section>.snowpile');await p.waitForSelector('#splash',{state:'detached'});await p.waitForSelector('.snowman.lone button');await quiet()
  await walk(line([e[1][0]+24,e[1][1]-3],[e[1][0]+e[1][2]-36,e[1][1]-3],22));await touch('touchEnd');await p.waitForSelector('.snowman .says:not([hidden])');assert.match(await p.locator('.snowman .says').innerText(),/belly/);assert.deepEqual((await kept()).map(m=>m.slice(0,2)),[[second[0][0],2]]);await pic('man-web-3')
  const says=await p.locator('.snowman .says').boundingBox();assert.ok(says.x>=0&&says.x+says.width<=393,JSON.stringify(says))
  await p.evaluate(()=>{const all=JSON.parse(localStorage['mw-snowmen']);all[0].balls=[26,20,14];localStorage['mw-snowmen']=JSON.stringify(all)});await p.reload();await p.waitForSelector('.snowman:not(.lone) button');await p.waitForSelector('#splash',{state:'detached'});await pic('man-web-3b')
  await p.getByRole('button',{name:'Your snowman'}).tap();await p.waitForSelector('.manpage .hats');assert.equal(await p.locator('.manpage .hats button').count(),5)
  await p.getByRole('button',{name:'Santa hat'}).tap();await p.getByRole('button',{name:'Green scarf'}).tap();assert.deepEqual((await kept())[0].slice(2),['santa','green']);assert.equal(await p.locator('.manpage [aria-pressed=true]').count(),2)
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),393);await p.waitForTimeout(300);await pic('man-web-4')
  const saved=p.waitForEvent('download');await p.getByRole('button',{name:'Show him to someone'}).tap();assert.equal((await saved).suggestedFilename(),'snowman.png')
  await p.getByRole('button',{name:'Let him melt'}).tap();await p.waitForSelector('.snowman',{state:'detached'});assert.deepEqual(await kept(),[])
  // A crumb is only powder.
  await walk(line([e[1][0]+60,e[1][1]-3],[e[1][0]+72,e[1][1]-3],2));await touch('touchEnd');await p.waitForTimeout(900);assert.deepEqual(await kept(),[])
  // Scrolling past the snow clears some of it, and makes no ball.
  for(let k=0;k<4;k++){await p.evaluate(()=>{document.querySelector('#page').scrollTop=0});const x=e[1][0]+60+k*70;await walk(line([x,e[1][1]+40],[x,e[1][1]-40],8));await touch('touchEnd')}
  await p.waitForTimeout(900);assert.deepEqual(await kept(),[],'scrolling made a ball')
  // On the menu as well: past the last card, a ball lands there.
  await p.evaluate(()=>{document.querySelector('#page').scrollTop=0});const rail=await p.locator('#rail').boundingBox();await walk(line([rail.x+40,rail.y-3],[rail.x+rail.width-50,rail.y-3],22));await touch('touchEnd');await p.waitForSelector('#workspace>.snowman.onbar button');await go('chat');await p.waitForTimeout(900);await pic('man-web-6')
  assert.ok(await p.evaluate(()=>Math.abs(document.querySelector('.snowman.onbar button').getBoundingClientRect().bottom-document.querySelector('#rail').getBoundingClientRect().top)<6),'on the menu of every page')
  await context.close()
 }
 {
  // With a mouse there is nothing to lift: the ball drops when the sweeping stops. A ball that lies there is pushed with the button down.
  const {p,context,signIn}=await open({at:new Date('2027-02-10T09:00:00Z'),width:1280,height:860});await signIn();await p.waitForSelector('#page section>.snowpile')
  const kept=()=>p.evaluate(()=>JSON.parse(localStorage['mw-snowmen']||'[]')),e=await p.evaluate(()=>[...document.querySelectorAll('#page :is(section,.tile)')].filter(e=>e.querySelector(':scope>.snowpile')).map(e=>e.getBoundingClientRect()).filter(r=>r.width>300&&r.top<700).map(r=>[r.left,r.top,r.width]))
  await p.mouse.move(e[0][0]+30,e[0][1]-3);for(let i=1;i<=24;i++){await p.mouse.move(e[0][0]+30+i*(e[0][2]-90)/24,e[0][1]-3);await p.waitForTimeout(12)}assert.equal(await p.locator('#snow .snowball').count(),1)
  await p.waitForSelector('.snowman.lone button');await p.waitForTimeout(200);const was=(await kept())[0],b=await p.locator('.snowman button').boundingBox();assert.ok(Math.abs(b.y+b.height-e[0][1])<8,JSON.stringify([b,e[0]]))
  const to=[e[1][0]+e[1][2]/2,e[1][1]-12];await p.mouse.move(b.x+30,b.y+22);await p.mouse.down();for(let i=1;i<=20;i++){await p.mouse.move(b.x+30+(to[0]-b.x-30)*i/20,b.y+22+(to[1]-b.y-22)*i/20);await p.waitForTimeout(12)}await p.waitForTimeout(800);assert.equal(await p.locator('#snow .snowball').count(),1,'held as long as the button is');await p.mouse.up()
  await p.waitForSelector('.snowman.lone button');const now=await kept();assert.equal(now.length,1);assert.notEqual(now[0].place,was.place);if(shots)await p.screenshot({path:shots+'/man-web-5.png'})
  await context.close()
 }
 console.log('Rolling a snowman passed')
 console.log('Snow piles passed')
 assert.ok(waits[0]>2500&&waits[0]<4500&&waits[1]>2500&&waits[1]<4500&&waits[2]<2500,waits.join());console.log('Christmas greeting passed',waits)
 {
  const {p,context,signIn,state,doing,go}=await open();await signIn();await doing('watch')
  if(shots){await p.waitForTimeout(2200);await p.screenshot({path:shots+'/pet-home.png'})}
  const pet=p.locator('#page .stage .pet'),box=await pet.boundingBox()
  assert.equal((await state()).totalPets,0)
  // A tap makes her hop, lifts her mood and gets a hint. A stroke shuts her eyes. Six quick taps are too many.
  await pet.click();await doing('tap');assert.deepEqual([(await state()).totalPets,(await state()).mood],[1,71]);await p.waitForSelector('.stage .say:not([hidden])')
  assert.ok(await p.locator('#page .stage .pose').evaluate(e=>e.getAnimations().length),'her head moves with it');await doing('watch')
  const rub=async()=>{await p.mouse.move(box.x+20,box.y+80);await p.mouse.down();for(let i=0;i<6;i++)await p.mouse.move(box.x+(i%2?20:box.width-20),box.y+80,{steps:4});await p.mouse.up()}
  await rub();await doing('pet');const rubbed=await state(),strokes=rubbed.totalPets-1;assert.ok(strokes>=1&&rubbed.mood===71+3*strokes,'a stroke is a pet, and not a tap as well: '+JSON.stringify(rubbed));if(shots){await p.waitForTimeout(500);await p.screenshot({path:shots+'/pet-stroke.png'})}
  for(let i=0;i<6;i++)await pet.click({delay:0});await doing('dizzy')
  assert.equal(await pet.evaluate(e=>e.querySelector('.react').src.startsWith('blob:')),true)
  // Holding her opens her corner: a treat, then an outfit that days in a row unlocked.
  await p.evaluate(u=>{const k='mw-pet:'+u,s=JSON.parse(localStorage[k]);s.bestStreak=7;s.streak=7;s.mood=40;localStorage[k]=JSON.stringify(s)},me.id)
  await p.mouse.move(box.x+box.width/2,box.y+90);await p.mouse.down();await p.waitForSelector('#sheet .corner');await p.waitForTimeout(500);await p.mouse.up()
  assert.equal((await state()).mood,40,'letting go is not a tap');const corner=p.locator('#sheet .corner');assert.match(await corner.textContent(),/7 days in a row.*Cosy.*Treat jar · 3 of 6.*Today’s treat: (cookie|momo|ice cream|bone biscuit)/s)
  await corner.locator('[data-act=treat]').click();await doing('treat','.corner .pet');assert.deepEqual([(await state()).treats,(await state()).mood],[2,58]);assert.equal(await corner.locator('.snacks img').count(),2)
  assert.equal(await corner.locator('.wardrobe button:not([disabled])').count(),3);await corner.locator('[data-act="wear:party_hat"]').click();assert.equal((await state()).outfit,'party_hat')
  await p.waitForFunction(()=>[...document.querySelectorAll('.wear')].every(i=>!i.hidden&&i.naturalWidth&&i.src.endsWith('wear_party_hat.webp')))
  if(shots){await p.waitForTimeout(900);await p.locator('#sheet').screenshot({path:shots+'/pet-corner.png'})}
  // Closed again before she says something: she keeps it for later.
  await p.keyboard.press('Escape');await p.waitForSelector('#sheet:not([open])',{state:'attached'});await p.evaluate(u=>{const k='mw-pet:'+u,s=JSON.parse(localStorage[k]);s.talkedAt=0;localStorage[k]=JSON.stringify(s)},me.id);await p.waitForTimeout(1700);assert.equal((await state()).talkedAt,0,'nothing is said where nobody sees it')
  // The keyboard reaches her too.
  await p.waitForSelector('#sheet:not([open])',{state:'attached'});await pet.focus();const was=(await state()).totalPets;await p.keyboard.press('Enter');await p.waitForFunction(([u,n])=>JSON.parse(localStorage['mw-pet:'+u]).totalPets===n+1,[me.id,was])
  console.log('Petting, treats and outfits passed')
  // She sits in Chats, and peeks over the message box while they have the chat open.
  await go('chat');await p.waitForSelector('.roomlist .contact');await p.locator('.roomlist [data-act="room:'+mira.id+'"]').click();await p.waitForSelector('.peek .pet');assert.match(await p.locator('.peek .pet').getAttribute('aria-label'),/Mira has this chat open/)
  if(shots){await p.waitForTimeout(900);await p.screenshot({path:shots+'/pet-chat.png'})}
  // In the right corner, above the message box. She types on what they use, and is gone when they are.
  // Measured once she has slid into place.
  const corner2=()=>p.evaluate(async()=>{await Promise.all([document.querySelector('.peek'),document.querySelector('.typist')].filter(Boolean).flatMap(e=>e.getAnimations()).map(a=>a.finished.catch(()=>{})));const r=q=>document.querySelector(q)?.getBoundingClientRect(),t=r('.timeline'),c=r('.composer'),w=r('.peek .pet, .peek .typist img');return w&&{right:t.right-w.right,over:w.bottom-c.top,left:w.left-t.left,w:t.width}})
  let at=await corner2();assert.ok(at.right<60&&at.left>at.w/2&&at.over<20,'right corner '+JSON.stringify(at))
  there={online:true,in_chat:true,typing:true,typing_on:'web'};await p.waitForSelector('.typist.web img[src*=laptop][alt="Mira is typing on the web"]');await p.waitForFunction(()=>document.querySelector('.typist img').naturalWidth);at=await corner2();assert.ok(at.right<60&&at.left>at.w/2);assert.equal(await p.locator('.peek .pet').count(),0);if(shots){await p.waitForTimeout(500);await p.screenshot({path:shots+'/type-web.png'})}
  there={online:true,in_chat:true,typing:true,typing_on:'phone'};await p.waitForSelector('.typist.phone img[src*=phone_typing][alt="Mira is typing on their phone"]');await p.waitForFunction(()=>document.querySelector('.typist img').naturalWidth);assert.equal(await p.locator('.typist .typing-dots').count(),0,'her own bubble has the dots');at=await corner2();assert.ok(at.right<60&&at.left>at.w/2&&at.over<20,'phone corner '+JSON.stringify(at));if(shots){await p.waitForTimeout(500);await p.screenshot({path:shots+'/type-phone.png'})}
  there={online:true,in_chat:false,typing:false};await p.waitForFunction(()=>!document.querySelector('.peek').childElementCount);there={online:true,in_chat:true,typing:false};await p.waitForSelector('.peek .pet',{timeout:9000})
  // Hidden in Profile, she is gone everywhere until she is brought back.
  await go('settings');await p.locator('.switch:has([name=petted])').click();assert.equal((await state()).shown,false);await go('home');await p.waitForSelector('.morning');assert.equal(await p.locator('#page .stage .pet').isVisible(),false)
  await go('settings');await p.locator('.switch:has([name=petted])').click()
  // On other pages she comes by now and then.
  await p.evaluate(u=>{const k='mw-pet:'+u,s=JSON.parse(localStorage[k]);s.talkedAt=0;s.talksToday=0;localStorage[k]=JSON.stringify(s)},me.id)
  await go('alarms');await p.waitForSelector('.visit .say:not([hidden])').catch(async e=>{throw Error(e.message+JSON.stringify([await state(),await p.evaluate(()=>[document.hidden,document.querySelector('#sheet').open,document.querySelector('#page').dataset.view,document.activeElement.outerHTML.slice(0,200)])]))});if(shots){await p.waitForTimeout(600);await p.screenshot({path:shots+'/pet-visit.png'})}
  await p.locator('.visit .say').click();await p.waitForSelector('.visit',{state:'detached'});await context.close()
  console.log('Chats, hiding and visits passed')
 }
 {
  // On a phone at night on Christmas Eve: asleep, in her Santa hat, and nothing moves with motion off.
  const {p,context,signIn,state,doing,go}=await open({width:390,height:844,at:new Date('2026-12-24T22:30:00Z'),sky:'night',motion:'off',touch:true});await signIn();await doing('sleepy')
  await p.waitForSelector('.stage .wear[src$="wear_santa_hat.webp"]');await p.waitForSelector('.stage .say:has-text("Christmas Eve")')
  assert.match(await p.locator('#page .stage .react').getAttribute('src'),/sleepy_still/);assert.equal(await p.locator('#page .stage .pose').evaluate(e=>e.getAnimations().length),0)
  if(shots)await p.screenshot({path:shots+'/pet-phone.png'})
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),390);await p.locator('#page .stage .pet').tap();await doing('tap');assert.equal((await state()).totalPets,1);await doing('sleepy')
  // The menu floats over the page. What is last on it still comes out from under it, and so does the button for a plan.
  const under=await p.evaluate(()=>{const page=document.querySelector('#page'),menu=document.querySelector('#rail').getBoundingClientRect(),plan=document.querySelector('.fab').getBoundingClientRect();page.scrollTop=1e6;const last=document.querySelector('.recent-list').closest('section').getBoundingClientRect();return [page.getBoundingClientRect().bottom,innerHeight-menu.bottom>=8,plan.bottom<=menu.top,last.bottom<=menu.top]})
  assert.deepEqual(under,[844,true,true,true])
  await go('chat');await p.waitForSelector('.roomlist .contact');if(shots){await p.waitForTimeout(400);await p.screenshot({path:shots+'/pet-phone-chats.png'})}
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),390);await context.close()
  console.log('Phone, festival and motion off passed')
 }
 assert.deepEqual(errors,[])
}finally{await b.close()}
