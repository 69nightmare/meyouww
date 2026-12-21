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
export async function saveRecent(owner,peer,rows){
 const path=owner+'/'+peer
 return vault(owner,async(key,store)=>{
  async function seal(value,id){
   const iv=crypto.getRandomValues(new Uint8Array(12))
   const box=await crypto.subtle.encrypt(params(iv,id),key,bytes(JSON.stringify(value)))
   return {iv,box}
  }
  // Keep a separate, encrypted preview so the list never reads entire threads.
  const preview=owner+'/preview/'+peer
  const [data,last]=await Promise.all([seal(rows,path),seal(rows.at(-1)||null,preview)])
  const tx=store(true)
  await Promise.all([request(tx.put(data,path)),request(tx.put(last,preview))])
 })
}
export async function recent(owner,peer){
 const path=owner+'/'+peer
 return vault(owner,async(key,store)=>{
  const row=await request(store().get(path))
  if(!row)return []
  return JSON.parse(new TextDecoder().decode(await crypto.subtle.decrypt(params(row.iv,path),key,row.box)))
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
export async function removeRecent(owner){
 return vault(owner,async(key,store)=>{
  await request(store(true).delete(IDBKeyRange.bound(owner+'/',owner+'/\uffff')))
 })
}
export function combine(archive,live,removed=[]){
 const ids=new Set([...removed,...live].map(r=>r.id))
 const union=archive.filter(r=>!ids.has(r.id)).concat(live).sort((a,b)=>Date.parse(a.at)-Date.parse(b.at))
 return union.filter((m,i)=>i>=union.length-100||m.pinned)
}
export function adapt(rows){
 return rows.filter(r=>/^[a-z0-9-]{1,80}$/i.test(r.id)&&Number.isFinite(r.at)).map(r=>({
  id:r.id,by:r.by,at:new Date(r.at).toISOString(),pinned:!!(r.saved||r.starred),archive:true,
  votes:{},reactions:{},content:r.sticker?{sticker:r.sticker.replace(/^whity:|^whity_/,'')}:
   {text:r.text||({file:'Attachment on your phone',chat_art:'Drawing on your phone',poll:'Poll',reminder:'Reminder'}[r.kind]||'Message on your phone')}
 }))
}
