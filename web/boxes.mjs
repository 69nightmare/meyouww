const subtle=crypto.subtle
const rsa={name:'RSA-OAEP',hash:'SHA-256'}
const aes={name:'AES-GCM',length:256}
const encode=s=>new TextEncoder().encode(s)
const bytes=s=>Uint8Array.from(atob(s),c=>c.charCodeAt(0))
function b64(data){
 const a=new Uint8Array(data)
 let text=''
 for(let i=0;i<a.length;i+=8192)text+=String.fromCharCode(...a.subarray(i,i+8192))
 return btoa(text)
}
export async function generate(){
 const pair=await subtle.generateKey({...rsa,modulusLength:2048,publicExponent:new Uint8Array([1,0,1])},false,['wrapKey','unwrapKey'])
 return {device:crypto.randomUUID(),pub:b64(await subtle.exportKey('spki',pair.publicKey)),secret:pair.privateKey}
}
function request(r){return new Promise((ok,no)=>{r.onsuccess=()=>ok(r.result);r.onerror=()=>no(r.error)})}
export async function identity(uid){
 const open=indexedDB.open('meyouww-chat',1)
 open.onupgradeneeded=()=>open.result.createObjectStore('keys')
 const db=await request(open)
 async function load(){
  const id=await request(db.transaction('keys').objectStore('keys').get(uid))
  if(id)return id
  const next=await generate()
  await request(db.transaction('keys','readwrite').objectStore('keys').add(next,uid))
  return next
 }
 try{return await (navigator.locks?navigator.locks.request('mw-browser-key',load):load())}finally{db.close()}
}
const cipher=(iv,id,by)=>({name:aes.name,iv,additionalData:encode('mw/1/'+id+'/'+by)})
export async function seal(value,id,by,targets){
 const iv=crypto.getRandomValues(new Uint8Array(12))
 const key=await subtle.generateKey(aes,true,['encrypt'])
 const box=b64(await subtle.encrypt(cipher(iv,id,by),key,encode(JSON.stringify(value))))
 if(box.length>1500000)throw Error('Please send a smaller file or shorter recording.')
 const keys=Object.fromEntries(await Promise.all(targets.map(async t=>{
  const pk=await subtle.importKey('spki',bytes(t.pub),rsa,false,['wrapKey'])
  return [t.device,b64(await subtle.wrapKey('raw',key,pk,rsa.name))]
 })))
 return {box,iv:b64(iv),keys}
}
export async function openBox(row,secret){
 const key=await subtle.unwrapKey('raw',bytes(row.key),secret,rsa.name,aes,false,['decrypt'])
 const data=await subtle.decrypt(cipher(bytes(row.iv),row.id,row.by),key,bytes(row.box))
 const obj=JSON.parse(new TextDecoder().decode(data))
 if(!obj||typeof obj!=='object')throw Error('Invalid message')
 return shaped(obj)
}
const words=['text','poll','sticker','photo','audio','art','anchor','side','reply','replyId','media','name']
/** Only its sender knows what is inside until now. One field of the wrong kind must not keep the whole chat from showing. */
export function shaped(o){
 for(const k of words)if(k in o&&typeof o[k]!=='string'){if(typeof o[k]==='number')o[k]=String(o[k]);else delete o[k]}
 if('options' in o)o.options=Array.isArray(o.options)?o.options.filter(x=>typeof x==='string'||typeof x==='number').map(String):undefined
 if('drawing' in o){const marks=Array.isArray(o.drawing?.marks)?o.drawing.marks.filter(m=>m&&typeof m==='object'&&!Array.isArray(m)&&(m.anchor==null||typeof m.anchor==='string')&&(m.sticker==null||typeof m.sticker==='string')):[];if(marks.length)o.drawing.marks=marks;else delete o.drawing}
 return o
}
