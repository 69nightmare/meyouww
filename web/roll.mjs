// Text buttons roll their letters up, one after another, when you point at them, reach them with the keyboard
// or tap them. The letters are split only while that happens, so buttons keep their plain text otherwise.
import {calm} from './ui.mjs'
const time=250,stagger=25,longest=320
const letters=new Intl.Segmenter('en',{granularity:'grapheme'})
// A second copy of each letter is a shadow in the text's colour. Pictures and joined scripts don't work that way.
const plain=/^[\p{Script=Latin}\p{N}\p{P}\p{Zs}\n+=<>|~^$€£₹·]+$/u
const rolling=new Map()
/** The words on a button, or null when it isn't a simple text button (a contact, a card, a date, an icon). */
function words(el){
 if(el.disabled||el.querySelector('strong,small,img,time,p,b,canvas,video'))return null
 const all=el.textContent.trim()
 if(!all||all.length>40||!/\p{L}/u.test(all)||!plain.test(all))return null
 const found=[],walk=document.createTreeWalker(el,NodeFilter.SHOW_TEXT),range=document.createRange()
 for(let n=walk.nextNode();n;n=walk.nextNode()){
  if(!n.data.trim()||n.parentElement.closest('svg'))continue
  const [,lead,text]=/^(\s*)([^]*?)\s*$/.exec(n.data)
  range.setStart(n,lead.length);range.setEnd(n,lead.length+text.length)
  const lines=new Set([...range.getClientRects()].filter(r=>r.width).map(r=>Math.round(r.top)))
  if(lines.size>1)return null
  if(lines.size)found.push([n,range.getBoundingClientRect().width])
 }
 return found.length?found:null
}
export function roll(el){
 if(calm()){rest(el);return false}
 const old=rolling.get(el)
 if(old){clearTimeout(old.timer);if(old.parts.every(p=>p.box.isConnected)){el.classList.add('rolled');return true}rest(el)}
 const found=words(el)
 if(!found)return false
 const count=el.textContent.trim().length,wait=Math.min(stagger,longest/count)
 let at=0
 const named=el.hasAttribute('aria-label')
 // Split letters would be read out one by one.
 if(!named)el.setAttribute('aria-label',el.textContent.trim().replace(/\s+/g,' '))
 const parts=found.map(([node,width])=>{
  const style=getComputedStyle(node.parentElement),[,lead,text,tail]=/^(\s*)([^]*?)(\s*)$/.exec(node.data)
  const box=document.createElement('span');box.className='roll';box.setAttribute('aria-hidden','true')
  box.style.setProperty('--line',(parseFloat(style.lineHeight)||parseFloat(style.fontSize)*1.3)+'px')
  for(const {segment} of letters.segment(text)){
   const i=document.createElement('i');i.textContent=segment;i.style.transitionDelay=Math.round(at++*wait)+'ms';box.append(i)
  }
  node.replaceWith(lead,box,tail)
  // Letters on their own lose their kerning. The word keeps the room it had.
  box.style.width=width+'px'
  return {node,box}
 })
 rolling.set(el,{parts,named,timer:0,length:time+at*wait})
 el.getBoundingClientRect()
 el.classList.add('rolled')
 return true
}
/** Puts the plain text back, unless the page has changed the button meanwhile. */
function rest(el){
 const r=rolling.get(el)
 if(!r)return
 clearTimeout(r.timer);rolling.delete(el);el.classList.remove('rolled')
 for(const {node,box} of r.parts)if(box.isConnected){
  const near=[box.previousSibling,box.nextSibling].filter(n=>n?.nodeType===3&&!n.data.trim())
  for(const n of near)n.remove()
  box.replaceWith(node)
 }
 if(!r.named)el.removeAttribute('aria-label')
}
export function unroll(el){
 const r=rolling.get(el)
 if(!r)return
 el.classList.remove('rolled');clearTimeout(r.timer)
 r.timer=setTimeout(rest,r.length+40,el)
}
export function startRolling(){
 const button=e=>e.target.closest?.('button,a.primary,a.light')
 let over=null
 addEventListener('pointerover',e=>{
  if(e.pointerType==='touch')return
  const el=button(e)
  if(el===over)return
  if(over)unroll(over)
  over=el||null
  if(el)roll(el)
 },{passive:true})
 document.documentElement.addEventListener('pointerleave',()=>{if(over)unroll(over);over=null})
 // Fingers don't hover: a tap rolls once.
 addEventListener('pointerdown',e=>{
  const el=e.pointerType==='touch'&&button(e)
  if(el&&roll(el))setTimeout(unroll,520,el)
 },{passive:true})
 addEventListener('focusin',e=>{const el=button(e);if(el?.matches(':focus-visible'))roll(el)})
 addEventListener('focusout',e=>{const el=button(e);if(el&&el!==over)unroll(el)})
}
