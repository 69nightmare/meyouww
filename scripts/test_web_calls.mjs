// Two browsers hold a real WebRTC call through an in-memory copy of the call service.
// NET=1 (root on Linux) also drops real packets between them to imitate a weak signal.
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {chromium} from 'playwright'
import {choose,tiers,fits,sized,voice,poor,patient,eager,retryDelays,patience} from '../web/callpolicy.mjs'

// The same thresholds and climb-out rule as Android's CallPolicyTest.
// What a call may use depends on how many are in it, never on the measured speed: that trapped calls at 8 frames a second.
assert.deepEqual([choose({}),choose({bps:150000}),choose({bps:5e6,loss:.32}),choose({peers:3}),choose({peers:6})],[2,2,2,1,0]);assert.ok(tiers[2].kbps>=2000&&tiers.every(t=>t.fps>=20))
assert.deepEqual([0,150000,4e5,9e5,2e6].map(bps=>fits({bps})),[720,240,360,480,720]);assert.deepEqual([0,150000,4e5,9e5].map(bps=>voice({bps})),[64,24,32,64])
const size=sized();assert.deepEqual([240,720,720,480,720].map(size),[240,240,720,480,480])
// A quiet line isn't a weak one.
assert.deepEqual([{},{bps:9e4},{bps:9e4,limited:true},{bps:5e6,loss:.2},{bps:5e6,rtt:1}].map(poor),[false,false,true,true,true])
const sure=patient();assert.deepEqual([1,1,0,1,1,1,0,0,1].map(x=>sure(!!x)),[false,false,false,false,false,true,true,false,false])
const sdp='a=rtpmap:96 VP8/90000\r\na=rtpmap:97 rtx/90000\r\na=fmtp:97 apt=96\r\na=rtpmap:102 H264/90000\r\na=fmtp:102 packetization-mode=1\r\na=fmtp:111 useinbandfec=1\r\n'
assert.equal(eager(sdp),sdp.replace('VP8/90000\r\n','VP8/90000\r\na=fmtp:96 x-google-start-bitrate=1500\r\n').replace('mode=1','mode=1;x-google-start-bitrate=1500'));assert.equal(eager(eager(sdp)),eager(sdp))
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
// The buttons step aside over a picture. Like a person, move first.
const press=async(p,q)=>{const {width,height}=p.viewportSize();await p.mouse.move(width/2,height/3);await p.mouse.move(width/2+9,height/3+9);await p.locator(q).click()}
const frames=p=>p.evaluate(()=>document.querySelector('.streams video:not(.selfie)')?.getVideoPlaybackQuality().totalVideoFrames||0)
const moving=async(p,limit=9000)=>{const from=await frames(p),t=Date.now();while(Date.now()-t<limit){await p.waitForTimeout(150);if(await frames(p)>from+8)return Date.now()-t}throw Error('Picture stopped')}
const stat=(p,type,kind)=>p.evaluate(async([type,kind])=>{const r=[...(await window.links.at(-1).getStats()).values()].find(x=>x.type===type&&x.kind===kind);return r&&{h:r.frameHeight,fps:r.framesPerSecond,delay:r.jitterBufferDelay/r.jitterBufferEmittedCount}},[type,kind])
const phase=(p,...s)=>p.waitForFunction(s=>s.includes(document.querySelector('.oncall')?.dataset.phase),s)
const [a,b]=await Promise.all([join(id(1)),join(id(2))])
async function call(){
 room=null;sent=[]
 await a.locator('#rail [data-act=calls]').click();await a.locator('.callpost [data-act^=video]').click()
 await press(b,'#call [data-act=accept]');const t=Date.now()
 await Promise.all([moving(a),moving(b)])
 return Date.now()-t
}
const hang=async()=>{await press(a,'#call .hang');for(const p of [a,b])await p.waitForSelector('#call',{state:'hidden'})}
const net=(...rule)=>execFileSync('iptables',rule)
try{
 const quick=await call()
 await phase(a,'live');console.log('Both pictures moving '+quick+' ms after answering')
 assert.ok(quick<4500,'slow to connect: '+quick)
 // Their picture fills the screen, your own sits in a corner, and every button is on screen.
 const look=()=>a.evaluate(()=>{const r=q=>{const b=document.querySelector(q).getBoundingClientRect();return {l:b.left,t:b.top,r:b.right,b:b.bottom,w:b.width,h:b.height}};return {W:innerWidth,H:innerHeight,them:r('.streams video:not(.selfie)'),me:r('.selfie'),keys:[...document.querySelectorAll('.dock button')].map(b=>b.getBoundingClientRect()).map(b=>[b.left,b.top,b.right,b.bottom])}})
 for(const [width,height] of [[1000,720],[320,568],[852,393],[393,852]]){
  await a.setViewportSize({width,height});await a.mouse.move(9,height/2);await a.waitForTimeout(600);const s=await look()
  assert.deepEqual([s.them.l,s.them.t,s.them.w,s.them.h],[0,0,width,height]);assert.ok(s.me.w<width*.45&&s.me.r<=width&&s.me.t>=0,'own picture '+JSON.stringify(s.me));assert.ok(s.keys.length===6&&s.keys.every(([l,t,r,b])=>l>=0&&t>=0&&r<=width&&b<=height),'buttons off screen at '+width)
 }
 // Dragged, it settles in the nearest corner.
 const m=(await look()).me;await a.mouse.move(m.l+20,m.t+20);await a.mouse.down();await a.mouse.move(60,700,{steps:5});await a.mouse.up();await a.waitForTimeout(600);const low=await look();assert.equal(await a.locator('.oncall').getAttribute('data-corner'),'bl');assert.ok(low.me.l<30&&low.me.b<Math.min(...low.keys.map(k=>k[1])),'above the buttons')
 await a.setViewportSize({width:1000,height:720});console.log('Full screen picture passed')
 // A reaction rises many times over on both sides, on its way at once, and is gone afterwards.
 const up=p=>p.evaluate(()=>{const all=[...document.querySelectorAll('.floats i')],r=all.map(i=>i.getBoundingClientRect()),seen=r.filter(b=>b.width>8&&b.top<innerHeight&&b.bottom>0);return {n:all.length,seen:seen.length,left:seen.some(b=>b.left<innerWidth*.35),right:seen.some(b=>b.right>innerWidth*.65),top:Math.min(...seen.map(b=>b.top))/innerHeight,
  moved:all.every(i=>i.getAnimations().length===1&&i.getAnimations()[0].effect.getKeyframes().every(k=>k.transform&&!k.left))}})
 for(const [width,height] of [[320,568],[1000,720]]){
  await a.setViewportSize({width,height});await press(a,'#call [data-act=react]')
  const row=await a.evaluate(()=>{const b=document.querySelector('.tray').getBoundingClientRect(),d=document.querySelector('.dock .key').getBoundingClientRect();return [b.left,b.right,b.bottom<=d.top,document.querySelectorAll('.tray button').length]});assert.ok(row[0]>=0&&row[1]<=width&&row[2]&&row[3]===8,JSON.stringify(row))
  if(width===320)await press(a,'#call [data-act=react]')
 }
 await a.locator('.tray button').first().click();await a.waitForTimeout(700)
 for(const p of [a,b]){const s=await up(p);assert.ok(s.n===18&&s.seen>=6&&s.left&&s.right&&s.moved,JSON.stringify(s))}
 await a.locator('.tray button').last().click();await a.waitForFunction(()=>document.querySelectorAll('.floats .sticker').length===18&&[...document.querySelectorAll('.floats img')].every(i=>i.naturalWidth));await a.waitForTimeout(900)
 assert.equal((await up(b)).n>=18,true);if(process.env.SHOTS){await a.screenshot({path:process.env.SHOTS+'/react-a.png'});await b.setViewportSize({width:393,height:852});await b.waitForTimeout(100);await b.screenshot({path:process.env.SHOTS+'/react-b.png'});await b.setViewportSize({width:1000,height:720})}
 for(const p of [a,b])await p.waitForFunction(()=>!document.querySelector('.floats').childElementCount,null,{timeout:7000})
 await press(a,'#call [data-act=react]');assert.equal(await a.locator('.tray').count(),0);console.log('Reactions passed')
 // The buttons step aside, and come back with a move. With their camera off they stay.
 await a.waitForSelector('.oncall.quiet',{timeout:9000});await a.mouse.move(300,300);await a.waitForSelector('.oncall:not(.quiet)')
 // What the Android app needs to hear before it shows a camera.
 await press(b,'#call [data-act=video]')
 await a.waitForFunction(()=>document.querySelector('.streams video:not(.selfie)').classList.contains('dark'))
 await a.waitForSelector('.oncall:not(.pictured)');assert.ok(await a.locator('.strung').isVisible());assert.equal(await a.evaluate(()=>document.documentElement.classList.contains('covered')),false,'the sky is drawn again')
 const cord=()=>a.evaluate(()=>document.querySelector('.thread').getAttribute('d')),one=await cord();assert.match(one,/^M[\d.]+ /);await a.waitForTimeout(200);assert.notEqual(await cord(),one,'the string moves')
 await press(b,'#call [data-act=video]')
 await a.waitForFunction(()=>!document.querySelector('.streams video:not(.selfie)').classList.contains('dark'))

 // Switching camera: a new picture in the same call, seen the right way round, and the front camera comes back.
 const mine=()=>a.evaluate(()=>{const v=document.querySelector('.selfie'),t=v.srcObject.getVideoTracks();return [t.length,t[0].id,t[0].readyState,v.classList.contains('back'),window.links.at(-1).getSenders().find(s=>s.track?.kind==='video').track.id===t[0].id]})
 const front=await mine(),offers=sent.length;await press(a,'#call [data-act=flip]');await a.waitForFunction(id=>document.querySelector('.selfie').srcObject.getVideoTracks()[0]?.id!==id,front[1])
 await a.waitForSelector('.selfie.back');const back=await mine();assert.deepEqual([back[0],back[2],back[3],back[4]],[1,'live',true,true]);await moving(b);assert.equal(sent.length,offers,'the call itself is not set up again')
 await press(a,'#call [data-act=flip]');await a.waitForSelector('.selfie:not(.back)');await moving(b)
 // A camera that can't be opened: the one before stays, and it says so.
 await a.evaluate(()=>{window.broken='environment'});await press(a,'#call [data-act=flip]');await a.waitForSelector('#toast:has-text("other camera")')
 const kept=await mine();assert.deepEqual([kept[0],...kept.slice(2)],[1,'live',false,true]);await moving(b);await a.evaluate(()=>{window.broken=null})
 // Off stays off after switching.
 await press(a,'#call [data-act=video]');await press(a,'#call [data-act=flip]');await a.waitForSelector('.selfie.back',{state:'attached'});assert.equal(await a.evaluate(()=>document.querySelector('.selfie').srcObject.getVideoTracks()[0].enabled),false)
 await press(a,'#call [data-act=video]');await moving(b);if(process.env.SHOTS){await a.setViewportSize({width:393,height:852});await a.waitForTimeout(400);await a.screenshot({path:process.env.SHOTS+'/flip.png'});await a.setViewportSize({width:1000,height:720})}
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
   await phase(a,'weak');await a.waitForTimeout(5000)
   await Promise.all([moving(a),moving(b)])
   console.log('18% packet loss: still moving',await stat(a,'outbound-rtp','video'),await stat(a,'inbound-rtp','video'))
  }finally{net('-D',...thin)}
  net('-I',...drop)
  try{await phase(a,'lost');await a.waitForTimeout(Number(process.env.GAP||9000))}finally{net('-D',...drop)}
  const t=Date.now();await Promise.all([moving(a,20000),moving(b,20000)])
  console.log('Signal gone, then back: moving again after '+(Date.now()-t)+' ms');await phase(a,'live','weak')
 }
 await hang();assert.deepEqual(errors,[]);console.log('Calls passed')
}finally{await browser.close()}
