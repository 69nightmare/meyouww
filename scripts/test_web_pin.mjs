// Holding a chat or a message to pin it, against fixtures. No account is used.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
let inbox={}
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),site='http://127.0.0.1:4173',id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},people=['Mira','Riya','Asha','Kabir','Neel'].map((n,i)=>({id:id(i+2),display_name:n,username:n.toLowerCase(),level:'friend'})),errors=[],calls=[]
const at=n=>new Date(Date.parse('2026-12-23T10:00:00Z')-n*36e5).toISOString()
async function open({touch,width=393,height=852}={}){
 const context=await b.newContext({viewport:{width,height},hasTouch:!!touch,isMobile:!!touch,locale:'en-US',timezoneId:'UTC'}),p=await context.newPage();p.setDefaultTimeout(8000);p.on('pageerror',e=>errors.push(e.message))
 await p.addInitScript(()=>{localStorage['mw-sky']='day';localStorage['mw-motion']='calm'})
 let sealed
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await p.route('https://*.supabase.co/**',async r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}
  if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};let json=[]
  if(name==='profiles')json=[me]
  if(name==='list_friends')json=people
  if(name==='web_timezone')json='UTC'
  if(name==='web_inbox')json=inbox
  if(name==='wallpaper_feedback')json={}
  if(name==='unread_activity_count')json=0
  if(name==='set_presence'||name==='peer_presence')json={status:'ok'}
  if(name==='chat_previews')json=people.map((x,i)=>({peer:x.id,by:mineLast?me.id:x.id,at:mineLast?'2026-12-26T09:00:00Z':at(i+1)}))
  if(name==='message_pins'){calls.push({pinned:[a.p_peer,a.p_group,a.p_message,a.p_on]});for(const m of rows)if(m.id===a.p_message)m.pinned=a.p_on;version++}
  if(name==='web_chat'){
   calls.push(a);json=[]
   if(a.op==='marks')json=a.peer?(marks[a.peer]||[]):Object.entries(marks).flatMap(([,l])=>l)
   if(a.op==='mark')json={ok:true}
   if(a.op==='enroll'){sealed=a.arg;json={ok:true}}
   if(a.op==='read'){
    if(!boxed)boxed=await p.evaluate(async([list,device])=>{const {seal}=await import('/boxes.mjs');return Promise.all(list.map(async m=>{const s=await seal(m.content,m.id,m.by,[device]);return {id:m.id,by:m.by,at:m.at,iv:s.iv,box:s.box,key:s.keys[device.device]}}))},[rows,{...sealed}]).catch(()=>null)
    if(!boxed)return
    json={stamp:version,removed:[],rows:boxed.map((x,i)=>({...x,native:!!rows[i].native,pinned:rows[i].pinned,reactions:{},votes:{}}))}
   }
  }
  if(name==='call_command')json={state:'unavailable',items:[]}
  r.fulfill({json,headers}).catch(()=>{})
 })
 await p.goto(site+'/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
 await p.goto(site);await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'})
 const names=()=>p.evaluate(()=>[...document.querySelectorAll('.roomlist .contact')].map(e=>[e.getBoundingClientRect().top,e.querySelector('strong').textContent]).sort((x,y)=>x[0]-y[0]).map(x=>x[1]))
 // A real finger, through the browser's own touch input.
 const cdp=touch&&await context.newCDPSession(p)
 const hold=async(q,ms=700,by=0)=>{await p.locator(q).first().evaluate(e=>e.scrollIntoView({block:'center'}));await p.waitForTimeout(120);const box=await p.locator(q).first().boundingBox(),x=box.x+box.width/2,y=box.y+box.height/2,point=(dx=0,dy=0)=>[{x:x+dx,y:y+dy}];await cdp.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:point()});if(by)for(let i=1;i<6;i++){await cdp.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:point(0,by*i/5)});await p.waitForTimeout(20)};await p.waitForTimeout(ms);await cdp.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});await p.waitForTimeout(150)}
 return {p,context,names,hold,go:t=>p.evaluate(t=>document.querySelector('#rail [data-act='+t+']').click(),t)}
}
let mineLast=false,version=1,boxed,marks={}
let rows=[{id:id(7),by:id(2),at:at(3),content:{text:'Dinner at 8?'},pinned:false},{id:id(8),by:me.id,at:at(2),content:{text:'Yes! See you there'},pinned:false}]
const room=n=>'.roomlist [data-act="room:'+people[n].id+'"]',shut=p=>p.waitForFunction(()=>!document.querySelector('#sheet').open)
try{
 {
  const {p,context,names,hold,go}=await open({touch:true});await go('chat');await p.waitForFunction(()=>[...document.querySelectorAll('.roomlist time')].filter(t=>t.textContent).length>=5)
  assert.deepEqual((await names()).filter(n=>n!=='My notes'),['Mira','Riya','Asha','Kabir','Neel'])
  // Holding opens the menu, and letting go doesn't open the chat.
  await hold(room(3));await p.waitForSelector('#sheet .held-menu');assert.equal(await p.locator('#page.opened').count(),0);if(shots){await p.waitForTimeout(400);await p.screenshot({path:shots+'/pin-menu.png'})}
  await p.locator('#sheet [data-act=pin]').tap();await shut(p);assert.equal((await names())[0],'Kabir');assert.ok(await p.locator(room(3)+' .pin-mark').isVisible())
  // A scroll or a quick tap is not a hold.
  await hold(room(1),600,60);await p.waitForTimeout(200);assert.equal(await p.locator('#sheet[open]').count(),0)
  // The menu appears under the finger. Lifting it presses nothing there.
  for(const n of [4,2]){await hold(room(n));await p.waitForTimeout(150);assert.ok(await p.locator('#sheet[open] [data-act=pin]:has-text("Pin chat")').isVisible(),'lifting the finger pressed something');await p.waitForTimeout(250);await p.locator('#sheet [data-act=pin]').tap();await shut(p)}
  assert.deepEqual((await names()).slice(0,3),['Asha','Kabir','Neel'],'pinned chats keep their own order, newest first')
  await hold(room(1));await p.locator('#sheet [data-act=pin]').tap();await p.waitForSelector('#toast:has-text("up to 3 chats")');await p.locator('#sheet [data-act=close]').tap()
  if(shots){await p.waitForTimeout(4900);await p.screenshot({path:shots+'/pin-list.png'})}
  // Still there after a reload, and unpinned the same way.
  await p.reload();await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'});await go('chat');await p.waitForSelector(room(3)+'.pinned');await hold(room(3));await p.locator('#sheet [data-act=pin]:has-text("Unpin")').tap();await shut(p);assert.equal(await p.locator('.roomlist .pinned').count(),2)
  // A pin left by someone who is no longer a friend takes no place.
  await p.evaluate(([k,gone])=>{const l=JSON.parse(localStorage[k]);localStorage[k]=JSON.stringify([gone,...l])},['mw-pins:'+me.id,id(9)]);await hold(room(1));await p.locator('#sheet [data-act=pin]').tap();await shut(p);assert.equal(await p.locator('.roomlist .pinned').count(),3)
  await p.locator(room(0)).tap();await p.waitForSelector('#page.opened')
  console.log('Holding a chat to pin it passed')
  // A message: held, pinned, shown at the top of the chat, unpinned.
  const words='#m'+rows[0].id+' .words';await p.waitForSelector(words);await hold(words);await p.waitForSelector('#sheet [data-act=pin]:has-text("Pin")');if(shots){await p.waitForTimeout(400);await p.screenshot({path:shots+'/pin-message.png'})}
  await p.locator('#sheet [data-act=pin]').tap();await p.waitForSelector('.pin-strip:not([hidden]):has-text("Dinner at 8?")');await p.waitForSelector('#toast:has-text("Pinned for everyone")');assert.deepEqual(calls.filter(c=>c.pinned).map(c=>c.pinned),[[people[0].id,false,rows[0].id,true]]);await shut(p)
  await hold(words);await p.locator('#sheet [data-act=pin]:has-text("Unpin")').tap();await p.waitForSelector('.pin-strip',{state:'hidden'});await context.close()
  console.log('Holding a message to pin it passed')
 }
 {
  // On a computer it is the right button. Chosen words keep the browser's menu.
  const {p,context,go,names}=await open({width:1280,height:840});await go('chat');await p.waitForSelector(room(2)+' time:not(:empty)');await p.locator(room(2)).click({button:'right'});await p.locator('#sheet [data-act=pin]').click();await shut(p);assert.equal((await names())[0],'Asha')
  // Opening another chat keeps the order, and the menu is about the chat that was clicked.
  await p.locator(room(0)).click();await p.waitForSelector('#m'+rows[1].id);assert.equal((await names())[0],'Asha');await p.locator(room(4)).click({button:'right'});assert.equal(await p.locator('#sheet h2').textContent(),'Neel');await p.keyboard.press('Escape')
  await p.locator('#m'+rows[1].id+' .words').click({button:'right'});await p.waitForSelector('#sheet [data-act=pin]:has-text("Pin")');await p.keyboard.press('Escape');await shut(p)
  await p.locator(room(0)).focus();await p.keyboard.press('Shift+F10').catch(()=>{});await context.close()
  console.log('Right click passed')
 }
 assert.deepEqual(errors,[])
{
  // The app's little traffic light on your own messages, in the chat and in the list of chats.
  boxed=null;version=9;mineLast=true;calls.length=0
  rows=[{id:id(7),by:id(2),at:'2026-12-26T08:00:00Z',content:{text:'Dinner at 8?'},pinned:false},{id:id(8),by:me.id,at:'2026-12-26T09:00:00Z',content:{text:'Yes! See you there'},pinned:false}]
  const {p,context,go}=await open({width:1280,height:840}),lit=q=>p.waitForFunction(([q,want])=>document.querySelector(q+' .signal')?.dataset.on===want,q),mine='#m'+rows[1].id
  marks={[people[1].id]:[{by:people[1].id,delivered:'2026-12-26T10:00:00Z',read:null}]};await go('chat')
  await lit([room(1),'delivered']);await lit([room(3),'sent']);await p.locator(room(0)).click();await lit([mine,'sent'])
  assert.equal(await p.locator('#m'+rows[0].id+' .signal').count(),0,'only on your own');assert.equal(await p.locator(mine+' .signal').innerText(),'Not delivered yet')
  await p.waitForFunction(()=>true);assert.ok(calls.some(c=>c.op==='mark'&&c.arg.read===true&&c.peer===people[0].id),'and theirs is reported as read')
  const theirs=(delivered,read)=>{marks={...marks,[people[0].id]:[{by:people[0].id,delivered,read,of:1}]}}
  theirs('2026-12-26T09:00:01Z',null);await lit([mine,'delivered']);if(shots)await p.screenshot({path:shots+'/lights.png'})
  theirs('2026-12-26T09:00:01Z','2026-12-26T09:05:00Z');await lit([mine,'read']);await lit([room(0),'read'])
  const lamp=await p.locator(mine+' .signal').boundingBox();assert.ok(lamp.width>8&&lamp.width<160&&lamp.height<24,JSON.stringify(lamp));assert.equal(await p.locator(mine+' .signal i').count(),1,'one lamp');assert.equal(await p.locator(mine+' .signal').innerText(),'Read')
  await context.close()
  // The same for one the phone sent long before there were lights, and a chat read on the phone isn't new here.
  boxed=null;version=20;rows=[{id:id(9),by:me.id,at:'2026-11-02T09:00:00Z',native:true,content:{text:'From the phone'},pinned:false}];marks={[people[0].id]:[{by:people[0].id,delivered:'2026-11-02T09:00:00Z',read:null,of:1}]}
  inbox={[people[2].id]:{id:id(21),at:'2026-12-26T09:00:00Z',seen:true},[people[3].id]:{id:id(22),at:'2026-12-26T09:00:00Z',seen:false}}
  const again=await open({width:1280,height:840});await again.go('chat');await again.p.waitForSelector(room(3)+'.unread');assert.equal(await again.p.locator('.roomlist .unread').count(),1,'only what was read nowhere')
  await again.p.locator(room(0)).click();await again.p.waitForFunction(q=>document.querySelector(q)?.dataset.on==='delivered','#m'+rows[0].id+' .signal');if(shots){await again.p.waitForTimeout(500);await again.p.screenshot({path:shots+'/lights-list.png'})};await again.context.close()
  console.log('Delivery lights passed')
 }
}finally{await b.close()}
