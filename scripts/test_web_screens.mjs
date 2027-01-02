// Calls, wallpapers, profile photos and permissions against fixtures. No account or media device is used.
import assert from 'node:assert/strict'
import {createHash} from 'node:crypto'
import {readFileSync} from 'node:fs'
import {chromium} from 'playwright'
const browser=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome',args:['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream']})
const shots=process.env.SHOTS
const picture=readFileSync(new URL('../web/assets/whity_flowers.webp',import.meta.url))
try{
const id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'other',avatar_path:null}
const mira={id:id(2),display_name:'Mira',username:'mirai',level:'partner',label:'girlfriend'}
const context=await browser.newContext({serviceWorkers:'block',viewport:{width:1280,height:840},permissions:['microphone','camera']})
const p=await context.newPage();p.setDefaultTimeout(8000)
const errors=[],calls=[],uploads=[]
p.on('pageerror',e=>errors.push(e.message))
p.on('dialog',d=>d.accept())
let alarmSays={status:'added'};let call={state:'unavailable',items:[]},avatar=null,sent=[],over=false,linked=[{device:id(9),seen:new Date(),can_end:true}]
await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:'window.google={accounts:{id:{initialize(){},renderButton(){}}}}'}))
await p.route('https://*.supabase.co/**',async r=>{
 const req=r.request(),path=new URL(req.url()).pathname,name=path.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}
 if(req.method()==='OPTIONS')return r.fulfill({status:204,headers})
 if(path.includes('/object/authenticated/wallpapers/'))return r.fulfill({headers,contentType:'image/webp',body:picture})
 if(path.includes('/object/authenticated/'))return r.fulfill({headers,contentType:'image/jpeg',body:uploads.at(-1)?.body||Buffer.alloc(0)})
 if(path.includes('/storage/')){
  if(req.method()==='POST')uploads.push({path,type:req.headers()['content-type'],body:req.postDataBuffer()})
  else calls.push(['drop',req.postDataJSON()])
  return r.fulfill({headers,json:{}})
 }
 const a=req.postDataJSON()||{};calls.push([name,a])
 if(over)return r.fulfill({status:403,headers,json:{code:'28000',message:'session ended'}})
 let json=[]
 if(name==='profiles')json=[{...me,avatar_path:avatar}]
 if(name==='list_friends')json=[mira]
 if(name==='web_timezone')json='UTC'
 if(name==='web_inbox'||name==='wallpaper_feedback')json={}
 if(name==='web_chat')json=a.op==='enroll'?{ok:true}:a.op==='read'?{rows:[],stamp:'none'}:a.op==='devices'?linked:a.op==='unlink'?(linked=[],{ok:true,ended:true}):[]
 if(name==='unread_activity_count')json=0
 if(name==='list_friend_requests')json={incoming:[],outgoing:[]}
 if(name==='set_avatar'){avatar=a.p_path;json={status:'ok'}}
 if(name==='create_alarm')json=alarmSays
 if(name==='set_presence')json={status:'ok'}
 if(name==='peer_presence')json={status:'ok',online:false}
 if(name==='list_sent_wallpapers')json=sent
 if(name==='list_received_wallpapers')json=[{id:id(6),sender:mira,target:'lock',status:'delivered',created_at:new Date()},{id:id(8),sender:mira,target:'lock',status:'applied',created_at:new Date(Date.now()-9e6)}]
 if(name==='wallpaper_commands')json=[{id:id(6),storage_path:mira.id+'/'+id(6)+'.webp',media_swept_at:null},{id:id(8),storage_path:mira.id+'/'+id(8)+'.webp',media_swept_at:'2026-12-22T00:00:00Z'}]
 if(name==='create_wallpaper_command'){sent=[{id:id(5),recipient:mira,target:a.p_target,status:'sent',created_at:new Date()}];json={status:'sent',mode:'auto',command_id:id(5)}}
 if(name==='cancel_wallpaper_command'){sent=[{...sent[0],status:'cancelled'}];json={status:'ok'}}
 if(name==='get_contact_permissions')json={status:'ok',permissions:{version:3,wallpaper_mode:'ask',wallpaper_lock:true,wallpaper_home:true,doodle_wallpapers:true,receipts:true,alarm_requests:true,alarm_auto:true,ringer_allowed:false,wallpaper_daily_limit:5}}
 if(name==='update_contact_permissions')json={status:'ok'}
 if(name==='call_command'){
  if(a.op==='start')call={state:'ringing',id:a.room_id,peer:a.peer,name:'Mira',video:a.arg.video}
  if(a.op==='accept')call={...call,state:'accepted'}
  json=a.op==='history'?{items:[{outgoing:true,video:false,state:'ended',seconds:75,created:new Date()}]}:call
  if(a.op==='end')call={state:'unavailable'}
 }
 r.fulfill({json,headers})
})
const click=q=>p.locator(q).first().click()
const last=name=>calls.findLast(c=>c[0]===name)?.[1]
const shot=n=>shots?p.waitForTimeout(500).then(()=>p.screenshot({path:shots+'/'+n+'.png'})):null
await p.goto('http://127.0.0.1:4173/')
await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e9,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
await p.reload();await p.waitForSelector('.morning')

// Calling out, muting, and hanging up
await click('#rail [data-act=calls]');await p.waitForSelector('.item strong:text-is("01:15")')
await click('.callpost [data-act^=video]')
await p.waitForSelector('#call .kind:has-text("Ringing…")')
assert.equal(last('call_command').op==='start'||calls.some(c=>c[1].op==='start'&&c[1].peer===mira.id),true)
await click('#call [data-act=mic]');await p.waitForSelector('#call [data-act=mic][aria-pressed=true]')
await click('#call [data-act=speaker]');await p.waitForSelector('#call [data-act=speaker][aria-pressed=true]')
// Your own camera fills the screen while it rings, with their picture, the words and the buttons in front of it.
for(const q of ['.them .avatar','.callhead h1','.dock .hang'])assert.equal(await p.evaluate(q=>{const el=document.querySelector(q),b=el.getBoundingClientRect(),was=[...document.querySelectorAll('.callhead')];was.forEach(x=>x.style.pointerEvents='auto');const top=document.elementFromPoint(b.left+b.width/2,b.top+b.height/2);was.forEach(x=>x.style.pointerEvents='');return b.width>0&&(el===top||el.contains(top))},q),true,q+' is behind the camera')
await shot('call-out')
await click('#call .hang');await p.waitForSelector('#call',{state:'hidden'})
// Being called
call={state:'incoming',id:id(7),peer:mira.id,name:'Mira',video:false}
await p.waitForSelector('#call [data-act=accept]',{timeout:12000})
assert.equal(await p.locator('#call h1').textContent(),'Mira')
await shot('call-in')
await click('#call [data-act=accept]');await p.waitForSelector('#call .kind:has-text("Connecting…")')
assert.equal(await p.evaluate(()=>getComputedStyle(document.querySelector('#workspace')).visibility),'hidden')
await click('#call .hang');await p.waitForSelector('#call',{state:'hidden'});call={state:'unavailable'}
// Being called while a sheet is open: it can be answered, and what was typed is still there afterwards.
await click('#rail [data-act=people]');await click('.heading [data-act=add]');await p.locator('#sheet [name=name]').fill('half a na');call={state:'incoming',id:id(8),peer:mira.id,name:'Mira',video:false}
await p.waitForSelector('#call [data-act=accept]',{timeout:12000});await p.keyboard.press('Escape');assert.ok(await p.locator('#call').isVisible(),'Escape is not an answer')
await p.locator('#call [data-act=accept]').click();await p.waitForSelector('#call .kind:has-text("Connecting…")');await click('#call .hang');await p.waitForSelector('#call',{state:'hidden'})
assert.equal(await p.locator('#sheet [name=name]').inputValue(),'half a na');await p.keyboard.press('Escape')
console.log('Outgoing and incoming calls passed')

// A photo wallpaper goes to the friend's phone with a matching checksum
await click('#rail [data-act=people]');await click('[data-act^=open]');await click('#sheet [data-act=wallpaper]')
await p.waitForSelector('.drawpad canvas')
await p.setInputFiles('.drawpad [type=file]',{name:'a.webp',mimeType:'image/webp',buffer:picture})
await p.waitForFunction(()=>document.querySelector('.drawpad canvas').style.backgroundImage)
await shot('studio')
await click('.brushes [data-act=send]')
assert.equal(await p.inputValue('#sheet [name=friend]'),mira.id)
await click('#sheet .primary');await p.waitForSelector('.deliveries strong:text-is("On its way")')
const order=last('create_wallpaper_command'),file=uploads.at(-1)
assert.deepEqual([order.p_recipient,order.p_target,order.p_is_doodle,order.p_mime,order.p_bytes],[mira.id,'lock',false,file.type,file.body.length])
assert.equal(order.p_sha256,createHash('sha256').update(file.body).digest('hex'))
assert.ok(file.path.endsWith('/wallpapers/'+order.p_path))
await click('.deliveries [data-act^=cancel]');await p.waitForSelector('.deliveries strong:text-is("Cancelled")')
console.log('Photo wallpaper and taking it back passed')

// Only what changed is saved
await click('#rail [data-act=people]');await click('[data-act^=open]');await click('#sheet [data-act=allow]')
await p.waitForSelector('#sheet [name=wallpaper_mode]')
await p.selectOption('#sheet [name=wallpaper_mode]','auto');await p.locator('#sheet .switch:has([name=ringer_allowed])').click()
await click('#sheet .primary');await p.waitForSelector('#sheet',{state:'hidden'})
assert.deepEqual(last('update_contact_permissions'),{p_contact:mira.id,p_changes:{wallpaper_mode:'auto',ringer_allowed:true},p_expected_version:3})
console.log('Friend permissions passed')

// A new profile photo
await click('#rail [data-act=settings]')
const choose=p.waitForEvent('filechooser');await click('[data-act=photo]')
await (await choose).setFiles({name:'me.webp',mimeType:'image/webp',buffer:picture})
await p.waitForSelector('.framing canvas');await shot('framing')
const pixels=()=>p.evaluate(()=>{const c=document.querySelector('.framing canvas'),d=c.getContext('2d');return [[90,90],[421,90],[421,421],[90,421]].map(([x,y])=>[...d.getImageData(x,y,1,1).data].slice(0,3))})
const close=(a,b)=>a.flat().every((n,i)=>Math.abs(n-b.flat()[i])<9)
const upright=await pixels();await click('#sheet [data-act=turn]');const side=await pixels();assert.ok(close(side,[upright[3],upright[0],upright[1],upright[2]])&&!close(side,upright),'a quarter turn: '+JSON.stringify([upright,side]));for(let i=0;i<3;i++)await click('#sheet [data-act=turn]')
assert.ok(close(await pixels(),upright))
await click('#sheet [data-act=save]');await p.waitForSelector('.identity .avatar.photo img')
await p.waitForSelector('#rail .avatar.photo img')
assert.match(avatar,new RegExp('^'+me.id+'/[0-9a-f-]{36}\\.jpg$'))
assert.ok(uploads.at(-1).body.length<512*1024)
// Your own photo, seen whole, turned and saved for everyone.
await click('.identity .avatar');await p.waitForSelector('.dp-full img');assert.equal(await p.locator('#sheet [data-act=keep]').isVisible(),false)
await click('#sheet [data-act=turn]');const before=avatar;await click('#sheet [data-act=keep]');await p.waitForSelector('#sheet',{state:'hidden'});assert.notEqual(avatar,before);await p.waitForSelector('.identity .avatar[data-dp="'+avatar+'"]')
// A friend's photo: a tap shows it, Turn sets it upright here and it stays that way.
mira.avatar=mira.id+'/'+id(4)+'.jpg';await click('#rail [data-act=chat]');await p.waitForSelector('.roomlist .avatar.photo img')
await click('.roomlist .contact strong:text-is("Mira")');await p.waitForSelector('.thread header .avatar.photo img');const off=await p.evaluate(()=>{const c=document.querySelector('.thread header .avatar'),a=c.getBoundingClientRect(),b=c.firstElementChild.getBoundingClientRect();return Math.max(...['x','y','width','height'].map(k=>Math.abs(a[k]-b[k])))})
assert.ok(off<.6,'the photo fills its circle: '+off)
await click('.thread header .avatar');await p.waitForSelector('#sheet h2:text-is("Mira")');await click('#sheet [data-act=turn]');await shot('dp-full')
await click('#sheet [data-act=close]');const leaning=()=>p.evaluate(()=>[...document.querySelectorAll('.avatar[data-dp^="'+document.querySelector('.thread header .avatar').dataset.dp+'"] img')].map(i=>i.style.rotate))
assert.ok((await leaning()).length>=2&&(await leaning()).every(r=>r==='90deg'));await shot('dp-chat')
await p.reload();await p.waitForSelector('.morning');await click('#rail [data-act=chat]');await p.waitForFunction(()=>document.querySelector('.roomlist .avatar.photo img')?.style.rotate==='90deg')
await p.locator('.roomlist .contact .avatar.photo').first().click();await p.waitForSelector('.dp-full img');assert.equal(await p.locator('#page.opened').count(),0,'the photo opens, not the chat');await click('#sheet [data-act=close]')
delete mira.avatar;console.log('Seeing and turning a photo passed')
// An alarm for a friend, from their chat. The server says "added" once it is set.
await click('.roomlist .contact strong:text-is("Mira")');await click('.composer [data-act=add]');await click('#sheet [data-act=alarm]');await p.waitForSelector('#sheet [name=time]')
assert.equal(await p.inputValue('#sheet [name=who]'),mira.id);await p.fill('#sheet [name=title]','Wake up');const ring=await p.inputValue('#sheet [name=time]');await click('#sheet .primary')
await p.waitForSelector('#sheet',{state:'hidden'});await p.waitForSelector('#toast:has-text("Alarm set for Mira")');assert.deepEqual([last('create_alarm').p_recipient,last('create_alarm').p_ring_local],[mira.id,ring])
await click('#rail [data-act=home]');await p.waitForSelector('.alarm-tile');await shot('home-alarm');await click('[data-act=alarm-new]');await p.waitForSelector('#sheet [name=time]');assert.equal(await p.inputValue('#sheet [name=who]'),me.id)
alarmSays={status:'in_past'};await p.fill('#sheet [name=title]','Tea');await click('#sheet .primary');await p.waitForSelector('text=That time has passed');assert.ok(await p.locator('#sheet[open]').count())
alarmSays={status:'added'};await click('#sheet .primary');await p.waitForSelector('#sheet',{state:'hidden'});assert.equal(last('create_alarm').p_recipient,me.id)
await click('[data-act=alarms]');await p.waitForSelector('#page[data-view=alarms] .heading');console.log('Setting alarms passed')
await click('#rail [data-act=settings]');await p.waitForSelector('.identity')
await click('[data-act=unphoto]');await p.waitForSelector('.identity .avatar.photo',{state:'detached'})
assert.equal(avatar,null)
console.log('Profile photo passed')

// A sticker chosen on its own page lands in the chosen chat
await click('#rail [data-act=stickers]');await p.waitForSelector('.largeDeck');await p.keyboard.press('ArrowRight');await p.waitForSelector('.deckctrl b:text-is("2 / 19")')
await click('.largeDeck .primary');await click('#sheet [data-act="to:'+mira.id+'"]')
await p.waitForSelector('.thread .named:text-is("Mira")')
// The chat shows the wallpaper this browser sent and one still on the server. One already deleted there keeps the app's placeholder.
await p.waitForFunction(()=>document.querySelectorAll('.wall .wallpic img').length===2)
assert.equal(await p.locator('.wall').count(),3);assert.equal(await p.locator('.wall div.wallpic').textContent(),'🎨')
await click('.wall button.wallpic');await p.waitForSelector('#sheet .wallbig');await shot('wallpaper');await click('#sheet [data-act=close]')
console.log('Wallpaper pictures passed')
// Lists and buttons in the picker keep their shape
await click('.composer [data-act=stickers]')
const cell=await p.locator('#sheet .pack button').first().boundingBox();assert.ok(Math.abs(cell.width-cell.height)<6,'sticker cells are squashed')
await shot('picker')
// Another browser is signed out from here, and this one leaves when it is signed out elsewhere
await p.keyboard.press('Escape');await click('#rail [data-act=settings]')
await click('[data-act^=unlink]');await p.waitForSelector('[data-act^=unlink]',{state:'detached'})
assert.deepEqual(last('web_chat').op==='unlink'||calls.some(c=>c[1].op==='unlink'&&c[1].arg.device===id(9)),true)
// The next request notices. That may be one the page makes by itself, before this click lands.
over=true;await p.locator('#rail [data-act=inbox]').click({timeout:1500}).catch(()=>{});await p.waitForSelector('.hello')
assert.equal(await p.evaluate(()=>localStorage.getItem('mw-web-1')),null)
console.log('Signing browsers out passed')
assert.deepEqual(errors,[])
}finally{await browser.close()}
