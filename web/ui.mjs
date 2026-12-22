import {beam,glyph} from './chat-art.mjs'
export const $=(q,root=document)=>root.querySelector(q)
export const $$=(q,root=document)=>[...root.querySelectorAll(q)]
export const esc=x=>String(x??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))
export const page=$('#page'), sheet=$('#sheet')
export const icon=n=>glyph(n)
export const btn=(name,label,cls='')=>'<button type="button" class="'+cls+'" data-act="'+esc(name)+'">'+label+'</button>'
export const ib=(name,i,label)=>'<button type="button" class="icon" data-act="'+esc(name)+'" title="'+esc(label)+'" aria-label="'+esc(label)+'">'+icon(i)+'</button>'
export function handle(root,fn){
 root.onclick=e=>{
  const b=e.target.closest('[data-act]')
  if(!b||b.disabled)return
  guard(()=>fn(...b.dataset.act.split(':'),b),b)
 }
}
export function form(root,fn){
 root.onsubmit=e=>{e.preventDefault();guard(()=>fn(new FormData(e.target),e.target),e.submitter)}
}
let timer
export function note(s){
 let el=$('#toast')
 if(!el)return
 const parent=$('dialog[open]:last-of-type')||$('dialog[open]')||document.body
 parent.append(el);el.textContent=s;el.hidden=false
 clearTimeout(timer);timer=setTimeout(()=>el.hidden=true,4800)
}
export async function guard(fn,b){
 if(b)b.disabled=true
 try{return await fn()}catch(e){note(e.message||'Please try again.')}finally{if(b)b.disabled=false}
}
export function modal(title,html,fn,submit){
 if(sheet.contains($('#toast')))document.body.append($('#toast'))
 sheet.innerHTML='<header class="row between"><h2>'+esc(title)+'</h2>'+ib('close','close','Close')+'</header>'+html
 handle(sheet,(a,...p)=>a==='close'?sheet.close():fn?.(a,...p))
 if(submit)form(sheet,submit);else sheet.onsubmit=null
 if(!sheet.open)sheet.showModal()
}
for(const d of $$('dialog'))d.addEventListener('close',()=>{if(d.contains($('#toast'))){$('#toast').hidden=true;document.body.append($('#toast'))}})
export const title=(s,detail='',right='')=>'<header class="row between heading"><div><h1>'+esc(s)+'</h1>'+(detail?'<p>'+esc(detail)+'</p>':'')+'</div>'+right+'</header>'
export const empty=t=>'<p class="empty">'+esc(t)+'</p>'
export const when=t=>new Date(t).toLocaleString([],{month:'short',day:'numeric',hour:'numeric',minute:'2-digit'})
export function avatar(p){
 const name=p?.display_name||p?.name||'?'
 const photo=p?.avatar||p?.avatar_path
 return '<span class="avatar beam" aria-hidden="true"'+(photo?' data-photo="'+esc(photo)+'"':'')+'>'+beam(p?.username||name)+'</span>'
}
export const face=p=>p.group?'<span class="avatar group">'+icon('people')+'</span>':avatar(p)
// A person or group with the three ways to reach them.
export const reach=p=>ib('chat:'+p.id,'chat','Message '+p.display_name)+ib('call:'+p.id,'calls','Call '+p.display_name)+ib('video:'+p.id,'video','Video call '+p.display_name)
export const contactLine=p=>'<div class="item">'+face(p)+'<span class="grow">'+esc(p.display_name)+'</span>'+reach(p)+'</div>'
export const person=p=>avatar(p)+'<span class="grow"><strong>'+esc(p.display_name||p.name)+'</strong><small>@'+esc(p.username)+'</small></span>'
export const opt=(v,t,on=false)=>'<option value="'+esc(v)+'" '+(on?'selected':'')+'>'+esc(t)+'</option>'
export const choices=list=>list.map(p=>opt(p.id,p.display_name+' · @'+p.username)).join('')
export const toggle=(name,label,on=false)=>'<label class="switch"><input type="checkbox" name="'+name+'" '+(on?'checked':'')+'><span></span>'+esc(label)+'</label>'
// Looks are a choice for this browser. Nothing here is sent to the account.
export const palettes=[['berry','Wild berry'],['mint','Pistachio'],['purple','Lavender'],['blue','Blueberry']]
const root=document.documentElement
const saved=k=>{try{return localStorage.getItem(k)}catch{return null}}
const store=(k,v)=>{try{localStorage.setItem(k,v)}catch{}}
export const palette=()=>root.dataset.palette
export function setPalette(v){
 root.dataset.palette=palettes.some(([id])=>id===v)?v:'berry'
 store('mw-palette',root.dataset.palette)
}
export const still=()=>root.dataset.motion==='off'
export const calm=()=>still()||matchMedia('(prefers-reduced-motion: reduce)').matches
export function setStill(on){
 root.dataset.motion=on?'off':'on'
 store('mw-motion',root.dataset.motion)
}
setPalette(saved('mw-palette'));setStill(saved('mw-motion')==='off')
export function burst(el){
 if(calm()||!el?.isConnected)return
 const box=el.getBoundingClientRect(),colors=['#ec5579','#996bea','#ffbe46','#4eb29b','#e9865a']
 const layer=document.createElement('div')
 layer.className='effects';layer.setAttribute('aria-hidden','true')
 // A modal dialog covers the page, so the sparks belong inside it.
 ;(el.closest('dialog')||document.body).append(layer)
 for(let i=0;i<15;i++){
  const s=document.createElement('i'),r=Math.random()*66+42,a=i/15*6.283
  s.style.cssText='left:'+(box.x+box.width/2)+'px;top:'+(box.y+box.height/2)+'px;color:'+colors[i%5]
  s.textContent=['✦','♥','●','✧'][i%4];layer.append(s)
  s.animate([{transform:'translate(-50%,-50%) scale(.25)'},{opacity:1,offset:.32},{transform:'translate('+Math.cos(a)*r+'px,'+(Math.sin(a)*r-22)+'px) rotate('+Math.round(Math.random()*220)+'deg) scale(.5)',opacity:0}],{duration:550+Math.random()*350,easing:'cubic-bezier(.05,.7,.3,1)',fill:'forwards'})
 }
 setTimeout(()=>layer.remove(),950)
}
export const stars=()=>'<div class="nebula" aria-hidden="true">'+Array.from({length:27},(_,i)=>'<i style="left:'+(i*41+7)%97+'%;top:'+(i*73+4)%92+'%;--i:'+i+'">'+(i%4?'·':'✦')+'</i>').join('')+'</div>'
export const orbit=p=>'<div class="orbit"><i></i><i></i><i></i>'+face(p)+'</div>'
export const stickers=['hi','love','cool','burrito','frog','hoodie','cheeks','bear','flowers']
export const numbered=Array.from({length:168},(_,i)=>'p'+String(6+Math.floor(i/10)).padStart(2,'0')+'_'+String(i%10+1).padStart(2,'0'))
export const whity=(s='hi')=>{
 const extended=numbered.includes(s)
 const src=extended?'/stickers/'+s+'.webp':'assets/whity_'+(stickers.includes(s)?s:'hi')+'.webp'
 return '<img class="sticker" '+(extended?'loading="lazy" ':'')+'src="'+src+'" alt="Whity '+esc(s)+'">'
}
export const stickerGrid=()=>'<div class="stickers pack">'+[...stickers,...numbered].map(s=>btn('sticker:'+s,whity(s))).join('')+'</div>'
