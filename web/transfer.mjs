// The approved history stays on this browser. One encrypted record per conversation.
function request(r){
 return new Promise((resolve,reject)=>{r.onsuccess=()=>resolve(r.result);r.onerror=()=>reject(r.error)})
}
async function vault(owner,op){
 const connect=indexedDB.open('meyouww-recent',1)
 connect.onupgradeneeded=()=>{connect.result.createObjectStore('recent');connect.result.createObjectStore('seal')}
 const db=await request(connect)
 try{
  const store=(name,write=false)=>db.transaction(name,write?'readwrite':'readonly').objectStore(name)
  let key=await request(store('seal').get(owner))
  if(!key){
   key=await crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt'])
   try{await request(store('seal',true).add(key,owner))}catch{key=await request(store('seal').get(owner))}
  }
  return await op(key,write=>store('recent',write))
 }finally{db.close()}
}
const bytes=s=>new TextEncoder().encode(s)
const params=(iv,path)=>({name:'AES-GCM',iv,additionalData:bytes(path)})
async function seal(key,value,id){
 const iv=crypto.getRandomValues(new Uint8Array(12))
 const box=await crypto.subtle.encrypt(params(iv,id),key,bytes(JSON.stringify(value)))
 return {iv,box}
}
async function unseal(key,row,path){
 const value=await crypto.subtle.decrypt(params(row.iv,path),key,row.box)
 return JSON.parse(new TextDecoder().decode(value))
}
const locked=(owner,fn)=>globalThis.navigator?.locks?navigator.locks.request('mw-history:'+owner,fn):fn()
async function record(key,owner,peer,rows,meta){
 const path=owner+'/'+peer,preview=owner+'/preview/'+peer
 const [data,last,info]=await Promise.all([seal(key,rows,path),seal(key,rows.at(-1)||null,preview),
  seal(key,meta,path+'/metadata')])
 return [[path,{...data,info}],[preview,last]]
}
async function metadata(key,old,path){
 return old?.info?unseal(key,old.info,path+'/metadata'):{asOf:0,hidden:[]}
}
// A failed or cancelled restore must never leave half a chat list behind.
function commit(store,entries,signal){
 signal?.throwIfAborted()
 if(!entries.length)return
 const records=store(true),tx=records.transaction
 return new Promise((resolve,reject)=>{
  const stop=()=>{try{tx.abort()}catch{}}
  signal?.addEventListener('abort',stop,{once:true})
  tx.oncomplete=()=>{signal?.removeEventListener('abort',stop);resolve()}
  tx.onabort=()=>{signal?.removeEventListener('abort',stop);reject(tx.error||new Error('Restore cancelled'))}
  try{for(const [path,value] of entries)records.put(value,path)}
  catch(e){stop();reject(e)}
 })
}
export function saveRecent(owner,peer,rows,options={}){
 return locked(owner,()=>vault(owner,async(key,store)=>{
  const path=owner+'/'+peer,old=await request(store().get(path))
  const meta=await metadata(key,old,path)
  if(options.phone)meta.asOf=Date.now()
  if(options.hide||options.removed?.length){
   meta.hidden=[...new Set([...meta.hidden,...(options.removed||[]),options.hide].filter(Boolean))]
  }
  if(options.pin){
   const localPins=new Map(meta.localPins)
   localPins.set(options.pin.id,options.pin.on)
   meta.localPins=[...localPins]
  }
  const hidden=new Set(meta.hidden)
  const visible=rows.filter(r=>!hidden.has(r.id))
  await commit(store,await record(key,owner,peer,visible,meta))
 }))
}
export function restoreRecent(owner,history,createdAt,signal,valid){
 return locked(owner,()=>vault(owner,async(key,store)=>{
  const writes=[],report={count:0,chats:0,newest:0,latest:null,skipped:0,restored:true}
  for(const [peer,rows] of history){
   signal.throwIfAborted()
   const path=owner+'/'+peer,old=await request(store().get(path))
   const meta=await metadata(key,old,path)
   const local=old?await unseal(key,old,path):[]
   // Never roll back a newer phone import or replace a user's pins with an older copy.
   const stale=old&&(meta.asOf>=createdAt||local.some(m=>Date.parse(m.at)>createdAt))
   if(stale){
    // Even then, a backup can fill in drawings and photos that were only labels here.
    const full=new Map(rows.filter(m=>!thin(m)).map(m=>[m.id,m]))
    const better=local.map(m=>thin(m)&&full.has(m.id)?{...full.get(m.id),pinned:m.pinned}:m)
    const filled=better.filter((m,i)=>m!==local[i]).length
    if(!filled){report.skipped++;continue}
    writes.push(...await record(key,owner,peer,better,meta))
    report.count+=filled;report.chats++
    const at=Date.parse(better.at(-1).at)
    if(at>report.newest){report.latest=peer;report.newest=at}
    continue
   }
   const hidden=new Set(meta.hidden)
   const localPins=new Map(meta.localPins)
   const updated=rows.filter(m=>!hidden.has(m.id)).map(m=>
    localPins.has(m.id)?{...m,pinned:localPins.get(m.id)}:m)
   // Newer snapshots carry edits. A browser-local pin or removal stays local.
   const merged=combine(local,updated)
   if(!merged.length)continue
   writes.push(...await record(key,owner,peer,merged,{...meta,asOf:createdAt}))
   report.count+=merged.length;report.chats++
   const at=Date.parse(merged.at(-1).at)
   if(at>report.newest){report.latest=peer;report.newest=at}
  }
  if(!valid())throw Error('Session changed')
  await commit(store,writes,signal)
  return report
 }))
}
export async function recent(owner,peer){
 const path=owner+'/'+peer
 return vault(owner,async(key,store)=>{
  const row=await request(store().get(path))
  return row?unseal(key,row,path):[]
 })
}
export async function recentPreviews(owner){
 return vault(owner,async(key,store)=>{
  const prefix=owner+'/preview/',range=IDBKeyRange.bound(prefix,prefix+'\uffff')
  const tx=store(false)
  const [paths,data]=await Promise.all([request(tx.getAllKeys(range)),request(tx.getAll(range))])
  return Promise.all(data.map(async({iv,box},i)=>{
   const value=await crypto.subtle.decrypt(params(iv,paths[i]),key,box)
   return {peer:paths[i].slice(prefix.length),row:JSON.parse(new TextDecoder().decode(value))}
  }))
 })
}
/** Small wallpaper pictures, kept encrypted like the chats. The server deletes its copy once one is applied. */
export const keepWallpaper=(owner,id,bytes)=>vault(owner,async(key,store)=>{
 const path=owner+'/wall/'+id,iv=crypto.getRandomValues(new Uint8Array(12))
 const box=await crypto.subtle.encrypt(params(iv,path),key,bytes)
 await request(store(true).put({iv,box},path))
})
export const keptWallpaper=(owner,id)=>vault(owner,async(key,store)=>{
 const path=owner+'/wall/'+id,row=await request(store().get(path))
 return row?new Blob([await crypto.subtle.decrypt(params(row.iv,path),key,row.box)],{type:'image/jpeg'}):null
})
/** A photo, voice note or video, sealed by itself. */
export const keepMedia=async(owner,id,blob)=>{
 const plain=await blob.arrayBuffer()
 return vault(owner,async(key,store)=>{
  const path=owner+'/media/'+id,iv=crypto.getRandomValues(new Uint8Array(12)),box=await crypto.subtle.encrypt(params(iv,path),key,plain)
  await request(store(true).put({iv,box,mime:blob.type},path))
 })
}
export const keptMedia=(owner,id)=>vault(owner,async(key,store)=>{
 const path=owner+'/media/'+id,row=await request(store().get(path))
 return row?new Blob([await crypto.subtle.decrypt(params(row.iv,path),key,row.box)],{type:row.mime}):null
})
export const mediaHere=owner=>vault(owner,async(key,store)=>{
 const start=owner+'/media/',keys=await request(store().getAllKeys(IDBKeyRange.bound(start,start+'\uffff')))
 return new Set(keys.map(k=>k.slice(start.length)))
})
/** Which file belongs to which message: [[id,{local,mime,…}]]. */
export const keepFiles=(owner,list)=>vault(owner,async(key,store)=>{const path=owner+'/files',box=await seal(key,list,path);await request(store(true).put(box,path))})
export const keptFiles=owner=>vault(owner,async(key,store)=>{const path=owner+'/files',row=await request(store().get(path));return row?unseal(key,row,path):[]})
export function removeRecent(owner){
 return locked(owner,()=>vault(owner,async(key,store)=>{
  await request(store(true).delete(IDBKeyRange.bound(owner+'/',owner+'/\uffff')))
 }))
}
/** The last 100 rows, kept ones, and whatever a kept drawing or sticker sits on. */
export function recentWindow(rows,kept,marks){
 const keep=new Set(rows.filter((m,i)=>i>=rows.length-100||kept(m)))
 const byId=new Map(rows.map(m=>['m:'+m.id,m]))
 // Rows added on the way are visited too, so a drawing over an older drawing keeps both.
 for(const m of keep)for(const mark of marks(m)||[]){const under=byId.get(mark?.anchor);if(under)keep.add(under)}
 return rows.filter(m=>keep.has(m))
}
export function combine(archive,live,removed=[]){
 const ids=new Set([...removed,...live].map(r=>r.id))
 const union=archive.filter(r=>!ids.has(r.id)).concat(live).sort((a,b)=>Date.parse(a.at)-Date.parse(b.at))
 return recentWindow(union,m=>m.pinned,m=>m.content?.drawing?.marks)
}
const labels=new Set(['Drew on the chat','Placed a sticker on the chat','Drawing on your phone','Attachment on your phone','Message on your phone'])
/** A copied message that only says something is on the phone. */
export const thin=r=>!!r.archive&&labels.has(r.content?.text)&&!r.content.photo&&!r.content.audio
/** The same for a drawing. The phone never shows these as messages. */
export const inkLabel=r=>thin(r)&&/^(Dr|Pl)/.test(r.content.text)
/** Whether this browser's copy still has labels where drawings belong. */
export async function lacksInk(owner){
 for(const {peer} of await recentPreviews(owner))if((await recent(owner,peer)).some(inkLabel))return true
 return false
}
export function adapt(rows){
 return rows.filter(r=>/^[a-z0-9-]{1,80}$/i.test(r.id)&&Number.isFinite(r.at)).map(r=>({
  id:r.id,by:r.by,at:new Date(r.at).toISOString(),pinned:!!(r.saved||r.starred),archive:true,...(r.fromMe&&['delivered','read'].includes(r.status)?{light:r.status}:{}),
  ...(r.file?{file:r.file}:{}),votes:r.votes||{},reactions:{},content:r.drawing?{drawing:r.drawing}:r.options?{poll:r.text||'Poll',options:r.options}:r.sticker?{sticker:r.sticker.replace(/^whity:|^whity_/,'')}:
   r.file?{media:r.file.mime.split('/')[0].replace('image','photo'),...(r.thumb?{photo:'data:image/jpeg;base64,'+r.thumb}:{}),...(r.text?{text:r.text}:{})}:
   {text:r.text||({file:'Attachment on your phone',chat_art:'Drawing on your phone',poll:'Poll',reminder:'Reminder'}[r.kind]||'Message on your phone')}
 }))
}
