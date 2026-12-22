import {me,rpc,clientId,signedInAs,driveHint} from './api.mjs'
import {$,btn,ib,esc,icon,handle,when} from './ui.mjs'
import {loadGoogle} from './google.mjs'
import {authorizeDrive,downloadManifest,openManifest,projectHistory,RestoreError} from './drive.mjs'
import {restoreRecent} from './transfer.mjs'

export function restoreDialog({phone,done}){
 const owner=me.id,controller=new AbortController(),signal=controller.signal
 const dialog=document.createElement('dialog')
 dialog.className='restore-dialog'
 dialog.setAttribute('aria-labelledby','restore-title')
 dialog.innerHTML='<header class="row between"><h2 id="restore-title">Restore chats</h2>'+ib('close','close','Close')+'</header>'+
  '<p>Bring your last 100 messages per chat and older pins to <strong>@'+esc(me.username)+'</strong> on this browser.</p>'+
  '<div class="restore-info"><strong>From your Android backup</strong><p>Google will ask for access to Meyouww’s private folder in Drive. Your phone can stay offline.</p></div>'+
  '<small>This saves an encrypted copy on this browser after sign-out. Photos and files stay on your phone.</small>'+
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
   status('Choose the Google account you use for Android backups.')
   let token=await authorizeDrive(clientId,driveHint(),signal)
   if(!valid())return
   status('Looking for your latest backup…')
   const blob=await downloadManifest(token,signal)
   token=null
   if(!valid())return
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
   status('Saving chats from '+when(manifest.createdAt)+'…')
   const report=await restoreRecent(owner,history,manifest.createdAt,signal,valid)
   if(!valid())return
   if(!report.count){
    status('You already have this history or a more recent copy. No chats were changed.')
    return
   }
   try{localStorage.setItem('mw-sync:'+owner,String(Date.now()))}catch{}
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
