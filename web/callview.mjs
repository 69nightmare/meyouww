// What a call looks like: two faces on one string, or the picture over the whole screen. The Android app draws the
// same scene (core/calls CallString.kt). calls.mjs runs the call itself.
import {$,avatar,face,calm,whity} from './ui.mjs'
import {whityPet} from './pet.mjs'
import {string,towards} from './callstring.mjs'
const root=document.documentElement
export const scene=(who,me)=>'<div class="strung"><div class="side them">'+face(who)+'</div><div class="side you">'+avatar(me)+'</div>'+
 '<svg class="cord" aria-hidden="true"><path class="under"/><path class="thread"/>'+['them','you'].map(k=>'<g class="cup '+k+'"><path class="rim" d="M-15-1Q0-6 15-1L11 27Q0 32-11 27Z"/><path class="band" d="M-13.5 9Q0 5 13.5 9L12.3 17Q0 13-12.3 17Z"/><circle cy="29" r="2.6"/></g>').join('')+'</svg></div>'
/**
 * Moves the string. `now()` tells the phase and how loud each side is.
 * What it shows: swinging while it rings, tugged while connecting, tight once connected, sagging when the signal is weak.
 */
export function strung(stage,now){
 const box=$('.strung',stage),svg=$('.cord',box),cups=[...svg.querySelectorAll('.cup')],lines=[...svg.querySelectorAll('.under,.thread')]
 let places,frame=0,over=false,sag=null,loud=[0,0]
 const measure=()=>{
  const b=box.getBoundingClientRect();if(!b.width)return places=null
  places=['.them','.you'].map(q=>{const r=$(q+' .avatar',box).getBoundingClientRect();return {x:r.left+r.width/2-b.left,y:r.top+r.height/2-b.top,r:r.width/2}})
  svg.setAttribute('viewBox','0 0 '+b.width+' '+b.height)
 }
 function draw(t){
  if(!places)return
  const {phase,them,you}=now(),[a,b]=places
  loud=[them,you].map((v,i)=>loud[i]+(v-loud[i])*.35)
  const goal=towards(phase,t);sag=sag==null||calm()?goal:sag+(goal-sag)*.09
  const ends=[[a,b],[b,a]].map(([p,q],i)=>{
   // Each cup is held to its face and points at the other one, a little downwards.
   const dx=q.x-p.x,dy=q.y-p.y+Math.hypot(q.x-p.x,q.y-p.y)*(.12+sag*.9),l=Math.hypot(dx,dy)||1,k=Math.max(.8,Math.min(1.9,p.r/46)),at=p.r*.93
   cups[i].setAttribute('transform','translate('+(p.x+dx/l*at)+' '+(p.y+dy/l*at)+') rotate('+(Math.atan2(dy,dx)*180/Math.PI-90)+') scale('+k+')')
   return {x:p.x+dx/l*(at+29*k),y:p.y+dy/l*(at+29*k)}
  })
  const d=string(ends[0],ends[1],{t,phase,sag,them:loud[0],you:loud[1],still:calm()})
  for(const l of lines)l.setAttribute('d',d)
 }
 const step=ms=>{if(over)return;frame=0;if(!document.hidden&&box.offsetParent)draw(ms/1000);if(!calm()&&box.offsetParent)frame=requestAnimationFrame(step)}
 const again=()=>{measure();if(!frame&&!over)frame=requestAnimationFrame(step)}
 const watch=new ResizeObserver(again);watch.observe(box)
 const whity=whityPet($('.sitter',stage))
 return {again,end(){over=true;cancelAnimationFrame(frame);watch.disconnect();whity?.end?.()}}
}
/** Your own picture can be dragged to any corner. */
export function corners(stage){
 let held=null
 stage.addEventListener('pointerdown',e=>{
  const v=e.target.closest('.selfie');if(!v||!stage.matches('.live'))return
  e.preventDefault();held={v,x:e.clientX,y:e.clientY};v.setPointerCapture(e.pointerId);v.classList.add('dragged')
 })
 stage.addEventListener('pointermove',e=>{if(held)held.v.style.translate=(e.clientX-held.x)+'px '+(e.clientY-held.y)+'px'})
 const drop=()=>{
  if(!held)return
  const {v}=held,r=v.getBoundingClientRect(),b=stage.getBoundingClientRect();held=null
  stage.dataset.corner=(r.top+r.height/2<b.top+b.height/2?'t':'b')+(r.left+r.width/2<b.left+b.width/2?'l':'r')
  v.classList.remove('dragged');v.style.translate=''
 }
 for(const t of ['pointerup','pointercancel'])stage.addEventListener(t,drop)
}
/** Over a picture the buttons step aside after a while. Any touch, key or mouse move brings them back. */
export function stepAside(stage,wait=5500){
 let timer=0
 const hide=()=>{if(stage.matches('.live.pictured:not([data-phase=lost])')&&!$('.dock :focus-visible',stage))stage.classList.add('quiet');else again()}
 const again=()=>{clearTimeout(timer);timer=setTimeout(hide,wait)}
 const show=()=>{stage.classList.remove('quiet');again()}
 let woke=false
 stage.addEventListener('pointerdown',e=>{woke=stage.classList.contains('quiet')&&e.pointerType!=='mouse';show()},true)
 // The touch that brings them back presses nothing.
 stage.addEventListener('click',e=>{if(woke){woke=false;e.stopPropagation();e.preventDefault()}},true)
 for(const t of ['pointermove','keydown','focusin'])stage.addEventListener(t,show)
 again()
 // Called when the call connects, and once more when it is over.
 return end=>{show();if(end)clearTimeout(timer)}
}
/** The sky needn't be drawn behind a picture that covers it. */
export function covered(on){
 if(root.classList.contains('covered')===on)return
 root.classList.toggle('covered',on);dispatchEvent(new Event('mw-covered'))
}
/** Fills the screen, unless that would cut most of the picture off: a phone's on a wide screen, or the other way round. */
export function fitted(video){
 const fit=()=>{const w=video.videoWidth,h=video.videoHeight,b=video.getBoundingClientRect();if(w&&h&&b.width)video.classList.toggle('whole',Math.max(w/h,b.width/b.height)/Math.min(w/h,b.width/b.height)>1.75)}
 video.addEventListener('resize',fit);video.addEventListener('loadedmetadata',fit)
 return fit
}
/** The same eight as in the app. "whity" is her hug. */
export const reactions=['❤️','🥺','😘','🫂','😂','🌙','💗','whity']
const words=['Love','Pleading','Kiss','Hug','Laughing','Good night','Hearts','A Whity hug']
const drawn=r=>r==='whity'?whity('teddy').replace(/alt="[^"]*"/,'alt=""').replace('loading="lazy" ',''):r
export const tray=()=>'<div class="tray" role="group" aria-label="Send a reaction">'+reactions.map((r,i)=>'<button type="button" data-act="react:'+r+'" aria-label="'+words[i]+'">'+drawn(r)+'</button>').join('')+'</div>'
/** One of the many copies: the numbers are those of the app (Floating.kt). Places are parts of the screen, times are seconds. */
export function floaters(count=18,dice=Math.random){
 const lanes=Array.from({length:count},(_,i)=>i)
 for(let i=count-1;i>0;i--){const k=Math.floor(dice()*(i+1));[lanes[i],lanes[k]]=[lanes[k],lanes[i]]}
 return lanes.map((lane,i)=>({x:.08+.84*(lane+dice())/count,wait:i*.055,life:2.3+dice()*1.1,size:.72+dice()*.62,sway:.012+dice()*.03,phase:dice()*6.28,top:.04+dice()*.3}))
}
export function floatPose(f,p){
 const born=Math.min(1,p*f.life/.34),swing=Math.sin(f.phase+p*f.life*2.6)
 return {x:f.x+swing*f.sway*(.3+p),y:1.02+(f.top-1.02)*(1-(1-p)**1.7),scale:Math.max(0,1+2.2*(born-1)**3+1.2*(born-1)**2)*(1-.12*p),turn:swing*13,alpha:Math.min(1,(1-p)/.3)}
}
/** Many copies of a reaction rise over the call. Only place and see-through change, so the screen moves them at its own full rate. */
export function float(stage,r){
 if(!reactions.includes(r))return
 const layer=$('.floats',stage);if(!layer)return
 while(layer.childElementCount>=6)layer.firstChild.remove()
 const group=layer.appendChild(document.createElement('div')),{width:w,height:h}=stage.getBoundingClientRect(),side=Math.max(24,Math.min(58,w*.135))
 const add=size=>{const i=group.appendChild(document.createElement('i'));i.innerHTML=drawn(r);i.style.fontSize=side*size*(r==='whity'?1.35:1)+'px';return i}
 if(calm()){add(1.7).style.transform='translate('+w/2+'px,'+h*.42+'px) translate(-50%,-50%)';setTimeout(()=>group.remove(),1800);return}
 Promise.allSettled(floaters().map(f=>add(f.size).animate(Array.from({length:25},(_,i)=>{
  const s=floatPose(f,i/24*(i/24)**.35)
  return {offset:i/24*(i/24)**.35,opacity:s.alpha,transform:'translate('+(s.x*w).toFixed(1)+'px,'+(s.y*h).toFixed(1)+'px) translate(-50%,-50%) rotate('+s.turn.toFixed(1)+'deg) scale('+s.scale.toFixed(3)+')'}
 }),{duration:f.life*1000,delay:f.wait*1000,fill:'both'}).finished)).then(()=>group.remove())
}
