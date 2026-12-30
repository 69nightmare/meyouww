// Android stores one authenticated manifest, plus one file per photo, video or document.
import {adapt,recentWindow} from './transfer.mjs'
import {anchored} from './marks.mjs'

const appData='https://www.googleapis.com/auth/drive.appdata'
const endpoint='https://www.googleapis.com/drive/v3/files'
const manifestName='meyouww-chats-v1'
const maxBytes=64*1024*1024
const uuid=/^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i
const messageId=/^[a-z0-9-]{1,80}$/i
export class RestoreError extends Error {}
function fail(message){throw new RestoreError(message)}
const damaged='Couldn’t verify this backup. Check the Google account or make a fresh backup on Android.'
const large='This backup is too large to open in the browser. Use Sync chats from Android instead.'
const denied='Drive access wasn’t granted. Try again or sync with your phone.'
const missing='No Meyouww backup found. Back up your chats in Android settings or sync from your phone.'
const validTime=t=>Number.isSafeInteger(t)&&t>0&&t<8640000000000000

// Call synchronously from the Restore button so Google can open a consent window.
// This short-lived permission is never added to the Meyouww session.
export function authorizeDrive(clientId,hint,signal){
 return new Promise((resolve,reject)=>{
  const oauth=globalThis.google?.accounts?.oauth2
  if(!oauth?.initTokenClient)fail('Google couldn’t load. Check your connection and try again.')
  const cancel=()=>reject(new RestoreError('Restore cancelled.'))
  if(signal.aborted)return cancel()
  signal.addEventListener('abort',cancel,{once:true})
  const client=oauth.initTokenClient({
   client_id:clientId,scope:appData,include_granted_scopes:false,
   ...(hint?{login_hint:hint}:{}),
   callback:result=>{
    if(signal.aborted)return
    const granted=String(result?.scope||'').split(/\s+/).includes(appData)
    if(result?.error||!result?.access_token||!granted)reject(new RestoreError(denied))
    else resolve(result.access_token)
   },
   error_callback:e=>{
    const blocked=e.type==='popup_failed_to_open'
    reject(Object.assign(new RestoreError(blocked?'Allow the Google popup to restore chats.':denied),{blocked}))
   }
  })
  client.requestAccessToken({prompt:''})
 })
}

export const encodeBytes=base64=>Uint8Array.from(atob(base64),c=>c.charCodeAt(0))
export function decodeUrl(url){
 const m=/^data:([a-z]+\/[a-z0-9.+-]+)[^,]*;base64,([A-Za-z0-9+/=]+)$/.exec(url||'')
 return m&&{mime:m[1],bytes:encodeBytes(m[2])}
}
const fileId=/^[a-zA-Z0-9_-]{1,256}$/
const reader=(token,signal)=>async(url,options={})=>{
 signal.throwIfAborted()
 const response=await fetch(url,{...options,headers:{Authorization:'Bearer '+token,...options.headers},signal,
  cache:'no-store',credentials:'omit',redirect:'error',referrerPolicy:'no-referrer'})
 if([401,403].includes(response.status))fail('Google couldn’t open the backup. Check Drive access and try again.')
 if(!response.ok&&!(options.method==='DELETE'&&response.status===404))fail(options.method?'Couldn’t save to Google Drive. Try again in a moment.':'Couldn’t download the backup. Try again or use your phone.')
 return response
}
/** Every Meyouww file in the app folder: {id,name,size,modifiedTime}. */
export async function listDrive(token,signal){
 const read=reader(token,signal),files=[]
 let next=''
 do{
  const query=new URLSearchParams({spaces:'appDataFolder',fields:'nextPageToken,files(id,name,size,modifiedTime)',orderBy:'modifiedTime desc',pageSize:'1000'})
  if(next)query.set('pageToken',next)
  const page=await (await read(endpoint+'?'+query)).json()
  files.push(...(page.files||[]).filter(f=>fileId.test(f.id)));next=page.nextPageToken
 }while(next)
 return files
}
const uploads='https://www.googleapis.com/upload/drive/v3/files'
export async function uploadDrive(token,name,bytes,signal){
 const save=reader(token,signal),meta=JSON.stringify({name,parents:['appDataFolder']}),type='application/octet-stream'
 if(bytes.length<=4.5e6){
  const edge='mw-'+crypto.randomUUID()
  const body=new Blob(['--'+edge+'\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n'+meta+'\r\n--'+edge+'\r\nContent-Type: '+type+'\r\n\r\n',bytes,'\r\n--'+edge+'--'])
  return (await save(uploads+'?uploadType=multipart&fields=id',{method:'POST',headers:{'Content-Type':'multipart/related; boundary='+edge},body})).json()
 }
 const start=await save(uploads+'?uploadType=resumable&fields=id',{method:'POST',headers:{'Content-Type':'application/json; charset=UTF-8','X-Upload-Content-Type':type,'X-Upload-Content-Length':String(bytes.length)},body:meta})
 const session=start.headers.get('Location')
 if(!session?.startsWith(uploads+'?'))fail('Couldn’t save to Google Drive. Try again in a moment.')
 return (await save(session,{method:'PUT',headers:{'Content-Type':type},body:bytes})).json()
}
export const deleteDrive=(token,id,signal)=>reader(token,signal)(endpoint+'/'+id,{method:'DELETE'})
export const isManifest=f=>f.name===manifestName
export {manifestName}
/** Read exactly the snapshots we intend to replace: one, or several when saves overlapped or an old one couldn't be removed. */
export async function backupBase(token,signal,files,key,owner){
 const copies=[]
 for(const f of files.filter(isManifest).sort((a,b)=>String(b.modifiedTime||'').localeCompare(String(a.modifiedTime||''))))
  copies.push(await openManifest(await readSnapshot(reader(token,signal),f),key,owner))
 return copies.length?combineManifests(copies):null
}
/** Everything that is in any of them. The newest comes first and wins; a message deleted in one is deleted. */
export function combineManifests([newest,...older]){
 if(!older.length)return newest
 const next={...newest,conversations:newest.conversations.slice(),messages:newest.messages.slice(),members:(newest.members||[]).slice()}
 const at=new Map(next.messages.map((m,i)=>[m.id,i]))
 for(const copy of older){
  const home=new Map()
  for(const c of copy.conversations){
   const here=next.conversations.find(x=>x.id===c.id)||next.conversations.find(x=>x.peerId===c.peerId)
   if(!here)next.conversations.push(c)
   home.set(c.id,(here||c).id)
  }
  for(const m of copy.messages){
   const i=at.get(m.id),kept=next.messages[i]
   if(!kept){if(home.has(m.conversationId)){at.set(m.id,next.messages.length);next.messages.push({...m,conversationId:home.get(m.conversationId)})}}
   else if(m.deleted&&!kept.deleted&&m.senderId===kept.senderId){const {text,sticker,extra,attachment,mentions,...rest}=kept;next.messages[i]={...rest,deleted:true}}
  }
  const known=new Set(next.members.map(g=>g.groupId))
  next.members.push(...(copy.members||[]).filter(g=>!known.has(g.groupId)))
 }
 return next
}
/** Remove only the snapshots we read, and only when Drive still shows exactly those and our upload. */
export async function finishBackup(token,signal,before,saved){
 const old=before.filter(isManifest)
 if(!saved?.id||!fileId.test(saved.id)||old.some(f=>f.id===saved.id))fail('Couldn’t confirm the new backup.')
 const expected=new Set([...old.map(f=>f.id),saved.id])
 const actual=new Set((await listDrive(token,signal)).filter(isManifest).map(f=>f.id))
 if(!actual.has(saved.id))fail('Couldn’t confirm the new backup.')
 if(actual.size!==expected.size||[...actual].some(id=>!expected.has(id))){
  fail('Your Drive backup changed during this save. Try again to add your newest messages.')
 }
 for(const f of old)await deleteDrive(token,f.id,signal).catch(()=>{})
}
/** The key for the files next to the manifest. */
export async function mediaKey(base64Key){
 const raw=encodeBytes(base64Key)
 try{return await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['decrypt'])}finally{raw.fill(0)}
}
/** One photo, voice note or video from the backup, opened here. */
export async function openFile(token,id,key,signal){
 const get=()=>fetch(endpoint+'/'+id+'?alt=media',{headers:{Authorization:'Bearer '+token},signal,cache:'no-store',credentials:'omit',redirect:'error',referrerPolicy:'no-referrer'})
 let response=await get()
 // Google asks for a little less at once: wait, and try this one again.
 if([403,429,500,503].includes(response.status)){await new Promise(ok=>setTimeout(ok,1500+Math.random()*1500));response=await get()}
 if(!response.ok)throw Object.assign(Error('Drive '+response.status),{denied:response.status===401})
 const blob=new Uint8Array(await response.arrayBuffer())
 return crypto.subtle.decrypt({name:'AES-GCM',iv:blob.subarray(0,12),tagLength:128},key,blob.subarray(12))
}
/** The phone's own wallpaper pictures, newest first, from Android versions that back them up. */
export async function fetchWallpapers(token,base64Key,signal,save){
 const list=(await listDrive(token,signal)).map(f=>({...f,wall:/^m-w-([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})\.(png|webp|jpg)$/i.exec(f.name)})).filter(f=>f.wall&&Number(f.size)>28&&Number(f.size)<6291456).slice(0,40)
 if(!list.length)return
 const read=reader(token,signal),raw=encodeBytes(base64Key),key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['decrypt'])
 raw.fill(0)
 for(const f of list)try{
  const blob=new Uint8Array(await (await read(endpoint+'/'+f.id+'?alt=media')).arrayBuffer())
  await save(f.wall[1],new Blob([await crypto.subtle.decrypt({name:'AES-GCM',iv:blob.subarray(0,12),tagLength:128},key,blob.subarray(12))]))
 }catch(e){signal.throwIfAborted()}
}
export async function downloadManifest(token,signal){
 const read=reader(token,signal)
 let next='',file
 // Empty pages can still contain a continuation token.
 do{
  const query=new URLSearchParams({spaces:'appDataFolder',q:"name = '"+manifestName+"' and trashed = false",
   fields:'nextPageToken,files(id,name,size,modifiedTime)',orderBy:'modifiedTime desc',pageSize:'10'})
  if(next)query.set('pageToken',next)
  const page=await (await read(endpoint+'?'+query)).json()
  file=page.files?.find(x=>x.name===manifestName)
  next=page.nextPageToken
 }while(!file&&next)
 if(!file)fail(missing)
 return readSnapshot(read,file)
}
async function readSnapshot(read,file){
 if(!fileId.test(file.id))fail(damaged)
 const size=Number(file.size)
 if(size>maxBytes)fail(large)
 if(!Number.isSafeInteger(size)||size<29)fail(damaged)
 const response=await read(endpoint+'/'+file.id+'?alt=media')
 const blob=new Uint8Array(size),stream=response.body.getReader()
 let offset=0
 while(true){
  const {done,value}=await stream.read()
  if(done)break
  if(offset+value.length>size){await stream.cancel();fail(damaged)}
  blob.set(value,offset);offset+=value.length
 }
 if(offset!==size)fail(damaged)
 return blob
}

// Match MediaCrypto.encrypt: 12-byte nonce, ciphertext and a 16-byte GCM tag.
export async function openManifest(blob,base64Key,owner){
 if(blob.length>maxBytes)fail(large)
 if(!base64Key)fail('Couldn’t get your backup key. Sign in again and retry.')
 let plain,raw,manifest
 try{
  raw=Uint8Array.from(atob(base64Key),c=>c.charCodeAt(0))
  if(raw.length!==32)fail(damaged)
  const key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['decrypt'])
  plain=new Uint8Array(await crypto.subtle.decrypt({name:'AES-GCM',iv:blob.subarray(0,12),tagLength:128},key,blob.subarray(12)))
  manifest=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(plain))
 }catch{fail(damaged)}
 finally{raw?.fill(0);plain?.fill(0)}
 if(!uuid.test(owner)||manifest?.owner!==owner)fail('This backup belongs to a different Meyouww account.')
 if((manifest.v!==undefined&&manifest.v!==1)||!validTime(manifest.createdAt)||
    !Array.isArray(manifest.conversations)||!Array.isArray(manifest.messages))fail(damaged)
 return manifest
}

const stored=s=>{try{return typeof s==='string'?JSON.parse(s):null}catch{return null}}
// Drawings and polls travel inside the message. For a file, only its name in this backup is kept.
function details(m){
 const extra=stored(m.extra)
 if(m.kind==='chat_art'||m.kind==='canvas'){
  const drawing=Array.isArray(extra?.marks)?extra:Array.isArray(extra?.points)?{marks:[extra]}:null
  return anchored(drawing)?{drawing}:{}
 }
 if(m.kind==='poll'&&Array.isArray(extra?.options)){
  const options=extra.options.slice(0,8).map(o=>String(o).slice(0,80))
  return {options,votes:Object.fromEntries(Object.entries(extra.votes||{}).filter(([u,v])=>uuid.test(u)&&Array.isArray(v)&&v[0]>=0&&v[0]<options.length).map(([u,v])=>[u,v[0]]))}
 }
 if(m.kind==='file'){
  const a=stored(m.attachment),meta=a?.meta||{},mime=meta.mime,whole=n=>Number.isSafeInteger(n)&&n>0&&n<1e8?n:undefined
  if(typeof a?.local!=='string'||!/^[A-Za-z0-9._-]{1,160}$/.test(a.local)||!/^(image\/(jpeg|png|webp|gif)|audio\/(mp4|ogg|webm)|video\/(mp4|webm|quicktime|3gpp))$/.test(mime||''))return {}
  const thumb=typeof meta.thumb==='string'&&/^[A-Za-z0-9+/]{40,16384}={0,2}$/.test(meta.thumb)?meta.thumb:undefined
  return {file:JSON.parse(JSON.stringify({local:a.local,mime,w:whole(meta.width),h:whole(meta.height),ms:whole(meta.durationMs)})),...(thumb?{thumb}:{})}
 }
 return {}
}
// A backup is not a membership list. Never create a friend or group from it.
// Retain the Android web window and drop attachment secrets, paths and other private metadata.
export function projectHistory(manifest,owner,allowed,blocked=new Set()){
 if(!uuid.test(owner)||manifest.owner!==owner)fail(damaged)
 const rooms=new Map(),buckets=new Map()
 for(const c of manifest.conversations){
  if(!c||!uuid.test(c.peerId)||!allowed.has(c.peerId)||blocked.has(c.peerId)||!uuid.test(c.id))continue
  if(rooms.has(c.id))fail(damaged)
  rooms.set(c.id,c.peerId)
 }
 for(const m of manifest.messages){
  const peer=rooms.get(m?.conversationId)
  if(!peer||m.deleted!==false||m.kind==='hidden_art'||m.kind==='deleted'||blocked.has(m.senderId))continue
  if(typeof m.id!=='string'||!messageId.test(m.id)||!validTime(m.sentAt))continue
  if(!buckets.has(peer))buckets.set(peer,new Map())
  const bucket=buckets.get(peer)
  if(bucket.has(m.id))fail(damaged)
  bucket.set(m.id,m)
 }
 const history=new Map()
 for(const [peer,bucket] of buckets){
  const sorted=[...bucket.values()].sort((a,b)=>
   Number(a.seq==null)-Number(b.seq==null)||(a.seq??0)-(b.seq??0)||a.sentAt-b.sentAt||(a.id<b.id?-1:1))
  const rows=recentWindow(sorted,m=>m.saved===true||m.starred===true,m=>details(m).drawing?.marks)
  const visible=adapt(rows.map(m=>({
   id:m.id,by:m.fromMe?owner:uuid.test(m.senderId)?m.senderId:peer,at:m.sentAt,
   kind:m.kind==='canvas'?'chat_art':m.kind,
   saved:m.saved===true,starred:m.starred===true,
   text:typeof m.text==='string'?m.text.slice(0,4000):'',
   ...details(m),
   sticker:typeof m.sticker==='string'?m.sticker.slice(0,80):''
  })))
  if(visible.length)history.set(peer,visible)
 }
 if(!history.size)fail('This backup has no visible messages for your current chats. Try syncing from Android.')
 return history
}
