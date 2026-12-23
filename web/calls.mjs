import {me,api,rpc} from './api.mjs'
import {tiers,choose,steady,weak,retryDelays,patience} from './callpolicy.mjs'
import {$,icon,esc,note,page,title,handle,when,empty,stars,orbit,contactLine} from './ui.mjs'
import {chime} from './planner.mjs'
import {quiet,alertWords,alertState,alertButton,alertsOn,alertsOff,install} from './install.mjs'
const panel=$('#call')
const command=(op,room_id=null,arg={},peer=null)=>rpc('call_command',{op,room_id,peer,arg},AbortSignal.timeout(7500))
const live=['incoming','ringing','calling','accepted']
let active,starting,busy,known=()=>null
const picture={width:{ideal:1280},height:{ideal:720},frameRate:{ideal:30,max:30}}
async function media(video){
 if(!navigator.mediaDevices?.getUserMedia)throw Error('Calls need microphone access.')
 return navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true},video:video?picture:false})
}
const cameras=async()=>(await navigator.mediaDevices.enumerateDevices().catch(()=>[])).filter(d=>d.kind==='videoinput')
/** From the front camera to the back one and back again. Computers with two cameras take the next one. */
async function flip(c){
 const old=c.local.getVideoTracks()[0],now=old?.getSettings()||{},on=old?.enabled??true,many=await cameras()
 if(active!==c||many.length<2)return
 const at=many.findIndex(d=>d.deviceId===now.deviceId),back=now.facingMode?now.facingMode!=='environment':!c.back
 const open=async want=>(await navigator.mediaDevices.getUserMedia({video:{...picture,...want}})).getVideoTracks()[0]
 // Phones open one camera at a time, so the first is let go before the other is asked for.
 old?.stop()
 let fresh,failed
 try{fresh=await open(now.facingMode?{facingMode:{exact:back?'environment':'user'}}:{deviceId:{exact:many[(at+1)%many.length].deviceId}})}
 catch{failed=true;fresh=await open(now.deviceId?{deviceId:{exact:now.deviceId}}:{}).catch(()=>null)}
 if(active!==c){fresh?.stop();return}
 if(old)c.local.removeTrack(old)
 if(!fresh){flags(c);throw Error('The camera couldn’t be opened. End the call and try again.')}
 fresh.enabled=on;fresh.contentHint='motion';c.local.addTrack(fresh)
 // The other side keeps watching the same call: only the picture inside it changes.
 for(const l of c.links.values())for(const t of l.pc.getTransceivers())if(t.sender.track===old||t.sender.track===null&&t.receiver.track?.kind==='video')await t.sender.replaceTrack(fresh).catch(()=>{})
 if(!failed)c.back=fresh.getSettings().facingMode?fresh.getSettings().facingMode==='environment':back
 const v=$('.selfie',panel);if(v){v.srcObject=c.local;v.classList.toggle('back',!!c.back)}
 if(failed)throw Error('The other camera couldn’t be opened.')
}
const stop=stream=>stream?.getTracks().forEach(t=>t.stop())
function close(c){
 if(active!==c)return
 active=null
 clearInterval(c.ring);quiet()
 clearInterval(c.timer)
 clearInterval(c.meter)
 c.links.forEach(l=>l.close());stop(c.local)
 panel.hidden=true;panel.replaceChildren()
}
async function end(c){
 c.links.forEach(l=>l.say('bye'))
 // Let the goodbye leave before the connection closes.
 if(c.links.size)await new Promise(ok=>setTimeout(ok,60))
 close(c);await command('end',c.id)
}
const spell=s=>[Math.floor(s/60),s%60].map(n=>String(n).padStart(2,'0')).join(':')
const wave=()=>'<div class="wave" aria-hidden="true">'+Array.from({length:32},(_,i)=>'<i style="--w:'+(12+Math.round(Math.abs(Math.sin(i*.35)*Math.cos(i*1.5))*84))+'%;--i:'+i+'"></i>').join('')+'</div>'
const round=(name,i,label,cls='',on)=>'<button type="button" class="'+cls+'" data-act="'+name+'" title="'+label+'" aria-label="'+label+'"'+(on==null?'':' aria-pressed="'+on+'"')+'>'+icon(i)+'</button>'
function mount(r,local,peer=known(r.peer)){
 const c=active={id:r.id,local,links:new Map(),cursor:0,state:r.state,video:r.video,group:!!r.group,servers:direct,seen:Date.now()}
 const who=peer||{display_name:r.name||'Meyouww',group:r.group}
 panel.hidden=false
 panel.innerHTML='<div class="oncall cosmos'+(c.video?' isvideo':'')+'">'+stars()+'<small class="kind" role="status"></small>'+orbit(who)+
  '<h1>'+esc(r.group?'Group call':who.display_name)+'</h1><div class="seconds" hidden>00:00</div>'+wave()+'<div class="streams"></div><div class="callbtns"></div></div>'
 const stage=$('.oncall',panel),timer=$('.seconds',panel)
 c.label=()=>{
  const links=[...c.links.values()],up=links.some(l=>l.up)
  const state=c.state!=='accepted'?c.state:up?'connected'+(c.weak?' · weak signal'+(c.video?', lighter video':''):''):c.began?'reconnecting…':'connecting…'
  stage.classList.toggle('pictured',links.some(l=>l.shows))
  const s=(c.video?'Video':'Voice')+' call · '+state;if($('.kind',panel).textContent!==s)$('.kind',panel).textContent=s
 }
 c.live=()=>{
  if(c.began||active!==c)return
  c.began=Date.now();timer.hidden=false;stage.classList.add('live')
  c.timer=setInterval(()=>timer.textContent=spell(Math.floor((Date.now()-c.began)/1000)),1000)
 }
 function buttons(){
  const mic=c.local?.getAudioTracks()[0]?.enabled,cam=c.local?.getVideoTracks()[0]?.enabled
  $('.callbtns',panel).innerHTML=c.local?
   round('speaker',c.deaf?'soundOff':'sound',c.deaf?'Turn sound on':'Turn sound off','',!!c.deaf)+
   round('mic',mic?'mic':'mute',mic?'Mute microphone':'Unmute microphone','',!mic)+round('end','end','Hang up','hang')+
   (c.video?round('video',cam?'video':'camoff',cam?'Turn camera off':'Turn camera on','',!cam)+(c.cameras>1?round('flip','flip','Switch camera'):''):''):
   round('end','end','Decline','hang')+round('accept',c.video?'video':'calls','Answer','answer')
 }
 function render(){
  buttons();c.label()
  $('.streams',panel).innerHTML=c.local&&c.video?'<video class="selfie" muted playsinline autoplay></video>':''
  if(c.local&&c.video){
   const v=$('.selfie',panel);v.muted=true;v.srcObject=c.local;v.classList.toggle('back',!!c.back)
   // Browsers name every camera only after one was allowed.
   cameras().then(list=>{if(active===c&&c.cameras!==list.length){c.cameras=list.length;buttons()}})
  }
 }
 render()
 handle(panel,async a=>{
  if(a==='end')return end(c)
  if(a==='accept'){
   const stream=await media(c.video)
   if(active!==c){stop(stream);return}
   c.local=stream;clearInterval(c.ring);quiet()
   try{
    const result=await command('accept',c.id)
    if(result.state!=='accepted'||active!==c)throw Error('This call ended.')
    c.state=result.state;render();hurry()
   }catch(e){close(c);throw e}
   return
  }
  if(a==='speaker'){
   c.deaf=!c.deaf
   for(const l of c.links.values())l.video.muted=c.deaf
  }else if(a==='flip'){
   if(c.flipping)return
   c.flipping=true
   try{await flip(c)}finally{c.flipping=false;if(active===c)buttons()}
   flags(c)
  }else{
   const track=(a==='mic'?c.local.getAudioTracks():c.local.getVideoTracks())[0]
   track.enabled=!track.enabled
   flags(c)
  }
  if(active!==c)return
  buttons();$('[data-act='+a+']',panel)?.focus()
 })
}
export async function startCall(peer,video){
 if(active||starting)throw Error('Already in a call.')
 starting=true
 let local
 try{
  local=await media(video)
  const r=await command('start',crypto.randomUUID(),{video,group:!!peer.group},peer.id)
  if(!live.includes(r.state))throw Error('Call '+r.state)
  mount(r,local);hurry()
 }catch(e){stop(local);throw e}finally{starting=false}
}
const direct=[{urls:'stun:stun.cloudflare.com:3478'}]
const relayUrl=/^turns?:turn\.cloudflare\.com:(3478|5349|443|80)\?transport=(udp|tcp)$/
/** The relay helps when both networks refuse a direct path. Never hold the call up waiting for it. */
async function relay(c){
 if(c.asked)return
 c.asked=true
 try{
  const r=await api('functions/v1/call-gateway',{id:c.id},undefined,AbortSignal.timeout(6000))
  const found=(r.iceServers||[]).map(s=>({username:s.username,credential:s.credential,urls:[s.urls].flat().filter(u=>relayUrl.test(u))})).filter(s=>s.urls.length&&s.username)
  if(active!==c||!found.length)return
  c.servers=[...direct,...found]
  for(const l of c.links.values())l.relay(c.servers)
 }catch{}
}
// The Android app shows a camera only after hearing about it on this channel.
function flags(c){
 const mic=c.local?.getAudioTracks()[0]?.enabled,cam=c.local?.getVideoTracks()[0]?.enabled
 for(const l of c.links.values())l.say('flags:'+[!mic,!!cam,false].join())
}
function link(c,peer){
 const pc=new RTCPeerConnection({iceServers:c.servers,bundlePolicy:'max-bundle'})
 const offers=me.id<peer.id,video=document.createElement('video')
 video.autoplay=true;video.playsInline=true;video.title=peer.name;video.hidden=!c.video;video.muted=!!c.deaf
 $('.streams',panel).append(video)
 for(const t of c.local.getTracks()){if(t.kind==='video')t.contentHint='motion';pc.addTrack(t,c.local)}
 const channel=pc.createDataChannel('meyouww',{negotiated:true,id:42})
 const say=text=>{if(channel.readyState==='open')try{channel.send(text)}catch{}}
 let gen=0,described=0,pending=false,ready=false,repeats=0,queue=[],closed=false,work=Promise.resolve()
 let timer,tries=0,lost=Date.now(),ever=false,poked=0
 const self={pc,video,up:false,shows:c.video,stats:null,say}
 // Signals travel over the same weak network, so each one gets a few chances.
 async function emit(body){
  const arg={to:peer.id,nonce:crypto.randomUUID(),body}
  for(let i=0;i<3&&!closed;i++){
   try{if((await command('send',c.id,arg)).state==='ok')return}catch{}
   await new Promise(ok=>setTimeout(ok,250<<i))
  }
 }
 const repeat=()=>emit({kind:pc.localDescription.type,sdp:pc.localDescription.sdp,gen:described})
 async function describe(type,restart){
  if(type==='offer'){gen++;pending=true;ready=false;repeats=0}
  const mine=gen,s=type==='offer'?await pc.createOffer({iceRestart:!!restart}):await pc.createAnswer()
  if(closed||mine!==gen)return
  await pc.setLocalDescription(s)
  described=mine;emit({kind:type,sdp:s.sdp,gen:mine})
 }
 async function restart(){
  if(closed)return
  if(!offers)return void emit({kind:'restart',gen})
  // The offer or its answer may have been lost. Repeat it before starting over.
  if(pending&&described!==gen)return
  if(pending&&repeats++<2)return void repeat()
  await describe('offer',true)
 }
 // One step at a time: a new description must not overtake the one before it.
 const queueUp=fn=>work=work.then(()=>closed?null:fn()).catch(()=>{})
 async function receive(b){
  if(b.kind==='restart'){
   if(offers&&Date.now()-poked>900){poked=Date.now();await restart()}
   return
  }
  if(!(b.gen>=1)||b.gen<gen||b.gen>gen+12)return
  if(b.kind==='ice'){
   const ice={sdpMid:b.mid,sdpMLineIndex:b.line,candidate:b.sdp}
   if(ready&&b.gen===gen)await pc.addIceCandidate(ice).catch(()=>{})
   else if(queue.length<160)queue.push([b.gen,ice])
   return
  }
  if(b.kind==='offer'&&!offers&&b.gen===gen){if(ready&&described===gen)repeat();return}
  if((b.kind==='offer'&&!offers)||(b.kind==='answer'&&offers&&b.gen===gen&&pending)){
   gen=b.gen;ready=false
   await pc.setRemoteDescription({type:b.kind,sdp:b.sdp})
   ready=true;pending=false
   const mine=queue.filter(([g])=>g===gen);queue=queue.filter(([g])=>g>gen)
   for(const [,a] of mine)await pc.addIceCandidate(a).catch(()=>{})
   // Play what arrives as soon as it can be played. The browser adds delay only when it must.
   for(const rx of pc.getReceivers())try{rx.jitterBufferTarget=0}catch{}
   if(!offers)await describe('answer')
  }
 }
 function mend(first){
  if(timer||closed)return
  timer=setTimeout(()=>{
   timer=null
   if(closed||self.up)return
   if(Date.now()-lost>patience){giveUp();return}
   queueUp(restart);tries++;mend()
  },first??retryDelays[Math.min(tries,retryDelays.length-1)])
 }
 function giveUp(){
  if(active!==c)return
  if(c.group&&[...c.links.values()].some(l=>l.up)){note(peer.name+' couldn’t reconnect.');return}
  close(c);command('fail',c.id).catch(()=>{});note('The connection was lost. Check your network and call again.')
 }
 pc.ontrack=e=>{video.srcObject=e.streams[0]||new MediaStream([e.track]);video.play().catch(()=>{video.hidden=false;video.controls=true})}
 pc.onicecandidate=e=>{const a=e.candidate;if(a?.candidate)emit({kind:'ice',gen,mid:a.sdpMid,line:a.sdpMLineIndex,sdp:a.candidate})}
 pc.onconnectionstatechange=()=>{
  if(closed)return
  const s=pc.connectionState
  if(s==='connected'){
   self.up=true;clearTimeout(timer);timer=null;tries=0
   if(!ever){ever=true;self.since=Date.now();c.live();command('connected',c.id).catch(()=>{})}
   flags(c)
  }else if(s==='disconnected'||s==='failed'){
   if(self.up){self.up=false;lost=Date.now()}
   // The last picture stays up while the link is mended.
   hurry()
   if(s==='failed'){clearTimeout(timer);timer=null;mend(200)}else mend()
  }
  c.label()
 }
 channel.onopen=()=>flags(c)
 channel.onmessage=e=>{
  const text=typeof e.data==='string'?e.data.slice(0,128):''
  if(text.startsWith('flags:')){self.shows=text.slice(6).split(',')[1]==='true';video.classList.toggle('dark',!self.shows);c.label()}
  if(text==='video?'){say('video-');note(peer.name+' asked for video. Start a video call from the chat to turn cameras on.')}
  if(text==='bye'&&!c.group&&active===c){close(c);command('end',c.id).catch(()=>{});note('Call ended')}
 }
 Object.assign(self,{
  receive:b=>queueUp(()=>receive(b)),
  relay(servers){try{pc.setConfiguration({iceServers:servers,bundlePolicy:'max-bundle'})}catch{return}if(!self.up)queueUp(restart)},
  close(){closed=true;clearTimeout(timer);channel.close();pc.close()}})
 c.links.set(peer.id,self)
 if(offers)queueUp(()=>describe('offer'))
 mend(3500)
}
/** Fit what we send to what the link can carry, before it backs up and everything arrives late. */
async function measure(c){
 for(const l of c.links.values()){
  if(!l.up)continue
  const rows=[...(await l.pc.getStats().catch(()=>new Map())).values()]
  const pair=rows.find(x=>x.id===rows.find(t=>t.type==='transport')?.selectedCandidatePairId)||rows.find(x=>x.type==='candidate-pair'&&x.nominated&&x.state==='succeeded')
  const warm=Date.now()-l.since>5000
  l.stats={bps:warm&&pair?.availableOutgoingBitrate||0,rtt:pair?.currentRoundTripTime||0,loss:Math.max(0,...rows.filter(x=>x.type==='remote-inbound-rtp').map(x=>x.fractionLost||0))}
 }
 if(active!==c)return
 const now=[...c.links.values()].filter(l=>l.up&&l.stats).map(l=>l.stats)
 if(!now.length)return
 const worst={loss:Math.max(...now.map(s=>s.loss)),rtt:Math.max(...now.map(s=>s.rtt)),bps:Math.min(...now.map(s=>s.bps||Infinity)),peers:c.links.size}
 if(worst.bps===Infinity)worst.bps=0
 c.level??=steady()
 const tier=tiers[c.level(choose(worst))]
 c.weak=weak(worst);c.tier=tier;c.label()
 for(const l of c.links.values())for(const tx of l.pc.getSenders()){
  if(!tx.track)continue
  const p=tx.getParameters()
  if(!p.encodings?.length)continue
  const e=p.encodings[0],want=tx.track.kind==='audio'?{maxBitrate:tier.voice*1000}:
   {maxBitrate:tier.kbps*1000,maxFramerate:tier.fps,scaleResolutionDownBy:Math.max(1,(tx.track.getSettings().height||720)/tier.height)}
  if(Object.entries(want).every(([k,v])=>e[k]===v))continue
  Object.assign(e,want)
  if(tx.track.kind==='video')p.degradationPreference='maintain-framerate'
  else{e.priority='high';e.networkPriority='high'}
  await tx.setParameters(p).catch(()=>{})
 }
}
/** Keeps ringing until it is answered or over. */
function ring(c){
 const once=()=>{chime();try{navigator.vibrate?.([400,200,400])}catch{}}
 once();c.ring=setInterval(once,2600)
}
async function tick(){
 if(busy||starting)return
 busy=true
 const c=active
 try{
  if(!c){
   if(document.hidden)return
   const r=await command('current')
   if(!active&&!starting&&r.state==='incoming'){mount(r);ring(active);await command('ring',r.id)}
   return
  }
  const r=await command('poll',c.id,{cursor:c.cursor})
  if(c!==active)return
  c.seen=Date.now()
  if(!live.includes(r.state)||(!c.local&&r.state!=='incoming')){close(c);note('Call ended');return}
  c.state=r.state;c.label()
  if(r.state!=='accepted'||!c.local)return
  relay(c);c.meter??=setInterval(()=>measure(c).catch(()=>{}),1200)
  const peers=r.peers||[]
  for(const [id,l] of c.links)if(!peers.some(p=>p.id===id)){l.close();l.video.remove();c.links.delete(id)}
  for(const p of peers)if(active===c&&!c.links.has(p.id))link(c,p)
  for(const signal of r.signals||[]){
   c.cursor=Math.max(signal.seq,c.cursor)
   if(signal.body)c.links.get(signal.from)?.receive(signal.body)
  }
 }catch{
  // A slow answer is normal on a weak signal. The call itself may still be fine.
  if(c&&active===c&&Date.now()-c.seen>patience&&![...c.links.values()].some(l=>l.up)){close(c);note('The connection was lost. Check your network and call again.')}
 }finally{busy=false}
}
let wake
/** Look for signals now instead of at the next turn. */
function hurry(){wake?.()}
export function listen(find){
 known=find
 const settled=()=>active&&active.links.size&&[...active.links.values()].every(l=>l.up)
 const loop=async()=>{
  await tick()
  await new Promise(ok=>{const t=setTimeout(ok,!active?3500:settled()?1500:350);wake=()=>{clearTimeout(t);ok()}})
  loop()
 }
 loop()
 // Closing the page hangs up. A call that only rings here can still be answered on another device.
 addEventListener('pagehide',()=>{if(active?.local)end(active).catch(()=>{})})
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)hurry()})
 navigator.serviceWorker?.addEventListener('message',e=>{if(e.data?.type==='call')hurry()})
 addEventListener('online',()=>hurry())
}
const outcome=i=>i.seconds>0?spell(i.seconds):{missed:'Missed',declined:'Declined',busy:'Busy',cancelled:'Cancelled',failed:'Failed'}[i.state]||'Ended'
export async function history(ctx){
 const {alive,friends,groups,contact}=ctx
 const list=[...friends,...groups],r=await command('history')
 if(!alive())return
 const first=list[0]
 page.innerHTML=title('Voice & video',alertWords[alertState()],alertButton())+
 '<div class="split"><section><h2>Start a call</h2>'+(list.map(contactLine).join('')||empty('Add a friend to make a call.'))+'</section>'+
 (first?'<section class="callpost cosmos">'+stars()+orbit(first)+'<h2>'+esc(first.display_name)+'</h2><div class="callbtns">'+round('call:'+first.id,'calls','Voice call')+round('video:'+first.id,'video','Video call')+'</div></section>':'')+
 '<section class="wide"><h2>History</h2>'+
 (r.items?.map(i=>'<div class="item">'+icon(i.video?'video':'calls')+'<span class="grow">'+(i.outgoing?'Outgoing':'Incoming')+(i.video?' video':' voice')+' call<small>'+when(i.created)+'</small></span><strong>'+esc(outcome(i))+'</strong></div>').join('')||empty('No recent calls.'))+'</section></div>'
 handle(page,async(a,id)=>{
  if(a==='install')return install()
  if(a==='alerts-on'||a==='alerts-off'){await (a==='alerts-on'?alertsOn():alertsOff());if(alive())return history(ctx);return}
  return contact(a,id)
 })
}
