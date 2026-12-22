// Reading back, opening chats and recording a voice note, against fixtures. No account or real microphone is used.
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {chromium} from 'playwright'
const browser=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome',args:['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream']})
const shots=process.env.SHOTS
const picture=readFileSync(new URL('../web/assets/whity_flowers.webp',import.meta.url))
try{
const id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'other',avatar_path:null}
const mira={id:id(2),display_name:'Mira',username:'mirai',level:'partner',label:'girlfriend'},jay={id:id(3),display_name:'Jay',username:'jaybird',level:'friend'}
const context=await browser.newContext({serviceWorkers:'block',viewport:{width:1280,height:840},permissions:['microphone']})
const p=await context.newPage();p.setDefaultTimeout(8000)
const errors=[],asked=[];p.on('pageerror',e=>errors.push(e.message));p.on('dialog',d=>d.accept())
let ident,slow=0;const rows={[mira.id]:[],[jay.id]:[]},sentRows=[]
await p.addInitScript(()=>{localStorage['mw-motion']||='calm'})
await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
// Pictures arrive late, as they do on a phone.
await p.route('**/stickers/*.webp',async r=>{await new Promise(ok=>setTimeout(ok,700));r.fulfill({contentType:'image/webp',body:picture}).catch(()=>{})})
await p.route('https://*.supabase.co/**',async r=>{
 const req=r.request(),name=new URL(req.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}
 if(req.method()==='OPTIONS')return r.fulfill({status:204,headers})
 const a=req.postDataJSON()||{};asked.push(name);let json=[]
 if(name==='profiles')json=[me]
 if(name==='list_friends')json=[mira,jay]
 if(name==='web_timezone')json='UTC'
 if(['web_inbox','wallpaper_feedback'].includes(name))json={}
 if(name==='unread_activity_count')json=0
 if(name==='set_presence')json={status:'ok'}
 if(name==='peer_presence')json={status:'ok',online:false}
 if(name==='call_command')json={state:'unavailable',items:[]}
 if(name==='web_chat'){
  if(a.op==='enroll'){ident={...a.arg,owner:me.id};json={ok:true}}
  if(a.op==='keys')json=[ident,{...ident,owner:mira.id,device:'d2'}]
  if(a.op==='read'){
   if(slow)await new Promise(ok=>setTimeout(ok,slow))
   const list=rows[a.peer]||[],stamp=String(list.length);json=a.arg.stamp===stamp?{same:true}:{rows:list,stamp}
  }
  if(a.op==='send'){sentRows.push(a.arg);json={ok:true}}
 }
 r.fulfill({json,headers}).catch(()=>{})
})
const click=q=>p.locator(q).first().click()
await p.goto('http://127.0.0.1:4173/')
await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e9,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
await p.reload();await p.waitForSelector('.morning')
for(let i=0;i<60&&!ident;i++)await p.waitForTimeout(100)
let made=0
async function add(peer,content,by=peer){
 const n=++made,mid='00000000-1111-4111-8111-'+String(n).padStart(12,'0')
 const pay=await p.evaluate(async([c,m,by,t])=>(await import('/boxes.mjs')).seal(c,m,by,[t]),[content,mid,by,{device:ident.device,pub:ident.pub}])
 rows[peer].push({id:mid,iv:pay.iv,box:pay.box,key:pay.keys[ident.device],by,at:new Date(Date.now()-36e5+n*2e4).toISOString(),votes:{},reactions:{},pinned:false});return mid
}
const ids=[];for(let i=1;i<=50;i++)ids.push(await add(mira.id,i%9===0?{sticker:'whity:hi'}:{text:'Line '+i}))
await add(jay.id,{text:'Hello from Jay'})
await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+mira.id+'"]')
await p.waitForSelector('#m'+ids.at(-1))
const gap=()=>p.evaluate(()=>{const t=document.querySelector('.timeline');return Math.round(t.scrollHeight-t.scrollTop-t.clientHeight)})
const top=i=>p.evaluate(m=>Math.round(document.querySelector('#m'+m).getBoundingClientRect().top),i)
const poll=()=>p.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')))
const until=async(fn,why)=>{for(let i=0;i<40;i++){if(await fn())return;await p.waitForTimeout(50)}assert.fail(why)}
assert.ok(await gap()<3,'opens at the newest message')
// Content that grows between an automatic scroll and its event must not look like reading back.
await p.evaluate(()=>{const t=document.querySelector('.timeline'),x=document.createElement('div');x.className='grown';x.style.height='300px';t.append(x);t.dispatchEvent(new Event('scroll'))})
await p.evaluate(()=>{const i=document.querySelector('.timeline img');i.dispatchEvent(new Event('load'))})
assert.ok(await gap()<3,'late content is followed');await p.evaluate(()=>document.querySelector('.grown').remove())
// Scroll back while pictures are still on their way: nothing may pull the reader down.
await p.locator('.timeline').hover();await p.mouse.wheel(0,-1200);await p.waitForTimeout(150)
const seen=ids[24];await p.evaluate(m=>document.querySelector('#m'+m).scrollIntoView({block:'center'}),seen);await p.waitForTimeout(80)
await p.evaluate(m=>{document.querySelector('#m'+m).closest('.line').mine=1},seen)
await p.waitForTimeout(1000)
const before=await top(seen);assert.ok(await gap()>400)
const fresh=await add(mira.id,{text:'A new one'});await poll();await p.waitForSelector('#m'+fresh,{state:'attached'});await p.waitForTimeout(200)
assert.ok(Math.abs(await top(seen)-before)<=2,'a new message moved the page')
assert.equal(await p.evaluate(m=>document.querySelector('#m'+m).closest('.line').mine,seen),1,'unchanged messages are drawn again')
// Something above changes too: an older message is edited into a longer one.
const older=rows[mira.id][3],pay=await p.evaluate(async([m,by,t])=>(await import('/boxes.mjs')).seal({text:('Longer now. ').repeat(60)},m,by,[t]),[older.id,mira.id,{device:ident.device,pub:ident.pub}])
rows[mira.id][3]={...older,iv:pay.iv,box:pay.box,key:pay.keys[ident.device],edited:new Date().toISOString()};await add(mira.id,{text:'And another'});await poll()
await p.waitForSelector('#m'+older.id+' .words:has-text("Longer now")',{state:'attached'});await p.waitForTimeout(200)
assert.ok(Math.abs(await top(seen)-before)<=2,'an edit above moved the page')
assert.ok(await p.locator('.latest').isVisible())
await click('.latest');await until(async()=>await gap()<3,'Jump to latest')
const last=await add(mira.id,{sticker:'whity:hi'});await poll();await p.waitForSelector('#m'+last);await p.waitForTimeout(1000)
assert.ok(await gap()<3,'at the bottom, new messages and late pictures are followed')
console.log('Reading back stays put, and the newest message is followed only from the bottom')
// Another chat replaces only the thread, and coming back is instant.
await p.evaluate(()=>{document.querySelector('.threads').kept=1});const lists=asked.filter(n=>n==='list_friends').length
await click('.roomlist [data-act="room:'+jay.id+'"]');await p.waitForSelector('.words:text-is("Hello from Jay")')
assert.equal(await p.evaluate(()=>document.querySelector('.threads').kept),1);assert.equal(await p.locator('.contact.chosen strong').textContent(),'Jay')
assert.equal(asked.filter(n=>n==='list_friends').length,lists);assert.equal(await p.locator('.thread').count(),1)
slow=1500;await click('.roomlist [data-act="room:'+mira.id+'"]');await p.waitForSelector('#m'+last,{timeout:900});assert.ok(await gap()<3);slow=0
await p.setViewportSize({width:390,height:844});await p.waitForTimeout(250)
await click('.thread [data-act=back]');await p.waitForTimeout(120);assert.equal(await p.locator('.thread.ghost').count(),1,'the chat slides away')
await p.waitForTimeout(500);assert.equal(await p.locator('.ghost').count(),0);assert.ok(await p.locator('.roomlist').isVisible())
await click('.roomlist [data-act="room:'+mira.id+'"]');await p.waitForTimeout(120)
assert.equal(await p.evaluate(()=>document.querySelector('.chats').classList.contains('entering')),true)
if(shots)await p.screenshot({path:shots+'/chat-opening.png'})
await p.waitForTimeout(500);assert.ok(await p.locator('.composer').isVisible());assert.ok(!await p.locator('.roomlist').isVisible())
console.log('Chats open in place on a computer and slide on a phone')
// Low voices move the bars on the left, high ones on the right.
const maths=await p.evaluate(async()=>{
 const {pitches,outline,clock}=await import('/voice.mjs')
 const tone=hz=>{const d=new Uint8Array(1024);d[Math.round(hz/(48000/2048))]=255;return pitches(d,48000,24).indexOf(1)}
 return {tones:[200,1000,3500].map(tone),still:Math.max(...pitches(new Uint8Array(1024),48000,12)),kept:[outline([.1,.9,.2,.3],2),outline([.5],3),outline([],2)],times:[0,5400,65000].map(clock)}
})
assert.ok(maths.tones[0]>=0&&maths.tones[0]<maths.tones[1]&&maths.tones[1]<maths.tones[2]);assert.equal(maths.still,0)
assert.deepEqual(maths.kept,[[.9,.3],[.5,.5,.5],[0,0]]);assert.deepEqual(maths.times,['00:00','00:05','01:05'])
// The recording pill: throw away, then send.
await click('[data-act=mic]');await p.waitForSelector('.recording');assert.ok(!await p.locator('.composer').isVisible())
const box=q=>p.locator(q).boundingBox()
await p.waitForTimeout(1300)
// The test microphone beeps now and then, so look for a while.
const loudest=()=>p.evaluate(()=>{const c=document.querySelector('.voicebar canvas'),d=c.getContext('2d').getImageData(0,0,c.width,c.height).data;let tall=0;for(let x=0;x<c.width;x++){let n=0;for(let y=0;y<c.height;y++)if(d[(y*c.width+x)*4+3]>90)n++;tall=Math.max(tall,n/c.height)}return tall})
assert.equal(await p.locator('.voicebar time').textContent(),'00:01')
await until(async()=>await loudest()>.35,'the bars move with the voice')
if(shots)await p.screenshot({path:shots+'/recording-phone.png'})
for(const width of [320,390]){await p.setViewportSize({width,height:844});await p.waitForTimeout(80);const t=await box('.voicebar time'),s=await box('.recording [data-act=voice-send]');assert.ok(t.x+t.width<=s.x&&s.x+s.width<=width,'the pill fits at '+width)}
// Stop, listen, then decide.
await click('[data-act=voice-stop]');await p.waitForSelector('[data-act=voice-stop][aria-label=Listen]');await p.waitForTimeout(200)
const held=await p.locator('.voicebar time').textContent();await p.waitForTimeout(1200);assert.equal(await p.locator('.voicebar time').textContent(),held,'the time stands still once stopped')
assert.ok(await loudest()>.3,'what was said stays drawn')
await click('[data-act=voice-stop]');await p.waitForSelector('[data-act=voice-stop][aria-label=Pause]');if(shots)await p.screenshot({path:shots+'/recording-listen.png'})
await p.waitForSelector('[data-act=voice-stop][aria-label=Listen]');assert.equal(sentRows.length,0)
await click('[data-act=voice-cancel]');await p.waitForSelector('.composer');assert.equal(await p.locator('.recording').count(),0);assert.equal(sentRows.length,0)
await click('[data-act=mic]');await p.waitForSelector('.recording');await p.waitForTimeout(1100);await click('[data-act=voice-send]')
await until(()=>sentRows.length===1,'the voice note was sent');await p.waitForSelector('.composer')
await click('[data-act=mic]');await p.waitForSelector('.recording');await p.waitForTimeout(1000);await click('[data-act=voice-stop]');await p.waitForSelector('[aria-label=Listen]');await click('[data-act=voice-send]')
await until(()=>sentRows.length===2,'a stopped voice note sends too');await p.waitForSelector('.composer')
await click('[data-act=mic]');await p.waitForSelector('.recording');await click('[data-act=voice-send]');await p.waitForSelector('#toast:has-text("Talk a little longer")',{state:'attached'});assert.equal(sentRows.length,2)
if(shots){await p.setViewportSize({width:1280,height:840});await click('[data-act=mic]');await p.waitForTimeout(3500);await p.screenshot({path:shots+'/recording-desk.png'})}
console.log('Voice recording moves with the voice, can be heard first, thrown away and sent')
// Buttons roll their letters, keep their size and go back to plain text.
await p.setViewportSize({width:1280,height:840});await p.reload();await p.waitForSelector('.morning');await p.mouse.move(2,2)
const open=p.locator('.morning [data-act=chat]');await p.waitForSelector('#splash',{state:'detached'});await p.waitForTimeout(1200)
const was=await open.boundingBox();await open.hover();await p.waitForSelector('.morning [data-act=chat].rolled .roll')
assert.equal(await open.getAttribute('aria-label'),'Open chats');assert.equal((await open.textContent()).trim(),'Open chats')
await p.waitForTimeout(700);const now=await open.boundingBox();assert.ok(Math.abs(now.width-was.width)<1&&Math.abs(now.height-was.height)<1,'the button keeps its size')
assert.notEqual(await p.evaluate(()=>getComputedStyle(document.querySelector('.rolled .roll i:last-child')).transform),'none')
await p.mouse.move(2,2);await until(async()=>!await p.locator('.roll').count(),'the plain text comes back');assert.equal(await open.getAttribute('aria-label'),null)
await p.keyboard.press('Tab');await p.keyboard.press('Tab');await p.waitForSelector('#rail .rolled');await p.evaluate(()=>document.activeElement.blur());await until(async()=>!await p.locator('.roll').count(),'and after the keyboard')
let tried=0
for(const [width,tabs] of [[1280,['home','people','calendar','draw','calls','stickers','alarms','cycle','inbox','settings','chat']],[390,['home','chat','calendar']]]){
 await p.setViewportSize({width,height:840})
 for(const tab of tabs){
  await click('#rail [data-act='+tab+']');await p.waitForSelector(tab==='chat'?'.roomlist':tab==='home'?'.morning':'#page .heading');await p.waitForTimeout(500);await p.mouse.move(2,2)
  const r=await p.evaluate(async()=>{
   const {roll,unroll}=await import('/roll.mjs'),bad=[];let n=0
   const all=[...document.querySelectorAll('#page button,#rail button')].filter(b=>b.offsetWidth&&!b.matches('.rolled'))
   for(const b of all){
    const text=b.textContent,one=b.getBoundingClientRect(),up=roll(b),two=b.getBoundingClientRect()
    if(up){n++;if(Math.abs(one.width-two.width)>1||Math.abs(one.height-two.height)>1)bad.push([text,one.width,two.width,one.height,two.height]);if(b.matches('.contact,.tile,.stage,.account'))bad.push(['card '+text])}
    for(const s of b.querySelectorAll('.roll')){const c=getComputedStyle(s);if(c.overflowY!=='clip'||Math.abs(s.offsetHeight-parseFloat(c.getPropertyValue('--line')))>1)bad.push(['both copies show '+text])}
    if(b.textContent!==text)bad.push(['text '+text]);unroll(b)
   }
   await new Promise(ok=>setTimeout(ok,750))
   return {n,bad,left:document.querySelectorAll('.roll').length}
  })
  assert.deepEqual(r.bad,[],tab+' at '+width);assert.equal(r.left,0);tried+=r.n
 }
}
assert.ok(tried>60,'most text buttons roll: '+tried)
await p.evaluate(()=>{document.documentElement.dataset.motion='off'});assert.equal(await p.evaluate(async()=>(await import('/roll.mjs')).roll(document.querySelector('#rail button'))),false)
console.log('Rolling letters passed on '+tried+' buttons')
assert.deepEqual(errors,[])
}finally{await browser.close()}
