// Saves shared chats to the person's own Drive, in the file the Android app writes and restores
// (core/chat ChatBackup). The phone's part of a backup is kept exactly as it is: messages are only added.
import {encodeBytes,decodeUrl} from './drive.mjs'
import {phoneName} from './whity.mjs'
const shared=new Set(['image/jpeg','image/png','image/webp','audio/webm','audio/ogg','audio/mp4'])
const cut=(s,n)=>typeof s==='string'&&s?s.slice(0,n):null
const without=o=>Object.fromEntries(Object.entries(o).filter(([,v])=>v!=null))
const byEmoji=r=>{const out={};for(const [user,emoji] of Object.entries(r||{}))(out[emoji]||=[]).push(user);return out}
/** One shared message as the phone's MessageRow, the way PlatformSync.parse() files it. */
export function messageRow(row,chat,owner){
 const c=row.content,mine=row.by===owner
 const base={id:row.id,conversationId:chat,fromMe:mine,senderId:row.by,replyTo:cut(c.replyId,36),status:mine?'sent':'received',seq:row.seq??0,
  sentAt:Date.parse(row.at),editedAt:row.edited?Date.parse(row.edited):null,deleted:false,reactions:JSON.stringify(byEmoji(row.reactions)),saved:false,starred:!!row.pinned}
 const make=(kind,rest)=>({row:without({...base,kind,...rest})})
 if(Array.isArray(c.drawing?.marks))return make('chat_art',{extra:JSON.stringify({marks:c.drawing.marks.map(m=>m.sticker?{...m,sticker:'whity:'+phoneName(m.sticker)}:m)})})
 if(c.sticker)return make('sticker',{sticker:'whity:'+phoneName(c.sticker)})
 if(Array.isArray(c.options))return make('poll',{text:cut(c.poll,4000),extra:JSON.stringify({options:c.options,multi:false,votes:Object.fromEntries(Object.entries(row.votes||{}).map(([u,v])=>[u,[v]]))})})
 const url=c.photo||c.audio
 if(url){
  // A phone keeps its own originals. Never put a small preview in their place.
  if(row.native)return null
  const data=decodeUrl(url)
  if(!data||!shared.has(data.mime))return null
  const name='shared-'+row.id+'.'+data.mime.split('/')[1]
  return {...make('file',{text:cut(c.text,4000),attachment:JSON.stringify({meta:{path:row.by+'/'+chat+'/'+row.id,key:'',sha256:'',mime:data.mime,name,size:data.bytes.length},local:name})}),file:{name,bytes:data.bytes}}
 }
 if(row.native&&/ · (preview|attachment on Android)$/.test(c.text||''))return null
 return c.text?make('text',{text:cut(c.text,4000)}):null
}
/** rooms: [{chat,peer,name,group,rows,removed}]. Returns the new manifest and the files it needs. */
export function mergeBackup(old,owner,rooms,now=Date.now()){
 const next=old?{...old,createdAt:now,conversations:old.conversations.slice(),messages:old.messages.slice()}:{v:1,owner,createdAt:now,conversations:[],messages:[],members:[]}
 if(next.owner!==owner)throw Error('This backup belongs to a different Meyouww account.')
 const at=new Map(next.messages.map((m,i)=>[m.id,i])),files=[]
 let added=0,updated=0
 for(const room of rooms){
  let index=next.conversations.findIndex(c=>c.id===room.chat||c.peerId===room.peer)
  const chat=index<0?room.chat:next.conversations[index].id
  let newest=null
  for(const row of room.rows){
   const made=messageRow(row,chat,owner)
   if(!made)continue
   if(!newest||made.row.sentAt>=newest.sentAt)newest=made.row
   const i=at.get(row.id)
   if(i==null){
    at.set(row.id,next.messages.length);next.messages.push(made.row);added++
    if(made.file)files.push(made.file)
   }else{
    const kept=next.messages[i]
    if(kept.deleted||kept.senderId!==row.by)continue
    if(made.row.kind==='text'&&kept.kind==='text'&&made.row.editedAt>(kept.editedAt||0)){next.messages[i]={...kept,text:made.row.text,editedAt:made.row.editedAt};updated++}
   }
  }
  for(const gone of room.removed||[]){
   const i=at.get(gone.id),kept=next.messages[i]
   if(!kept||kept.deleted||kept.senderId!==gone.by)continue
   const {text,sticker,extra,attachment,mentions,...rest}=kept
   next.messages[i]={...rest,deleted:true};updated++
  }
  if(!newest)continue
  const last=without({lastText:newest.text,lastKind:newest.kind,lastFromMe:newest.fromMe,lastAt:newest.sentAt})
  if(index<0)next.conversations.push({id:room.chat,peerId:room.peer,peerName:room.name,...last,unread:0,muted:false,isGroup:!!room.group})
  else if(newest.sentAt>(next.conversations[index].lastAt||0)){const {lastText,...kept}=next.conversations[index];next.conversations[index]={...kept,...last}}
 }
 return {manifest:next,files,added,updated}
}
export async function sealBackup(manifest,base64Key){return sealBytes(new TextEncoder().encode(JSON.stringify(manifest)),base64Key)}
export async function sealBytes(plain,base64Key){
 const raw=encodeBytes(base64Key)
 if(raw.length!==32)throw Error('Couldn’t get your backup key. Sign in again and retry.')
 const key=await crypto.subtle.importKey('raw',raw,'AES-GCM',false,['encrypt'])
 raw.fill(0)
 const iv=crypto.getRandomValues(new Uint8Array(12)),box=new Uint8Array(await crypto.subtle.encrypt({name:'AES-GCM',iv,tagLength:128},key,plain))
 const out=new Uint8Array(12+box.length);out.set(iv);out.set(box,12)
 return out
}
