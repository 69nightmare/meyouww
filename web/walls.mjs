// Wallpaper pictures in the chat. The server deletes a picture soon after it is applied, so this
// browser keeps a small copy of the ones it sent or saw in time. The phone's own copies come with its
// Drive backup, from Android versions that include them.
import {api,binary} from './api.mjs'
import {keepWallpaper,keptWallpaper} from './transfer.mjs'
const uuid=/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i,stored=/^[0-9a-f-]{36}\/[0-9a-f-]{36}\.(png|webp)$/
/** Shrinks a picture (a Blob or a canvas) and keeps it. Returns the small picture. */
export async function saveWallpaper(owner,id,source){
 if(!uuid.test(id))return null
 const image=source instanceof Blob?await createImageBitmap(source):source
 const c=document.createElement('canvas'),k=Math.min(1,900/Math.max(image.width,image.height))
 c.width=Math.max(1,Math.round(image.width*k));c.height=Math.max(1,Math.round(image.height*k))
 c.getContext('2d').drawImage(image,0,0,c.width,c.height);image.close?.()
 const small=await new Promise(ok=>c.toBlob(ok,'image/jpeg',.82))
 await keepWallpaper(owner,id,await small.arrayBuffer())
 return small
}
/** Calls show(id, url) for every picture that can be found. */
export async function wallpaperPictures(owner,ids,show){
 const missing=[]
 for(const id of ids.filter(id=>uuid.test(id)).slice(0,60)){
  const kept=await keptWallpaper(owner,id).catch(()=>null)
  if(kept)show(id,URL.createObjectURL(kept));else missing.push(id)
 }
 if(!missing.length)return
 const rows=await api('rest/v1/wallpaper_commands?select=id,storage_path,media_swept_at&id=in.('+missing.join()+')').catch(()=>[])
 for(const row of Array.isArray(rows)?rows:[]){
  if(row.media_swept_at||!stored.test(row.storage_path||''))continue
  const small=await binary('storage/v1/object/authenticated/wallpapers/'+row.storage_path).then(b=>b.size<=5242880?saveWallpaper(owner,row.id,b):null).catch(()=>null)
  if(small)show(row.id,URL.createObjectURL(small))
 }
}
