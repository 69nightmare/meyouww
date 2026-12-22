import {me,rpc} from './api.mjs'
import {$,icon,esc,note,page,title,handle,when,empty,stars,orbit,contactLine} from './ui.mjs'
import {chime} from './planner.mjs'
const panel=$('#call')
const command=(op,room_id=null,arg={},peer=null)=>rpc('call_command',{op,room_id,peer,arg})
const live=['incoming','ringing','calling','accepted']
let active,starting,busy,known=()=>null
async function media(video){
 if(!navigator.mediaDevices?.getUserMedia)throw Error('Calls need microphone access.')
 return navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true},video:video?{width:{ideal:1280},height:{ideal:720},frameRate:{ideal:60,max:60}}:false})
}
const stop=stream=>stream?.getTracks().forEach(t=>t.stop())
function close(c){
 if(active!==c)return
 active=null
 clearInterval(c.timer)
 c.links.forEach(l=>l.pc.close());stop(c.local)
 panel.hidden=true;panel.replaceChildren()
}
async function end(c){
 close(c);await command('end',c.id)
}
const spell=s=>[Math.floor(s/60),s%60].map(n=>String(n).padStart(2,'0')).join(':')
const wave=()=>'<div class="wave" aria-hidden="true">'+Array.from({length:32},(_,i)=>'<i style="--w:'+(12+Math.round(Math.abs(Math.sin(i*.35)*Math.cos(i*1.5))*84))+'%;--i:'+i+'"></i>').join('')+'</div>'
const round=(name,i,label,cls='',on)=>'<button type="button" class="'+cls+'" data-act="'+name+'" title="'+label+'" aria-label="'+label+'"'+(on==null?'':' aria-pressed="'+on+'"')+'>'+icon(i)+'</button>'
function mount(r,local,peer=known(r.peer)){
 const c=active={id:r.id,local,links:new Map(),cursor:0,state:r.state,video:r.video}
 const who=peer||{display_name:r.name||'Meyouww',group:r.group}
 panel.hidden=false
 panel.innerHTML='<div class="oncall cosmos'+(c.video?' isvideo':'')+'">'+stars()+'<small class="kind" role="status"></small>'+orbit(who)+
  '<h1>'+esc(r.group?'Group call':who.display_name)+'</h1><div class="seconds" hidden>00:00</div>'+wave()+'<div class="streams"></div><div class="callbtns"></div></div>'
 const stage=$('.oncall',panel),timer=$('.seconds',panel)
 c.label=()=>{const s=(c.video?'Video':'Voice')+' call · '+(c.state==='accepted'?'connected':c.state);if($('.kind',panel).textContent!==s)$('.kind',panel).textContent=s}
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
   (c.video?round('video',cam?'video':'camoff',cam?'Turn camera off':'Turn camera on','',!cam):''):
   round('end','end','Decline','hang')+round('accept',c.video?'video':'calls','Answer','answer')
 }
 function render(){
  buttons();c.label()
  $('.streams',panel).innerHTML=c.local&&c.video?'<video class="selfie" muted playsinline autoplay></video>':''
  if(c.local&&c.video){const v=$('.selfie',panel);v.muted=true;v.srcObject=c.local}
 }
 render()
 handle(panel,async a=>{
  if(a==='end')return end(c)
  if(a==='accept'){
   const stream=await media(c.video)
   if(active!==c){stop(stream);return}
   c.local=stream
   try{
    const result=await command('accept',c.id)
    if(result.state!=='accepted'||active!==c)throw Error('This call ended.')
    c.state=result.state;render()
   }catch(e){close(c);throw e}
   return
  }
  if(a==='speaker'){
   c.deaf=!c.deaf
   for(const l of c.links.values())l.video.muted=c.deaf
  }else{
   const track=(a==='mic'?c.local.getAudioTracks():c.local.getVideoTracks())[0]
   track.enabled=!track.enabled
  }
  buttons();$('[data-act='+a+']',panel).focus()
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
  mount(r,local)
 }catch(e){stop(local);throw e}finally{starting=false}
}
async function link(c,peer){
 const pc=new RTCPeerConnection({iceServers:[{urls:'stun:stun.cloudflare.com:3478'}]})
 const offer=me.id<peer.id
 const video=document.createElement('video')
 video.autoplay=true;video.playsInline=true;video.title=peer.name;video.hidden=!c.video;video.muted=!!c.deaf
 $('.streams',panel).append(video)
 for(const t of c.local.getTracks())pc.addTrack(t,c.local)
 const emit=async body=>{
  const r=await command('send',c.id,{to:peer.id,nonce:crypto.randomUUID(),body})
  if(r.state!=='ok')throw Error('Call signal unavailable')
 }
 let gen=0,queue=[],retries=0
 async function describe(type){
  if(type==='offer')gen++
  const s=type==='offer'?await pc.createOffer({iceRestart:gen>1}):await pc.createAnswer()
  await pc.setLocalDescription(s)
  await emit({kind:type,sdp:s.sdp,gen})
 }
 pc.ontrack=e=>{video.srcObject=e.streams[0]||new MediaStream([e.track]);video.play().catch(()=>{video.hidden=false;video.controls=true})}
 pc.onicecandidate=e=>{const a=e.candidate;if(a)emit({kind:'ice',gen,mid:a.sdpMid,line:a.sdpMLineIndex,sdp:a.candidate}).catch(()=>{})}
 pc.onconnectionstatechange=()=>{
  if(pc.connectionState==='connected'){c.live();command('connected',c.id).catch(()=>{})}
  if(pc.connectionState==='failed'&&active===c){
   if(++retries>2){note('Couldn’t connect. Check your network.');return}
   ;(offer?describe('offer'):emit({kind:'restart',gen})).catch(()=>{})
  }
 }
 const receive=async b=>{
  if(!b||b.gen<gen||b.gen>gen+1)return
  if(b.kind==='ice'){
   const ice={sdpMid:b.mid,sdpMLineIndex:b.line,candidate:b.sdp}
   if(pc.remoteDescription&&b.gen===gen&&pc.signalingState!=='have-local-offer')await pc.addIceCandidate(ice)
   else if(queue.length<160)queue.push([b.gen,ice])
  }else if(b.kind==='restart'&&offer)await describe('offer')
  else if((b.kind==='offer'&&!offer&&b.gen>gen)||(b.kind==='answer'&&offer&&b.gen===gen)){
   gen=b.gen
   await pc.setRemoteDescription({type:b.kind,sdp:b.sdp})
   for(const [g,a] of queue)if(g===gen)await pc.addIceCandidate(a).catch(()=>{})
   queue=[]
   if(!offer)await describe('answer')
  }
 }
 c.links.set(peer.id,{pc,video,receive})
 if(offer)await describe('offer')
}
async function tick(){
 if(busy||starting)return
 busy=true
 const c=active
 try{
  if(!c){
   if(document.hidden)return
   const r=await command('current')
   if(!active&&!starting&&r.state==='incoming'){mount(r);chime();await command('ring',r.id)}
   return
  }
  const r=await command('poll',c.id,{cursor:c.cursor})
  if(c!==active)return
  if(!live.includes(r.state)||(!c.local&&r.state!=='incoming')){close(c);note('Call ended');return}
  c.state=r.state;c.label()
  if(r.state!=='accepted'||!c.local)return
  const peers=r.peers||[]
  for(const [id,l] of c.links)if(!peers.some(p=>p.id===id)){l.pc.close();l.video.remove();c.links.delete(id)}
  for(const p of peers)if(active===c&&!c.links.has(p.id))await link(c,p)
  for(const signal of r.signals||[]){
   c.cursor=Math.max(signal.seq,c.cursor)
   await c.links.get(signal.from)?.receive(signal.body)
  }
 }catch{if(c&&active===c)note('Call connection interrupted. Retrying…')}finally{busy=false}
}
export function listen(find){
 known=find
 const loop=async()=>{await tick();setTimeout(loop,active?950:5500)}
 loop()
 addEventListener('pagehide',()=>{if(active)end(active).catch(()=>{})})
}
const outcome=i=>i.seconds>0?spell(i.seconds):{missed:'Missed',declined:'Declined',busy:'Busy',cancelled:'Cancelled',failed:'Failed'}[i.state]||'Ended'
export async function history({alive,friends,groups,contact}){
 const list=[...friends,...groups],r=await command('history')
 if(!alive())return
 const first=list[0]
 page.innerHTML=title('Voice & video','Calls ring while this tab is open.')+
 '<div class="split"><section><h2>Start a call</h2>'+(list.map(contactLine).join('')||empty('Add a friend to make a call.'))+'</section>'+
 (first?'<section class="callpost cosmos">'+stars()+orbit(first)+'<h2>'+esc(first.display_name)+'</h2><div class="callbtns">'+round('call:'+first.id,'calls','Voice call')+round('video:'+first.id,'video','Video call')+'</div></section>':'')+
 '<section class="wide"><h2>History</h2>'+
 (r.items?.map(i=>'<div class="item">'+icon(i.video?'video':'calls')+'<span class="grow">'+(i.outgoing?'Outgoing':'Incoming')+(i.video?' video':' voice')+' call<small>'+when(i.created)+'</small></span><strong>'+esc(outcome(i))+'</strong></div>').join('')||empty('No recent calls.'))+'</section></div>'
 handle(page,contact)
}
