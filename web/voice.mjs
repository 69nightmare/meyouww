// Recording a voice note. The microphone opens into one pill: throw it away, a turning square that stops, bars
// that move with your voice, the time, and send. Stopping first lets you listen before you send.
import {ib,icon,guard,note,calm} from './ui.mjs'
const longest=45000,shortest=700
export const clock=ms=>[Math.floor(ms/60000),Math.floor(ms/1000)%60].map(n=>String(n).padStart(2,'0')).join(':')
const step=5,thick=3
/** How many bars fit, and never so many that they stop looking like a voice. */
const fits=canvas=>Math.max(8,Math.min(44,Math.floor((canvas.clientWidth+step-thick)/step)))
/** Rounded bars around the middle line. The ones already played (0..1) are stronger. */
function draw(canvas,levels,played=1){
 const dpr=Math.min(3,devicePixelRatio||1),w=canvas.clientWidth,h=canvas.clientHeight,g=canvas.getContext('2d')
 if(!w||!h)return
 if(canvas.width!==Math.round(w*dpr)||canvas.height!==Math.round(h*dpr)){canvas.width=Math.round(w*dpr);canvas.height=Math.round(h*dpr)}
 g.setTransform(dpr,0,0,dpr,0,0);g.clearRect(0,0,w,h)
 g.fillStyle=getComputedStyle(canvas).color
 const from=(w-(levels.length*step-step+thick))/2
 levels.forEach((level,i)=>{
  const tall=Math.max(thick,h*Math.min(1,level))
  g.globalAlpha=i/levels.length<played?1:.35
  g.beginPath();g.roundRect(from+i*step,(h-tall)/2,thick,tall,thick/2);g.fill()
 })
}
/** The loudest moment in each part of the recording. */
export function outline(levels,bars){
 if(!levels.length)return Array(bars).fill(0)
 return Array.from({length:bars},(_,i)=>{
  const a=Math.floor(i*levels.length/bars),b=Math.max(a+1,Math.floor((i+1)*levels.length/bars))
  return Math.max(...levels.slice(a,b))
 })
}
/** Loudness at each pitch a voice has, low to high, as one height per bar. */
export function pitches(data,rate,bars){
 const width=rate/2/data.length,low=90,high=4200
 return Array.from({length:bars},(_,i)=>{
  const a=Math.floor(low*(high/low)**(i/bars)/width),b=Math.max(a+1,Math.ceil(low*(high/low)**((i+1)/bars)/width))
  let top=0;for(let k=a;k<b&&k<data.length;k++)top=Math.max(top,data[k])
  return (top/255)**1.6
 })
}
export async function recorder({alive,after,done,send}){
 const stream=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true}})
 const quiet=()=>stream.getTracks().forEach(t=>t.stop())
 if(!alive()){quiet();done();return null}
 let rec,sound
 try{rec=new MediaRecorder(stream)}catch(e){quiet();throw e}
 const chunks=[],levels=[],bar=document.createElement('div')
 bar.className='recording';bar.dataset.state='live'
 bar.innerHTML=ib('voice-cancel','trash','Throw away')+'<div class="voicebar"><button type="button" class="icon" data-act="voice-stop" title="Stop" aria-label="Stop recording"><i></i></button>'+
  '<canvas aria-hidden="true"></canvas><time role="timer" aria-label="Recording">00:00</time></div>'+
  '<button type="button" class="primary icon" data-act="voice-send" title="Send voice note" aria-label="Send voice note">'+icon('send')+'</button>'
 after.hidden=true;after.after(bar)
 const main=bar.querySelector('[data-act=voice-stop]'),time=bar.querySelector('time'),canvas=bar.querySelector('canvas')
 let ear,loud=()=>0
 try{
  sound=new AudioContext();sound.resume?.()
  ear=sound.createAnalyser();ear.fftSize=2048;ear.smoothingTimeConstant=.72;ear.minDecibels=-85;ear.maxDecibels=-18
  sound.createMediaStreamSource(stream).connect(ear)
  const wave=new Uint8Array(1024)
  loud=()=>{ear.getByteTimeDomainData(wave);let top=0;for(const v of wave)top=Math.max(top,Math.abs(v-128));return Math.sqrt(Math.min(1,top/128))}
 }catch{}
 const began=performance.now(),tones=ear&&new Uint8Array(ear.frequencyBinCount)
 let length=0,frame=0,state='live',blob,player,address
 const paint=()=>{
  if(state==='live'){
   if(ear)ear.getByteFrequencyData(tones)
   draw(canvas,ear?pitches(tones,sound.sampleRate,fits(canvas)):Array(fits(canvas)).fill(0))
  }else if(state==='held'){
   const at=player&&!player.ended?player.currentTime*1000:0
   draw(canvas,outline(levels,fits(canvas)),at?at/length:1);time.textContent=clock(at||length)
   if(!player||player.paused)return
  }else return
  frame=requestAnimationFrame(paint)
 }
 rec.ondataavailable=e=>{if(e.data.size)chunks.push(e.data)}
 rec.start()
 const timer=setInterval(()=>{
  length=performance.now()-began;levels.push(loud());time.textContent=clock(length)
  if(length>=longest){hold();note('45 seconds is the longest voice note.')}
 },80)
 paint()
 function button(glyph,label){main.innerHTML=glyph==='stop'?'<i></i>':icon(glyph);main.title=label;main.setAttribute('aria-label',label)}
 // Everything the microphone was doing ends here. What was said stays.
 let ending
 const finish=()=>ending||=new Promise(ok=>{
  clearInterval(timer);cancelAnimationFrame(frame);length=Math.min(longest,performance.now()-began)
  const end=()=>{quiet();sound?.close().catch(()=>{});blob=new Blob(chunks,{type:rec.mimeType});ok()}
  if(rec.state==='inactive')end();else{rec.onstop=end;rec.stop()}
 })
 async function hold(){
  if(state!=='live')return
  state='held';bar.dataset.state='held';time.setAttribute('aria-label','Voice note length');button('play','Listen')
  await finish();if(state==='held')paint()
 }
 function listen(){
  if(!blob)return
  if(!player){
   address=URL.createObjectURL(blob);player=new Audio(address)
   player.onplay=()=>{button('pause','Pause');cancelAnimationFrame(frame);paint()}
   player.onpause=player.onended=()=>{if(state==='held'){button('play','Listen');paint()}}
  }
  return player.paused?player.play():player.pause()
 }
 async function leave(){
  state='gone';player?.pause();if(address)URL.revokeObjectURL(address)
  // The pill closes the way it opened.
  if(!calm()&&bar.isConnected)await bar.animate([{},{clipPath:'inset(-8px 0 -44px calc(100% - 62px) round 36px)',opacity:.4}],{duration:200,easing:'ease-in'}).finished.catch(()=>{})
  bar.remove();done()
 }
 return {
  toggle(){return state==='live'?hold():state==='held'?listen():undefined},
  async cancel(){if(state==='gone')return;state='gone';await finish();await leave()},
  async send(){
   if(state==='gone')return
   state='gone';player?.pause();bar.classList.add('sending')
   await finish()
   try{
    if(length<shortest)return note('Talk a little longer, then send.')
    if(!alive())return
    const url=await new Promise((ok,no)=>{const r=new FileReader();r.onload=()=>ok(r.result);r.onerror=()=>no(Error('Couldn’t save the recording.'));r.readAsDataURL(blob)})
    await send(url)
   }finally{await leave()}
  }
 }
}
