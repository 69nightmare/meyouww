export const $=(q,root=document)=>root.querySelector(q)
export const $$=(q,root=document)=>[...root.querySelectorAll(q)]
export const esc=x=>String(x??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))
export const page=$('#page'), sheet=$('#sheet')
export const icons={
 search:'M18 10.5a7.5 7.5 0 1 1-15 0 7.5 7.5 0 0 1 15 0ZM16 16l5 5',
 pin:'M8 3h8m-7 0v6l-4 5v1h14v-1l-4-5V3m-3 12v6',
 home:'M3 10 12 3l9 7v10H3z M9 20v-7h6v7',
 qr:'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h3v3h4m-7 1v3m5 0h2m0-7v.2 M6.5 6.5v.1m11-.1v.1m-11 11v.1',
 chat:'M4 17a9 8 0 1 1 4 2L3 21z M8 10h8M8 14h5',
 people:'M16 21v-2a6 5 0 0 0-13 0v2 M13 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0 M17 4a4 4 0 0 1 0 7M18 14q4 1 4 7',
 calendar:'M3 6q0-1 2-1h14q2 0 2 2v12q0 2-2 2H5q-2 0-2-2z M3 10h18 M8 3v4m8-4v4M8 15h2m4 0h2',
 cycle:'M12 3C7 10 5 12 5 15a7 7 0 0 0 14 0c0-3-2-5-7-12zM9 15q0 2 2 3',
 alarms:'M20 13a8 8 0 1 1-16 0 8 8 0 1 1 16 0 M12 9v5l3 1 M3 6l4-4m10 0 4 4M6 19l-2 2m14-2 2 2',
 draw:'m15 5 4 4M4 16l-1 5 5-1L21 7q2-2-1-4t-3 0z M13 21h8',
 calls:'M4 3h4l2 5-3 2q2 5 7 7l2-3 5 2v4q-1 3-7 0Q4 16 3 6z',
 video:'M3 6h12v13H3zM15 10l6-3v11l-6-3',
 inbox:'M5 10a7 7 0 0 1 14 0v4l2 3H3l2-3z M10 21h4',
 settings:'M12 3a9 9 0 1 0 .01 0M16 10a4 4 0 1 0-8 0 4 4 0 1 0 8 0M5 18q7-7 14 0',
 download:'M12 2v13m-5-5 5 5 5-5M4 15v5h16v-5',send:'M3 3l18 9-18 9 3-9zM6 12h15',close:'M5 5l14 14M5 19 19 5',plus:'M12 4v16M4 12h16',back:'m14 5-7 7 7 7',next:'m10 5 7 7-7 7',more:'M5 12h.1m6.9 0h.1m6.9 0h.1',mic:'M8 6a4 4 0 0 1 8 0v6a4 4 0 0 1-8 0z M5 12a7 7 0 0 0 14 0M12 19v3'
}
export const icon=n=>'<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="'+(n==='more'?4:2)+'" stroke-linecap="round" stroke-linejoin="round"><path d="'+icons[n]+'"/></svg>'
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
 const tint=['honey','sky','lilac','rose'][name.codePointAt(0)%4]
 return '<span class="avatar '+tint+'">'+esc(Array.from(name)[0].toUpperCase())+'</span>'
}
export const person=p=>avatar(p)+'<span class="grow"><strong>'+esc(p.display_name||p.name)+'</strong><small>@'+esc(p.username)+'</small></span>'
export const opt=(v,t,on=false)=>'<option value="'+esc(v)+'" '+(on?'selected':'')+'>'+esc(t)+'</option>'
export const choices=list=>list.map(p=>opt(p.id,p.display_name+' · @'+p.username)).join('')
export const toggle=(name,label,on=false)=>'<label class="switch"><input type="checkbox" name="'+name+'" '+(on?'checked':'')+'><span></span>'+esc(label)+'</label>'
export const stickers=['hi','love','cool','burrito','frog','hoodie','cheeks','bear','flowers']
const numbered=Array.from({length:168},(_,i)=>'p'+String(6+Math.floor(i/10)).padStart(2,'0')+'_'+String(i%10+1).padStart(2,'0'))
export const whity=(s='hi')=>{
 const extended=numbered.includes(s)
 const src=extended?'/stickers/'+s+'.webp':'assets/whity_'+(stickers.includes(s)?s:'hi')+'.webp'
 return '<img class="sticker" '+(extended?'loading="lazy" ':'')+'src="'+src+'" alt="Whity '+esc(s)+'">'
}
export const stickerGrid=()=>'<div class="stickers pack">'+[...stickers,...numbered].map(s=>btn('sticker:'+s,whity(s))).join('')+'</div>'
