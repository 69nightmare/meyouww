// Drag a message to the right to answer it, as in the app (feature/chat ChatScreen, SwipeToReply).
const trigger=64,limit=96,start=10
/** reply(id) is called with the message's id once it was pulled far enough and let go. */
export function swipeToReply(timeline,reply,calm){
 let held=null
 function drop(){
  const h=held;held=null
  if(!h?.on)return
  timeline.classList.remove('swiping');h.mark.remove()
  const from=h.by;h.bubble.style.translate=''
  if(from&&!calm())h.bubble.animate([{translate:from+'px 0'},{translate:'0 0'}],{duration:180,easing:'cubic-bezier(.4,0,.2,1)'})
  return from>=trigger?h.id:null
 }
 timeline.addEventListener('pointerdown',e=>{
  if(!e.isPrimary||e.button||e.target.closest('audio,input,textarea,a'))return
  const line=e.target.closest('.line[data-id]'),bubble=e.target.closest('.bubble')
  if(line&&bubble)held={line,bubble,id:line.dataset.id,x:e.clientX,y:e.clientY,by:0,on:false}
 })
 timeline.addEventListener('pointermove',e=>{
  if(!held||!e.isPrimary)return
  const dx=e.clientX-held.x,dy=e.clientY-held.y
  if(!held.on){
   // Up, down and to the left stay what they were: scrolling and selecting words.
   if(Math.abs(dy)>start&&Math.abs(dy)>Math.abs(dx)||dx<-start){held=null;return}
   if(dx<start||dx<Math.abs(dy)*1.5)return
   held.on=true;held.x+=start
   timeline.setPointerCapture(e.pointerId);timeline.classList.add('swiping');getSelection()?.removeAllRanges()
   const mark=held.mark=document.createElement('span');mark.className='swipe-mark';mark.setAttribute('aria-hidden','true');mark.textContent='↩'
   mark.style.left=held.bubble.offsetLeft+8+'px';mark.style.top=held.bubble.offsetTop+held.bubble.offsetHeight/2+'px'
   held.line.prepend(mark)
  }
  const by=Math.max(0,Math.min(limit,e.clientX-held.x)),far=Math.min(1,by/trigger)
  if(by>=trigger&&held.by<trigger)navigator.vibrate?.(10)
  held.by=by;held.bubble.style.translate=by+'px 0'
  held.mark.style.opacity=far;held.mark.style.scale=.6+.4*far;held.mark.classList.toggle('armed',by>=trigger)
 })
 timeline.addEventListener('pointerup',()=>{const id=drop();if(id)reply(id)})
 timeline.addEventListener('pointercancel',drop)
 timeline.addEventListener('dragstart',e=>{if(e.target.closest?.('.bubble'))e.preventDefault()})
}
