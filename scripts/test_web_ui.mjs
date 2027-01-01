// Runs on CI against the local build. No account or production chat data is used.
import {phone,driveBackup} from './web_fixture.mjs'
import {createHash} from 'node:crypto'
import {readFileSync} from 'node:fs'
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const browser=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome',args:['--enable-unsafe-swiftshader']})
try{
const p=await (await browser.newContext({serviceWorkers:'block',timezoneId:'UTC'})).newPage()
const errors=[]
const uid='11111111-1111-4111-8111-111111111111'
const me={id:uid,display_name:'Sample',username:'sample',is_adult:true}
const pal='22222222-2222-4222-8222-222222222222'
const friend={id:pal,display_name:'Mira',username:'mirabelle'}
const friends=[friend,{id:'33333333-3333-4333-8333-333333333333',display_name:'Jay',username:'jaybird'}]
let claims=0,challenge,identity,rows=[],shared=[],periods=[],adult=false,username=null,renamed
const face=uid+'/99999999-9999-4999-8999-999999999999.webp'
// The moving sky has its own checks. Here it holds still, which keeps software rendering quick.
await p.addInitScript(()=>{localStorage['mw-motion']||='calm'})
p.on('pageerror',e=>{errors.push(e);console.log(e.message)})
const policy=JSON.parse(readFileSync(new URL('../web/vercel.json',import.meta.url),'utf8')).headers[0].headers.find(h=>h.key==='Content-Security-Policy')
await p.route('http://127.0.0.1:4173/',async route=>{
 const source=await route.fetch()
 await route.fulfill({response:source,headers:{...source.headers(),'content-security-policy':policy.value}})
})
// Vercel serves these from the Android pictures.
const pictures=new Set()
await p.route('**/stickers/live/*.webp',r=>r.fulfill({contentType:'image/webp',body:readFileSync(new URL('../core/designsystem/src/main/res/raw/whity_live_'+new URL(r.request().url()).pathname.split('/').pop(),import.meta.url))}))
await p.route('**/stickers/*.webp',r=>{
 const name=new URL(r.request().url()).pathname.split('/').pop();pictures.add(name)
 return r.fulfill({contentType:'image/webp',body:readFileSync(new URL('../core/designsystem/src/main/res/drawable-nodpi/whity_'+name,import.meta.url))})
})
let backup=driveBackup(pal,pal),driveMode='empty',driveRequests=0,blockPopup=false
await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:`
 window.blockPopup=${blockPopup};window.asked=0
 window.google={accounts:{
  id:{initialize(opts){this.options=opts},renderButton(el){el.textContent="Continue with Google";el.onclick=()=>this.options.callback({credential:"test-id-token"})}},
  oauth2:{initTokenClient(opts){
   if(opts.scope!=='https://www.googleapis.com/auth/drive.appdata'||opts.include_granted_scopes!==false)throw Error('Drive scope')
   return {requestAccessToken(){
    const grant=()=>opts.callback({scope:opts.scope,access_token:'fixture-drive-token'})
    window.asked++
    if(window.blockPopup){window.blockPopup=false;return opts.error_callback({type:'popup_failed_to_open'})}
    if(window.holdConsent)window.finishConsent=grant
    else grant()
   }}
  }}
 }}
`}))
const saved=[],removed=[]
let photos=[]
await p.route('https://www.googleapis.com/**',async r=>{
 const req=r.request(),url=new URL(req.url())
 if(req.method()==='OPTIONS')return r.fulfill({status:204,headers:{'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}})
 assert.equal(req.headers().authorization,'Bearer fixture-drive-token')
 driveRequests++
 const headers={'Access-Control-Allow-Origin':'*'}
 if(url.pathname.startsWith('/upload/')){
  saved.push(req.postDataBuffer())
  return r.fulfill({headers,json:{id:'web-backup-'+saved.length}})
 }
 if(req.method()==='DELETE'){removed.push(url.pathname.split('/').pop());return r.fulfill({status:204,headers})}
 if(url.pathname.endsWith('/files')&&!url.searchParams.get('q')){
  assert.equal(url.searchParams.get('spaces'),'appDataFolder')
  const manifests=[...saved.map((_,i)=>'web-backup-'+(i+1)).reverse(),...(driveMode==='empty'?[]:['android-backup'])].filter(id=>!removed.includes(id))
  return r.fulfill({headers,json:{files:[...manifests.map(id=>({name:'meyouww-chats-v1',size:id==='android-backup'?String(backup.blob.length):'900',id})),...photos]}})
 }
 if(url.pathname.endsWith('/files')){
  assert.equal(url.searchParams.get('spaces'),'appDataFolder')
  assert.equal(url.searchParams.get('orderBy'),'modifiedTime desc')
  assert.ok(url.searchParams.get('q').includes('meyouww-chats-v1'))
  return r.fulfill({headers,json:{files:driveMode==='empty'?[]:[{name:'meyouww-chats-v1',size:String(backup.blob.length),id:'android-backup'}]}})
 }
 assert.equal(url.pathname,'/drive/v3/files/android-backup')
 assert.equal(url.searchParams.get('alt'),'media')
 await r.fulfill({headers,body:backup.blob,contentType:'application/octet-stream'})
})
await p.route('https://api.github.com/**',r=>r.fulfill({json:{tag_name:'v0.38.0',assets:[{name:'meyouww-v0.38.0.apk'}]}}))
await p.route('https://*.supabase.co/**',async route=>{
 const r=route.request(),name=new URL(r.url()).pathname.split('/').pop()
 if(name===face.split('/')[1])return route.fulfill({body:readFileSync(new URL('../web/assets/whity_hi.webp',import.meta.url)),contentType:'image/webp',headers:{'Access-Control-Allow-Origin':'*'}})
 const args=r.postDataJSON()||{}
 let json=[]
 switch(name){
  case 'backup_key':json={status:'ok',key:backup.key};break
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
  case 'profiles':json=[{...me,is_adult:adult,username,nickname:'secret nick',avatar_path:face}];break
  case 'complete_age_gate':adult=true;json={status:'ok'};break
  case 'claim_username':renamed=args;username=args.p_username;me.display_name=args.p_display_name;json={status:'ok'};break
  case 'open_conversation':json={status:'ok',conversation_id:'cc444444-4444-4444-8444-444444444444'};break
  case 'peer_presence':json={status:'ok',online:args.p_user===pal,last_seen:new Date()};break
  case 'message_pins':{const m=[...rows,...shared].find(r=>r.id===args.p_message);if(m)m.pinned=args.p_on;json=[];break}
  case 'web_chat':
    if(args.op==='enroll')identity={...args.arg,owner:uid}
    if(args.op==='keys')json=args.peer===pal?[identity,{...identity,device:'abababab-abab-4bab-8bab-abababababab',owner:pal}]:[identity]
    if(args.op==='send'){
     const {id,payload}=args.arg
     ;(args.peer===pal?shared:rows).push({id,...payload,key:payload.keys[identity.device],by:uid,at:new Date(),votes:{},reactions:{}})
    }
    if(args.op==='read')json={rows:args.peer===uid?rows:args.peer===pal?shared:[],stamp:'rows'+rows.length+shared.length}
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
  const extra=await p.evaluate(()=>Math.max(...[document.documentElement,...document.querySelectorAll('#page:not(:has(.toc-root)),.entry,#auth,.thread,.restore-dialog,.toc-side,.toc-title,.week,.filters,.roomlist,.compose-field,.split,.friendsGrid,.drawpad,.gallery,.day-label')].map(e=>e.scrollWidth-e.clientWidth)))
  assert.ok(extra<=1,label+' at '+width+' overflows '+extra+' px')
 }
 await p.setViewportSize({width:1280,height:840})
 console.log(label+' fits')
}
const click=q=>p.locator(q).first().click()
await p.goto('http://127.0.0.1:4173/')
await p.waitForSelector('[type=email]')
await p.evaluate(()=>document.fonts.ready)
await fit('Login')
await p.waitForFunction(()=>document.querySelector('#pet img').naturalWidth>0)
await click('#pet');await p.waitForSelector('#getapp canvas');await click('#getapp button')
await p.fill('[type=email]','sample@example.invalid');await click('#auth .switch');await click('#auth .primary')
await p.fill('[name=code]','123456');await click('#auth .primary')
await p.fill('[name=year]','1990');await click('#auth input[type=checkbox]');await click('#auth .primary')
await p.fill('[name=display]','Sample');await p.fill('[name=user]','sample');await click('#auth .primary')
await p.waitForSelector('.morning');await p.reload();await p.waitForSelector('.morning')
await fit('Today')
await p.waitForSelector('.plan:has-text("Picnic in the park")')
assert.equal(await p.locator('.week button').count(),7)
const day=p.locator('.week button:not([aria-current])').first()
const picked=await day.getAttribute('data-act')
await day.click()
await p.waitForSelector('[data-role=top] [data-selected][data-cell="'+picked.split(':')[1]+'"]')
await p.setViewportSize({width:375,height:800})
assert.deepEqual(await p.locator('#rail button:visible').allInnerTexts(),['Home','Chats','Cycle','Create','More'])
await click('#rail [data-act=menu]');await click('.more-tools [data-act=calendar]');await p.waitForSelector('#page[data-view=calendar] .heading');await p.waitForSelector('#rail [data-act=menu].chosen')
await click('#rail [data-act=menu]')
await click('.more-tools [data-act=alarms]')
await p.waitForSelector('#page[data-view=alarms] .heading')
await p.setViewportSize({width:1280,height:840})
console.log('Week selection and compact navigation passed')
for(const name of ['people','calendar','alarms','calls','stickers','settings','inbox','cycle','draw','chat']){
 await click('#rail [data-act='+name+']')
 await p.waitForSelector('#page .heading')
 assert.equal(await p.locator('[data-act=retry]').count(),0,name+' failed')
 if(name==='cycle'){await click('[data-role=top] [data-today] .toc-hit');await click('.toc-ghost');await p.waitForSelector('[data-role=top] [data-today] .toc-sticky');await click('[data-toc=close]');await p.waitForSelector('[data-role=top]:not(.locked) .logged')}
 if(name==='people')assert.equal(await p.locator('.friendsGrid section').count(),3)
 if(name==='stickers'){await click('.packs button:has-text("On the phone")');await p.waitForFunction(()=>{const i=document.querySelector('.p0 img');return /\/stickers\/live\/p23_01/.test(i.src)&&i.naturalWidth>200});await click('.packs button:has-text("Classic")');await click('[data-act="turn:1"]');await p.waitForSelector('.deckctrl b:text-is("2 / 19")')}
 if(name==='chat'){
  await click('.heading [data-act=seek]');await click('[data-act="filter:groups"]')
  assert.equal(await p.locator('.roomlist .contact:visible').count(),1)
  await p.waitForSelector('.roomlist .group:visible')
  await click('[data-act="filter:unread"]')
  await p.waitForSelector('.roomlist .unread:visible')
  await p.fill('.room-search input','not-a-contact')
  await click('.no-rooms [data-act=reset]')
  assert.equal(await p.locator('.roomlist .contact:visible').count(),4)
  await click('.roomlist [data-act="room:'+uid+'"]')
  await p.fill('textarea','hello from web');await click('.composer .primary')
  await p.waitForSelector('.words');await click('.bubble .icon');await click('[data-act=pin]')
  await p.waitForSelector('.bubble .stamp .pin-mark')
  await click('.pin-strip [data-act=pins]');await p.waitForSelector('.jumped')
  await click('[data-act=about]');await click('#sheet [data-act=find]');await p.locator('#sheet input[type=checkbox]').check()
  await click('#sheet .results button')
  console.log('Search, inbox tabs and pin shortcut passed')
  await click('.composer [data-act=add]');await click('#sheet [data-act=blank]')
  const b=await p.locator('.bubble').first().boundingBox()
  const right=b.x+b.width
  await p.mouse.move(right-70,b.y+8);await p.mouse.down();await p.mouse.move(right-20,b.y+8,{steps:12});await p.mouse.up()
  await click('.brushes [data-act=send]');await p.waitForSelector('.line.inked .bubble.mine');await p.waitForSelector('.brushes',{state:'detached'})
  // Ink must sit over the same words after the window changes, as it does between a phone and a computer.
  const inkOver=()=>p.evaluate(()=>{
   const c=document.querySelector('canvas.ink'),o=c.getBoundingClientRect(),b=document.querySelector('.bubble').getBoundingClientRect(),k=c.width/o.width
   const seen=(x,y)=>[...c.getContext('2d').getImageData(Math.round((b.right-x-o.left)*k)-3,Math.round((b.top+y-o.top)*k)-3,7,7).data].some((v,i)=>i%4===3&&v>120)
   return [seen(45,8),seen(45,8+22),seen(120,8)]
  })
  for(const width of [1280,1024,820,390]){
   await p.setViewportSize({width,height:840})
   let seen;for(let i=0;i<20;i++){await p.waitForTimeout(120);seen=await inkOver();if(String(seen)==='true,false,false')break}
   assert.deepEqual(seen,[true,false,false],'drawing moved at '+width)
  }
  await p.setViewportSize({width:1280,height:840})
  console.log('Drawing stays on its message at every width')
 }
 await fit(name)
}
await click('#rail [data-act=settings]')
await click('[data-act=logout]')
await p.waitForSelector('#auth [type=email]')
// Kept unless someone turns it off, as on a shared computer.
assert.equal(await p.locator('#auth [name=stay]').isChecked(),true)
await click('#auth .switch')
await click('#google:text-is("Continue with Google")')
await p.waitForSelector('.morning')
assert.equal(await p.evaluate(()=>localStorage.getItem('mw-brief')),'1')
// A second tab is signed in too, and signing out there would reach this one.
const second=await p.context().newPage()
await second.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
await second.route('https://*.supabase.co/**',r=>{const n=new URL(r.request().url()).pathname.split('/').pop();return r.fulfill({json:n==='profiles'?[{...me,is_adult:true,username:'sample'}]:n==='web_timezone'?'UTC':[],headers:{'Access-Control-Allow-Origin':'*'}})})
await second.goto('http://127.0.0.1:4173/');await second.waitForSelector('.morning')
// Closing the browser drops the cookie. The next visit starts signed out.
const jar=await p.context().cookies();assert.ok(jar.some(c=>c.name==='mw_open'&&c.expires===-1&&c.sameSite==='Strict'))
await second.close()
console.log('One sign-in serves every tab')
console.log('Sign-out and tab-only Google credential flow passed with fixtures')
// Signing in with Google looks for the backup without a question. A new account simply has none.
for(let i=0;i<60&&!driveRequests;i++)await p.waitForTimeout(50)
assert.ok(driveRequests);await p.waitForTimeout(200);assert.equal(await p.locator('#toast:has-text("backup")').count(),0,'nothing pops up about it')
await click('#rail [data-act=settings]');await p.waitForSelector('small:has-text("No Meyouww backup found")');await click('#rail [data-act=home]');await p.waitForSelector('.morning')
assert.equal(await p.locator('.restore-dialog').count(),0)
driveRequests=0
await click('.history-actions [data-act=restore]')
await p.waitForSelector('.restore-dialog')
await fit('Drive restore')
assert.equal(driveRequests,0)
const restoreDrive=()=>click('.restore-dialog [data-act=restore]')
await p.evaluate(()=>window.holdConsent=true)
await restoreDrive()
await p.waitForFunction(()=>!!window.finishConsent)
await click('.restore-dialog [data-act=close]')
await p.evaluate(()=>{window.holdConsent=false;window.finishConsent()})
await p.waitForSelector('.restore-dialog',{state:'detached'})
assert.equal(driveRequests,0)
await click('.history-actions [data-act=restore]')
await restoreDrive()
await p.waitForSelector('.restore-status:has-text("No Meyouww backup")')
driveMode='full'
await restoreDrive()
await p.waitForSelector('.restore-status:has-text("different Meyouww account")')
assert.equal(await p.evaluate(()=>localStorage.getItem('mw-sync:11111111-1111-4111-8111-111111111111')),null)
backup=driveBackup(uid,pal)
await restoreDrive()
await p.waitForSelector('#mdrive-122')
assert.equal(await p.locator('.bubble').count(),102)
assert.equal(await p.locator('.bubble .words').first().textContent(),'From backup 2')
assert.equal(await p.evaluate(()=>[...Object.values(localStorage),...Object.values(sessionStorage)].join().includes('fixture-drive-token')),false)
assert.equal(await p.locator('.threads [data-act=restore],.threads [data-act=sync]').count(),0,'no bar under the chats')
await click('#rail [data-act=settings]');await p.waitForSelector('small:has-text("Chats on this browser")');await click('#page [data-act=restore]')
await restoreDrive()
await p.waitForSelector('.restore-status:has-text("already have")')
await click('.restore-dialog [data-act=close]')
const readsBefore=driveRequests
await p.reload();await p.waitForSelector('.morning')
await click('#rail [data-act=chat]')
await p.waitForSelector('.roomlist small:text-is("From backup 122")')
await click('.roomlist [data-act="room:'+pal+'"]')
await p.waitForSelector('#mdrive-122')
assert.equal(await p.locator('.bubble').count(),102)
assert.equal(readsBefore,driveRequests)
console.log('Drive with production CSP, cancelled consent, no backup, wrong owner, repeat restore and reload passed')
// Signing in by email: Google's window can't open yet, so the next click brings the chats back by itself.
await p.evaluate(async uid=>{const m=await import('/transfer.mjs');await m.removeRecent(uid);localStorage.removeItem('mw-sync:'+uid)},uid)
blockPopup=true
await click('#rail [data-act=settings]');await click('[data-act=logout]');await p.waitForSelector('#auth [type=email]')
await p.fill('[type=email]','sample@example.invalid');await click('#auth .primary')
await p.fill('[name=code]','123456');await click('#auth .primary');await p.waitForSelector('.morning')
await p.waitForFunction(()=>window.asked===1)
assert.equal(await p.evaluate(uid=>localStorage.getItem('mw-sync:'+uid),uid),null)
blockPopup=false
await click('#rail [data-act=calendar]')
await p.waitForFunction(uid=>localStorage.getItem('mw-sync:'+uid),uid);assert.equal(await p.locator('#toast:has-text("Sync")').count(),0,'synced quietly')
assert.deepEqual([await p.evaluate(()=>window.asked),await p.locator('.restore-dialog').count()],[2,0])
await click('#rail [data-act=home]');assert.equal(await p.evaluate(()=>window.asked),2)
await click('#rail [data-act=chat]');await p.waitForSelector('.roomlist small:text-is("From backup 122")')
await click('.roomlist [data-act="room:'+pal+'"]');await p.waitForSelector('#mdrive-122')
console.log('Chats sync after sign-in without a question, also when the first popup is blocked')
// Signing in again where the chats already are: Google's second window stays shut.
await click('#rail [data-act=settings]');await click('[data-act=logout]');await p.waitForSelector('#auth [type=email]')
const windows=await p.evaluate(()=>window.asked);await click('#google:text-is("Continue with Google")');await p.waitForSelector('.morning');await p.waitForTimeout(400)
assert.equal(await p.locator('.history-actions').count(),0)
await click('#rail [data-act=calendar]');await p.waitForTimeout(200);assert.equal(await p.evaluate(()=>window.asked),windows,'one window, not two')
await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+pal+'"]');await p.waitForSelector('#mdrive-122')
console.log('Signing in again opens one Google window and keeps the chats')
// Cancellation just before the transaction must preserve both the old chat and its preview.
const rollback=await p.evaluate(async({uid,pal})=>{
 const {restoreRecent,recent,recentPreviews}=await import('/transfer.mjs')
 const old=await recent(uid,pal),ctrl=new AbortController()
 const next={...old.at(-1),id:'never-commit',at:new Date().toISOString()}
 let stopped=false
 try{await restoreRecent(uid,new Map([[pal,[next]]]),Date.now(),ctrl.signal,()=>{ctrl.abort();return true})}
 catch(e){stopped=e.name==='AbortError'}
 return [stopped,(await recent(uid,pal)).at(-1).id,(await recentPreviews(uid)).find(x=>x.peer===pal).row.id]
},{uid,pal})
assert.deepEqual(rollback,[true,'drive-122','drive-122'])
console.log('Interrupted restore retained the previous history and preview')
// Chats copied before drawings travelled with them only say "Drew on the chat". The phone never shows that as a message.
const jay=friends[1].id
await p.evaluate(async({uid,jay})=>{
 const {saveRecent}=await import('/transfer.mjs'),at=n=>new Date(Date.now()-n*60000).toISOString(),row=(id,n,text)=>({id,by:jay,at:at(n),archive:true,votes:{},reactions:{},content:{text}})
 await saveRecent(uid,jay,[row('hello-1',9,'Look at this'),row('ink-1',8,'Drew on the chat'),row('ink-2',7,'Placed a sticker on the chat'),row('hello-2',6,'Cute!')],{phone:true})
},{uid,jay})
await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+jay+'"]')
await p.waitForSelector('.ink-note:has-text("2 older drawings are")')
assert.equal(await p.locator('.bubble').count(),2)
const filled=await p.evaluate(async({uid,jay})=>{
 const {restoreRecent}=await import('/transfer.mjs')
 const old={id:'ink-1',by:jay,at:new Date(Date.now()-480000).toISOString(),archive:true,votes:{},reactions:{},content:{drawing:{marks:[{points:[{x:60,y:500},{x:300,y:500}],anchor:'m:hello-1',offset:20,rowY:500,aspect:2000,color:-4312468,width:5}]}}}
 return (await restoreRecent(uid,new Map([[jay,[old]]]),Date.now()-86400000,new AbortController().signal,()=>true)).count
},{uid,jay})
assert.equal(filled,1)
await click('.roomlist [data-act="room:'+uid+'"]');await click('.roomlist [data-act="room:'+jay+'"]')
await p.waitForSelector('.ink-note:has-text("1 older drawing is")');await p.waitForSelector('.line.inked:has-text("Look at this")')
assert.equal(await p.locator('.bubble').count(),2)
console.log('Older drawings are filled in from a backup instead of shown as text')
// A browser that is already signed in with such a copy fetches the drawings once, without being asked.
await p.evaluate(uid=>{localStorage.removeItem('mw-auto-sync:'+uid);localStorage.setItem('mw-sync:'+uid,'1700000000000')},uid)
for(const asked of [1,0]){
 await p.reload();await p.waitForSelector('.morning');await p.waitForTimeout(700)
 await click('#rail [data-act=calendar]');await p.waitForTimeout(300)
 assert.equal(await p.evaluate(()=>window.asked??0),asked)
}
console.log('An older copy on another computer catches up by itself')
// A friend's messages from the shared store: a text, and a drawing made on a phone over that text.
const fromFriend=async(id,content)=>{
 const payload=await p.evaluate(async([content,id,by,target])=>(await import('/boxes.mjs')).seal(content,id,by,[target]),[content,id,pal,{device:identity.device,pub:identity.pub}])
 shared.push({id,iv:payload.iv,box:payload.box,key:payload.keys[identity.device],by:pal,seq:shared.length+900,at:new Date(),votes:{},reactions:{}})
}
const over='55555555-5555-4555-8555-555555555555'
await fromFriend(over,{text:'Draw over me'})
await fromFriend('66666666-6666-4666-8666-666666666666',{anchor:'m:'+over,drawing:{marks:[{points:[{x:60,y:500},{x:300,y:500}],anchor:'m:'+over,offset:20,rowY:500,aspect:2000,color:-4312468,width:5}]}})
await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+pal+'"]')
await p.waitForSelector('#m'+over);await p.waitForSelector('.line.inked')
await p.waitForSelector('.thread header.is-online small:text-is("Online")')
const phoneInk=()=>p.evaluate(over=>{
 const c=document.querySelector('canvas.ink'),o=c.getBoundingClientRect(),b=document.querySelector('#m'+over).getBoundingClientRect(),k=c.width/o.width
 // Phone row: 12 px of space, then the bubble. 500 thousandths down, starting 60 thousandths across a phone-wide page.
 const y=b.top-12+(b.height+12)/2,x=b.left-14+400*.2
 return c.getContext('2d').getImageData(Math.round((x-o.left)*k),Math.round((y-o.top)*k),1,1).data[3]>200
},over)
for(const width of [1366,900,414]){await p.setViewportSize({width,height:840});let ok;for(let i=0;i<20&&!ok;i++){await p.waitForTimeout(150);ok=await phoneInk()}assert.ok(ok,'phone drawing misplaced at '+width)}
await p.setViewportSize({width:1280,height:840})
console.log('A drawing made on a phone sits on the same message here')
// Stickers placed on a phone: on that message, on one that has since been deleted, and on one too old to be here.
const stamp=(anchor,x,sticker)=>({points:[{x,y:400}],anchor,offset:10,rowY:500,aspect:2000,sticker:'whity:'+sticker,stickerSize:70,rotation:20})
await fromFriend('77777777-7777-4777-8777-777777777777',{drawing:{marks:[stamp('m:'+over,820,'MoodWave')]}})
await fromFriend('88888888-8888-4888-8888-888888888888',{drawing:{marks:[stamp('m:99999999-9999-4999-8999-999999999999',600,'LoveYou')]}})
await fromFriend('99999999-1111-4111-8111-999999999999',{sticker:'PartyWow'})
await p.waitForSelector('.bubble img[alt="Whity party wow"]',{timeout:20000})
await p.evaluate(()=>{const t=document.querySelector('.timeline');t.scrollTop=t.scrollHeight})
const stampAt=x=>p.waitForFunction(([over,x])=>{
 const c=document.querySelector('canvas.ink'),o=c.getBoundingClientRect(),b=document.querySelector('#m'+over).getBoundingClientRect(),k=c.width/o.width
 const y=b.top-12+(b.height+12)/2,px=b.left-14+400*x/1000
 const d=c.getContext('2d').getImageData(Math.round((px-o.left-12)*k),Math.round((y-o.top-12)*k),Math.round(24*k),Math.round(24*k)).data
 return d.filter((v,i)=>i%4===3&&v>200).length>d.length/4*.6
},[over,x])
await stampAt(820);await stampAt(600)
assert.ok(pictures.has('p06_01.webp')&&pictures.has('love_you.webp'),'the phone’s own stickers')
if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/stickers.png'})
await click('.composer [data-act=stickers]')
assert.deepEqual([await p.locator('#sheet .packs button').count(),await p.locator('#sheet .pack button:visible').count()],[20,19])
// The owner's newer ones: small they hold still, sent they move.
await click('#sheet .packs button:has-text("On the phone")');assert.equal(await p.locator('#sheet .pack button:visible').count(),21)
assert.match(await p.locator('#sheet .pack button:visible img').first().getAttribute('src'),/^\/stickers\/p23_01/)
await click('#sheet .packs button:has-text("Moods")')
assert.equal(await p.locator('#sheet .pack button:visible').count(),10)
if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/packs.png'})
await click('#sheet [data-act="sticker:p06_02"]')
await p.waitForSelector('.bubble.mine img[alt="Whity mood cozy"]')
console.log('Placed and sent stickers match the phone')
// No labels between the messages. Drawings are listed in the message's menu and in Share.
assert.doesNotMatch(await p.locator('.timeline').innerText(),/Drawing/)
await p.locator('#m'+over+' [data-act^=actions]').click()
assert.equal(await p.locator('#sheet .menu [data-act^=actions]').count(),3)
await click('#sheet .menu [data-act^=actions]:has-text("Sticker")');await p.waitForSelector('#sheet h2:text-is("Drawing")')
await click('#sheet [data-act=close]');await click('.composer [data-act=add]');await click('#sheet [data-act=drawings]')
await p.waitForSelector('#sheet h2:text-is("Drawings on this chat")');assert.equal(await p.locator('#sheet .contact').count(),3)
if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/layers.png'})
await click('#sheet [data-act=close]')
await click('#rail [data-act=settings]')
await click('[data-act=backup]')
await p.waitForSelector('.restore-dialog')
await fit('Drive backup')
await click('.restore-dialog [data-act=save]')
await p.waitForSelector('.restore-dialog',{state:'detached'})
assert.equal(saved.length,1)
assert.deepEqual(removed,['android-backup'])
console.log('Backup to Drive kept the phone’s file until the new one was saved')
// A name change must not wipe the private nickname, and a colour choice stays on this browser.
await click('[data-act=rename]');await p.fill('#sheet [name=display]','Sam Ple');await click('#sheet .primary')
await p.waitForSelector('.identity h2:text-is("Sam Ple")')
assert.equal(renamed.p_nickname,'secret nick')
await click('[data-act="sky:dusk"]');await click('[data-act="motion:off"]')
await p.reload();await p.waitForSelector('.morning')
assert.deepEqual(await p.evaluate(()=>{const r=document.documentElement;return [r.dataset.sky,r.dataset.motion,getComputedStyle(r).getPropertyValue('--accent').trim()]}),['dusk','off','#9a45b8'])
await p.waitForSelector('#rail .avatar.photo img')
console.log('Name, sky, motion and profile photo passed')
shared=[]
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
await fit('QR sign-in')
phoneKey=phone(await p.evaluate(()=>window.testQR),'web2')
push({type:'pair',code:'123456'})
await p.waitForSelector('#mold-119')
assert.equal(await p.locator('.sync-notice').count(),0)
assert.ok(closed)
assert.equal(await p.locator('.bubble').count(),101)
assert.equal(claims,1)
await click('.pin-strip [data-act=pins]')
await p.waitForSelector('#mold-1.jumped')
await click('.thread .latest')
await p.waitForFunction(()=>document.querySelector('.thread .latest').hidden)
console.log('QR login opened the newest imported chat immediately and returned to it after viewing old pins')
await p.reload();await p.waitForSelector('.morning')
await click('#rail [data-act=chat]')
await p.waitForSelector('.roomlist small:text-is("Note 119")')
await click('.roomlist [data-act="room:'+pal+'"]')
await p.waitForSelector('#mold-119')
assert.equal(await p.locator('.bubble').count(),101)
assert.equal(await p.locator('.bubble .words').first().textContent(),'Note 1')
// An existing email or Google session can import without a second login.
await click('#rail [data-act=settings]');await click('#page [data-act=sync]')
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
await p.reload();await p.waitForSelector('.morning')
await click('#rail [data-act=chat]')
await p.waitForSelector('.roomlist small:text-is("Synced 119")')
await click('.roomlist [data-act="room:'+pal+'"]')
await p.waitForSelector('#mold-119 .words:text-is("Synced 119")')
assert.equal(await p.locator('.bubble').count(),101)
console.log('In-chat sync, wrong-account rejection, retry, persistence and no duplicate messages passed')
await click('#rail [data-act=calendar]');await p.waitForSelector('.toc-root')
await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+uid+'"]')
await p.fill('textarea','The phone has disconnected')
await click('.composer .primary');await p.waitForSelector('text=The phone has disconnected')
console.log('Independent QR login, 100 + old pin after phone exit, reload, calendar and send passed')
assert.deepEqual(errors,[])
console.log('Sign-up, storage, cycle mark, encrypted note, pin and on-chat drawing passed')
}finally{await browser.close()}
