// Android stores one authenticated manifest, plus separate media files. Read only the manifest.
import {adapt} from './transfer.mjs'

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
   error_callback:e=>reject(new RestoreError(e.type==='popup_failed_to_open'?'Allow the Google popup to restore chats.':denied))
  })
  client.requestAccessToken({prompt:''})
 })
}

export async function downloadManifest(token,signal){
 const read=async url=>{
  signal.throwIfAborted()
  const response=await fetch(url,{headers:{Authorization:'Bearer '+token},signal,
   cache:'no-store',credentials:'omit',redirect:'error',referrerPolicy:'no-referrer'})
  if([401,403].includes(response.status))fail('Google couldn’t open the backup. Check Drive access and try again.')
  if(!response.ok)fail('Couldn’t download the backup. Try again or use your phone.')
  return response
 }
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
 if(!/^[a-zA-Z0-9_-]{1,256}$/.test(file.id))fail(damaged)
 const size=Number(file.size)
 if(size>maxBytes)fail(large)
 if(!Number.isSafeInteger(size)||size<29)fail(damaged)
 const response=await read(endpoint+'/'+file.id+'?alt=media')
 const blob=new Uint8Array(size),reader=response.body.getReader()
 let offset=0
 while(true){
  const {done,value}=await reader.read()
  if(done)break
  if(offset+value.length>size){await reader.cancel();fail(damaged)}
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
  const rows=sorted.filter((m,i)=>i>=sorted.length-100||m.saved===true||m.starred===true)
  const visible=adapt(rows.map(m=>({
   id:m.id,by:m.fromMe?owner:uuid.test(m.senderId)?m.senderId:peer,at:m.sentAt,
   kind:m.kind==='canvas'?'chat_art':m.kind,
   saved:m.saved===true,starred:m.starred===true,
   text:typeof m.text==='string'?m.text.slice(0,4000):'',
   sticker:typeof m.sticker==='string'?m.sticker.slice(0,80):''
  })))
  if(visible.length)history.set(peer,visible)
 }
 if(!history.size)fail('This backup has no visible messages for your current chats. Try syncing from Android.')
 return history
}
