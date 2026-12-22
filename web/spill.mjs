// Opening the sketch page spills ink over the screen: a ragged blot spreads from where you tapped, throwing a few
// drops ahead that it swallows, the page changes underneath, and a ragged hole opens from the middle.
import {calm} from './ui.mjs'
const color='#0b0b0d',duration=850,ragged=.6
const easeInOut=t=>t<.5?4*t**3:1-(-2*t+2)**3/2
const easeIn=t=>t**2.2
const wait=ms=>new Promise(ok=>setTimeout(ok,ms))
let busy=false,tap={x:0,y:0,at:-1e9}
addEventListener('pointerdown',e=>{tap={x:e.clientX,y:e.clientY,at:performance.now()}},{capture:true,passive:true})
/** The last tap, or the button the keyboard is on, or the middle. */
function origin(){
 if(performance.now()-tap.at<1500)return tap
 const el=document.activeElement,r=el&&el!==document.body&&el.getBoundingClientRect()
 return r&&r.width?{x:r.left+r.width/2,y:r.top+r.height/2}:{x:innerWidth/2,y:innerHeight/2}
}
/** Runs swap while the screen is covered. Without motion, or during another spill, it just runs it. */
export async function spill(swap){
 if(busy||calm()||document.hidden)return swap()
 busy=true
 const el=document.createElement('canvas'),ctx=el.getContext('2d'),dpr=Math.min(2,devicePixelRatio||1),from=origin()
 el.className='spill';el.setAttribute('aria-hidden','true')
 const w=el.width=Math.round(innerWidth*dpr),h=el.height=Math.round(innerHeight*dpr)
 document.body.append(el)
 const reach=(x,y)=>Math.max(...[0,w].flatMap(cx=>[0,h].map(cy=>Math.hypot(cx-x,cy-y))))
 // The edge wobbles by a few slow waves that drift as it grows, so it seems to bleed.
 const waves=Array.from({length:6},(_,i)=>({k:3+i*2+Math.floor(Math.random()*3),p:Math.random()*6.28,a:.11/(i+1)*ragged,s:(Math.random()-.5)*3}))
 const blot=(x,y,r,t)=>{
  ctx.beginPath()
  for(let i=0;i<=120;i++){
   const a=i/120*Math.PI*2;let m=1
   for(const v of waves)m+=Math.sin(a*v.k+v.p+t*v.s)*v.a
   const rr=Math.max(0,r*m);ctx[i?'lineTo':'moveTo'](x+Math.cos(a)*rr,y+Math.sin(a)*rr)
  }
  ctx.closePath();ctx.fill()
 }
 const drops=Array.from({length:7},()=>({a:Math.random()*Math.PI*2,d:.25+Math.random()*.45,r:.02+Math.random()*.035}))
 // A tab in the background gets no frames, so a timer makes sure every step ends.
 const tween=(ms,draw)=>new Promise(done=>{
  const start=performance.now();let over=false
  const end=()=>{if(over)return;over=true;clearTimeout(late);draw(1);done()}
  const late=setTimeout(end,ms+500)
  const frame=now=>{if(over)return;const t=Math.min(1,Math.max(0,(now-start)/ms));if(t>=1)return end();draw(t);requestAnimationFrame(frame)}
  requestAnimationFrame(frame)
 })
 let swapped=false
 try{
  const ox=from.x*dpr,oy=from.y*dpr,full=reach(ox,oy)*1.35
  await tween(duration,t=>{
   ctx.clearRect(0,0,w,h);ctx.fillStyle=color
   blot(ox,oy,easeIn(t)*full,t*2)
   for(const d of drops)blot(ox+Math.cos(d.a)*d.d*full*.6,oy+Math.sin(d.a)*d.d*full*.6,d.r*full*Math.min(1,t*2.2)*(.4+t),t*3+d.a)
  })
  ctx.fillRect(0,0,w,h)
  swapped=true
  // On a slow connection the ink clears anyway, and the page finishes loading in view.
  const ready=swap();await Promise.race([ready,wait(1500)])
  for(const v of waves)v.p=Math.random()*6.28
  const open=reach(w/2,h/2)*1.35
  await tween(duration*1.1,t=>{
   ctx.globalCompositeOperation='source-over';ctx.clearRect(0,0,w,h);ctx.fillStyle=color;ctx.fillRect(0,0,w,h)
   ctx.globalCompositeOperation='destination-out';blot(w/2,h/2,easeInOut(t)*open,t*2)
  })
  return ready
 }finally{
  el.remove();busy=false
  if(!swapped)swap()
 }
}
