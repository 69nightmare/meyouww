// Two browsers hold a real WebRTC call through an in-memory copy of the call service.
// NET=1 (root on Linux) also drops real packets between them to imitate a weak signal.
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {chromium} from 'playwright'
import {choose,steady,tiers,retryDelays,patience} from '../web/callpolicy.mjs'

// The same thresholds and climb-out rule as Android's CallPolicyTest.
assert.deepEqual([choose({}),choose({bps:950000}),choose({bps:320000}),choose({bps:150000}),choose({bps:5e6,loss:.32}),choose({bps:5e6,rtt:.8}),choose({peers:3})],[4,3,1,0,0,2,2])
const step=steady();assert.deepEqual([step(1),step(4),step(4),step(4),step(4)],[1,1,1,2,2])
for(const [i,need] of [[0,190000],[1,440000],[2,710000],[3,1450000]])assert.ok(tiers[i].kbps*2000>need)
assert.ok(retryDelays.reduce((a,b)=>a+b)<60000&&patience<65000)

const id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const people={[id(1)]:'Ayush',[id(2)]:'Mira'}
let room=null,signals=[],seq=0,lose=()=>false,sent=[]
const stateFor=me=>{
 if(!room)return {state:'unavailable'}
 if(room.ended)return {state:'ended'}
 return {state:!room.joined.has(me)?'incoming':room.answered?'accepted':'ringing',id:room.id,peer:me===room.host?room.target:room.host,name:people[me===room.host?room.target:room.host],video:room.video,group:false,
  peers:room.joined.has(me)?[...room.joined].filter(x=>x!==me).map(x=>({id:x,name:people[x]})):null}
}
function service(me,a){
 if(a.op==='history')return {items:[]}
 if(a.op==='start'){room={id:a.room_id,host:me,target:a.peer,video:a.arg.video,joined:new Set([me])};signals=[];return stateFor(me)}
 if(!room)return {state:'unavailable'}
 if(a.op==='accept'){room.joined.add(me);room.answered=true}
 if(a.op==='end'||a.op==='fail'){room.ended=a.op;return {state:'ended'}}
 if(a.op==='send'){
  sent.push({by:me,...a.arg.body,at:Date.now()})
  if(!lose(me,a.arg.body))signals.push({seq:++seq,from:me,to:a.arg.to,body:a.arg.body})
  return {state:'ok'}
 }
 return {...stateFor(me),signals:signals.filter(s=>s.to===me&&s.seq>(a.arg?.cursor||0))}
}
const browser=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome',args:['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--disable-features=WebRtcHideLocalIpsWithMdns']})
const errors=[]
async function join(me){
 const other=Object.keys(people).find(x=>x!==me),profile={id:me,display_name:people[me],username:people[me].toLowerCase(),is_adult:true}
 const c=await browser.newContext({serviceWorkers:'block',permissions:['microphone','camera'],viewport:{width:1000,height:720}}),p=await c.newPage()
 p.setDefaultTimeout(9000);p.on('pageerror',e=>errors.push(e.message))
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await p.route('https://*.supabase.co/**',async r=>{
  const name=new URL(r.request().url()).pathname.split('/').pop(),a=r.request().postDataJSON()||{},J={profiles:[profile],list_friends:[{id:other,display_name:people[other],username:'friend',level:'friend'}],web_timezone:'UTC',web_inbox:{},unread_activity_count:0,set_presence:{status:'ok'},web_chat:{ok:true}}
  await new Promise(ok=>setTimeout(ok,60))
  r.fulfill({json:name==='call_command'?service(me,a):J[name]??[],headers:{'Access-Control-Allow-Origin':'*'}}).catch(()=>{})
 })
 await p.addInitScript(u=>{
  localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e9,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')
  // A phone: a front and a back camera, one open at a time. The browser's own second pretend camera can't feed a call.
  const cams=navigator.mediaDevices,gum=cams.getUserMedia.bind(cams),list=cams.enumerateDevices.bind(cams);window.open=0
  cams.enumerateDevices=async()=>{const all=await list(),one=all.find(d=>d.kind==='videoinput');return [...all,{...one?.toJSON(),kind:'videoinput',deviceId:'back'}]}
  cams.getUserMedia=async o=>{
   const way=o.video?.facingMode?.exact
   if(o.video&&(window.open||window.broken===way&&way))throw new DOMException('busy','NotReadableError')
   const got=await gum({...o,video:o.video&&{width:o.video.width,height:o.video.height,frameRate:o.video.frameRate}}),t=got.getVideoTracks()[0]
   if(t){const was=t.getSettings.bind(t),end=t.stop.bind(t),face=way||window.facing||'user';window.facing=face;window.open++;t.getSettings=()=>({...was(),facingMode:face});t.stop=()=>{if(t.readyState==='live')window.open--;end()}}
   return got
  }
  const Real=RTCPeerConnection;window.links=[];window.RTCPeerConnection=function(...a){const pc=new Real(...a);window.links.push(pc);return pc};window.RTCPeerConnection.prototype=Real.prototype
 },me)
 await p.goto('http://127.0.0.1:4173/');await p.waitForSelector('.morning')
 return p
}
const frames=p=>p.evaluate(()=>document.querySelector('.streams video:not(.selfie)')?.getVideoPlaybackQuality().totalVideoFrames||0)
const moving=async(p,limit=9000)=>{const from=await frames(p),t=Date.now();while(Date.now()-t<limit){await p.waitForTimeout(150);if(await frames(p)>from+8)return Date.now()-t}throw Error('Picture stopped')}
const stat=(p,type,kind)=>p.evaluate(async([type,kind])=>{const r=[...(await window.links.at(-1).getStats()).values()].find(x=>x.type===type&&x.kind===kind);return r&&{h:r.frameHeight,fps:r.framesPerSecond,delay:r.jitterBufferDelay/r.jitterBufferEmittedCount}},[type,kind])
const label=(p,s)=>p.waitForFunction(s=>document.querySelector('#call .kind')?.textContent.includes(s),s)
const [a,b]=await Promise.all([join(id(1)),join(id(2))])
async function call(){
 room=null;sent=[]
 await a.locator('#rail [data-act=calls]').click();await a.locator('.callpost [data-act^=video]').click()
 await b.locator('#call [data-act=accept]').click();const t=Date.now()
 await Promise.all([moving(a),moving(b)])
 return Date.now()-t
}
const hang=async()=>{await a.locator('#call .hang').click();for(const p of [a,b])await p.waitForSelector('#call',{state:'hidden'})}
const net=(...rule)=>execFileSync('iptables',rule)
try{
 const quick=await call()
 await label(a,'connected');console.log('Both pictures moving '+quick+' ms after answering')
 assert.ok(quick<4500,'slow to connect: '+quick)
 // What the Android app needs to hear before it shows a camera.
 await b.locator('#call [data-act=video]').click()
 await a.waitForFunction(()=>document.querySelector('.streams video:not(.selfie)').classList.contains('dark'))
 await b.locator('#call [data-act=video]').click()
 await a.waitForFunction(()=>!document.querySelector('.streams video:not(.selfie)').classList.contains('dark'))

 // Switching camera: a new picture in the same call, seen the right way round, and the front camera comes back.
 const mine=()=>a.evaluate(()=>{const v=document.querySelector('.selfie'),t=v.srcObject.getVideoTracks();return [t.length,t[0].id,t[0].readyState,v.classList.contains('back'),window.links.at(-1).getSenders().find(s=>s.track?.kind==='video').track.id===t[0].id]})
 const front=await mine(),offers=sent.length;await a.locator('#call [data-act=flip]').click();await a.waitForFunction(id=>document.querySelector('.selfie').srcObject.getVideoTracks()[0]?.id!==id,front[1])
 await a.waitForSelector('.selfie.back');const back=await mine();assert.deepEqual([back[0],back[2],back[3],back[4]],[1,'live',true,true]);await moving(b);assert.equal(sent.length,offers,'the call itself is not set up again')
 await a.locator('#call [data-act=flip]').click();await a.waitForSelector('.selfie:not(.back)');await moving(b)
 // A camera that can't be opened: the one before stays, and it says so.
 await a.evaluate(()=>{window.broken='environment'});await a.locator('#call [data-act=flip]').click();await a.waitForSelector('#toast:has-text("other camera")')
 const kept=await mine();assert.deepEqual([kept[0],...kept.slice(2)],[1,'live',false,true]);await moving(b);await a.evaluate(()=>{window.broken=null})
 // Off stays off after switching.
 await a.locator('#call [data-act=video]').click();await a.locator('#call [data-act=flip]').click();await a.waitForSelector('.selfie.back');assert.equal(await a.evaluate(()=>document.querySelector('.selfie').srcObject.getVideoTracks()[0].enabled),false)
 await a.locator('#call [data-act=video]').click();await moving(b);if(process.env.SHOTS){await a.setViewportSize({width:393,height:852});await a.waitForTimeout(400);await a.screenshot({path:process.env.SHOTS+'/flip.png'});await a.setViewportSize({width:1000,height:720})}
 console.log('Switching camera passed')
 await hang();console.log('Camera on and off reaches the other side, and hanging up ends both')

 // The first answer never arrives. Before, both sides waited for each other until the call died.
 let dropped=0;lose=(me,s)=>s.kind==='answer'&&dropped++===0
 const lost=await call();lose=()=>false
 assert.ok(dropped>=2,'the answer was repeated');console.log('Recovered from a lost answer in '+lost+' ms');await hang()
 dropped=0;lose=(me,s)=>s.kind==='offer'&&dropped++===0
 console.log('Recovered from a lost offer in '+await call()+' ms');lose=()=>false

 if(process.env.NET){
  const drop=['INPUT','-p','udp','!','--sport','53','-j','DROP'],thin=['INPUT','-p','udp','!','--sport','53','-m','statistic','--mode','random','--probability','0.18','-j','DROP']
  await a.waitForTimeout(6500)
  console.log('Good link',await stat(a,'outbound-rtp','video'),await stat(a,'inbound-rtp','video'))
  net('-I',...thin)
  try{
   await label(a,'weak signal');await a.waitForTimeout(5000)
   await Promise.all([moving(a),moving(b)])
   console.log('18% packet loss: still moving',await stat(a,'outbound-rtp','video'),await stat(a,'inbound-rtp','video'))
  }finally{net('-D',...thin)}
  net('-I',...drop)
  try{await label(a,'reconnecting');await a.waitForTimeout(Number(process.env.GAP||9000))}finally{net('-D',...drop)}
  const t=Date.now();await Promise.all([moving(a,20000),moving(b,20000)])
  console.log('Signal gone, then back: moving again after '+(Date.now()-t)+' ms');await label(a,'connected')
 }
 await hang();assert.deepEqual(errors,[]);console.log('Calls passed')
}finally{await browser.close()}
