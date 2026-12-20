import {me,rpc} from './api.mjs'
import {$,btn,icon,esc,note,page,title,handle,when,empty,whity} from './ui.mjs'
import {chime} from './planner.mjs'
const panel=$('#call')
const command=(op,room_id=null,arg={},peer=null)=>rpc('call_command',{op,room_id,peer,arg})
const live=['incoming','ringing','calling','accepted']
let active,starting,busy
async function media(video){
 if(!navigator.mediaDevices?.getUserMedia)throw Error('Calls need microphone access.')
 return navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true},video:video?{width:{ideal:1280},height:{ideal:720},frameRate:{ideal:60,max:60}}:false})
}
const stop=stream=>stream?.getTracks().forEach(t=>t.stop())
function close(c){
 if(active!==c)return
 active=null
 c.links.forEach(l=>l.pc.close());stop(c.local)
 panel.hidden=true;panel.replaceChildren()
}
async function end(c){
 close(c);await command('end',c.id)
}
function mount(r,local){
 const c=active={id:r.id,local,links:new Map(),cursor:0,state:r.state,video:r.video}
 panel.hidden=false
 panel.innerHTML='<div class="stack"><h2>'+esc(r.group?'Group call':r.name||'Meyouww')+'</h2><p></p><div class="streams"></div><div class="row"></div></div>'
 function render(){
  const row=$('.row',panel)
  row.innerHTML=(c.local?btn('mic','Mute')+(c.video?btn('video','Camera off'):''):btn('accept','Answer','primary'))+btn('end',c.local?'Hang up':'Decline','light')
  $('p',panel).textContent=(r.video?'Video':'Voice')+' · '+c.state
  $('.streams',panel).innerHTML=c.local&&c.video?'<video muted playsinline autoplay></video>':whity('hoodie')
  if(c.local&&c.video)$('video',panel).srcObject=c.local
 }
 render()
 handle(panel,async (a,b)=>{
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
  const track=(a==='mic'?c.local.getAudioTracks():c.local.getVideoTracks())[0]
  track.enabled=!track.enabled
  b.textContent=a==='mic'?(track.enabled?'Mute':'Unmute'):(track.enabled?'Camera off':'Camera on')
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
 video.autoplay=true;video.playsInline=true;video.title=peer.name;video.hidden=!c.video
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
  if(pc.connectionState==='connected')command('connected',c.id).catch(()=>{})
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
  c.state=r.state;$('p',panel).textContent=(c.video?'Video':'Voice')+' · '+r.state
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
export function listen(){
 const loop=async()=>{await tick();setTimeout(loop,active?950:5500)}
 loop()
 addEventListener('pagehide',()=>{if(active)end(active).catch(()=>{})})
}
export async function history({alive,friends,groups}){
 const list=[...friends,...groups],r=await command('history')
 if(!alive())return
 page.innerHTML=title('Calls','Calls ring while this tab is open.')+
 '<div class="columns"><section class="stack"><h2>Start a call</h2>'+
 (list.map((p,i)=>'<div class="contact"><strong class="grow">'+esc(p.display_name)+'</strong>'+btn('audio:'+i,icon('calls')+' Voice')+btn('video:'+i,icon('video')+' Video')+'</div>').join('')||empty('Add a friend to make a call.'))+'</section><section class="stack"><h2>History</h2>'+
 (r.items?.map(i=>'<div class="contact">'+icon(i.video?'video':'calls')+'<span>'+(i.outgoing?'Outgoing':'Incoming')+' · '+esc(i.state)+' · '+i.seconds+'s<small>'+when(i.created)+'</small></span></div>').join('')||empty('No recent calls.'))+'</section></div>'
 handle(page,(a,id)=>startCall(list[id],a==='video'))
}
