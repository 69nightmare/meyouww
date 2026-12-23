// What a call looks like: two faces on one string, or the picture over the whole screen. The Android app draws the
// same scene (core/calls CallString.kt). calls.mjs runs the call itself.
import {$,avatar,face,calm} from './ui.mjs'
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
