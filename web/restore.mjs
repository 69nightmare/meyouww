import {me,rpc,clientId,signedInAs,driveHint} from './api.mjs'
import {$,btn,ib,esc,icon,handle,when} from './ui.mjs'
import {loadGoogle} from './google.mjs'
import {authorizeDrive,downloadManifest,openManifest,projectHistory,fetchPhotos,fetchWallpapers,listDrive,uploadDrive,deleteDrive,isManifest,manifestName,RestoreError} from './drive.mjs'
import {restoreRecent,keptWallpaper} from './transfer.mjs'
import {saveWallpaper} from './walls.mjs'
import {mergeBackup,sealBackup,sealBytes} from './backup.mjs'
import {openBox} from './boxes.mjs'

/** Asks Google for the private folder, then keeps the newest backup on this browser. Nothing if it was called off. */
async function pull({owner,signal,valid,status}){
 status('Choose the Google account you use for Android backups.')
 let token=await authorizeDrive(clientId,driveHint(),signal)
 if(!valid())return
 status('Looking for your latest backup…')
 const blob=await downloadManifest(token,signal)
 status('Checking the backup on this browser…')
 const [credentials,friends,groups,blocked]=await Promise.all([
  rpc('backup_key'),rpc('list_friends'),rpc('list_my_groups'),rpc('list_blocked')])
 if(!valid())return
 if(credentials?.status==='rate_limited')throw new RestoreError('Too many restore attempts. Please try again in an hour.')
 const manifest=await openManifest(blob,credentials?.key,owner)
 const allow=new Set([owner,...friends.map(f=>f.id),...groups.map(g=>g.group_id)])
 const excluded=new Set(blocked.map(p=>(p.user||p).id))
 const history=projectHistory(manifest,owner,allow,excluded)
 if(!valid())return
 status('Bringing back photos…')
 await fetchPhotos(token,credentials.key,history,signal,(n,all)=>{if(valid())status('Bringing back photos '+n+' of '+all+'…')})
 // Wallpapers are extra: never let them stop the chats from coming back.
 await fetchWallpapers(token,credentials.key,signal,async(id,blob)=>{if(valid()&&!await keptWallpaper(owner,id))await saveWallpaper(owner,id,blob)}).catch(e=>{if(signal.aborted)throw e})
 token=null
 if(!valid())return
 status('Saving chats from '+when(manifest.createdAt)+'…')
 const report=await restoreRecent(owner,history,manifest.createdAt,signal,valid)
 trouble=''
 if(!valid())return
 if(report.count)try{localStorage.setItem('mw-sync:'+owner,String(Date.now()))}catch{}
 return report
}

let auto,trouble=''
/** What Profile says about the chats on this browser. The automatic sync itself says nothing. */
export function copyNote(){
 const at=Number(localStorage.getItem('mw-sync:'+me.id))
 return trouble||(at?'Chats on this browser · copied '+when(at):'No earlier chats on this browser yet.')
}
/**
 * After signing in, chats come back without a question. Browsers only let Google open its window
 * from a click, so it starts now if the sign-in click still counts, or else on the next click.
 * `free` says whether a click may be used: never one that starts a call or leaves the page.
 */
export async function syncFromDrive({free,done}){
 if(auto)return
 const owner=me.id,controller=auto=new AbortController(),signal=controller.signal
 const valid=()=>!signal.aborted&&signedInAs(owner)
 let blocked=0
 const finish=()=>{if(auto===controller)auto=null}
 const wait=()=>addEventListener('click',click,{capture:true,signal})
 function click(e){
  if(!valid()||e.button||!free(e.target.closest?.('[data-act]')?.dataset.act||''))return
  removeEventListener('click',click,true)
  run()
 }
 async function run(){
  const timeout=setTimeout(()=>controller.abort(),180000)
  try{
   trouble=''
   const report=await pull({owner,signal,valid,status(){}})
   if(report)await done(report)
   finish()
  }catch(error){
   if(!valid())return finish()
   if(error.blocked&&!blocked++)return wait()
   finish()
   // Told in Profile, next to the buttons that help.
   trouble=error instanceof RestoreError?error.message:'Couldn’t sync your chats. Try Restore.'
  }finally{clearTimeout(timeout)}
 }
 try{await loadGoogle()}catch{return finish()}
 if(!valid())return finish()
 if(navigator.userActivation?.isActive)run()
 else wait()
}
/** The person is restoring by hand, so the automatic one steps aside. */
export function stopAutoSync(){auto?.abort();auto=null}

export function restoreDialog({phone,done}){
 stopAutoSync()
 const owner=me.id,controller=new AbortController(),signal=controller.signal
 const dialog=document.createElement('dialog')
 dialog.className='restore-dialog'
 dialog.setAttribute('aria-labelledby','restore-title')
 dialog.innerHTML='<header class="row between"><h2 id="restore-title">Restore chats</h2>'+ib('close','close','Close')+'</header>'+
  '<p>Bring your last 100 messages per chat and older pins to <strong>@'+esc(me.username)+'</strong> on this browser.</p>'+
  '<div class="restore-info"><strong>From your Android backup</strong><p>Google will ask for access to Meyouww’s private folder in Drive. Your phone can stay offline.</p></div>'+
  '<small>This keeps an encrypted copy on this browser after sign-out, with your latest photos and voice notes. Videos and documents stay on your phone.</small>'+
  '<div role="status" class="restore-status" hidden></div>'+
  btn('restore','Restore from Google Drive','primary')+btn('phone',icon('qr')+' Sync from Android instead')+
  btn('close','Not now','plain')
 document.body.append(dialog)
 const submit=$('[data-act=restore]',dialog),scan=$('[data-act=phone]',dialog),message=$('.restore-status',dialog)
 const status=s=>{message.hidden=false;message.textContent=s}
 const valid=()=>dialog.open&&!signal.aborted&&signedInAs(owner)
 const stop=()=>controller.abort()
 const exit=()=>{stop();dialog.close()}
 dialog.addEventListener('close',()=>{
  stop()
  removeEventListener('pagehide',exit)
  dialog.remove()
 },{once:true})
 addEventListener('pagehide',exit,{once:true})
 dialog.showModal()
 submit.disabled=true
 function prepare(){
  loadGoogle().then(()=>{if(valid())submit.disabled=false}).catch(()=>{
   if(!valid())return
   status('Google couldn’t load. Check your connection and try again.')
   submit.disabled=false
  })
 }
 prepare()
 handle(dialog,async action=>{
  if(action==='close')return exit()
  if(action==='phone'){exit();return phone()}
  if(!valid())return
  if(!globalThis.google?.accounts?.oauth2){
   status('Loading Google…')
   try{await loadGoogle();status('Select Restore from Google Drive to continue.')}
   catch{status('Couldn’t load Google. Reload this page or use your phone.')}
   return
  }
  scan.disabled=true
  const timeout=setTimeout(stop,180000)
  try{
   const report=await pull({owner,signal,valid,status})
   if(!report)return
   if(!report.count){
    status('You already have this history or a more recent copy. No chats were changed.')
    return
   }
   exit()
   await done(report)
  }catch(error){
   if(dialog.open)status(signal.aborted?'Restore timed out. Close this window and try again.':
    error instanceof RestoreError?error.message:error.name==='QuotaExceededError'?'Free up browser storage before trying again.':
    'Couldn’t restore chats. Check your connection and browser storage, then retry.')
  }finally{
   clearTimeout(timeout)
   scan.disabled=false
   if(signal.aborted&&dialog.open)submit.hidden=true
  }
 })
}

const lastBackup=()=>Number(localStorage.getItem('mw-backup:'+me.id))||0
export const backupNote=()=>lastBackup()?'Last saved from this browser · '+when(lastBackup()):'Not saved from this browser yet.'
/** Everything this browser can read, added to the same Drive backup the phone uses. */
export function backupDialog({key,friends,groups,done}){
 const owner=me.id,controller=new AbortController(),signal=controller.signal
 const dialog=document.createElement('dialog')
 dialog.className='restore-dialog'
 dialog.setAttribute('aria-labelledby','backup-title')
 dialog.innerHTML='<header class="row between"><h2 id="backup-title">Back up chats</h2>'+ib('close','close','Close')+'</header>'+
  '<p>Save your chats, photos and drawings to a private Meyouww folder in <strong>your own Google Drive</strong>.</p>'+
  '<div class="restore-info"><strong>One backup for phone and web</strong><p>This adds web messages to your phone’s backup. Nothing already there is replaced. Choose the Google account you use on Android.</p></div>'+
  '<small>Locked on this device first. Google can’t read it. My notes aren’t included.</small>'+
  '<div role="status" class="restore-status" hidden></div>'+btn('save',icon('download')+' Back up to Google Drive','primary')+btn('close','Not now','plain')
 document.body.append(dialog)
 const submit=$('[data-act=save]',dialog),message=$('.restore-status',dialog)
 const status=s=>{message.hidden=false;message.textContent=s}
 const valid=()=>dialog.open&&!signal.aborted&&signedInAs(owner)
 const exit=()=>{controller.abort();dialog.close()}
 dialog.addEventListener('close',()=>{controller.abort();dialog.remove()},{once:true})
 dialog.showModal();submit.disabled=true
 const ready=()=>loadGoogle().then(()=>{submit.disabled=false},()=>{status('Google couldn’t load. Check your connection and try again.');submit.disabled=false})
 ready()
 async function room(p){
  const group=!!p.group
  const [r,opened]=await Promise.all([rpc('web_chat',{op:'read',peer:p.id,is_group:group,arg:{device:key.device}}),group?null:rpc('open_conversation',{p_user:p.id})])
  const chat=group?p.id:opened?.conversation_id
  if(!chat)return null
  const rows=[]
  for(const row of r.rows||[]){
   const content=await openBox(row,key.secret).catch(()=>null)
   if(content)rows.push({...row,content})
  }
  return {chat,peer:p.id,name:p.display_name,group,rows,removed:r.removed||[]}
 }
 handle(dialog,async action=>{
  if(action==='close')return exit()
  if(!valid())return
  if(!globalThis.google?.accounts?.oauth2)return ready()
  const timeout=setTimeout(()=>controller.abort(),240000)
  try{
   status('Choose the Google account you use for backups.')
   const token=await authorizeDrive(clientId,driveHint(),signal)
   status('Looking at your current backup…')
   const [before,credentials]=await Promise.all([listDrive(token,signal),rpc('backup_key')])
   if(credentials?.status==='rate_limited')throw new RestoreError('Too many attempts. Please try again in an hour.')
   const manifests=before.filter(isManifest)
   // A backup that can't be read is never replaced.
   const old=manifests.length?await openManifest(await downloadManifest(token,signal),credentials?.key,owner):null
   status('Gathering your chats…')
   const rooms=[],people=[...friends,...groups]
   for(let i=0;i<people.length;i+=4)rooms.push(...(await Promise.all(people.slice(i,i+4).map(room))).filter(Boolean))
   if(!valid())return
   const {manifest,files,added,updated}=mergeBackup(old,owner,rooms)
   const have=new Set(before.map(f=>f.name)),missing=files.filter(f=>!have.has('m-'+f.name))
   if(added||updated||!old){
    for(const [i,f] of missing.entries()){status('Saving photos '+(i+1)+' of '+missing.length+'…');await uploadDrive(token,'m-'+f.name,await sealBytes(f.bytes,credentials.key),signal)}
    status('Saving your chats…')
    const saved=await uploadDrive(token,manifestName,await sealBackup(manifest,credentials.key),signal)
    // The phone may have finished its own backup meanwhile. Then its copy stays and ours goes.
    const known=new Set([...manifests.map(f=>f.id),saved.id]),after=(await listDrive(token,signal)).filter(isManifest)
    if(!after.some(f=>f.id===saved.id))throw new RestoreError('Couldn’t confirm the backup. Your previous backup is unchanged.')
    if(after.some(f=>!known.has(f.id))){await deleteDrive(token,saved.id,signal);throw new RestoreError('Your phone just saved a backup too. Try again to add your web messages.')}
    for(const f of manifests)await deleteDrive(token,f.id,signal).catch(()=>{})
   }
   try{localStorage.setItem('mw-backup:'+owner,String(Date.now()))}catch{}
   exit();done(added?added+' new message'+(added===1?'':'s')+' saved to your Drive.':'Your Drive backup is up to date.')
  }catch(error){
   if(dialog.open)status(signal.aborted?'Backup timed out. Your previous backup is unchanged.':error instanceof RestoreError?error.message:'Couldn’t finish the backup. Your previous backup is unchanged. Check your connection and retry.')
   if(signal.aborted)submit.hidden=true
  }finally{clearTimeout(timeout)}
 })
}
