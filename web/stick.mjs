// Drag a sticker out of the picker and drop it anywhere on the chat. A tap still sends it as a message.
import {phoneName} from './whity.mjs'
const far=8,hold=230
/** Watches the picker in root. over(x,y) says whether that is on the chat, drop(name,x,y) places it there. */
export function dragStickers(root,{over,close,drop,missed}){
 const gone=new AbortController(),on=(target,type,fn,more)=>target.addEventListener(type,fn,{signal:gone.signal,...more})
 let held=null,ghost=null,timer
 const at=e=>{const t=e.changedTouches?.[0]||e;return [t.clientX,t.clientY]}
 const find=e=>e.target.closest?.('.stickers.pack [data-act^="sticker:"]')
 function begin(x,y){
  clearTimeout(timer)
  const img=held.el.querySelector('img'),box=img.getBoundingClientRect()
  ghost=document.createElement('div');ghost.className='sticker-drag';ghost.append(img.cloneNode());ghost.style.setProperty('--grab',Math.round(box.width/ 90*100)/100)
  held.dragging=true
  // The picker covers the chat, so it steps aside. Its button stays in the page: a finger's drag belongs to it.
  close();document.body.append(ghost);document.documentElement.classList.add('placing')
  navigator.vibrate?.(12);move(x,y)
 }
 function move(x,y){
  ghost.style.translate=x+'px '+y+'px';ghost.classList.toggle('over',over(x,y))
 }
 function end(x,y,cancelled){
  clearTimeout(timer)
  const h=held;held=null
  if(!h?.dragging)return false
  ghost.remove();ghost=null;document.documentElement.classList.remove('placing')
  if(!cancelled){if(over(x,y))drop('whity:'+phoneName(h.name),x,y);else missed()}
  return true
 }
 const start=(el,x,y)=>{held={el,x,y,name:el.dataset.act.slice(8),dragging:false}}
 // Mouse and pen: moving a little with the button down is a drag.
 on(root,'pointerdown',e=>{if(e.pointerType==='touch'||e.button)return;const el=find(e);if(el)start(el,e.clientX,e.clientY)})
 on(root,'dragstart',e=>{if(find(e))e.preventDefault()})
 on(window,'pointermove',e=>{
  if(!held||e.pointerType==='touch')return
  if(!held.dragging&&Math.hypot(e.clientX-held.x,e.clientY-held.y)>far)begin(e.clientX,e.clientY)
  else if(held.dragging)move(e.clientX,e.clientY)
 })
 on(window,'pointerup',e=>{
  if(!held||e.pointerType==='touch'||!end(e.clientX,e.clientY))return
  // Letting go is not also a click on whatever is underneath.
  const stop=c=>{c.stopPropagation();c.preventDefault()};addEventListener('click',stop,{capture:true,once:true});setTimeout(()=>removeEventListener('click',stop,true),60)
 })
 on(window,'keydown',e=>{if(e.key==='Escape'&&held?.dragging){end(0,0,true);e.preventDefault()}})
 // Fingers scroll the picker, so there a sticker is picked up by holding it for a moment, or by pulling it sideways.
 on(root,'touchstart',e=>{
  const el=e.touches.length===1&&find(e);if(!el)return
  const [x,y]=at(e);start(el,x,y);timer=setTimeout(()=>{if(held&&!held.dragging)begin(held.x,held.y)},hold)
 },{passive:true})
 on(window,'touchmove',e=>{
  if(!held)return
  const [x,y]=at(e)
  if(held.dragging){e.preventDefault();move(x,y);return}
  const dx=Math.abs(x-held.x),dy=Math.abs(y-held.y)
  if(dx>far&&dx>dy*1.4){e.preventDefault();begin(x,y)}
  else if(dy>far){clearTimeout(timer);held=null}
 },{passive:false})
 on(window,'touchend',e=>{if(held){if(end(...at(e)))e.preventDefault()}},{passive:false})
 on(window,'touchcancel',()=>end(0,0,true))
 on(root,'contextmenu',e=>{if(held&&find(e))e.preventDefault()})
 return ()=>{end(0,0,true);gone.abort()}
}
