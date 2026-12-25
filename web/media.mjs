// The photos, voice notes and videos behind copied messages. A copy arrives with a tiny preview for each, so a chat is
// complete at once; the real ones follow from the person's own Drive, several at a time, the open chat's first. Each is
// kept encrypted on this browser, on its own, so a chat still opens fast with hundreds of them.
import {me,clientId,driveHint,signedInAs,rpc} from './api.mjs'
import {authorizeDrive,listDrive,mediaKey,openFile} from './drive.mjs'
import {loadGoogle} from './google.mjs'
import {keepFiles,keepMedia,keptFiles,keptMedia,mediaHere} from './transfer.mjs'
export const TOGETHER=6
const AUTO=150e6,BIGGEST=27e6,VIDEO=/^video\//
const urls=new Map(),asked=new Set()
let owner,files=new Map(),first=[],pass,running
const told=ids=>dispatchEvent(new CustomEvent('mw-media',{detail:ids}))
/** What a message's file is, if this browser knows it. A video sent from a phone only brings its preview along. */
export const fileOf=row=>row.file||(row.native?files.get(row.id):undefined)
export const mediaUrl=id=>urls.get(id)
export async function knowFiles(){
 if(owner===me.id)return
 const mine=me.id,known=await keptFiles(mine).catch(()=>[])
 if(me.id===mine){owner=mine;files=new Map([...known,...files])}
}
/** Opens what is already here for these messages. The chat hears when it can show them. */
export async function reveal(rows){
 const film=r=>VIDEO.test(fileOf(r).mime),ids=rows.filter(r=>fileOf(r)).reverse().sort((a,b)=>film(a)-film(b)).map(r=>r.id);first=ids
 const mine=me.id,shown=[],want=ids.filter(id=>!urls.has(id)&&!asked.has(id));if(!want.length)return
 const here=await mediaHere(mine).catch(()=>new Set())
 await Promise.all(want.filter(id=>here.has(id)&&!asked.has(id)).map(async id=>{
  asked.add(id)
  const blob=await keptMedia(mine,id).catch(()=>null)
  if(blob&&me.id===mine){urls.set(id,URL.createObjectURL(blob));shown.push(id)}else asked.delete(id)
 }))
 if(shown.length)told(shown)
}
/** Newest first, small things before videos; whatever the open chat needs jumps ahead. */
export function queueOf(items){
 const left=new Map([...items].sort((a,b)=>VIDEO.test(a.file.mime)-VIDEO.test(b.file.mime)||b.at-a.at).map(x=>[x.id,x]))
 return {get size(){return left.size},next(wanted=[]){const id=wanted.find(i=>left.has(i))??left.keys().next().value,x=left.get(id);left.delete(id);return x}}
}
/** Runs `job` over the queue, TOGETHER at a time. One that fails is skipped; a job can stop everything with {stop:true}. */
export async function drain(queue,job,wanted=()=>[]){
 let over=false,missed=0
 await Promise.all(Array.from({length:TOGETHER},async()=>{
  for(let x;!over&&(x=queue.next(wanted()));)try{await job(x)}catch(e){missed++;if(e?.stop)over=true}
 }))
 return missed
}
const thrifty=()=>{const c=navigator.connection;return !!c&&(c.saveData||c.type==='cellular')}
async function fetchOne(x,inDrive,control){
 const f=inDrive.get('m-'+x.file.local);if(!f)return
 let plain
 try{plain=await openFile(pass.token,f.id,pass.key,control.signal)}catch(e){if(control.signal.aborted||e.denied)e.stop=true;throw e}
 if(!signedInAs(pass.owner)){control.abort();throw Object.assign(Error(),{stop:true})}
 const blob=new Blob([plain],{type:x.file.mime})
 // A full disk: it can still be seen now.
 await keepMedia(pass.owner,x.id,blob).catch(()=>{})
 asked.add(x.id);if(!urls.has(x.id))urls.set(x.id,URL.createObjectURL(blob))
 told([x.id])
}
/** Starts after a copy was saved. Nobody waits for it, and closing the restore window doesn't stop it. */
export async function fill({token,key,history,extra}){
 running?.abort();const control=running=new AbortController(),mine=me.id
 const items=[...history.values()].flat().filter(r=>r.file).map(r=>({id:r.id,file:r.file,at:Date.parse(r.at)}))
 owner=mine;files=new Map([...files,...items.map(x=>[x.id,x.file])])
 pass={token,owner:mine,until:Date.now()+50*60000,key:await mediaKey(key)}
 await keepFiles(mine,[...files]).catch(()=>{})
 return more(items,control,extra)
}
async function more(items,control,extra){
 try{
  const [list,here]=await Promise.all([listDrive(pass.token,control.signal),mediaHere(pass.owner)]),inDrive=new Map(list.map(f=>[f.name,f]))
  let room=AUTO;const slow=thrifty()
  const queue=queueOf(items.filter(x=>{
   const size=Number(inDrive.get('m-'+x.file.local)?.size)
   if(here.has(x.id)||!(size>28&&size<BIGGEST)||VIDEO.test(x.file.mime)&&slow||size>room)return false
   room-=size;return true
  }))
  await drain(queue,x=>fetchOne(x,inDrive,control),()=>first)
  if(!control.signal.aborted)await extra?.(control.signal)
 }catch{}
}
/** Tapped before it was here: this one now, and the rest after it. Google may ask first, so call it straight from the tap. */
export async function fetchNow(row){
 const file=fileOf(row);if(!file||urls.has(row.id))return
 if(!(pass?.owner===me.id&&pass.until>Date.now())){
  // The tap still counts for a few seconds, so Google's window may open even if its file had to load first.
  if(!globalThis.google?.accounts?.oauth2)await loadGoogle()
  const mine=me.id,token=await authorizeDrive(clientId,driveHint(),new AbortController().signal).catch(e=>{throw e.blocked?Error('Tap it again to get it from your Google Drive.'):e}),credentials=await rpc('backup_key')
  if(!signedInAs(mine)||!credentials?.key)throw Error('Couldn’t open your backup. Try again in a while.')
  pass={token,owner:mine,until:Date.now()+50*60000,key:await mediaKey(credentials.key)}
 }
 const control=new AbortController(),inDrive=new Map((await listDrive(pass.token,control.signal)).map(f=>[f.name,f]))
 if(!inDrive.has('m-'+file.local))throw Error('This one isn’t in your Drive backup.')
 await fetchOne({id:row.id,file},inDrive,control)
 if(!running||running.signal.aborted){running=control;more([...files].filter(([id])=>!urls.has(id)).map(([id,f])=>({id,file:f,at:0})),control)}
}
export function dropMedia(){running?.abort();running=pass=null;for(const u of urls.values())URL.revokeObjectURL(u);urls.clear();asked.clear();files=new Map();owner=undefined;first=[]}
