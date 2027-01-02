// A calendar pad you tear the months off. Grab the sheet anywhere and pull: it rips along the perforation and falls.
// Tap a day and it comes closer, with its note pinned to it. What a note is, planner.mjs decides.
import {$,$$,esc,icon,guard,calm} from './ui.mjs'
if(globalThis.document&&!document.querySelector('link[href="pad.css"]')){const l=document.createElement('link');l.rel='stylesheet';l.href='pad.css';document.head.append(l)}
export const noteColors={yellow:['#fff48f','#ffd83d'],pink:['#ffd3e4','#ff9dc3'],mint:['#cff8dc','#8ee5b0'],sky:['#d3eaff','#9bcdff']}
export const NOTE_MAX=60
const STRIP=30,TEAR=STRIP+6
const two=n=>String(n).padStart(2,'0'),keyOf=(y,m,d)=>y+'-'+two(m+1)+'-'+two(d),dayOf=key=>+key.slice(8,10)
/** Six weeks from the Monday on or before the 1st. */
export function monthCells(y,m){
 const lead=(new Date(y,m,1).getDay()+6)%7
 return Array.from({length:42},(_,i)=>{const d=new Date(y,m,1-lead+i);return {key:keyOf(d.getFullYear(),d.getMonth(),d.getDate()),day:d.getDate(),weekday:d.getDay(),inMonth:d.getMonth()===m}})
}
const names=(()=>{
 const months=s=>Array.from({length:12},(_,i)=>new Date(2024,i,1).toLocaleDateString([],{month:s})),week=s=>Array.from({length:7},(_,i)=>new Date(2024,0,7+i).toLocaleDateString([],{weekday:s}))
 return {long:months('long'),short:months('short'),narrow:months('narrow'),week:week('long'),weekShort:week('short')}
})()
/** Outline of one sheet: a ragged top edge where it was ripped off, and straight sides. */
function outlineOf(w,h,seed){
 let r=Math.abs(seed*9301+49297)%233280;const rand=()=>(r=(r*9301+49297)%233280)/233280
 const pts=[];for(let x=0;x<w;x+=3+rand()*5)pts.push([x,TEAR+rand()*4.6])
 pts.push([w,TEAR+rand()*4],[w,h],[0,h]);return pts
}
/** The part of an outline to the right or left of a vertical line. */
function slab(outline,x,right){
 const out=[],inside=p=>right?p[0]>=x:p[0]<=x
 outline.forEach((a,i)=>{const b=outline[(i+1)%outline.length];if(inside(a))out.push(a);if(inside(a)!==inside(b))out.push([x,a[1]+(b[1]-a[1])*(x-a[0])/(b[0]-a[0])])})
 return out.length>2?'polygon('+out.map(p=>p[0].toFixed(1)+'px '+p[1].toFixed(1)+'px').join(',')+')':'polygon(0 0,0 0,0 0)'
}
const stubs=['polygon(0 0,100% 0,100% 62%,96% 38%,91% 78%,86% 44%,80% 92%,74% 50%,69% 70%,63% 36%,57% 88%,50% 46%,44% 76%,38% 40%,31% 96%,25% 52%,19% 72%,12% 38%,6% 84%,0 48%)',
 'polygon(4% 0,100% 0,100% 44%,93% 86%,88% 40%,81% 66%,75% 34%,68% 94%,61% 48%,55% 72%,47% 38%,40% 90%,33% 46%,27% 70%,20% 36%,13% 82%,8% 44%,4% 66%)',
 'polygon(0 0,93% 0,93% 58%,87% 36%,82% 82%,76% 46%,70% 68%,64% 34%,58% 92%,52% 44%,45% 74%,39% 38%,32% 86%,26% 48%,20% 70%,14% 36%,7% 88%,0 52%)']
let pins=0
const pinSvg=()=>{const id='toc'+ ++pins;return '<svg class="toc-pin" viewBox="0 0 44 44" aria-hidden="true"><defs><radialGradient id="'+id+'" cx="36%" cy="30%" r="78%"><stop offset="0" stop-color="#fff" stop-opacity=".9"/><stop offset=".3" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".4"/></radialGradient></defs><ellipse cx="26" cy="31.5" rx="10" ry="4.4" fill="#000" opacity=".22"/><path d="M21 23l5.4 8.2" stroke="#8d929b" stroke-width="2.2" stroke-linecap="round" fill="none"/><circle cx="20" cy="17" r="10.6" fill="var(--toc-accent)"/><circle cx="20" cy="17" r="10.6" fill="url(#'+id+')"/><circle cx="20.6" cy="17.8" r="4.9" fill="#000" opacity=".16"/><circle cx="19.2" cy="16.2" r="4.5" fill="var(--toc-accent)"/><circle cx="19.2" cy="16.2" r="4.5" fill="url(#'+id+')" opacity=".85"/></svg>'}
const fill=c=>{const [a,b]=noteColors[c]||noteColors.yellow;return 'linear-gradient(165deg,'+a+','+b+')'}
const sizeOf=t=>t.length<=16?33:t.length<=38?28:t.length<=54?24:21

/**
 * One sheet of the pad. The drag, tear and fall are worked out every frame while something moves, and nothing runs
 * otherwise. The sheet stays put up to the point the tear has reached; a copy of it hangs loose from there.
 */
function sheetOf(idx,events){
 const el=document.createElement('div');el.className='toc-layer-wrap'
 el.innerHTML='<div class="toc-paper toc-sheet"><div class="toc-face"></div><span class="toc-perf" aria-hidden="true"></span></div>'+
  '<div class="toc-flapwrap" aria-hidden="true"><div class="toc-paper toc-flap"><div class="toc-face"></div><span class="toc-perf"></span><span class="toc-tint"></span><span class="toc-crease"></span></div></div>'+
  '<div class="toc-stub" aria-hidden="true"><span></span></div><div class="toc-bits" aria-hidden="true"></div>'+
  '<div class="toc-zone foot"></div><div class="toc-zone left"></div><div class="toc-zone right"></div>'
 const sheet=$('.toc-sheet',el),face=$('.toc-face',sheet),flapWrap=$('.toc-flapwrap',el),flap=$('.toc-flap',el),loose=$('.toc-face',flap),crease=$('.toc-crease',el),tint=$('.toc-tint',el),stub=$('.toc-stub',el),bits=$('.toc-bits',el)
 const s={w:0,h:0,mode:'idle',side:'r',t:0,th:0,tt:0,hover:0,hv:0,gx:0,gy:0,px:0,py:0,decided:false,crumbAt:0,raf:0,last:0,t0:0,dur:0,outline:[],t0g:0,d1:30,track:[],fx:0,fy:0,fvx:0,fvy:0,fth:0,fom:0,ft:0}
 let role='under',locked=false,copied=false
 const sign=()=>s.side==='r'?1:-1,pivot=t=>s.side==='r'?s.w*(1-t):s.w*t,reach=()=>Math.max(150,Math.min(260,Math.hypot(s.w,s.h)*.36))
 /** The loose part is a still copy, made when it is first needed. */
 const copy=()=>{if(copied)return;copied=true;loose.replaceChildren(...[...face.childNodes].map(n=>n.cloneNode(true)));for(const r of $$('.roll',loose))r.replaceWith(r.textContent);for(const b of $$('.rolled',loose))b.classList.remove('rolled');for(const b of $$('button,textarea',loose))b.tabIndex=-1}
 function begin(side){s.side=side;s.crumbAt=pivot(0);stub.firstChild.style.clipPath=events.stub();copy()}
 function crumbs(){
  const x=pivot(s.t);if(Math.abs(x-s.crumbAt)<24)return
  s.crumbAt=x
  for(let i=0;i<2;i++){
   const b=document.createElement('span');b.className='toc-crumb'
   b.style.cssText='--s:'+(1.6+Math.random()*2.8)+'px;--x0:'+x+'px;--y0:'+(TEAR+1)+'px;--x1:'+(x+(Math.random()-.5)*54)+'px;--y1:'+(TEAR+34+Math.random()*70)+'px;--r:'+(Math.random()-.5)*620+'deg;--d:'+(.5+Math.random()*.5)+'s'
   b.addEventListener('animationend',()=>b.remove());bits.append(b)
  }
 }
 function apply(){
  if(!s.w||s.mode==='fall')return
  const ripped=s.t>.0005,side=ripped?s.side:s.hv>=0?'r':'l',t=Math.max(s.t,Math.abs(s.hv)*.05)
  if(t<.0005){sheet.style.clipPath='';flapWrap.style.visibility='hidden';stub.style.display='none';return}
  copy()
  const right=side==='r',x=right?s.w*(1-t):s.w*t,angle=ripped?s.th:s.hv*3.2,lift=Math.min(1,.25+t*1.2)
  sheet.style.clipPath=right?'inset(0 '+(s.w-x).toFixed(1)+'px 0 0)':'inset(0 0 0 '+x.toFixed(1)+'px)'
  flapWrap.style.visibility='visible'
  flapWrap.style.filter='drop-shadow('+(right?-5:5)*lift+'px '+(4+9*lift).toFixed(1)+'px '+(5+15*lift).toFixed(1)+'px rgba(0,0,0,'+(.14+.2*lift).toFixed(2)+'))'
  flap.style.clipPath=slab(s.outline,x,right);flap.style.transformOrigin=x.toFixed(1)+'px '+TEAR+'px'
  flap.style.transform='perspective(1500px) rotate('+angle.toFixed(3)+'deg) rotateY('+((right?-1:1)*9*lift).toFixed(2)+'deg)'
  tint.style.opacity=(.05*lift).toFixed(3)
  crease.style.left=(right?x:x-54).toFixed(1)+'px';crease.style.background='linear-gradient(to '+(right?'right':'left')+',rgba(0,0,0,'+(.2*lift).toFixed(2)+'),rgba(0,0,0,0))'
  stub.style.display=ripped?'block':'none'
  if(ripped)stub.style.clipPath=right?'inset(-2px 0 -8px '+x.toFixed(1)+'px)':'inset(-2px '+(s.w-x).toFixed(1)+'px -8px 0)'
 }
 function detach(){
  s.t=1;apply()
  // The same pose, now turning around the middle of the sheet.
  const a=s.th*Math.PI/180,dx=pivot(1)-s.w/2,dy=TEAR-s.h/2
  s.fx=dx-(dx*Math.cos(a)-dy*Math.sin(a));s.fy=dy-(dx*Math.sin(a)+dy*Math.cos(a));s.fth=s.th
  const first=s.track[0],end=s.track.at(-1),span=first&&end?Math.max(16,end[0]-first[0]):0
  const vx=span?(end[1]-first[1])/span*1000:0,vy=span?(end[2]-first[2])/span*1000:0
  s.fvx=-sign()*80+Math.max(-280,Math.min(280,vx*.3));s.fvy=30+Math.max(-120,Math.min(320,vy*.3));s.fom=sign()*55;s.ft=0;s.mode='fall'
  sheet.style.visibility='hidden';flap.style.transformOrigin='50% 50%';crease.style.background='none'
  events.torn(idx)
 }
 function frame(now){
  const dt=Math.min(.034,Math.max(.001,(now-s.last)/1000));s.last=now
  let again=true
  if(s.mode==='drag'){
   const d=Math.hypot(s.px-s.gx,s.py-s.gy)
   if(!s.decided&&d>8){
    s.decided=true;begin(s.gx>s.w/2?'r':'l')
    // The tear first runs up to the hand, then follows it.
    const share=Math.min(.62,(s.side==='r'?s.w-s.gx:s.gx)/s.w);s.t0g=share+.06;s.d1=26+70*share
   }
   const pull=Math.max(0,d-8);s.tt=s.decided?Math.min(1,s.t0g*Math.min(1,pull/s.d1)+Math.max(0,pull-s.d1)/reach()):0
   const ox=pivot(s.tt);let dir=(Math.atan2(s.py-TEAR,s.px-ox)-Math.atan2(s.gy-TEAR,s.gx-ox))*180/Math.PI
   if(dir>180)dir-=360;if(dir<-180)dir+=360
   const want=sign()*Math.min(38,Math.max(4+10*s.tt,sign()*dir*.9+9*s.tt)),k=Math.min(1,dt*24)
   s.t+=(s.tt-s.t)*k;s.th+=(want-s.th)*k;s.hv-=s.hv*k;crumbs();if(s.t>.985)detach()
  }else if(s.mode==='back'){
   const k=Math.min(1,dt*13);s.t-=s.t*k;s.th-=s.th*k;s.hv+=(s.hover-s.hv)*Math.min(1,dt*10)
   if(s.t<.002&&Math.abs(s.th)<.05){s.t=0;s.th=0;s.mode='idle'}
  }else if(s.mode==='finish'){
   s.t=Math.min(1,s.t+dt*(2+5.5*s.t));s.th+=(sign()*(14+12*s.t)-s.th)*Math.min(1,dt*12);s.hv-=s.hv*Math.min(1,dt*20);crumbs();if(s.t>=1)detach()
  }else if(s.mode==='script'){
   const p=Math.min(1,(now-s.t0)/s.dur),e=p*p*(3-2*p);s.t=e;s.th=sign()*(6+18*e)*Math.min(1,p*4);s.hv=0;crumbs();if(p>=1)detach()
  }else if(s.mode==='nudge'){
   const p=Math.min(1,(now-s.t0)/s.dur),e=Math.sin(p*Math.PI)**2;s.t=.2*e;s.th=sign()*9*e;if(p>=1){s.t=0;s.th=0;s.mode='idle'}
  }else if(s.mode==='idle'){
   s.hv+=(s.hover-s.hv)*Math.min(1,dt*10);if(Math.abs(s.hover-s.hv)<.004){s.hv=s.hover;again=false}
  }
  if(s.mode==='fall'){
   s.ft+=dt;s.fvy+=2500*dt;s.fx+=s.fvx*dt;s.fy+=s.fvy*dt;s.fth+=s.fom*dt
   const flutter=Math.sin(s.ft*11)*14*Math.min(1,s.ft*2.4)
   flap.style.transform='perspective(1100px) translate('+s.fx.toFixed(1)+'px,'+s.fy.toFixed(1)+'px) rotate('+s.fth.toFixed(2)+'deg) rotateX('+flutter.toFixed(2)+'deg)'
   flap.style.opacity=s.ft<.44?1:Math.max(0,1-(s.ft-.44)/.4)
   if(s.ft>.86){s.raf=0;events.fallen(idx);return}
  }else apply()
  s.raf=again&&el.isConnected?requestAnimationFrame(frame):0
 }
 const run=()=>{if(!s.raf){s.last=performance.now();s.raf=requestAnimationFrame(frame)}}
 const measure=()=>{s.w=el.clientWidth;s.h=el.clientHeight;s.outline=outlineOf(s.w,s.h,idx);apply()}
 new ResizeObserver(measure).observe(el)
 const at=e=>{const r=el.getBoundingClientRect();return [e.clientX-r.left,e.clientY-r.top]},free=()=>!['finish','script','fall'].includes(s.mode)
 const press={id:-1,x:0,y:0,lx:0,ly:0,dragged:false}
 for(const z of $$('.toc-zone',el)){
  z.onpointerenter=e=>{if(role!=='top'||locked||s.mode!=='idle'||press.id!==-1||e.pointerType==='touch'||calm())return;s.hover=at(e)[0]>s.w/2?1:-1;run()}
  z.onpointerleave=()=>{s.hover=0;run()}
 }
 el.addEventListener('pointerdown',e=>{
  press.dragged=false
  if(role!=='top'||locked||!free()||e.button>0)return
  const [lx,ly]=at(e);Object.assign(press,{id:e.pointerId,x:e.clientX,y:e.clientY,lx,ly})
 })
 el.addEventListener('pointermove',e=>{
  if(press.id!==e.pointerId)return
  if(s.mode!=='drag'){
   if(Math.hypot(e.clientX-press.x,e.clientY-press.y)<6||!free())return
   try{el.setPointerCapture(e.pointerId)}catch{}
   el.style.cursor='grabbing';press.dragged=true
   Object.assign(s,{gx:press.lx,gy:press.ly,track:[[performance.now(),press.lx,press.ly]],decided:false,hover:0,tt:0,mode:'drag'})
  }
  [s.px,s.py]=at(e);s.track.push([performance.now(),s.px,s.py]);if(s.track.length>6)s.track.shift();run()
 })
 function up(e){
  if(press.id!==e.pointerId)return
  press.id=-1;el.style.cursor=''
  if(s.mode!=='drag'){
   // A plain click on an edge belongs to the day underneath.
   if(e.type==='pointerup'&&e.target.classList.contains('toc-zone'))document.elementsFromPoint(e.clientX,e.clientY).find(n=>n.dataset?.tocDay&&face.contains(n))?.click()
   return
  }
  const first=s.track[0],end=s.track.at(-1),speed=end[0]>first[0]?Math.hypot(end[1]-first[1],end[2]-first[2])/(end[0]-first[0]):0,pulled=Math.hypot(s.px-s.gx,s.py-s.gy)
  s.mode=s.decided&&e.type==='pointerup'&&(pulled>Math.min(74,s.d1+34)||speed>.7&&pulled>34)?'finish':'back'
  if(s.mode==='finish'&&calm()){s.mode='back';events.torn(idx)}
  run()
 }
 el.addEventListener('pointerup',up);el.addEventListener('pointercancel',up)
 el.addEventListener('click',e=>{if(press.dragged){press.dragged=false;e.preventDefault();e.stopPropagation()}},true)
 return {el,face,
  html(h){face.innerHTML=h;copied=false},
  role(next){
   role=next;el.dataset.role=next;el.inert=next!=='top'
   if(next==='falling'){if(s.mode!=='fall')events.fallen(idx);return}
   if(s.mode==='fall'){Object.assign(s,{mode:'idle',t:0,th:0,hv:0,hover:0});sheet.style.visibility=sheet.style.clipPath=flap.style.opacity=flap.style.transform='';flapWrap.style.visibility='hidden';stub.style.display='none'}
   if(next==='under'){s.hover=0;if(['drag','nudge'].includes(s.mode))s.mode='back';run()}
  },
  lock(on){locked=on;el.classList.toggle('locked',on);if(on){s.hover=0;if(['drag','nudge'].includes(s.mode))s.mode='back';run()}},
  tear(fast){
   if(role!=='top'||!free())return
   if(calm()||!s.w)return events.torn(idx)
   if(s.t<.01)begin('r')
   s.track=[];s.t0=performance.now()-(fast?0:s.t*560);s.dur=fast?170:560;s.mode='script';run()
  },
  hint(){if(role!=='top'||locked||s.mode!=='idle'||calm()||!s.w)return;begin('r');s.t0=performance.now();s.dur=1150;s.mode='nudge';run()}}
}

/**
 * The pad. `o`: accent, today, picked, extra (html above the panel's button),
 * notes(key) -> [{id,text,color,edit,remove}], cell(key) -> classes, say(key) -> words for that day,
 * panel(month,key) -> {title,rows:[{key,color,text}],empty,count}, pinWords {ghost,button(key,has)}, can(key),
 * save(key,note,old), pin(key) for notes without words of their own, drop(key,note), pick(key), month(prefix).
 */
export function tearOff(host,o){
 const start=new Date(+o.picked.slice(0,4),+o.picked.slice(5,7)-1,1),layers=new Map(),fallers=new Set()
 let index=0,torn=0,picked=o.picked,queue=0,zoom=null,busy=false
 host.className='toc-root';host.style.setProperty('--toc-accent',o.accent)
 host.innerHTML='<aside class="toc-side"></aside><div class="toc-pad"><div class="toc-stack">'+[4,3,2,1].map(i=>'<span class="toc-back" aria-hidden="true" style="transform:translate('+i*1.9+'px,'+i*3+'px) rotate('+(i%2?.22:-.16)+'deg)"></span>').join('')+
  '<div class="toc-stubs" aria-hidden="true"></div><div class="toc-bind"><button type="button" class="toc-strip-btn" data-toc="back" aria-label="Put the last month back">'+icon('back')+'</button><span class="toc-studs" aria-hidden="true"><i></i><i></i></span><button type="button" class="toc-strip-btn" data-toc="tear" aria-label="Tear off this month">'+icon('next')+'</button></div></div></div>'
 const side=$('.toc-side',host),stack=$('.toc-stack',host),stubBox=$('.toc-stubs',host)
 const monthAt=i=>new Date(start.getFullYear(),start.getMonth()+i,1),prefix=(i=index)=>{const d=monthAt(i);return d.getFullYear()+'-'+two(d.getMonth()+1)}
 const selected=()=>picked.startsWith(prefix())?picked:o.today.startsWith(prefix())?o.today:prefix()+'-01'
 const longDay=key=>{const d=new Date(+key.slice(0,4),+key.slice(5,7)-1,dayOf(key));return names.week[d.getDay()]+', '+names.long[d.getMonth()]+' '+d.getDate()}
 const sticky=(n,tilt,count)=>'<div class="toc-slot" style="--r:'+tilt+'deg"><div class="toc-sticky" style="background:'+fill(n.color)+'"><span class="toc-curl"></span><div class="toc-words" style="font-size:'+sizeOf(n.text)+'px">'+esc(n.text)+'</div>'+pinSvg()+'</div>'+(count>1?'<b class="toc-more">+'+(count-1)+'</b>':'')+'</div>'
 function face(i){
  const d=monthAt(i),y=d.getFullYear(),m=d.getMonth(),sel=i===index?selected():''
  return '<div class="toc-layer"><div class="toc-soft toc-title"><h2>'+esc(names.long[m])+' <span>'+y+'</span></h2><small>Sheet '+two(m+1)+'/12</small></div>'+
   '<div class="toc-soft toc-ticks">'+names.short.map((l,k)=>'<button type="button" class="toc-tick" data-toc="jump:'+k+'" aria-label="Go to '+esc(names.long[k])+'"'+(k===m?' aria-current="true"':'')+'><span>'+esc(l)+'</span><span>'+esc(names.narrow[k])+'</span></button>').join('')+'</div>'+
   '<div class="toc-soft toc-week" aria-hidden="true">'+[1,2,3,4,5,6,0].map(k=>'<span>'+esc(names.weekShort[k])+'</span>').join('')+'</div>'+
   '<div class="toc-grid" role="group" aria-label="'+esc(names.long[m])+' '+y+'">'+monthCells(y,m).map(c=>{
    const list=c.inMonth?o.notes(c.key):[],words=c.inMonth?o.say(c.key):''
    return '<div class="toc-cell '+(c.inMonth?o.cell(c.key):'')+'"'+(c.inMonth?' data-cell="'+c.key+'"':' data-out')+(c.weekday%6?'':' data-weekend')+(c.inMonth&&c.key===o.today?' data-today':'')+(c.key===sel&&c.inMonth?' data-selected':'')+(list.length?' data-note':'')+'>'+
     (c.inMonth?'<button type="button" class="toc-hit" data-toc="day" data-toc-day="'+c.key+'" tabindex="'+(c.key===sel?0:-1)+'"'+(c.key===o.today?' aria-current="date"':'')+' aria-label="'+esc(longDay(c.key)+(words?'. '+words:'')+(list.length?'. '+list.map(n=>n.text).join(', '):''))+'"></button>':'')+
     '<span class="toc-num" aria-hidden="true">'+two(c.day)+'</span>'+(list.length?sticky(list[0],c.day*37%9-4,list.length):'')+'</div>'
   }).join('')+'</div><p class="toc-soft toc-pull" aria-hidden="true">'+icon('next')+' Pull to tear off</p><div class="toc-glass" data-toc="done"></div></div><div class="toc-ui"><p class="toc-date"></p><div class="toc-bar"></div></div>'
 }
 const sized=new ResizeObserver(()=>{for(const l of layers.values())fitNotes(l);if(zoom)place()});sized.observe(stack)
 function fitNotes(l){
  const g=$('.toc-grid',l.face),layer=$('.toc-layer',l.face);if(!g?.clientWidth)return
  const w=g.clientWidth/7,h=g.clientHeight/6,open=Math.min(h*.8,w*.62),set=(k,v)=>layer.style.setProperty('--toc-'+k,v)
  set('ns',Math.min(w,h)*.66/160);set('nsa',open/160);set('ax',(w-open)/2-w*.05+'px');set('ay',(h-open)/2-h*.07+'px');set('nx',w*.29+'px');set('ny',h*.27+'px');set('ox',w*.08+'px');set('oy',h*.09+'px')
 }
 function sync(entering){
  for(const i of [index,index+1])if(!layers.has(i)){
   const l=sheetOf(i,{torn:onTorn,fallen:onFallen,stub:()=>stubs[torn%3]});layers.set(i,l);stack.prepend(l.el);l.html(face(i))
   if(i===entering&&!calm())l.el.classList.add('toc-enter')
  }
  for(const [i,l] of layers)if(i!==index&&i!==index+1&&!fallers.has(i)){l.el.remove();layers.delete(i)}
  for(const [i,l] of [...layers])l.role(i===index?'top':i>index?'under':'falling')
  stubBox.innerHTML=stubs.slice(0,Math.min(torn,3)).map((c,i)=>'<span style="clip-path:'+c+';opacity:'+(1-i*.12)+'"></span>').join('')
  for(const l of layers.values())fitNotes(l)
  panel()
 }
 function panel(){
  const d=monthAt(index),key=selected(),p=o.panel(prefix(),key),here=o.today.startsWith(prefix()),weekday=names.week[new Date(d.getFullYear(),d.getMonth(),dayOf(key)).getDay()]
  const words=o.can(key)&&o.pinWords.button(key,o.notes(key))
  side.innerHTML='<div class="toc-when"><span>'+esc(names.short[d.getMonth()])+' '+d.getFullYear()+'</span>'+(here?'':'<button type="button" class="toc-side-btn toc-today" data-toc="today">Today</button>')+'</div>'+
   '<div class="toc-hero"><div class="toc-big">'+dayOf(key)+'</div><div><strong>'+esc(weekday)+'</strong><small>'+esc((key===o.today?'Today':names.long[d.getMonth()])+(p.count?' · '+p.count:''))+'</small></div></div>'+
   '<div class="toc-list"><b>'+esc(p.title)+'</b>'+(p.rows.length?'<ul>'+p.rows.slice(0,3).map(r=>'<li>'+(r.key?'<button type="button" class="toc-side-btn" data-toc="open:'+r.key+'">':'<span class="toc-row">')+'<i style="background:'+(noteColors[r.color]||[0,r.color])[1]+'"></i>'+(r.key?'<b>'+two(dayOf(r.key))+'</b>':'')+'<em>'+esc(r.text)+'</em>'+(r.key?'</button>':'</span>')+'</li>').join('')+(p.rows.length>3?'<li class="toc-rest">+'+(p.rows.length-3)+' more</li>':'')+'</ul>':'<p>'+esc(p.empty)+'</p>')+'</div>'+
   (words?'<button type="button" class="toc-side-btn toc-add" data-toc="add">'+esc(words)+'<span>'+icon('plus')+'</span></button>':'<div class="toc-add none"></div>')
 }
 function onTorn(i){
  if(i!==index)return
  index=i+1;torn++;if(!calm())fallers.add(i)
  sync();o.month?.(prefix());o.pick?.(selected());next()
 }
 function onFallen(i){fallers.delete(i);const l=layers.get(i);if(l&&i!==index&&i!==index+1){l.el.remove();layers.delete(i)}}
 function putBack(){if(zoom)return;index--;torn=Math.max(0,torn-1);fallers.delete(index);sync(index);o.month?.(prefix());o.pick?.(selected());next()}
 const tear=fast=>{if(!zoom)layers.get(index)?.tear(fast)}
 // Several months in a row, one after the other.
 function next(){if(queue)setTimeout(()=>{if(!host.isConnected)return;if(queue>0){queue--;tear(true)}else if(queue<0){queue++;putBack()}},95)}
 function travel(by){
  if(!by||zoom||queue)return
  if(Math.abs(by)>14){index+=by;torn=Math.max(0,torn+by);sync();o.month?.(prefix());o.pick?.(selected());return}
  if(by>0){queue=by-1;tear(by>1)}else{queue=by+1;putBack()}
 }
 const top=()=>layers.get(index).face,cellOf=key=>$('[data-cell="'+key+'"]',top())

 // One day, up close.
 function place(){
  const v=top(),l=$('.toc-layer',v),cell=cellOf(zoom.key)
  let x=0,y=0,n=cell;while(n&&n!==l){x+=n.offsetLeft;y+=n.offsetTop;n=n.offsetParent}
  const head=TEAR+46,room=v.clientHeight-head-76,all=Math.min(v.clientWidth*.82/cell.offsetWidth,room/cell.offsetHeight),near=Math.min(1.8,all)
  // The sheet comes a little closer; the day itself grows the rest of the way, above the frosted sheet.
  l.style.transform='translate('+(v.clientWidth/2-near*(x+cell.offsetWidth/2))+'px,'+(head+room/2-near*(y+cell.offsetHeight/2))+'px) scale('+near+')'
  l.style.setProperty('--toc-k',all/near);l.style.setProperty('--toc-gb',7/near+'px')
 }
 const old=()=>zoom.list[zoom.n]
 function show(fresh){
  const cell=cellOf(zoom.key),n=zoom.draft,edit=!!n?.edit
  $('.toc-slot',cell)?.remove();cell.toggleAttribute('data-note',!!n)
  if(n){
   cell.insertAdjacentHTML('beforeend',sticky(n,-1.5,1))
   $('.toc-sticky',cell).classList.toggle('toc-fresh',!!fresh)
   if(edit){
    const t=document.createElement('textarea');Object.assign(t,{value:n.text,maxLength:NOTE_MAX,placeholder:'Write a note…',spellcheck:false});t.setAttribute('aria-label','Note');t.style.fontSize=sizeOf(n.text)+'px'
    t.oninput=()=>{n.text=t.value;t.style.fontSize=sizeOf(t.value)+'px'}
    t.onkeydown=e=>{if(e.key==='Enter'){e.preventDefault();guard(done)}}
    $('.toc-words',cell).replaceWith(t)
   }
  }else if(o.can(zoom.key))cell.insertAdjacentHTML('beforeend','<div class="toc-slot"><button type="button" class="toc-ghost" data-toc="pin">'+icon('pin')+esc(o.pinWords.ghost)+'</button></div>')
  const tool=(a,label,words='',cls='')=>'<button type="button" class="toc-tool '+cls+'" data-toc="'+a+'"'+(words?'':' aria-label="'+label+'" title="'+label+'"')+'>'+(words?label+words:'')+'</button>',pic=(a,label,i)=>'<button type="button" class="toc-tool" data-toc="'+a+'" aria-label="'+label+'" title="'+label+'">'+icon(i)+'</button>'
  const more=zoom.list.length>1&&n&&!n.isNew?tool('turn',zoom.n+1+' of ',zoom.list.length+' ›','toc-wide'):''
  $('.toc-date',top()).textContent=longDay(zoom.key)+(o.say(zoom.key)?' · '+o.say(zoom.key):'')
  $('.toc-bar',top()).innerHTML=edit?'<div class="toc-colors" role="group" aria-label="Note color">'+Object.keys(noteColors).map(c=>'<button type="button" class="toc-swatch" data-toc="color:'+c+'" aria-label="'+c+'" aria-pressed="'+(c===(n.color||'yellow'))+'" style="background:'+fill(c)+'"></button>').join('')+'</div><i class="toc-rule"></i>'+more+(n.isNew?'':pic('drop','Remove note','trash'))+pic('close','Cancel','close')+tool('save',icon('check'),' Save','toc-primary'):
   tool('close','Close',' ','toc-wide')+more+(n?.remove?tool('drop',icon('trash'),' Remove','toc-wide'):'')+(o.can(zoom.key)&&(!n||o.save)?tool('pin',icon('pin'),' '+esc(o.pinWords.ghost),'toc-primary'):'')
 }
 function open(key,pin){
  if(zoom||queue)return
  picked=key;const list=o.notes(key);zoom={key,list,n:0,draft:list[0]?{...list[0]}:null}
  if(pin&&o.save&&!list.some(n=>n.edit))zoom.draft={text:'',color:'yellow',edit:true,isNew:true}
  else if(pin&&o.save){zoom.n=list.findIndex(n=>n.edit);zoom.draft={...old()}}
  document.addEventListener('keydown',escape)
  o.pick?.(key);panel();const l=layers.get(index);l.lock(true)
  for(const c of $$('.toc-cell',top()))c.toggleAttribute('data-selected',c.dataset.cell===key)
  cellOf(key).setAttribute('data-active','');$('.toc-layer',top()).dataset.zoom='true';$('.toc-ui',top()).dataset.on='true';$('.toc-ui',top()).setAttribute('role','dialog');$('.toc-ui',top()).setAttribute('aria-label','Notes for this day')
  for(const b of $$('.toc-hit,.toc-tick',top()))b.disabled=true
  show(zoom.draft?.isNew);place();focus(zoom.draft?.isNew?560:640)
  if(pin&&!o.save&&!list.length)guard(pinNow)
 }
 function focus(ms){const z=zoom;setTimeout(()=>{if(zoom===z&&z)($('textarea',top())||$('.toc-primary',top())||$('.toc-tool',top()))?.focus({preventScroll:true})},calm()?0:ms)}
 function close(){
  if(!zoom)return
  const {key}=zoom,l=layers.get(index),layer=$('.toc-layer',l.face);zoom=null
  layer.style.transform='';layer.style.setProperty('--toc-k',1);delete layer.dataset.zoom;delete $('.toc-ui',l.face).dataset.on
  setTimeout(()=>{if(zoom||!host.isConnected)return;l.lock(false);refresh();if(host.contains(document.activeElement)||document.activeElement===document.body)$('[data-toc-day="'+key+'"]',l.face)?.focus({preventScroll:true})},calm()?0:740)
 }
 /** Only one thing is being saved at a time, and the day stays open until it is. */
 async function work(f){if(busy)return;busy=true;host.classList.add('toc-busy');try{return await f()}finally{busy=false;host.classList.remove('toc-busy')}}
 const reread=(id,fresh)=>{if(!zoom)return;zoom.list=o.notes(zoom.key);zoom.n=Math.max(0,zoom.list.findIndex(n=>n.id===id));zoom.draft=old()?{...old()}:null;show(fresh)}
 const pinNow=()=>work(async()=>{await o.pin(zoom.key);reread(null,true);focus(0)})
 async function done(){
  if(!zoom)return
  const n=zoom.draft,was=n?.isNew?null:old(),text=n?.text.trim()
  if(n?.edit&&text&&(!was||text!==was.text||n.color!==was.color)){const key=zoom.key;if(await work(async()=>{await o.save(key,{...n,text},was);return true})!==true)return}
  close()
 }
 async function drop(){
  const n=old(),key=zoom.key
  if(await work(async()=>{await o.drop(key,n);$('.toc-sticky',cellOf(key))?.classList.add('toc-leaving');await new Promise(ok=>setTimeout(ok,calm()?0:300));return true})){reread();focus(0)}
 }
 host.addEventListener('click',e=>{
  const b=e.target.closest('[data-toc]');if(!b||b.disabled)return
  const [a,arg]=b.dataset.toc.split(':')
  if(busy)return
  if(a==='back')return putBack()
  if(a==='tear')return tear()
  if(a==='jump')return travel(+arg-monthAt(index).getMonth())
  if(a==='today'){picked=o.today;return travel((+o.today.slice(0,4)-monthAt(index).getFullYear())*12+ +o.today.slice(5,7)-1-monthAt(index).getMonth())}
  if(a==='day')return open(b.dataset.tocDay)
  if(a==='open')return open(arg)
  if(a==='add'){if(zoom)return;return open(selected(),true)}
  if(!zoom)return
  if(a==='close')return close()
  if(a==='pin'){if(!o.save)return guard(pinNow);zoom.draft={text:'',color:'yellow',edit:true,isNew:true};show(true);return focus(460)}
  if(a==='color'){zoom.draft.color=arg;$('.toc-sticky',cellOf(zoom.key)).style.background=fill(arg);for(const x of $$('.toc-swatch',top()))x.setAttribute('aria-pressed',x===b);return}
  if(a==='turn'){zoom.n=(zoom.n+1)%zoom.list.length;zoom.draft={...old()};show(true);return $('[data-toc=turn]',top())?.focus({preventScroll:true})}
  if(a==='drop')return guard(drop)
  if(a==='save'||a==='done')return guard(done)
 })
 host.addEventListener('keydown',e=>{
  const step={ArrowRight:1,ArrowLeft:-1,ArrowDown:7,ArrowUp:-7}[e.key]
  if(!step||!e.target.dataset?.tocDay)return
  const all=$$('.toc-hit',top()),to=all[[...all].indexOf(e.target)+step];if(to){e.preventDefault();to.focus()}
 })
 // Wherever the focus went. A dialog on top handles its own.
 function escape(e){
  if(!host.isConnected||!zoom)return document.removeEventListener('keydown',escape)
  if(e.key==='Escape'&&!document.querySelector('dialog[open]')){e.preventDefault();if(!busy)close()}
 }
 /** Draws the months again after something changed. An open day is left alone. */
 function refresh(){panel();if(zoom)return;for(const [i,l] of layers)if(!fallers.has(i)){l.html(face(i));fitNotes(l)}}
 sync();setTimeout(()=>{if(host.isConnected)layers.get(0)?.hint()},1100)
 return {refresh,open,get zoomed(){return !!zoom}}
}
