import {sets,pictureOf,phoneName,live} from './whity.mjs'
import {glyph,toneOf} from './chat-art.mjs'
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
 const parent=$('#call[open]')||$('dialog[open]:last-of-type')||$('dialog[open]')||document.body
 parent.append(el);el.textContent=s;el.hidden=false
 clearTimeout(timer);timer=setTimeout(()=>el.hidden=true,4800)
}
export async function guard(fn,b){
 if(b)b.disabled=true
 try{return await fn()}catch(e){note(e.message||'Please try again.')}finally{if(b)b.disabled=false}
}
/** `look`: 'lifted' for a held message, 'rise' for something that comes up from below, 'fullpage' for a page of its own. */
export function modal(title,html,fn,submit,look=''){
 sheet.className=look
 if(sheet.contains($('#toast')))document.body.append($('#toast'))
 sheet.innerHTML='<header class="row between"><h2>'+esc(title)+'</h2>'+ib('close','close','Close')+'</header>'+html
 handle(sheet,(a,...p)=>a==='close'?sheet.close():fn?.(a,...p))
 if(submit)form(sheet,submit);else sheet.onsubmit=null
 if(!sheet.open)sheet.showModal()
}
// A touch beside a held message or a tray puts it away.
sheet.addEventListener('click',e=>{if(e.target===sheet&&/lifted|rise/.test(sheet.className))sheet.close()})
for(const d of $$('dialog'))d.addEventListener('close',()=>{if(d.contains($('#toast'))){$('#toast').hidden=true;document.body.append($('#toast'))}})
export const title=(s,detail='',right='')=>'<header class="row between heading"><div><h1>'+esc(s)+'</h1>'+(detail?'<p>'+esc(detail)+'</p>':'')+'</div>'+right+'</header>'
export const empty=t=>'<p class="empty">'+esc(t)+'</p>'
/** The same letters in a line of text: "Connecting…". */
export const waiting=words=>'<span class="letters" role="status" aria-label="'+esc(words)+'">'+[...words].map((c,i)=>'<i aria-hidden="true" style="--i:'+i+'">'+esc(c)+'</i>').join('')+'</span>'
/** A word whose letters keep rolling, for the moments something is still loading. */
export const rolling=(text,label)=>'<div class="opening" role="status" aria-label="'+esc(label)+'"><span class="letters" aria-hidden="true">'+[...text].map((c,i)=>'<i style="--i:'+i+'">'+esc(c)+'</i>').join('')+'</span></div>'
/** Where the cards of a page will be, so it doesn't open empty. */
export const ghosts='<div class="ghosts" aria-hidden="true">'+'<section><i></i><i></i><i></i></section>'.repeat(4)+'</div>'
export const when=t=>new Date(t).toLocaleString([],{month:'short',day:'numeric',hour:'numeric',minute:'2-digit'})
/** A round 3D coin with their photo or first letter, in the colour of your relationship. */
export function avatar(p){
 const name=String(p?.display_name||p?.name||p?.username||'?').trim()||'?',photo=p?.avatar||p?.avatar_path
 return '<span class="avatar" data-tone="'+toneOf(p)+'" aria-hidden="true"'+(photo?' data-photo="'+esc(photo)+'" data-who="'+esc(name)+'"':'')+'>'+esc([...name][0].toUpperCase())+'</span>'
}
const bonds={best_friend:'Best Friend',friend:'Friend',partner:'Partner'}
export const bondOf=p=>p?.group||!p?.level?'':p.level==='partner'&&p.label?p.label[0].toUpperCase()+p.label.slice(1):bonds[p.level]||''
/** "Girlfriend", "Best Friend": the little pill beside a name. */
export const bondPill=p=>bondOf(p)?'<span class="level" data-tone="'+toneOf(p)+'">'+esc(bondOf(p))+'</span>':''
export const face=p=>p.group?'<span class="avatar group" data-tone="butter">'+icon('people')+'</span>':avatar(p)
// A person or group with the three ways to reach them.
export const reach=p=>ib('chat:'+p.id,'chat','Message '+p.display_name)+ib('call:'+p.id,'calls','Call '+p.display_name)+ib('video:'+p.id,'video','Video call '+p.display_name)
export const contactLine=p=>'<div class="item">'+face(p)+'<span class="grow">'+esc(p.display_name)+'</span>'+reach(p)+'</div>'
export const person=p=>avatar(p)+'<span class="grow"><strong>'+esc(p.display_name||p.name)+'</strong><small>@'+esc(p.username)+'</small></span>'
export const opt=(v,t,on=false)=>'<option value="'+esc(v)+'" '+(on?'selected':'')+'>'+esc(t)+'</option>'
export const choices=list=>list.map(p=>opt(p.id,p.display_name+' · @'+p.username)).join('')
export const toggle=(name,label,on=false)=>'<label class="switch"><input type="checkbox" name="'+name+'" '+(on?'checked':'')+'><span></span>'+esc(label)+'</label>'
const root=document.documentElement
export const calm=()=>root.dataset.motion==='off'||matchMedia('(prefers-reduced-motion: reduce)').matches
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
const local=['teddy','hi','love','cool','burrito','frog','hoodie','cheeks','bear','flowers']
/** [moving]: the big ones move, if the owner made them so. */
export const whity=(s='hi',moving=false)=>{
 const file=pictureOf(s)||'hi',here=local.includes(file),dir=moving&&live.has(file)&&!calm()?'/stickers/live/':'/stickers/'
 return '<img class="sticker" '+(here?'':'loading="lazy" ')+'src="'+(here?'assets/whity_'+file:dir+file)+'.webp" alt="Whity '+esc(phoneName(s).replace(/([a-z])([A-Z])/g,'$1 $2').toLowerCase())+'">'
}
/** One button per pack with its first sticker, like the picker in the app. */
export const packTabs=(on,attr)=>'<div class="packs" role="group" aria-label="Sticker packs">'+sets.map(([name,list],i)=>'<button type="button" '+attr(i)+' aria-pressed="'+(i===on)+'">'+whity(list[0]).replace(/alt="[^"]*"/,'alt=""')+esc(name)+'</button>').join('')+'</div>'
let shownPack=0
export const stickerGrid=()=>packTabs(shownPack,i=>'data-pack="'+i+'"')+
 sets.map(([name,list],i)=>'<div class="stickers pack" aria-label="'+esc(name)+'"'+(i===shownPack?'':' hidden')+'>'+list.map(s=>btn('sticker:'+s,whity(s))).join('')+'</div>').join('')
document.addEventListener('click',e=>{
 const tab=e.target.closest?.('[data-pack]');if(!tab)return
 shownPack=+tab.dataset.pack
 const box=tab.closest('.packs')
 for(const b of box.children)b.setAttribute('aria-pressed',String(b===tab))
 box.parentElement.querySelectorAll('.stickers.pack').forEach((g,i)=>{g.hidden=i!==shownPack;g.scrollTop=0})
 tab.scrollIntoView({block:'nearest',inline:'center'})
})
