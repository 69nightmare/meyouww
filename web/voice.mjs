// Recording a voice note, as in the app: throw it away, a dot that swells with your voice, the time, a live
// wave that runs in from the right, and send.
import {ib,icon,guard,note} from './ui.mjs'
const longest=45000,shortest=700,every=80
const clock=ms=>Math.floor(ms/60000)+':'+String(Math.floor(ms/1000)%60).padStart(2,'0')
/** One bar for each reading, the newest on the right, older ones fading. Quiet talking still shows. */
export function wave(canvas,levels,dpr=Math.min(3,devicePixelRatio||1)){
 const w=canvas.clientWidth,h=canvas.clientHeight,g=canvas.getContext('2d')
 if(canvas.width!==Math.round(w*dpr)||canvas.height!==Math.round(h*dpr)){canvas.width=Math.round(w*dpr);canvas.height=Math.round(h*dpr)}
 g.setTransform(dpr,0,0,dpr,0,0);g.clearRect(0,0,w,h)
 g.strokeStyle=getComputedStyle(canvas).color;g.lineWidth=3;g.lineCap='round'
 const fits=Math.max(1,Math.floor(w/5)),shown=levels.slice(-fits)
 shown.forEach((level,k)=>{
  const back=shown.length-1-k,x=w-1.5-back*5,tall=Math.min(h-3,Math.max(.1,(h-3)*level))
  g.globalAlpha=1-.6*back/fits
  g.beginPath();g.moveTo(x,(h-tall)/2);g.lineTo(x,(h+tall)/2);g.stroke()
 })
}
export async function recorder({alive,after,done,send}){
 const stream=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true}})
 const quiet=()=>stream.getTracks().forEach(t=>t.stop())
 if(!alive()){quiet();done();return null}
 let rec,sound
 try{rec=new MediaRecorder(stream)}catch(e){quiet();throw e}
 const chunks=[],levels=[],bar=document.createElement('div')
 bar.className='recording'
 bar.innerHTML=ib('voice-cancel','trash','Throw away')+'<div class="voicebar"><i role="status" aria-label="Recording"></i><time>0:00</time><canvas aria-hidden="true"></canvas></div>'+
  '<button type="button" class="primary icon" data-act="voice-send" title="Send voice note" aria-label="Send voice note">'+icon('send')+'</button>'
 after.hidden=true;after.after(bar)
 const dot=bar.querySelector('i'),time=bar.querySelector('time'),canvas=bar.querySelector('canvas')
 let read=()=>0
 try{
  sound=new AudioContext();sound.resume?.()
  const ear=sound.createAnalyser(),data=new Uint8Array(1024);ear.fftSize=1024
  sound.createMediaStreamSource(stream).connect(ear)
  read=()=>{ear.getByteTimeDomainData(data);let top=0;for(const v of data)top=Math.max(top,Math.abs(v-128));return Math.min(1,top/128)}
 }catch{}
 rec.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)}
 const began=performance.now(),length=()=>performance.now()-began
 rec.start()
 const timer=setInterval(()=>{
  if(length()>=longest)return void guard(api.send)
  const level=read()
  levels.push(Math.sqrt(level));if(levels.length>400)levels.shift()
  time.textContent=clock(length());dot.style.scale=String(1+.8*level)
  wave(canvas,levels)
 },every)
 let over=false
 const stop=()=>new Promise(ok=>{
  over=true;clearInterval(timer)
  const end=()=>{quiet();sound?.close().catch(()=>{});ok()}
  if(rec.state==='inactive')end();else{rec.onstop=end;rec.stop()}
 })
 const api={
  async cancel(){if(over)return;await stop();bar.remove();done()},
  async send(){
   if(over)return
   const ms=length();bar.classList.add('sending')
   await stop()
   try{
    if(ms<shortest)return note('Talk a little longer, then send.')
    if(!alive())return
    const url=await new Promise((ok,no)=>{const r=new FileReader();r.onload=()=>ok(r.result);r.onerror=()=>no(Error('Couldn’t save the recording.'));r.readAsDataURL(new Blob(chunks,{type:rec.mimeType}))})
    await send(url)
   }finally{bar.remove();done()}
  }
 }
 return api
}
