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
let wait=null,drops=0,refuse=false,keep=false;const goes=[],reacted=[]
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
  if(a.op==='send'||a.op==='react'){
   goes.push(a.arg.id);if(drops){drops--;return r.abort()}
   if(wait)await wait
   if(refuse)return r.fulfill({status:400,json:{message:'Not today'},headers})
   json={ok:true};if(a.op==='react')reacted.push(a.arg.emoji)
   else{sentRows.push(a.arg);if(keep){const y=a.arg.payload;rows[a.peer].push({id:a.arg.id,iv:y.iv,box:y.box,key:y.keys[ident.device],by:me.id,at:new Date().toISOString(),votes:{},reactions:{},pinned:false})}}
  }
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
// What you write is on the page at once and the box is free again. It is sent in order, and only once.
keep=true;let go;wait=new Promise(ok=>{go=ok})
const write=async t=>{await p.fill('.composer textarea',t);await p.keyboard.press('Enter')},mine=t=>p.locator('.bubble.mine:has(.words:text-is("'+t+'"))')
await p.locator('.composer textarea').focus();await write('One');await mine('One').waitFor({timeout:900});await write('Two');await mine('Two').waitFor({timeout:900})
assert.equal(await p.locator('.bubble.sending').count(),2);assert.equal(await p.inputValue('.composer textarea'),'');assert.equal(sentRows.length,0);assert.ok(await gap()<3)
go();wait=null;await until(async()=>await p.locator('.bubble.sending').count()===0,'sent');assert.equal(sentRows.length,2);assert.deepEqual(goes.slice(-2),sentRows.map(x=>x.id));assert.equal(await mine('One').count()+await mine('Two').count(),2)
assert.deepEqual(await p.locator('.bubble.mine .words').allTextContents().then(a=>a.slice(-2)),['One','Two'])
// The answer gets lost: the same message goes again, with the same id.
drops=1;await write('Three');await until(async()=>sentRows.length===3,'sent again');assert.equal(goes.at(-1),goes.at(-2));await until(async()=>await p.locator('.bubble.sending').count()===0,'there');assert.equal(await mine('Three').count(),1)
// The server says no: the words come back to the box.
refuse=true;await write('Four');await until(async()=>await p.inputValue('.composer textarea')==='Four','back in the box');assert.equal(await mine('Four').count(),0);refuse=false;await p.fill('.composer textarea','')
// A heart shows before the server has it, and goes if it can't.
const heart=async()=>{await click('#m'+last+' [data-act^=actions]');await click('#sheet [data-act="react:❤️"]')},hearts=()=>p.locator('#m'+last+' .feels:has-text("❤️")').count()
wait=new Promise(ok=>{go=ok});await heart();await until(async()=>await hearts()===1,'at once');assert.equal(reacted.length,0);refuse=true;go();wait=null;await until(async()=>await hearts()===0,'taken back');refuse=false
sentRows.length=0;keep=false;console.log('Sent messages and hearts show at once, in order, and never twice')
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
const box=q=>p.locator(q).first().boundingBox()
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
for(const [width,tabs] of [[1280,['home','people','calendar','draw','calls','stickers','alarms','cycle','inbox','settings','chat']],[390,['home','chat','cycle']]]){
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
   // The plain text comes back after about 0.6 s; a busy machine takes longer, but it must come back.
   for(const end=performance.now()+6000;document.querySelector('.roll')&&performance.now()<end;)await new Promise(ok=>setTimeout(ok,50))
   return {n,bad,left:document.querySelectorAll('.roll').length}
  })
  assert.deepEqual(r.bad,[],tab+' at '+width);assert.equal(r.left,0);tried+=r.n
 }
}
assert.ok(tried>60,'most text buttons roll: '+tried)
// Stickers go anywhere: drag one out of the picker, drop it on the far side of a wide chat, move it, send it.
await p.setViewportSize({width:1280,height:840});await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+mira.id+'"]');await p.waitForSelector('.composer');await p.waitForTimeout(500)
const chatBox=await box('.timeline'),sent=()=>p.evaluate(()=>window.boxed.at(-1))
await p.evaluate(()=>{const seal=crypto.subtle.encrypt.bind(crypto.subtle);window.boxed=[];crypto.subtle.encrypt=(a,k,d)=>{try{const t=JSON.parse(new TextDecoder().decode(d));if(t.drawing)window.boxed.push(t)}catch{}return seal(a,k,d)}})
const dragOut=async(x,y)=>{
 await click('.composer [data-act=stickers]');await p.waitForSelector('#sheet .stickers.pack:not([hidden]) img');await p.waitForTimeout(350)
 const from=await box('#sheet .stickers.pack:not([hidden]) button');await p.mouse.move(from.x+from.width/2,from.y+from.height/2);await p.mouse.down()
 await p.mouse.move(from.x+from.width/2+14,from.y+from.height/2,{steps:3});await p.waitForSelector('.sticker-drag img');assert.equal(await p.locator('#sheet[open]').count(),0,'the picker steps aside')
 await p.mouse.move(x,y,{steps:8})
}
// A chat with nothing in it yet still opens.
const full=rows[mira.id];rows[mira.id]=[];await click('#rail [data-act=home]');await p.waitForSelector('.morning');await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+mira.id+'"]');await p.waitForSelector('.first-page [data-act=restore]')
rows[mira.id]=full;await poll();await p.waitForFunction(()=>document.querySelectorAll('.bubble').length>5);await p.waitForTimeout(400)
const stickerCount=await p.locator('.bubble').count()
await dragOut(20,300);assert.equal(await p.locator('.sticker-drag.over').count(),0);await p.mouse.up();await p.waitForSelector('.sticker-drag',{state:'detached'});assert.equal(await p.locator('.brushes').count(),0,'dropped outside: nothing happens')
for(const [where,part] of [['l',.12],['l',.55],['r',.95]]){
 const x=chatBox.x+chatBox.width*part,y=chatBox.y+chatBox.height*.4
 await dragOut(x,y);await p.waitForSelector('.sticker-drag.over img')
 if(shots&&part===.55)await p.screenshot({path:shots+'/stick-a.png'})
 await p.mouse.up();await p.waitForSelector('.brushes .adjust:not([hidden])')
 const drawnAt=()=>p.evaluate(()=>{const c=document.querySelector('.ink'),b=c.getBoundingClientRect(),d=c.getContext('2d').getImageData(0,0,c.width,c.height).data;let l=1e9,r=-1,t=1e9,o=-1;for(let j=0;j<c.height;j+=2)for(let i=0;i<c.width;i+=2)if(d[(j*c.width+i)*4+3]>40){l=Math.min(l,i);r=Math.max(r,i);t=Math.min(t,j);o=Math.max(o,j)}const s=b.width/c.width;return r<0?null:[b.x+(l+r)/2*s,b.y+(t+o)/2*s,(r-l)*s]})
 const others=await p.locator('.line.inked').count()
 let at;await until(async()=>(at=await drawnAt()),'the sticker shows')
 if(!others)assert.ok(Math.abs(at[0]-x)<12&&at[2]<110,'it lands where it was dropped: '+at+' for '+x)
 if(shots&&part===.55)await p.screenshot({path:shots+'/stick-b.png'})
 const n=await p.evaluate(()=>window.boxed.length);await click('.brushes [data-act=send]');await p.waitForSelector('.brushes',{state:'detached'});await until(()=>p.evaluate(n=>window.boxed.length>n,n),'sent')
 const mark=(await sent()).drawing.marks[0]
 assert.ok(mark.sticker&&mark.wide&&Number.isInteger(mark.points[0].x)&&mark.points[0].x>=80&&mark.points[0].x<=920,'whole on a phone too: '+JSON.stringify(mark))
 await add(mira.id,await sent(),me.id);await poll();await until(async()=>await p.locator('.line.inked').count()>0,'the other side has it');await p.waitForTimeout(300)
 if(!others){const after=await drawnAt();assert.ok(Math.abs(after[0]-x)<14,'and stays there once sent: '+after[0]+' for '+x)}
}
if(shots)await p.screenshot({path:shots+'/stick-c.png'})
assert.equal(await p.locator('.bubble').count(),stickerCount,'none of them became a message')
// The pen reaches the whole width too.
await click('.composer [data-act=add]');await click('#sheet [data-act=blank]');await p.waitForSelector('.brushes');const inkFrame=await box('.ink-frame'),lineBox=await p.evaluate(()=>{const r=[...document.querySelectorAll('.timeline .line')].at(-1).getBoundingClientRect();return [r.left,r.right]})
assert.ok(inkFrame.x<=lineBox[0]&&inkFrame.x+inkFrame.width>=lineBox[1],'the sheet covers every message')
await click('.brushes [data-act=exit]')
// Fingers: hold to pick up, a flick still scrolls the picker.
const finger=(type,x,y)=>p.evaluate(([type,x,y])=>{const el=window.touched||=document.querySelector('#sheet .stickers.pack:not([hidden]) button'),t=new Touch({identifier:1,target:el,clientX:x,clientY:y});const e=new TouchEvent(type,{bubbles:true,cancelable:true,touches:type==='touchend'?[]:[t],changedTouches:[t]});el.dispatchEvent(e);if(type==='touchend')window.touched=null;return e.defaultPrevented},[type,x,y])
await p.setViewportSize({width:390,height:844});await p.waitForTimeout(200)
await click('.composer [data-act=stickers]');await p.waitForSelector('#sheet .stickers.pack:not([hidden]) img');await p.waitForTimeout(350)
const cell=await box('#sheet .stickers.pack:not([hidden]) button'),cx=cell.x+cell.width/2,cy=cell.y+cell.height/2
await finger('touchstart',cx,cy);assert.equal(await finger('touchmove',cx,cy-30),false,'a flick scrolls');await finger('touchend',cx,cy-30);await p.waitForTimeout(300);assert.equal(await p.locator('.sticker-drag').count(),0)
await finger('touchstart',cx,cy);await p.waitForSelector('.sticker-drag img');assert.equal(await finger('touchmove',200,300),true);await p.waitForSelector('.sticker-drag.over img')
if(shots)await p.screenshot({path:shots+'/stick-phone.png'})
await finger('touchend',200,300);await p.waitForSelector('.brushes .adjust:not([hidden])');await click('.brushes [data-act=send]');await p.waitForSelector('.brushes',{state:'detached'})
assert.equal((await sent()).drawing.marks[0].wide,undefined,'a phone needs no extra note')
console.log('Stickers can be dragged from the picker to anywhere on the chat')
// Pull a message to the right to answer it. A small pull, or one to the left, does nothing.
await p.setViewportSize({width:1280,height:840});await p.waitForTimeout(300);await click('.thread .latest').catch(()=>{});
const words=p.locator('.line[data-id] .bubble.simple').last(),where=await words.boundingBox(),said=await words.locator('.words').textContent(),py=where.y+where.height/2
const pull=async(by,up=true)=>{await p.mouse.move(where.x+20,py);await p.mouse.down();await p.mouse.move(where.x+20+by/2,py,{steps:4});await p.mouse.move(where.x+20+by,py+3,{steps:4});if(up)await p.mouse.up()}
await pull(40);assert.equal(await p.locator('.reply').isVisible(),false);await pull(-90);assert.equal(await p.locator('.reply').isVisible(),false);await p.evaluate(()=>getSelection().removeAllRanges())
await pull(120,false);await p.waitForSelector('.swipe-mark.armed');assert.ok((await words.boundingBox()).x-where.x>60);if(shots)await p.screenshot({path:shots+'/swipe.png'})
await p.mouse.up();await p.waitForSelector('.reply:not([hidden])');assert.ok((await p.locator('.reply').textContent()).includes(said));assert.equal(await p.locator('.swipe-mark').count(),0)
await p.waitForTimeout(250);assert.ok(Math.abs((await words.boundingBox()).x-where.x)<1,'it slides back');assert.equal(await p.evaluate(()=>document.activeElement.name),'msg')
if(shots)await p.screenshot({path:shots+'/swipe-bar.png'})
await click('.reply [data-act=clear]');assert.equal(await p.locator('.reply').isVisible(),false)
console.log('Dragging a message to answer it passed')
// The sketch page arrives through ink, from the tap, and only changes while covered.
await p.setViewportSize({width:1280,height:840});await click('#rail [data-act=home]');await p.waitForSelector('.morning')
await p.evaluate(()=>{
 window.ink=[];const page=document.querySelector('#page')
 const look=()=>{const c=document.querySelector('.spill');if(c){const g=c.getContext('2d'),at=(x,y)=>g.getImageData(Math.min(c.width-1,Math.round(x*c.width)),Math.min(c.height-1,Math.round(y*c.height)),1,1).data[3]>200
  window.ink.push({view:page.dataset.view,corners:[at(0,0),at(1,0),at(0,1),at(1,1)],middle:at(.5,.5),tap:at(.08,window.tapY/innerHeight),top:document.elementFromPoint(600,400)===c})}
  requestAnimationFrame(look)}
 look()
})
const pen=await p.locator('#rail [data-act=draw]').boundingBox();await p.evaluate(y=>{window.tapY=y},pen.y+pen.height/2)
await p.mouse.click(1280*.08,pen.y+pen.height/2);await p.waitForSelector('.spill')
if(shots){await p.waitForTimeout(430);await p.screenshot({path:shots+'/spill-a.png'});await p.waitForSelector('.drawpad',{state:'attached'});await p.waitForTimeout(420);await p.screenshot({path:shots+'/spill-b.png'})}
await p.waitForSelector('.spill',{state:'detached',timeout:9000});assert.ok(await p.locator('.drawpad').isVisible())
const ink=await p.evaluate(()=>window.ink),flood=ink.filter(f=>f.view!=='draw'),first=ink.find(f=>f.view==='draw')
assert.ok(flood.some(f=>f.tap&&!f.corners[1]&&!f.corners[3]),'it starts at the tap');assert.ok(first.corners.every(Boolean),'the page changes under full cover')
assert.ok(ink.every(f=>f.top),'nothing can be tapped through it');assert.ok(ink.some(f=>f.view==='draw'&&!f.middle&&f.corners.some(Boolean)),'it clears from the middle')
await click('#rail [data-act=draw]');await p.waitForTimeout(150);assert.equal(await p.locator('.spill').count(),0,'already there: no ink')
await click('#rail [data-act=chat]');await click('.roomlist [data-act="room:'+mira.id+'"]')
await click('.composer [data-act=add]');await click('#sheet [data-act=wallpaper]');await p.waitForSelector('.spill');assert.equal(await p.locator('#sheet[open]').count(),0,'a dialog never covers the ink')
await p.waitForSelector('.spill',{state:'detached',timeout:9000});assert.ok(await p.locator('.drawpad').isVisible())
await click('#rail [data-act=home]');await p.waitForSelector('.morning');await p.evaluate(()=>{document.documentElement.dataset.motion='off'})
await click('#rail [data-act=draw]');await p.waitForTimeout(120);assert.equal(await p.locator('.spill').count(),0,'no motion, no ink');await p.waitForSelector('.drawpad')
console.log('Ink into the sketch page passed')
// A ribbon follows the mouse, then leaves nothing running.
await click('#rail [data-act=home]');await p.waitForSelector('.morning')
const wave=async(x=500,y=300)=>{await p.mouse.move(x,y);for(let i=1;i<=14;i++)await p.mouse.move(x+i*26,y+Math.sin(i/2)*60)}
const ribbon=()=>p.evaluate(()=>[...document.querySelectorAll('.trail path')].filter(l=>l.getAttribute('d')).length)
await wave();assert.equal(await ribbon(),0,'no motion, no ribbon')
await p.evaluate(()=>{delete document.documentElement.dataset.motion});await wave();assert.equal(await ribbon(),5,'five colours')
if(shots){await wave(420,330);await p.screenshot({path:shots+'/trail.png'})}
assert.equal(await p.evaluate(()=>document.elementFromPoint(700,300).closest('.trail')),null,'clicks go through')
await until(async()=>await p.locator('.trail :is(circle,rect,polygon)').count()===0&&await ribbon()===0,'it clears itself')
await click('.morning ~ * [data-act=add], [data-act=add]');await p.waitForSelector('#sheet[open]');await wave();assert.equal(await ribbon(),5)
assert.ok(await p.evaluate(()=>document.querySelector('.trail').matches(':popover-open')),'above a dialog too');await p.keyboard.press('Escape');await p.waitForSelector('#sheet[open]',{state:'detached'}).catch(()=>{})
await p.waitForTimeout(600);await p.evaluate(()=>dispatchEvent(new PointerEvent('pointermove',{pointerType:'touch',clientX:9,clientY:9})));assert.equal(await ribbon(),0,'nothing for fingers')
await click('#rail [data-act=draw]');await p.waitForSelector('.spill',{state:'detached'});await p.waitForSelector('.drawpad canvas');await p.waitForTimeout(1500)
const paper=await box('.drawpad canvas');await p.mouse.move(paper.x+40,paper.y+60);await p.waitForTimeout(700);for(let i=0;i<9;i++)await p.mouse.move(paper.x+50+i*9,paper.y+80+i*20);assert.equal(await ribbon(),0,'never over a drawing')
console.log('The ribbon behind the mouse passed')
await p.evaluate(()=>{document.documentElement.dataset.motion='off'});assert.equal(await p.evaluate(async()=>(await import('/roll.mjs')).roll(document.querySelector('#rail button'))),false)
console.log('Rolling letters passed on '+tried+' buttons')
assert.deepEqual(errors,[])
}finally{await browser.close()}
