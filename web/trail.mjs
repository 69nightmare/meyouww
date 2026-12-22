// A ribbon of colours follows the mouse and throws off little shapes. Nothing runs while the mouse is still.
const colors=['#ff6b6b','#fff200','#45b7d1','#96ceb4','#ffeaa7'],keep=400,biggest=60,ns='http://www.w3.org/2000/svg'
const root=document.documentElement,still=matchMedia('(prefers-reduced-motion: reduce)')
const quiet=()=>still.matches||root.dataset.motion==='off'||root.dataset.motion==='calm'
const box=document.createElement('div'),stage=document.createElementNS(ns,'svg')
box.className='trail';box.setAttribute('aria-hidden','true');box.popover='manual';box.append(stage)
// A flick across the screen stays a ribbon and never becomes a sheet.
const cap=n=>Math.max(-28,Math.min(28,n))
const drift=()=>(Math.random()-.5)*3
class Follower{
 points=[]
 constructor(color){
  this.color=color;this.line=document.createElementNS(ns,'path')
  this.line.style.fill=this.line.style.stroke=color;stage.append(this.line)
 }
 add(x,y,time){
  const last=this.points[0],dx=last?cap((x-last.x)*.25):0,dy=last?cap((y-last.y)*.25):0
  const point={x,y,dx,dy,time,age:0,driftX:drift()+dx/2,driftY:drift()+dy/2}
  const kind=Math.floor(Math.random()*10),size=Math.min(biggest,(Math.abs(dx)+Math.abs(dy))*1.5)
  if(kind<3&&size>2)this.shape(kind,size,point)
  this.points.unshift(point)
 }
 /** One side of the ribbon on the way out, the other on the way back. It loosens as it gets older. */
 draw(now,step){
  while(this.points.length&&this.points.at(-1).time<now-keep)this.points.pop()
  const n=this.points.length,there=[],back=[]
  this.points.forEach((p,i)=>{
   p.age+=.2*step
   const thin=(i-n)/n*.6,ox=p.dx*thin,oy=p.dy*thin,x=p.x+p.driftX*p.age,y=p.y+p.driftY*p.age
   there.push((x+oy).toFixed(1)+' '+(y+ox).toFixed(1));back.unshift((x-oy).toFixed(1)+' '+(y-ox).toFixed(1))
  })
  this.line.setAttribute('d',n?'M'+there.concat(back).join('L'):'')
  return n
 }
 shape(kind,size,p){
  const el=document.createElementNS(ns,['circle','rect','polygon'][kind]),set=(k,v)=>el.setAttribute(k,v)
  if(!kind)set('r',size/1.5)
  else if(kind===1){set('width',size);set('height',size)}
  else set('points','0,0 '+size+','+size/2+' 0,'+size)
  el.style.fill=this.color;stage.append(el)
  const x=p.x+p.dx*Math.random()*20+p.driftX*Math.random()*10,y=p.y+p.dy*Math.random()*20+p.driftY*Math.random()*10
  const move=el.animate([{transform:'translate('+p.x+'px,'+p.y+'px)'},{transform:'translate('+x+'px,'+y+'px) scale(0) rotate('+Math.random()*360+'deg)'}],{duration:500,easing:'ease-out',fill:'forwards'})
  move.onfinish=move.oncancel=()=>el.remove()
 }
}
let followers,frame=0,before=0
function tick(now){
 const step=Math.min(3,(now-before)/16.7);before=now
 let left=0;for(const f of followers)left+=f.draw(now,step)
 frame=left?requestAnimationFrame(tick):0
}
/** Not over anything you draw on, a sticker being placed, or a call. */
const busy=e=>e.target.closest?.('canvas')||root.classList.contains('placing')||document.querySelector('.spill,#call:not([hidden])')
addEventListener('pointermove',e=>{
 if(e.pointerType!=='mouse'||quiet()||busy(e))return
 if(!followers){document.body.append(box);followers=colors.map(c=>new Follower(c))}
 const now=performance.now()
 for(const f of followers)f.add(e.clientX,e.clientY,now)
 if(frame)return
 // Shown again each time it starts, so it is also on top of a dialog opened since.
 if(box.showPopover){if(box.matches(':popover-open'))box.hidePopover();box.showPopover()}
 before=now;frame=requestAnimationFrame(tick)
},{passive:true})
