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
let call={state:'unavailable',items:[]},avatar=null,sent=[],over=false,linked=[{device:id(9),seen:new Date(),can_end:true}]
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
await p.waitForSelector('#call .kind:text-is("Video call · ringing")')
assert.equal(last('call_command').op==='start'||calls.some(c=>c[1].op==='start'&&c[1].peer===mira.id),true)
await click('#call [data-act=mic]');await p.waitForSelector('#call [data-act=mic][aria-pressed=true]')
await click('#call [data-act=speaker]');await p.waitForSelector('#call [data-act=speaker][aria-pressed=true]')
await shot('call-out')
await click('#call .hang');await p.waitForSelector('#call',{state:'hidden'})
// Being called
call={state:'incoming',id:id(7),peer:mira.id,name:'Mira',video:false}
await p.waitForSelector('#call [data-act=accept]',{timeout:12000})
assert.equal(await p.locator('#call h1').textContent(),'Mira')
await shot('call-in')
await click('#call [data-act=accept]');await p.waitForSelector('#call .kind:text-is("Voice call · connecting…")')
await click('#call .hang');await p.waitForSelector('#call',{state:'hidden'})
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
await click('#sheet [data-act=save]');await p.waitForSelector('.identity .avatar.photo img')
await p.waitForSelector('#rail .avatar.photo img')
assert.match(avatar,new RegExp('^'+me.id+'/[0-9a-f-]{36}\\.jpg$'))
assert.ok(uploads.at(-1).body.length<512*1024)
await click('[data-act=unphoto]');await p.waitForSelector('.identity .avatar.photo',{state:'detached'})
assert.equal(avatar,null)
console.log('Profile photo passed')

// A sticker chosen on its own page lands in the chosen chat
await click('#rail [data-act=stickers]');await p.waitForSelector('.largeDeck');await p.keyboard.press('ArrowRight');await p.waitForSelector('.deckctrl b:text-is("2 / 19")')
await click('.largeDeck .primary');await click('#sheet [data-act="to:'+mira.id+'"]')
await p.waitForSelector('.thread h2:text-is("Mira")')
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
over=true;await click('#rail [data-act=inbox]');await p.waitForSelector('.hello')
assert.equal(await p.evaluate(()=>localStorage.getItem('mw-web-1')),null)
console.log('Signing browsers out passed')
assert.deepEqual(errors,[])
}finally{await browser.close()}
