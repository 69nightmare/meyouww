// Snow lies on the top edge of cards, rooms and bars while it snows, and is swept off with a finger or the mouse.
// Then it gathers again. The app does the same (SnowPile.kt), with the same numbers.
import {$,$$} from './ui.mjs'
import {rolling,snowball,send,stand,melt} from './snowman.mjs'
export const STEP=5,REACH=26,REFILL=100
const TICK=1.2,PAGE='#page:not(.chats) :is(section,.tile):not(#page section *,.tile *,.ghosts *),.roomlist>.contact',BARS='#rail,.thread header,.thread .composer'
/** The snow on one edge. Lengths are CSS pixels. */
export function pile(seed,height){
 let snow=new Float32Array(0)
 return {
  get snow(){return snow},height,
  fit(width){
   const count=Math.round(width/STEP)+1;if(count===snow.length||count<3)return false
   const old=snow;snow=Float32Array.from({length:count},(_,i)=>old.length?old[Math.round(i*(old.length-1)/(count-1))]:.62);return true
  },
  grow(s){let changed=false;for(let i=0;i<snow.length;i++)if(snow[i]<1){snow[i]=Math.min(1,snow[i]+s/REFILL);changed=true}return changed},
  wipe(from,to){
   const a=Math.min(from,to),b=Math.max(from,to);let off=0
   for(let i=0;i<snow.length;i++){
    const away=Math.max(a-i*STEP,i*STEP-b,0);if(away>=REACH)continue
    const left=Math.min(snow[i],Math.max(0,Math.min(1,(away-REACH*.55)/(REACH*.45))));off+=snow[i]-left;snow[i]=left
   }
   return off
  },
  top(i){
   const x=i*STEP,end=Math.min(x,(snow.length-1-i)*STEP),bumps=.66+.2*Math.sin(x*.041+seed)+.14*Math.sin(x*.097+seed*2.3)
   return height*bumps*snow[i]*(2-snow[i])*Math.min(1,end/26)
  },
  edge(i,corner){const end=Math.min(i,snow.length-1-i)*STEP;if(end>=corner)return 0;return corner-Math.sqrt(corner*corner-(corner-end)**2)}
 }
}
const root=globalThis.document?.documentElement
// Known by what they are, so a page that is drawn again keeps what was swept.
const known=new Map(),ledges=new Map()
let on=false,timer,watch,sizes,last
const keyOf=(el,i)=>el.dataset.act||(el.id||el.className.split(' ')[0]||el.tagName)+':'+i+':'+($('h1,h2,h3',el)?.textContent||'').slice(0,30)
const shown=()=>on&&!['calm','off'].includes(root.dataset.motion)&&!matchMedia('(prefers-reduced-motion:reduce)').matches
function draw(l){
 const {p,canvas,corner}=l,g=canvas.getContext('2d'),dpr=Math.min(2,devicePixelRatio||1),up=p.height+3,n=p.snow.length-1
 const w=Math.round(n*STEP),h=Math.ceil(up+corner+6)
 if(canvas.width!==w*dpr||canvas.height!==h*dpr){canvas.width=w*dpr;canvas.height=h*dpr;canvas.style.width=w+'px';canvas.style.height=h+'px'}
 g.setTransform(dpr,0,0,dpr,0,up*dpr);g.clearRect(0,-up,w,h);if(n<2)return
 const y=i=>p.edge(i,corner)-p.top(i);g.beginPath();g.moveTo(0,y(0))
 for(let i=1;i<=n;i++)g.quadraticCurveTo((i-1)*STEP,y(i-1),(i-.5)*STEP,(y(i-1)+y(i))/2)
 g.lineTo(n*STEP,y(n));for(let i=n;i>=0;i--)g.lineTo(i*STEP,p.edge(i,corner)+Math.min(4.5,p.top(i)*.5))
 g.closePath();const c=g.createLinearGradient(0,-p.height,0,5);c.addColorStop(0,'#fff');c.addColorStop(.6,'#f4f8ff');c.addColorStop(1,'#c3d5f2');g.fillStyle=c;g.fill()
}
function place(el,l){
 const r=el.getBoundingClientRect();l.r=r;l.here=r.width>60&&r.height>20;l.canvas.hidden=!l.here;if(!l.here)return stand(el,l,lift)
 const s=getComputedStyle(el);l.corner=Math.min(parseFloat(s.borderTopLeftRadius)||0,r.height/2,40)
 // A held or pressed card is drawn smaller for a moment: its own width counts.
 l.p.fit(el.offsetWidth);const up=l.p.height+3
 if(l.bar){l.canvas.style.left=r.left+'px';l.canvas.style.top=r.top-up+'px'}
 else{l.canvas.style.left='0';l.canvas.style.top=-up+'px'}
 draw(l);if(hold?.l!==l)stand(el,l,lift)
}
/** Bars slide in and out with their page. Their snow goes with them until they rest. */
let until=0,following=0
function follow(){
 until=performance.now()+900
 if(following)return
 const step=()=>{
  following=performance.now()<until&&on?requestAnimationFrame(step):0
  for(const [el,l] of ledges)if(l.bar){const r=el.getBoundingClientRect(),was=l.r;if(!was||r.left!==was.left||r.top!==was.top||r.width!==was.width)place(el,l)}
 }
 following=requestAnimationFrame(step)
}
/** Finds the edges of the page as it is now. */
function scan(){
 if(!on)return
 const layer=$('#snow'),now=new Set(),bars=$$(BARS)
 for(const el of [...bars,...$$(PAGE)]){
  now.add(el);let l=ledges.get(el)
  if(!l){
   const bar=bars.includes(el),s=getComputedStyle(el)
   if(!bar&&/hidden|clip|auto|scroll/.test(s.overflowX+s.overflowY))continue
   const key=keyOf(el,[...el.parentElement.children].indexOf(el));if(!known.has(key))known.set(key,pile(Math.random()*60|0,bar||el.matches('.contact')?10:13))
   l={key,p:known.get(key),bar,canvas:document.createElement('canvas')};l.canvas.className='snowpile';l.canvas.setAttribute('aria-hidden','true');ledges.set(el,l);sizes.observe(el)
  }
  if(!l.canvas.isConnected){
   if(l.bar)layer?.append(l.canvas)
   else{if(getComputedStyle(el).position==='static')el.style.position='relative';el.append(l.canvas)}
   place(el,l)
  }
 }
 for(const [el,l] of ledges)if(!now.has(el)){l.canvas.remove();l.man?.remove();ledges.delete(el);sizes.unobserve(el)}
 follow()
}
let flying=0
function puff(x,y,push,n){
 const layer=$('#snow');if(!layer||flying>50)return
 for(let i=0;i<n;i++){
  const b=layer.appendChild(document.createElement('b')),side=Math.random()*2-1,vx=push*7+side*46,vy=-70-34*Math.random()
  b.className='puff';b.style.width=b.style.height=3+Math.random()*4+'px';flying++
  b.animate(Array.from({length:9},(_,k)=>{const t=k/8*.75;return {transform:'translate('+(x+side*14+vx*t).toFixed(1)+'px,'+(y-5+vy*t+210*t*t).toFixed(1)+'px)',opacity:1-k/8}}),{duration:750,fill:'both'}).finished.catch(()=>{}).finally(()=>{b.remove();flying--})
 }
}
// What is swept off becomes a ball under the finger. It goes where the finger goes, and drops onto the edge below when that is lifted.
let ball=null,rest,stale,hold=null
/** A finger or a pressed mouse on a ball that lies there: when it moves, the ball is pushed on. It grows and can go to another card. */
const lift=(l,e,r)=>{hold={l,r,x:e.clientX,y:e.clientY,up:false}}
function push(x,y){
 if(!hold||hold.up||Math.hypot(x-hold.x,y-hold.y)<6)return
 // Hidden and not gone: a finger that started on it keeps telling that element.
 hold.up=true;hold.l.man.style.opacity=0;melt(hold.l.key);ball={snow:rolling(hold.r)}
}
/** The first edge at or below the foot of a ball, where there is room above for somebody. */
function below(x,foot){
 let best;for(const l of ledges.values()){if(!l.here)continue;const el=l.canvas,b=el.getBoundingClientRect(),top=b.top+l.p.height+3
  if(x<b.left+10||x>b.right-10||top<Math.max(64,foot-14)||top>innerHeight-4||best&&top>=best.r.top)continue
  best=l;l.r=new DOMRect(b.left,top,b.width,l.r.height)}
 return best
}
function roll(columns,x,y,far){
 // Should its finger get lost with a page that is drawn again.
 clearTimeout(stale);stale=setTimeout(letGo,4000)
 if(!ball){if(!columns)return;ball={snow:rolling()}}
 const s=ball.snow;s.add(columns);s.roll(far);if(!s.big)return
 if(!ball.el){ball.el=document.createElement('canvas');ball.el.className='snowball';ball.el.width=ball.el.height=136;$('#snow')?.append(ball.el)}
 const g=ball.el.getContext('2d');g.setTransform(2,0,0,2,0,0);g.clearRect(0,0,68,68);snowball(g,34,34,s.r,s.turn)
 Object.assign(ball,{x,y:y-s.r});ball.el.style.transform='translate('+(ball.x-34)+'px,'+(ball.y-34)+'px)'
}
function letGo(){
 clearTimeout(rest);clearTimeout(stale);rest=null;const b=ball,h=hold;ball=hold=null;if(h?.up&&h.l.man){h.l.man.remove();h.l.man=null}if(!b)return
 b.el?.remove();const layer=$('#snow');if(!b.el||!layer||!shown())return
 send(layer,b.snow,{x:b.x,y:b.y},below(b.x,b.y+b.snow.r)).then(done=>{
  if(!done)return
  puff(done.to.x,done.to.y,0,5);again()
  // The page may have been drawn again meanwhile.
  for(const l of ledges.values())if(l.man&&l.key===done.key)done.settle(l)
 })
}
function sweep(x0,y0,x1,y1,mouse){
 if(!shown())return
 push(x1,y1)
 let edge=null,all=0
 for(const [el,l] of ledges){
  if(!l.here)continue
  const r=el.getBoundingClientRect(),lo=Math.min(y0,y1)-r.top,hi=Math.max(y0,y1)-r.top
  if(hi<-34||lo>46||Math.max(x0,x1)<r.left-REACH||Math.min(x0,x1)>r.right+REACH)continue
  const off=l.p.wipe(x0-r.left,x1-r.left);if(off<.15)continue
  all+=off;if(edge===null||Math.abs(y1-r.top)<Math.abs(y1-edge))edge=r.top
  draw(l);puff(x1,r.top,Math.max(-18,Math.min(18,x1-x0)),Math.max(1,Math.min(5,Math.round(off*1.4))))
 }
 // It rolls on the edge next to the finger. Off the edges it stays above the finger, so it can be seen.
 // Only a sweep along an edge makes a ball. Scrolling past it doesn't.
 if(edge!==null)roll(Math.abs(x1-x0)>Math.abs(y1-y0)?all:0,x1,edge+4,x1-x0);else if(ball)roll(0,x1,y1-26,x1-x0)
 // A mouse has nothing to lift: it lets go when it stops sweeping.
 if(mouse&&ball&&!hold&&(edge!==null||!rest)){clearTimeout(rest);rest=setTimeout(()=>{rest=null;letGo()},650)}
}
const at=new Map()
const go=(id,x,y,t)=>{const a=at.get(id);if(a&&t-a.t<160&&(x!==a.x||y!==a.y))sweep(a.x,a.y,x,y,id==='mouse');at.set(id,{x,y,t})}
const mouse=e=>{if(e.pointerType==='mouse')go('mouse',e.clientX,e.clientY,e.timeStamp)}
// Touch moves keep coming while the page scrolls; pointer moves don't. Nothing here holds the page back.
const touch=e=>{for(const t of e.changedTouches)go(t.identifier,t.clientX,t.clientY,e.timeStamp)}
const raise=e=>{for(const t of e.changedTouches)at.delete(t.identifier);if(!e.touches.length)letGo()}
/** A mouse that pushes a ball lets go of it with its button. */
const release=e=>{if(e.pointerType==='mouse'&&hold)letGo()}
const again=()=>{for(const [el,l] of ledges)place(el,l)}
const listeners=[['pointermove',mouse],['touchstart',touch],['touchmove',touch],['touchend',raise],['touchcancel',raise],['pointerup',release],['snowmen',again],['resize',again],['transitionrun',follow],['animationstart',follow]]
export function piles(want){
 if(want===on)return
 on=want;document.documentElement.classList.toggle('snowy',want)
 for(const [type,fn] of listeners)(want?addEventListener:removeEventListener)(type,fn,{passive:true,capture:true})
 if(!want){clearInterval(timer);watch.disconnect();sizes.disconnect();for(const l of ledges.values()){l.canvas.remove();l.man?.remove()}ledges.clear();return}
 sizes=new ResizeObserver(all=>{for(const {target} of all){const l=ledges.get(target);if(l)place(target,l)}for(const [el,l] of ledges)if(l.bar)place(el,l)})
 // Before the next picture is drawn, so nothing blinks when a page is drawn again.
 watch=new MutationObserver(all=>{if(all.some(m=>[...m.addedNodes,...m.removedNodes].some(n=>n.nodeType===1&&!n.matches('.snowpile,.puff,.snowball,.snowman'))))scan()})
 watch.observe($('#workspace')||document.body,{childList:true,subtree:true})
 last=performance.now()
 timer=setInterval(()=>{
  const t=performance.now(),s=Math.min(10,(t-last)/1000);last=t
  if(document.hidden)return
  for(const [el,l] of ledges){if(l.bar)place(el,l);if(l.p.grow(s)&&l.here)draw(l)}
 },TICK*1000)
 scan()
}
