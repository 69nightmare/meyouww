// Runs on CI against the local build. No account or production chat data is used.
import {phone} from './web_fixture.mjs'
import {createHash} from 'node:crypto'
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const browser=await chromium.launch({channel:'chrome',args:['--enable-unsafe-swiftshader']})
try{
const p=await browser.newPage()
const errors=[]
const uid='11111111-1111-4111-8111-111111111111'
const me={id:uid,display_name:'Sample',username:'sample',is_adult:true}
const pal='22222222-2222-4222-8222-222222222222'
const friend={id:pal,display_name:'Mira',username:'mirabelle'}
const friends=[friend,{id:'33333333-3333-4333-8333-333333333333',display_name:'Jay',username:'jaybird'}]
let claims=0,challenge,identity,rows=[],periods=[],adult=false,username=null
p.on('pageerror',e=>{errors.push(e);console.log(e.message)})
await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:'window.google={accounts:{id:{initialize(opts){this.options=opts},renderButton(el){el.textContent="Continue with Google";el.onclick=()=>this.options.callback({credential:"test-id-token"})}}}}'}))
await p.route('https://api.github.com/**',r=>r.fulfill({json:{tag_name:'v0.38.0',assets:[{name:'meyouww-v0.38.0.apk'}]}}))
await p.route('https://*.supabase.co/**',async route=>{
 const r=route.request(),name=new URL(r.url()).pathname.split('/').pop(),args=r.postDataJSON()||{}
 let json=[]
 switch(name){
  case 'list_friends':json=friends;break
  case 'list_my_groups':json=[{group_id:'44444444-4444-4444-8444-444444444444',members:[me,...friends].map(m=>({user_id:m.id,name:m.display_name}))}];break
  case 'web_inbox':json={[pal]:{id:'test',at:new Date(1600000000000).toISOString()}};break
  case 'list_events':json=[{all_day:true,local_date:new Date().toISOString().slice(0,10),title:'Picnic in the park',owner:me,mine:true}];break
  case 'web-login':
   claims++
   assert.equal(createHash('sha256').update(args.proof).digest('hex'),challenge)
   assert.equal(args.ticket,pal)
   json={user:me,access_token:'qr-test',refresh_token:'fixture',expires_in:3600};break
  case 'token':
   assert.equal(args.provider,'google')
   assert.equal(args.id_token,'test-id-token')
   assert.equal(args.nonce.length,64)
   json={user:me,access_token:'test-session',refresh_token:'fixture',expires_in:3600}
   break
  case 'verify':json={user:me,access_token:'fixture',refresh_token:'test',expires_in:3600};break
  case 'profiles':json=[{...me,is_adult:adult,username}];break
  case 'complete_age_gate':adult=true;json={status:'ok'};break
  case 'claim_username':username=args.p_username;json={status:'ok'};break
  case 'web_chat':
    if(args.op==='enroll')identity={...args.arg,owner:uid}
    if(args.op==='keys')json=[identity]
    if(args.op==='send'){
     const {id,payload}=args.arg
     rows.push({id,...payload,key:payload.keys[identity.device],by:uid,at:new Date(),votes:{},reactions:{}})
    }
    if(args.op==='pin')rows.find(r=>r.id===args.arg.id).pinned=true
    if(args.op==='read')json={rows:args.peer===uid?rows:[],stamp:'rows'+rows.length}
    break
  case 'cycle_get':json={mine:true,cycle_days:28,period_days:5,days:periods};break
  case 'cycle_mark':periods=[{day:args.p_days[0]}];json={status:'ok'};break
  case 'list_friend_requests':json={incoming:[],outgoing:[]};break
  case 'web_timezone':json='UTC';break
  case 'call_command':json={state:'unavailable',items:[]};break
  case 'unread_activity_count':json=0;break
 }
 await route.fulfill({json,headers:{'Access-Control-Allow-Origin':'*'}})
})
p.setDefaultTimeout(8000)
const widths=[1366,1024,820,768,390,320]
async function fit(label){
 for(const width of widths){
  await p.setViewportSize({width,height:800})
  const extra=await p.evaluate(()=>Math.max(...[document.documentElement,...document.querySelectorAll('#page,.entry,#auth,.thread,.month')].map(e=>e.scrollWidth-e.clientWidth)))
  assert.ok(extra<=1,label+' at '+width+' overflows '+extra+' px')
 }
 await p.setViewportSize({width:1280,height:840})
 console.log(label+' fits')
}
async function proof(label){const jpeg=await p.screenshot({type:'jpeg',quality:70,animations:'disabled'});for(const piece of jpeg.toString('base64').match(/.{1,6000}/g))console.log('PREVIEW_'+label+' '+piece)}
const click=q=>p.locator(q).first().click()
await p.goto('http://127.0.0.1:4173/')
await p.waitForSelector('[type=email]')
await p.evaluate(()=>document.fonts.ready)
await fit('Login')
await p.waitForFunction(()=>document.querySelector('#backup').hidden)
await proof('login')
await p.setViewportSize({width:375,height:820});await proof('mobile');await p.setViewportSize({width:1280,height:840})
const fps=await p.evaluate(async()=>{
 const times=[]
 for(let i=0;i<110;i++){
  document.dispatchEvent(new PointerEvent('pointermove',{clientX:600+500*Math.sin(i/22),clientY:400+300*Math.cos(i/22)}))
  times.push(await new Promise(requestAnimationFrame))
 }
 return Math.round(900000/(times[109]-times[19]))/10
})
console.log('3D mascot rendered',fps,'fps')
await click('#pet');await p.waitForSelector('#getapp canvas');await click('#getapp button')
await p.fill('[type=email]','sample@example.invalid');await click('#auth .switch');await click('#auth .primary')
await p.fill('[name=code]','123456');await click('#auth .primary')
await p.fill('[name=year]','1990');await click('#auth input[type=checkbox]');await click('#auth .primary')
await p.fill('[name=display]','Sample');await p.fill('[name=user]','sample');await click('#auth .primary')
await p.waitForSelector('.spread');await p.reload();await p.waitForSelector('.spread')
await fit('Today');await proof('home');await p.setViewportSize({width:375,height:820});await proof('homephone');await p.setViewportSize({width:1280,height:840})
await p.waitForSelector('.plan:has-text("Picnic in the park")')
assert.equal(await p.locator('.week button').count(),7)
const day=p.locator('.week button:not([aria-current])').first()
const picked=await day.getAttribute('data-act')
await day.click()
await p.waitForSelector('.month .chosen[data-act="day:'+picked.split(':')[1]+'"]')
await p.setViewportSize({width:375,height:800})
assert.equal(await p.locator('#rail button:visible').count(),5)
await click('#rail [data-act=menu]')
await click('.more-tools [data-act=alarms]')
await p.waitForSelector('#page[data-view=alarms] .heading')
await p.setViewportSize({width:1280,height:840})
console.log('Week selection and compact navigation passed')
for(const name of ['people','calendar','alarms','calls','settings','inbox','cycle','draw','chat']){
 await click('#rail [data-act='+name+']')
 await p.waitForSelector('#page .heading')
 assert.equal(await p.locator('[data-act=retry]').count(),0,name+' failed')
 if(name==='cycle'){await click('.month .today');await p.waitForSelector('.period')}
 if(name==='chat'){
  await p.waitForSelector('.first-page');await proof('empty');await click('[data-act="filter:groups"]')
  assert.equal(await p.locator('.roomlist .contact:visible').count(),1)
  await p.waitForSelector('.roomlist .group:visible')
  await click('[data-act="filter:unread"]')
  await p.waitForSelector('.roomlist .unread:visible')
  await p.fill('.room-search input','not-a-contact')
  await click('.no-rooms [data-act=reset]')
  assert.equal(await p.locator('.roomlist .contact:visible').count(),4)
  await click('[data-act="room:'+uid+'"]')
  await p.fill('textarea','hello from web');await click('.composer .primary')
  await p.waitForSelector('.words');await click('.bubble .icon');await click('[data-act=pin]')
  await p.waitForSelector('text=You · Pinned')
  await click('.pin-strip')
  assert.ok(await p.locator('#sheet input[type=checkbox]').isChecked())
  await click('#sheet .results button')
  console.log('Search, inbox tabs and pin shortcut passed')
  await click('[data-act=ink]')
  const b=await p.locator('.drawing canvas').boundingBox()
  await p.mouse.move(b.x+40,b.y+40);await p.mouse.down();await p.mouse.move(b.x+88,b.y+66,{steps:10});await p.mouse.up()
  await click('.brushes [data-act=send]');await p.waitForSelector('.layer')
 }
 await fit(name)
}
await click('#rail [data-act=settings]')
await click('[data-act=logout]')
await p.waitForSelector('#auth [type=email]')
await click('#google:text-is("Continue with Google")')
await p.waitForSelector('.spread')
assert.equal(await p.evaluate(()=>localStorage.getItem('mw-web-1')),null)
assert.ok(await p.evaluate(()=>!!sessionStorage.getItem('mw-web-1')))
console.log('Sign-out and tab-only Google credential flow passed with fixtures')
await click('#rail [data-act=settings]');await click('[data-act=logout]')
await p.waitForSelector('#auth [type=email]')
let wire,topic,phoneKey,closed=false,phoneOwner=uid,revision=0
await p.route('**/vendor/qrcode.js',async r=>{
 const response=await r.fetch()
 await r.fulfill({response,body:(await response.text())+';const factory=qrcode;qrcode=(...args)=>{const code=factory(...args),add=code.addData;code.addData=(value,...rest)=>{window.testQR=value;return add(value,...rest)};return code}'})
})
const push=msg=>wire.send(JSON.stringify({topic,event:'broadcast',payload:{event:'phone',payload:phoneKey.encode(msg)}}))
await p.routeWebSocket(/wss:.*realtime/,ws=>{
 wire=ws
 ws.onMessage(frame=>{
  const msg=JSON.parse(frame)
  if(msg.event==='phx_join'){
   topic=msg.topic
   ws.send(JSON.stringify({event:'phx_reply',ref:'1',payload:{status:'ok'}}))
   return
  }
  if(msg.event!=='broadcast')return
  const data=phoneKey.decode(msg.payload.payload)
  if(data.type==='seen'){
   challenge=data.challenge
   push({type:'linked',ticket:pal,owner:phoneOwner})
  }
  if(data.type==='accepted')push({type:'chats',rows:[{id:pal,peer:pal}],end:true})
  if(data.type==='open'){
   const rows=Array.from({length:120},(_,i)=>({by:pal,id:'old-'+i,at:Date.now()-60000*(120-i),text:(revision?'Synced ':'Note ')+i,starred:i===1}))
   for(let i=0;i<rows.length;i+=8)push({type:'messages',id:pal,rows:rows.slice(i,i+8)})
   push({type:'messages',id:pal,order:rows.map(r=>r.id)})
   push({type:'messages',id:pal,end:true})
  }
  if(data.type==='bye')closed=true
 })
})
await click('#qr-link')
await p.waitForSelector('.qr-box canvas')
await fit('QR sign-in');await proof('qr')
phoneKey=phone(await p.evaluate(()=>window.testQR),'web2')
push({type:'pair',code:'123456'})
await p.waitForSelector('#mold-119')
assert.ok(closed)
assert.equal(await p.locator('.bubble').count(),101)
assert.equal(claims,1)
await proof('chat');await p.setViewportSize({width:390,height:844});await proof('chatphone');await p.setViewportSize({width:1280,height:840})
console.log('QR login opened the newest imported chat immediately')
await p.reload();await p.waitForSelector('.spread')
await click('#rail [data-act=chat]')
await p.waitForSelector('.roomlist small:text-is("Note 119")')
await click('[data-act="room:'+pal+'"]')
await p.waitForSelector('#mold-119')
assert.equal(await p.locator('.bubble').count(),101)
assert.equal(await p.locator('.bubble .words').first().textContent(),'Note 1')
// An existing email or Google session can import without a second login.
await click('.sync-line [data-act=sync]')
await p.waitForSelector('.sync-dialog canvas')
await fit('Sync chats')
phoneOwner=pal
phoneKey=phone(await p.evaluate(()=>window.testQR),'web2')
push({type:'pair',code:'654321'})
await p.waitForSelector('.sync-dialog #qr-status:has-text("same account")')
assert.equal(claims,1)
await click('.sync-dialog [data-act=retry]')
await p.waitForSelector('.sync-dialog canvas')
phoneOwner=uid;revision=1;closed=false
phoneKey=phone(await p.evaluate(()=>window.testQR),'web2')
push({type:'pair',code:'654321'})
await p.waitForSelector('#mold-119 .words:text-is("Synced 119")')
assert.equal(claims,1)
assert.ok(closed)
assert.equal(await p.locator('.bubble').count(),101)
await p.reload();await p.waitForSelector('.spread')
await click('#rail [data-act=chat]')
await p.waitForSelector('.roomlist small:text-is("Synced 119")')
await click('[data-act="room:'+pal+'"]')
await p.waitForSelector('#mold-119 .words:text-is("Synced 119")')
assert.equal(await p.locator('.bubble').count(),101)
console.log('In-chat sync, wrong-account rejection, retry, persistence and no duplicate messages passed')
await click('#rail [data-act=calendar]');await p.waitForSelector('.month')
await click('#rail [data-act=chat]');await click('[data-act="room:'+uid+'"]')
await p.fill('textarea','The phone has disconnected')
await click('.composer .primary');await p.waitForSelector('text=The phone has disconnected')
console.log('Independent QR login, 100 + old pin after phone exit, reload, calendar and send passed')
assert.deepEqual(errors,[])
console.log('Sign-up, storage, cycle mark, encrypted note, pin and on-chat drawing passed')
}finally{await browser.close()}
