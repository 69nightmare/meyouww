// Profile pictures live in the same private store as on Android. Only friends can read them.
import {me,api,binary,rpc,check,profile} from './api.mjs'
import {$,modal,sheet,note,btn,esc,guard} from './ui.mjs'
const path=/^[0-9a-f-]{36}\/[0-9a-f-]{36}\.(jpg|webp)$/
const urls=new Map()
// Some photos were saved lying on their side. How far this browser turns each one: {path: quarter turns}.
const turnKey='mw-photo-turns'
const turns=()=>{try{return JSON.parse(localStorage.getItem(turnKey))||{}}catch{return {}}}
const turned=(img,by)=>{img.style.rotate=by?by*90+'deg':'';return img}
function load(name){
 if(!urls.has(name))urls.set(name,binary('storage/v1/object/authenticated/avatars/'+name).then(b=>{
  if(b.size>512*1024||!/^image\/(jpeg|webp)$/.test(b.type))throw Error('Not a profile picture')
  return URL.createObjectURL(b)
 }).catch(()=>{setTimeout(()=>urls.delete(name),60000);return null}))
 return urls.get(name)
}
async function fill(el){
 const name=el.dataset.photo
 delete el.dataset.photo
 if(!path.test(name))return
 const url=await load(name)
 if(!url||!el.isConnected)return
 const img=turned(new Image(),turns()[name]);img.alt='';img.src=url
 await img.decode().then(()=>{
  el.replaceChildren(img);el.classList.add('photo');el.dataset.dp=name
  if(el.closest('.thread header,.friendsGrid,.identity')){el.removeAttribute('aria-hidden');el.tabIndex=0;el.setAttribute('role','button');el.setAttribute('aria-label','View photo of '+el.dataset.who)}
 },()=>{})
}
/** The whole picture. Turning a friend's photo changes it on this browser only; your own can be saved that way. */
async function view(el){
 const name=el.dataset.dp,own=name.startsWith(me.id+'/'),url=await load(name)
 if(!url)return
 let by=own?0:turns()[name]||0
 modal(own?'Your photo':el.dataset.who,'<div class="dp-full"></div><div class="row">'+btn('turn','Turn')+(own?btn('keep','Save','primary'):'')+'</div>'+(own?'':'<small class="dp-note" hidden>Turned on this browser. '+esc(el.dataset.who)+' can fix it for everyone by choosing the photo again.</small>'),async a=>{
  if(a==='turn'){
   by=(by+1)%4;turned(img,by);if(own){save_.hidden=!by;return}
   const all=turns();delete all[name];if(by)all[name]=by
   try{localStorage.setItem(turnKey,JSON.stringify(all))}catch{}
   for(const x of document.querySelectorAll('.avatar[data-dp="'+name+'"] img'))turned(x,by)
   $('.dp-note',sheet).hidden=false
  }
  if(a==='keep'&&by){
   const canvas=document.createElement('canvas'),g=canvas.getContext('2d'),side=canvas.width=canvas.height=Math.min(960,img.naturalWidth)
   g.translate(side/2,side/2);g.rotate(by*Math.PI/2);g.drawImage(img,-side/2,-side/2,side,side)
   await save(await new Promise(ok=>canvas.toBlob(ok,'image/jpeg',.88)))
   for(const x of document.querySelectorAll('.avatar[data-dp="'+name+'"]')){x.dataset.photo=me.avatar_path;fill(x)}
   sheet.close();note('Photo updated')
  }
 })
 const img=turned(new Image(),by),save_=$('[data-act=keep]',sheet);if(save_)save_.hidden=true
 img.alt=own?'Your photo':'Photo of '+el.dataset.who;img.src=url;$('.dp-full',sheet).append(img)
}
// Before the row or button the picture sits in hears about it.
const dpAt=e=>{const el=e.target.closest?.('.avatar.photo[data-dp]');return el&&!el.closest('#rail,.coins,.orbit,#call,dialog')?el:null}
addEventListener('click',e=>{const el=dpAt(e);if(el){e.preventDefault();e.stopPropagation();guard(()=>view(el))}},true)
addEventListener('keydown',e=>{const el=(e.key==='Enter'||e.key===' ')&&e.target.matches?.('.avatar[role=button]')&&dpAt(e);if(el){e.preventDefault();guard(()=>view(el))}},true)
/** Every avatar is drawn as a little face first. Real photos replace them as they arrive. */
export function watchPhotos(){
 const scan=root=>{if(root.matches?.('[data-photo]'))fill(root);root.querySelectorAll?.('[data-photo]').forEach(fill)}
 new MutationObserver(list=>{for(const m of list)for(const n of m.addedNodes)scan(n)}).observe(document.body,{childList:true,subtree:true})
 scan(document.body)
}
async function save(blob){
 const old=me.avatar_path,name=me.id+'/'+crypto.randomUUID()+'.jpg'
 await api('storage/v1/object/avatars/'+name,blob)
 try{check(await rpc('set_avatar',{p_path:name}))}
 catch(e){await api('storage/v1/object/avatars',{prefixes:[name]},'DELETE').catch(()=>{});throw e}
 if(old)await api('storage/v1/object/avatars',{prefixes:[old]},'DELETE').catch(()=>{})
 await profile()
}
export async function removePhoto(){
 const old=me.avatar_path
 check(await rpc('set_avatar',{p_path:null}))
 if(old)await api('storage/v1/object/avatars',{prefixes:[old]},'DELETE').catch(()=>{})
 await profile()
}
/** Frame a picture in the circle: drag to move it, slide to zoom. */
export async function framePhoto(file,done){
 if(!['image/jpeg','image/png','image/webp'].includes(file.type)||file.size>16000000)throw Error('Choose a JPG, PNG or WebP under 16 MB.')
 const image=await createImageBitmap(file)
 modal('Frame your photo','<div class="framing"><canvas width="512" height="512" aria-label="Drag to move your photo"></canvas></div><label>Zoom<input type="range" min="1" max="4" step="0.01" value="1"></label><div class="row">'+btn('turn','Turn')+btn('save','Use this photo','primary')+'</div>',async a=>{
  if(a==='turn'){by=(by+1)%4;[x,y]=[-y,x];return draw()}
  if(a!=='save')return
  const blob=await new Promise(ok=>canvas.toBlob(ok,'image/jpeg',.86))
  await save(blob);sheet.close();note('Photo updated');done()
 })
 const canvas=$('.framing canvas',sheet),zoom=$('[type=range]',sheet),g=canvas.getContext('2d')
 let x=0,y=0,by=0,from
 function draw(){
  const s=512/Math.min(image.width,image.height)*zoom.value,iw=image.width*s,ih=image.height*s,[w,h]=by%2?[ih,iw]:[iw,ih]
  x=Math.min((w-512)/2,Math.max((512-w)/2,x));y=Math.min((h-512)/2,Math.max((512-h)/2,y))
  g.fillStyle='#fff';g.fillRect(0,0,512,512);
  g.save();g.translate(256+x,256+y);g.rotate(by*Math.PI/2);g.drawImage(image,-iw/2,-ih/2,iw,ih);g.restore()
 }
 zoom.oninput=draw
 canvas.onpointerdown=e=>{from=[e.clientX,e.clientY];canvas.setPointerCapture(e.pointerId)}
 canvas.onpointermove=e=>{if(!from)return;const k=512/canvas.clientWidth;x+=(e.clientX-from[0])*k;y+=(e.clientY-from[1])*k;from=[e.clientX,e.clientY];draw()}
 canvas.onpointerup=canvas.onpointercancel=()=>from=null
 draw()
}
