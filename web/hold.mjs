// Holding something opens its menu, as in the app. A right click, or the menu key, does the same on a computer.
const wait=470,slack=9
/** The finger is still down when the menu appears under it. Lifting it must not press what is there now. */
function swallow(){
 let ends=0
 const eat=e=>{e.preventDefault();e.stopPropagation()},lift=()=>{clearTimeout(ends);ends=setTimeout(done,90)}
 function done(){for(const t of ['click','contextmenu'])removeEventListener(t,eat,true);for(const t of ['pointerup','pointercancel'])removeEventListener(t,lift,true)}
 for(const t of ['click','contextmenu'])addEventListener(t,eat,true);for(const t of ['pointerup','pointercancel'])addEventListener(t,lift,true)
}
/** `find(target)` returns what was held, or nothing. `open(it)` shows its menu. */
export function onHold(root,find,open){
 let press=null,timer=0,opened=0
 const drop=()=>{clearTimeout(timer);press=null;root.querySelector('.held')?.classList.remove('held')}
 root.addEventListener('pointerdown',e=>{
  drop()
  // A mouse has its right button; a slow click with the left one is still a click.
  if(!e.isPrimary||e.button||e.pointerType==='mouse')return
  const it=find(e.target);if(!it)return
  press={id:e.pointerId,x:e.clientX,y:e.clientY};it.classList.add('held')
  timer=setTimeout(()=>{
   if(!press)return
   drop();opened=performance.now();swallow();navigator.vibrate?.(18);getSelection()?.removeAllRanges();open(it)
  },wait)
 })
 root.addEventListener('pointermove',e=>{if(press?.id===e.pointerId&&Math.hypot(e.clientX-press.x,e.clientY-press.y)>slack)drop()})
 for(const type of ['pointerup','pointercancel'])root.addEventListener(type,drop)
 root.addEventListener('scroll',drop,{capture:true,passive:true})
 root.addEventListener('contextmenu',e=>{
  // Links, fields and chosen words keep the browser's own menu.
  if(e.target.closest('a,input,textarea,audio')||e.pointerType!=='touch'&&String(getSelection()))return
  const it=find(e.target);if(!it)return
  e.preventDefault()
  // On a phone this comes with the hold itself.
  if(e.pointerType==='touch'||performance.now()-opened<900)return
  open(it)
 })
}
