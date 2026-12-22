// Profile pictures live in the same private store as on Android. Only friends can read them.
import {me,api,binary,rpc,check,profile} from './api.mjs'
import {$,modal,sheet,note,btn} from './ui.mjs'
const path=/^[0-9a-f-]{36}\/[0-9a-f-]{36}\.(jpg|webp)$/
const urls=new Map()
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
 const img=new Image();img.alt='';img.src=url
 await img.decode().then(()=>{el.replaceChildren(img);el.classList.add('photo')},()=>{})
}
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
 modal('Frame your photo','<div class="framing"><canvas width="512" height="512" aria-label="Drag to move your photo"></canvas></div><label>Zoom<input type="range" min="1" max="4" step="0.01" value="1"></label>'+btn('save','Use this photo','primary'),async()=>{
  const blob=await new Promise(ok=>canvas.toBlob(ok,'image/jpeg',.86))
  await save(blob);sheet.close();note('Photo updated');done()
 })
 const canvas=$('.framing canvas',sheet),zoom=$('[type=range]',sheet),g=canvas.getContext('2d')
 let x=0,y=0,from
 function draw(){
  const s=512/Math.min(image.width,image.height)*zoom.value,w=image.width*s,h=image.height*s
  x=Math.min((w-512)/2,Math.max((512-w)/2,x));y=Math.min((h-512)/2,Math.max((512-h)/2,y))
  g.fillStyle='#fff';g.fillRect(0,0,512,512);g.drawImage(image,256-w/2+x,256-h/2+y,w,h)
 }
 zoom.oninput=draw
 canvas.onpointerdown=e=>{from=[e.clientX,e.clientY];canvas.setPointerCapture(e.pointerId)}
 canvas.onpointermove=e=>{if(!from)return;const k=512/canvas.clientWidth;x+=(e.clientX-from[0])*k;y+=(e.clientY-from[1])*k;from=[e.clientX,e.clientY];draw()}
 canvas.onpointerup=canvas.onpointercancel=()=>from=null
 draw()
}
