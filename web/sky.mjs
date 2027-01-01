// The app's Living Sky, ported from core/designsystem theme/Sky.kt and component/LivingSky.kt.
// A small sky behind every screen follows the clock: sun by day, the real moon by night.
import {createScene} from './garden.mjs'
export const phases=['dawn','day','gold','dusk','night']
export const phaseNames={dawn:'Dawn',day:'Day',gold:'Golden hour',dusk:'Dusk',night:'Night'}
const middle={dawn:375,day:735,gold:1035,dusk:1150,night:1320}
// Raw colours as in SkyPalette. scripts/test_web.mjs compares them with the app's.
export const palettes={
 dawn:{top:'#b9c8f2',middle:'#f7c3d2',bottom:'#ffe0bf',onSky:'#3a2a32',soft:'#5a4650',link:'#7e1f45',card:'#fffbf8',cardEdge:'#efd3ce',ink:'#3a2a32',edge:'#9a8590',line:'#f3e1da',accent:'#c93d66',accentDeep:'#8f2346',onAccent:'#ffffff',shadow:'#8c465a42',sunX:6,cloud:'#ffffff',cloudBelly:'#ffe3de',heart:'#f28ba8',field:'#ffffff'},
 day:{top:'#8fcbfa',middle:'#c6e6ff',bottom:'#eaf6ff',onSky:'#2b2530',soft:'#4a4458',link:'#7a1e44',card:'#ffffff',cardEdge:'#cfdff2',ink:'#3a2a32',edge:'#9a8590',line:'#e8eef6',accent:'#c7386b',accentDeep:'#962350',onAccent:'#ffffff',shadow:'#325a963d',sunX:0,cloud:'#ffffff',cloudBelly:'#e3f1ff',heart:'#f7a1bb',field:'#ffffff'},
 gold:{top:'#8fb4ee',middle:'#ffcfa6',bottom:'#ffb58c',onSky:'#2b2530',soft:'#45394a',link:'#7a2219',card:'#fffaf2',cardEdge:'#efd5b6',ink:'#3a2a32',edge:'#9a8590',line:'#f3e4d2',accent:'#c2463c',accentDeep:'#8e2a22',onAccent:'#ffffff',shadow:'#96501e47',sunX:-6,cloud:'#fff6ea',cloudBelly:'#ffd9bc',heart:'#f08a8a',field:'#ffffff'},
 dusk:{top:'#4a3f96',middle:'#7353ae',bottom:'#8e4884',onSky:'#ffffff',soft:'#eee6ff',link:'#ffe3f6',card:'#fbf6ff',cardEdge:'#d5c4ec',ink:'#33263a',edge:'#93849f',line:'#ece2f7',accent:'#9a45b8',accentDeep:'#6c2a86',onAccent:'#ffffff',shadow:'#28145a5c',sunX:-3,cloud:'#5e4c9e',cloudBelly:'#4c3d8a',heart:'#ffb3c9',field:'#ffffff',cardSoft:'#66557a',cardLink:'#6c2a86'},
 night:{top:'#14103a',middle:'#2a2063',bottom:'#4b2f78',onSky:'#fff3ec',soft:'#d5c8d6',link:'#ff8fb1',card:'#2b2547',cardEdge:'#1a1533',ink:'#fff3ec',edge:'#9c90b4',line:'#3b3356',accent:'#ff8fb1',accentDeep:'#b85a7c',onAccent:'#3a2a32',shadow:'#00000080',sunX:0,cloud:'#3b3468',cloudBelly:'#2b2550',heart:'#ff8fb1',field:'#1f1a38'}
}
export const phaseAt=m=>m<300?'night':m<480?'dawn':m<960?'day':m<1110?'gold':m<1200?'dusk':'night'
const ramp=(m,a,b)=>Math.min(1,Math.max(0,(m-a)/(b-a)))
/** How far the night has gone: black from ten until the first light. */
export const deepAt=m=>m>=1200?ramp(m,1200,1320):m<300?1-ramp(m,250,300):0
/** A night without a moon, about three a month: only black and the stars, so the screen's pixels are off. */
export const goneAt=(lit,deep)=>deep*(1-ramp(lit,.015,.045))
/** How strongly each phase's sky shows, painted in order over the night. */
export const layers=m=>[ramp(m,270,330)*(1-ramp(m,640,641)),ramp(m,435,525)*(1-ramp(m,1100,1101)),ramp(m,915,1005)*(1-ramp(m,1215,1216)),ramp(m,1080,1140)*(1-ramp(m,1330,1331)),ramp(m,1170,1230)]
function arc(p){
 const q=Math.min(1.06,Math.max(-.06,p))
 return {x:(-20+q*430)/390,y:(240-Math.sin(Math.PI*q)*206)/390,alpha:Math.min(1,Math.max(0,Math.min((p+.03)/.05,(1.03-p)/.05)))}
}
export const sun=m=>arc((m-360)/750)
export function moon(m){const p=(m>=1125?m-1125:m+315)/690,o=arc(p>1.55?-.06:p);return {x:o.x,y:o.y,alpha:arc(p).alpha}}
/** The moon's real shape for a date: its angle from the sun, with the orbit's main wobbles (Meeus, ch. 48). */
export function moonAt(ms){
 const t=(ms-946728000000)/864e5/36525,rad=Math.PI/180,sin=d=>Math.sin(d*rad)
 const D=297.8501921+445267.1114034*t,S=357.5291092+35999.0502909*t,M=134.9633964+477198.8675055*t
 const angle=D+6.289*sin(M)-2.1*sin(S)+1.274*sin(2*D-M)+.658*sin(2*D)+.214*sin(2*M)+.11*sin(D),turn=((angle%360)+360)%360
 return {age:turn/360*29.530588853,lit:(1-Math.cos(turn*rad))/2,waxing:turn<180}
}
const read=k=>{try{return localStorage.getItem(k)}catch{return null}}
const write=(k,v)=>{try{localStorage.setItem(k,v)}catch{}}
/** 'auto' follows the clock; a phase holds that sky all day. Kept in this browser only. */
export const sky=()=>phases.includes(read('mw-sky'))?read('mw-sky'):'auto'
export function minute(){
 if(sky()!=='auto')return middle[sky()]
 const d=new Date();return d.getHours()*60+d.getMinutes()+d.getSeconds()/60
}
const root=globalThis.document?.documentElement
/** Full: clouds drift and hearts float. Calm: the scenery holds still. Off: nothing moves. */
export const motions=[['full','Full'],['calm','Calm'],['off','Off']]
export const motion=()=>['calm','off'].includes(read('mw-motion'))?read('mw-motion'):'full'
export function setMotion(v){write('mw-motion',v);if(root)root.dataset.motion=motion();restart()}
export function setSky(v){write('mw-sky',v);paint()}
let shown
function paint(){
 if(!root)return
 const phase=phaseAt(minute())
 if(phase!==shown){
  shown=phase;root.dataset.sky=phase
  const c=palettes[phase]
  const names={top:'top',middle:'middle',bottom:'bottom',onSky:'on-sky',soft:'sky-soft',link:'sky-link',card:'card',cardEdge:'card-edge',ink:'ink',edge:'edge',line:'line',accent:'accent',accentDeep:'accent-deep',onAccent:'on-accent',shadow:'shade',cloud:'cloud',cloudBelly:'cloud-belly',heart:'heart',field:'field'}
  for(const [k,name] of Object.entries(names))root.style.setProperty('--'+name,c[k])
  root.style.setProperty('--card-soft',c.cardSoft||c.soft);root.style.setProperty('--card-link',c.cardLink||c.link);root.style.setProperty('--sunx',c.sunX+'px')
  document.querySelector('meta[name=theme-color]')?.setAttribute('content',c.top)
 }
 const deep=deepAt(minute());root.style.setProperty('--deep',deep.toFixed(3));root.classList.toggle('deep',deep>.01);root.style.setProperty('--shine',(1-.7*goneAt(moonAt(Date.now()).lit,deep)).toFixed(2));if(phase==='night')document.querySelector('meta[name=theme-color]')?.setAttribute('content',deep>.5?'#000000':palettes.night.top)
 restart()
}
const wave=(ms,period,offset=0)=>(1-Math.cos(2*Math.PI*((ms+offset)%period)/period))/2
const faces={dawn:['#ffe9b8','#ffdcaa8c'],day:['#fff3b0','#fff6beb3'],gold:['#ffd27a','#ffbe6e99'],dusk:['#ffb48a','#ff968280'],night:['#fff0c9','#fff0c933']}
// Left edge, top and width on a 390-wide phone, drift period, direction, strength. Wide windows get two more.
const clouds=[[-34,122,150,24000,0,1],[304,70,108,32000,1,.92],[280,300,190,40000,0,.7]],wider=[[150,56,120,36000,0,.8],[96,430,170,44000,1,.6]]
const rising=[[.1,0,1],[.36,3200,.7],[.64,6100,.85],[.88,8000,.6]]
function heart(size){
 const s=size/2,p=new Path2D()
 p.moveTo(0,s*.95);p.bezierCurveTo(-s*1.25,s*.05,-s*.85,-s*1.05,0,-s*.45);p.bezierCurveTo(s*.85,-s*1.05,s*1.25,s*.05,0,s*.95);p.closePath()
 return p
}
function cloud(w,h){
 const p=new Path2D(),oval=(x,y,a,b)=>{p.moveTo(x+a,y+b/2);p.ellipse(x+a/2,y+b/2,a/2,b/2,0,0,7)}
 p.roundRect(0,0,w,h,h/2);oval(w*.14,-h*.86,w*.46,h*1.6);oval(w*.51,-h*.52,w*.34,h*1.16)
 return p
}
function lit(r,m){
 const p=new Path2D(),rx=r*Math.abs(1-2*m.lit),left=(m.lit<.5)!==m.waxing
 p.arc(0,0,r,-Math.PI/2,Math.PI/2,!m.waxing)
 p.ellipse(0,0,Math.max(.01,rx),r,0,Math.PI/2,-Math.PI/2,!left);p.closePath()
 return p
}
/** A flat garden for browsers without WebGL. */
function flatGarden(w,h,u,ms,dark){
 for(const [lift,colour,k] of [[74,dark?'#2a3468':'#a5d6a0',.9],[48,dark?'#1b2656':'#7fc489',1.7]]){
  g.fillStyle=colour;g.beginPath();g.moveTo(0,h)
  for(let x=0;x<=w+20;x+=20)g.lineTo(x,h-(lift+Math.sin(x/140*k+lift)*14)*Math.min(1.2,u))
  g.lineTo(w,h);g.fill()
 }
 g.strokeStyle=dark?'#41598f':'#5fae6d';g.lineWidth=2;g.beginPath()
 for(let x=4;x<w;x+=9){const top=16+(x*37%17),y=h-(48+Math.sin(x/140*1.7+48)*14)*Math.min(1.2,u)+6,lean=Math.sin(ms/900+x/60)*4;g.moveTo(x,y+4);g.quadraticCurveTo(x,y-top*.5,x+lean,y-top)}
 g.stroke()
}
let scene,ground,canvas,g,frame=0,timer=0,last=0,slow=0,drawn=0
function draw(ms){
 if(scene)try{drawScene(ms)}catch{flat()}
 paintAir(ms)
}
// What the light can't pass: the page's own boxes, stickers and drawings, at a quarter of the size.
const boxes='.strung .avatar,.dock,.bubble:not(:has(> .sticker)),.contact,.thread header,.composer,.pin-strip,.day-label span,#rail,#page:not(.chats) section,.tile,.drawpad,.say,.level,.coins .is-online .avatar,.primary,.pill,.heading .icon,.room-search,.filters,.entry,.top button,dialog[open]'
const cutouts='.pet .react,.bubble > .sticker,#pet img',corners=new WeakMap()
let shade,ink,stale=true,seen=0
function shadows(w,h){
 const now=performance.now()
 // Follow scrolling at once; otherwise a look three times a second is enough.
 if(!stale&&now-seen<330)return
 stale=false;seen=now
 if(!shade){shade=document.createElement('canvas');ink=shade.getContext('2d')}
 const W=Math.max(2,w>>2),H=Math.max(2,h>>2)
 if(shade.width!==W||shade.height!==H){shade.width=W;shade.height=H}
 ink.setTransform(W/w,0,0,H/h,0,0);ink.clearRect(0,0,w,h);ink.fillStyle='#000'
 const shown=el=>{const r=el.getBoundingClientRect();return r.width>2&&r.bottom>0&&r.top<h&&r.right>0&&r.left<w?r:null}
 // Rows scrolled out of their list are hidden behind its edge.
 const inside=el=>{const frame=el.closest('.timeline,.roomlist');if(!frame)return null;const f=frame.getBoundingClientRect();return [f.left,f.top,f.width,f.height]}
 const paintIn=(el,fn)=>{const f=inside(el);if(!f)return fn();ink.save();ink.beginPath();ink.rect(...f);ink.clip();fn();ink.restore()}
 for(const el of document.querySelectorAll(boxes)){
  const r=shown(el);if(!r)continue
  if(!corners.has(el))corners.set(el,parseFloat(getComputedStyle(el).borderTopLeftRadius)||0)
  paintIn(el,()=>{ink.beginPath();ink.roundRect(r.left,r.top,r.width,r.height,Math.min(corners.get(el),r.height/2,r.width/2));ink.fill()})
 }
 for(const el of document.querySelectorAll(cutouts)){const r=shown(el);if(r&&el.complete&&el.naturalWidth){const k=Math.min(r.width/el.naturalWidth,r.height/el.naturalHeight),a=el.naturalWidth*k,b=el.naturalHeight*k;paintIn(el,()=>ink.drawImage(el,r.left+(r.width-a)/2,r.top+(r.height-b)/2,a,b))}}
 for(const el of document.querySelectorAll('canvas.ink')){const r=shown(el);if(r&&el.width)ink.drawImage(el,r.left,r.top,r.width,r.height)}
 scene.occluders(shade)
}
const scale=w=>Math.min(1.7,Math.max(.8,w/390))
/** With a chat open, the sun and moon stand in its open part, so the light falls past the messages. */
function beside(at){
 const box=document.querySelector('.chats .thread .timeline')?.getBoundingClientRect(),w=innerWidth,tall=390*scale(w)
 // On the list of chats it stands beside the title, never behind it.
 if(w<=800&&document.querySelector('#page.chats:not(.opened)'))return {...at,x:.585,y:Math.max(.17,Math.min(.2,at.y))}
 if(!box?.width)return at
 return {...at,x:(box.left+box.width*(.1+.8*at.x))/w,y:Math.max(at.y*tall,box.top+46*scale(w))/tall}
}
function drawScene(ms){
 const w=innerWidth,m=minute(),now=Date.now()
 if(scene.level)shadows(w,innerHeight)
 scene.draw({w,h:innerHeight,dpr:Math.min(devicePixelRatio||1,w<700?2:1.5),ms,on:layers(m),phases,colours:palettes,phase:phaseAt(m),faces,sun:beside(sun(m)),moon:beside(moon(m)),shape:moonAt(now),unit:scale(w),day:now/864e5,deep:deepAt(m),gone:goneAt(moonAt(now).lit,deepAt(m))})
 light(w,m)
}
/** The page is lit from where the moon stands: each thing gets the way the light comes to it. */
let litAt=0
function light(w,m){
 if(!deepAt(m)||performance.now()-litAt<400)return
 litAt=performance.now()
 const o=beside(moon(m)),x=o.x*w,y=o.y*390*scale(w),shines=1-goneAt(moonAt(Date.now()).lit,deepAt(m))
 for(const el of document.querySelectorAll('.bubble,.contact,.composer,.day-label span,.thread header,#page section,.morning h1,.morning em,.coins .avatar,#rail,.heading h1')){
  const b=el.getBoundingClientRect();if(!b.width||b.bottom<0||b.top>innerHeight)continue
  const dx=b.left+b.width/2-x,dy=b.top+b.height/2-y,l=Math.hypot(dx,dy)||1,near=shines*Math.exp(-l/(innerHeight*.55))
  el.style.setProperty('--dx',(dx/l).toFixed(2));el.style.setProperty('--dy',(dy/l).toFixed(2));el.style.setProperty('--near',near.toFixed(2))
 }
}
function flat(){scene=null;ground?.remove();ground=null}
function paintAir(ms){
 const w=innerWidth,h=innerHeight,dpr=Math.min(devicePixelRatio||1,1.5)
 if(canvas.width!==Math.round(w*dpr)||canvas.height!==Math.round(h*dpr)){canvas.width=Math.round(w*dpr);canvas.height=Math.round(h*dpr)}
 // One design unit: a phone's width, growing a little on big screens.
 const u=Math.min(1.7,Math.max(.8,w/390)),m=minute(),phase=phaseAt(m),c=palettes[phase]
 g.setTransform(dpr,0,0,dpr,0,0);g.globalAlpha=1;g.clearRect(0,0,w,h)
 if(!scene){
 const wash=p=>{const s=g.createLinearGradient(0,0,0,h);s.addColorStop(0,p.top);s.addColorStop(.5,p.middle);s.addColorStop(1,p.bottom);g.fillStyle=s;g.fillRect(0,0,w,h)}
 wash(palettes.night)
 const on=layers(m)
 phases.forEach((p,i)=>{if(on[i]>.003){g.globalAlpha=on[i];wash(palettes[p])}})
 const deep=deepAt(m);if(deep>.01){g.globalAlpha=deep;g.fillStyle='#000';g.fillRect(0,0,w,h)}
 const daylight=Math.max(on[0],on[1],on[2]),nightish=on[0]+on[1]+on[2]+on[3]===0?1:on[4],starry=(1-daylight)*(.3+.45*nightish)
 if(starry>.02)for(let i=0,n=Math.round((34+90*deep)*Math.min(2.6,Math.max(1,w/390)));i<n;i++){
  g.globalAlpha=Math.min(1,starry*(.55+.45*wave(ms,2800+i%5*400,i*377)));g.fillStyle=i%4===1?'#ffe3a3':'#fff'
  g.beginPath();g.arc((i*.618034+.11)%1*w,(i*.381966+.05*(i%4))%.55*h,(i%5?1.1:1.9)*(i<34?1:.55),0,7);g.fill()
 }
 const orb=(o,r,glow,reach)=>{
  const x=o.x*w,y=o.y*390*u,s=g.createRadialGradient(x,y,0,x,y,reach);s.addColorStop(0,glow);s.addColorStop(1,glow.slice(0,7)+'00')
  g.globalAlpha=o.alpha;g.fillStyle=s;g.beginPath();g.arc(x,y,reach,0,7);g.fill();return [x,y]
 }
 const day=beside(sun(m))
 if(day.alpha>.01){
  const [x,y]=orb(day,36*u,faces[phase][1],100*u)
  g.fillStyle='#ffffff24';g.beginPath();g.arc(x,y,50*u,0,7);g.fill();g.fillStyle=faces[phase][0];g.beginPath();g.arc(x,y,36*u,0,7);g.fill()
 }
 const gone=goneAt(moonAt(Date.now()).lit,deep),night=beside(moon(m));night.alpha*=1-gone
 if(night.alpha>.01){
  const r=26*u,[x,y]=orb(night,r,'#fff0c94d',r*2.2)
  g.fillStyle='#ffffff1a';g.strokeStyle='#fff0c959';g.lineWidth=1.5*u;g.beginPath();g.arc(x,y,r,0,7);g.fill();g.stroke()
  g.save();g.translate(x,y);g.fillStyle='#fff0c9';g.fill(lit(r,moonAt(Date.now())));g.restore()
 }
 flatGarden(w,h,u,ms,daylight<.5)
 if(deep>.01){g.globalAlpha=.62*deep+.38*gone;g.fillStyle='#000';g.fillRect(0,h-110*u,w,110*u)}
 }
 for(const [left,top,width,period,back,strength] of w>900?[...clouds,...wider]:clouds){
  if(top*u>h*.62)continue
  const swing=wave(ms,period*2),shape=cloud(width*u,34*u),fill=g.createLinearGradient(0,-17*u,0,34*u)
  fill.addColorStop(0,c.cloud);fill.addColorStop(1,c.cloudBelly)
  const thin=(1-.82*deepAt(m))*(1-goneAt(moonAt(Date.now()).lit,deepAt(m)))
  g.save();g.translate(left/390*w+(-26+56*(back?1-swing:swing))*u,top*u)
  g.save();g.translate(c.sunX*u*2,12*u);g.globalAlpha=.35*strength;g.fillStyle=c.shadow;g.fill(shape);g.restore()
  g.globalAlpha=strength*thin;g.fillStyle=fill;g.fill(shape);g.restore()
 }
 if(ms>0){
  const shape=heart(18*u);g.fillStyle=c.heart
  for(const [x,delay,size] of rising){
   const p=(ms+delay)%10000/10000,k=size*(.6+.4*p)
   g.save();g.globalAlpha=p<.14?p/.14*.8:.8*(1-(p-.14)/.86)
   g.translate(x*w+22*u*p,h-90*u-Math.min(h*.7,520*u)*p);g.scale(k,k);g.fill(shape);g.restore()
  }
 }
 g.globalAlpha=1
}
// Nobody watching for two minutes: hold the scene still and let the battery rest.
let touched=0
const idle=()=>performance.now()-touched>120000
// A picture over the whole screen hides it: a video call.
const covered=()=>root.classList.contains('covered')
const moving=()=>motion()==='full'&&!document.hidden&&!covered()&&!idle()&&!matchMedia('(prefers-reduced-motion:reduce)').matches
function loop(t){
 frame=requestAnimationFrame(loop)
 // 24 frames a second is plenty for drifting clouds, and easy on a laptop. The flat version runs at 12.
 if(t-last<(scene?41:83))return
 if(idle()||covered())return restart()
 if(scene&&last&&drawn++<400){
  // A machine that can't keep up gets a thinner field, then the flat one.
  slow+=t-last>75?1:-.5;slow=Math.max(0,slow)
  if(slow>14){slow=0;if(!scene.lighter())flat()}
 }
 last=t;draw(t+1)
}
/** It snows over every page all winter, December to February, as in the app (Kusurimas.kt). */
export const snowSeason=d=>[11,0,1].includes(d.getMonth())
let snow
/** Every flake is a small layer of its own, moved by the screen itself. sky.css hides them unless motion is Full. */
function snowfall(){
 if(!snowSeason(new Date())){if(snow)import('./snow.mjs').then(m=>m.piles(false)).catch(()=>{});snow?.remove();snow=null;return}
 if(snow)return
 snow=document.createElement('div');snow.id='snow';snow.setAttribute('aria-hidden','true')
 snow.innerHTML=Array.from({length:42},(_,i)=>{const near=i%3,time=(1/((.07+near*.045)*.62)).toFixed(1);return '<i style="left:'+(i*75.48777%100).toFixed(1)+'%;--r:'+((1.6+near*1.15+i%4*.3)*2).toFixed(1)+'px;--o:'+(.72+near*.12).toFixed(2)+';--t:'+time+'s;--d:-'+(i*.618034%1*time).toFixed(1)+'s;--w:'+(5+i%5*.9).toFixed(1)+'s;--s:'+(5+near*4)+'px"><b></b></i>'}).join('')
 document.body.append(snow)
 // What lies on the cards comes after everything that matters.
 const lay=()=>import('./snow.mjs').then(m=>m.piles(true)).catch(()=>{})
 document.readyState==='complete'?lay():addEventListener('load',lay)
}
function restart(){
 if(!canvas)return
 cancelAnimationFrame(frame);frame=0;last=0
 if(moving())frame=requestAnimationFrame(loop);else if(!document.hidden)draw(0)
}
export function startSky(){
 if(canvas||!root)return
 canvas=document.createElement('canvas');canvas.id='sky';canvas.setAttribute('aria-hidden','true')
 document.body.prepend(canvas);g=canvas.getContext('2d')
 ground=document.createElement('canvas');ground.id='garden';ground.setAttribute('aria-hidden','true');document.body.prepend(ground)
 try{scene=createScene(ground,read('mw-scene')==='force')}catch{scene=null}
 if(!scene)flat()
 else ground.addEventListener('webglcontextlost',()=>{flat();restart()})
 root.dataset.motion=motion();paint();snowfall()
 clearInterval(timer);timer=setInterval(()=>{paint();snowfall()},20000)
 addEventListener('mw-covered',restart)
 addEventListener('resize',()=>{stale=true;if(!frame)draw(0)})
 addEventListener('scroll',()=>{stale=true;if(!frame&&scene)requestAnimationFrame(()=>draw(0))},{capture:true,passive:true})
 document.addEventListener('visibilitychange',paint)
 for(const e of ['pointermove','pointerdown','keydown','wheel','touchstart'])addEventListener(e,()=>{const slept=idle();touched=performance.now();if(slept)restart()},{passive:true,capture:true})
 matchMedia('(prefers-reduced-motion:reduce)').addEventListener('change',restart)
 addEventListener('storage',e=>{if(['mw-sky','mw-motion'].includes(e.key)){root.dataset.motion=motion();paint()}})
}
