// Meyouww as an app on the home screen, and calls that reach it while it is closed.
import {api,rpc,installed,remember} from './api.mjs'
import {$,btn,ib,icon,handle,note} from './ui.mjs'
const agent=navigator.userAgent
export const ios=/iP(hone|ad|od)/.test(agent)||(/Macintosh/.test(agent)&&navigator.maxTouchPoints>1)
export const android=/Android/.test(agent)
let prompt=null
const changed=new Set()
/** Tells you when installing becomes possible or is done. */
export const onInstall=fn=>{changed.add(fn);return ()=>changed.delete(fn)}
const tell=()=>{for(const fn of changed)fn()}
export function prepare(){
 addEventListener('beforeinstallprompt',e=>{e.preventDefault();prompt=e;tell()})
 addEventListener('appinstalled',()=>{
  prompt=null;tell();note('Installed. Open Meyouww from your home screen or apps.')
  // The installed app shares this browser's sign-in, so keep it.
  try{remember(true)}catch{}
 })
 navigator.serviceWorker?.register('/sw.js').catch(()=>{})
 if(installed())navigator.storage?.persist?.().catch(()=>{})
}
export async function install(){
 if(prompt){
  const p=prompt;prompt=null
  await p.prompt()
  const {outcome}=await p.userChoice.catch(()=>({}))
  if(outcome!=='accepted')prompt=p
  return tell()
 }
 const d=$('#getapp'),step=(n,s)=>'<li><b>'+n+'</b><span>'+s+'</span></li>'
 const steps=ios?[
  'Tap <strong>Share</strong> '+icon('share')+' in your browser’s toolbar.','Choose <strong>Add to Home Screen</strong>, then <strong>Add</strong>.','Open Meyouww from your home screen and sign in there once. It stays signed in.','Tap <strong>Turn on call alerts</strong> so calls reach you when it’s closed.']:
 android?['Open your browser’s menu '+icon('more')+'.','Choose <strong>Install app</strong> or <strong>Add to Home screen</strong>.','Open Meyouww from your home screen, then tap <strong>Turn on call alerts</strong>.']:
 ['In Chrome or Edge, select the install icon at the right of the address bar. In Safari on a Mac, choose <strong>File → Add to Dock</strong>.','Open Meyouww from your apps, then select <strong>Turn on call alerts</strong>.']
 d.innerHTML='<header class="row between"><h2>Install Meyouww</h2>'+ib('close','close','Close')+'</header><ol class="steps">'+steps.map((s,i)=>step(i+1,s)).join('')+'</ol>'+
  (ios?'<small>Call alerts need iOS 16.4 or later.</small>':'')
 handle(d,()=>d.close());if(!d.open)d.showModal()
}
const wanted='mw-call-alerts',able=()=>'serviceWorker' in navigator&&'PushManager' in window&&'Notification' in window
/** install: iPhones only allow alerts for the installed app · off · on · blocked · none */
export function alertState(){
 if(!able())return ios&&!installed()?'install':'none'
 if(Notification.permission==='denied')return 'blocked'
 return Notification.permission==='granted'&&localStorage.getItem(wanted)==='1'?'on':'off'
}
const bytes=t=>Uint8Array.from(atob(t.replace(/-/g,'+').replace(/_/g,'/')),c=>c.charCodeAt(0))
const text=b=>btoa(String.fromCharCode(...new Uint8Array(b))).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'')
const ready=()=>Promise.race([navigator.serviceWorker.ready,new Promise((_,no)=>setTimeout(()=>no(Error('Reload Meyouww and try again.')),9000))])
async function subscribe(){
 const worker=await ready(),{key}=await api('functions/v1/call-gateway',{push:'key'})
 if(!key)throw Error('Call alerts aren’t available right now.')
 let sub=await worker.pushManager.getSubscription()
 // A new server key makes the old subscription useless.
 if(sub&&sub.options?.applicationServerKey&&text(sub.options.applicationServerKey)!==key){await sub.unsubscribe();sub=null}
 sub||=await worker.pushManager.subscribe({userVisibleOnly:true,applicationServerKey:bytes(key)})
 await rpc('web_push',{op:'save',arg:{endpoint:sub.endpoint,p256dh:text(sub.getKey('p256dh')),auth:text(sub.getKey('auth'))}})
}
export async function alertsOn(){
 // Ask first, while this still counts as the person's own tap.
 const answer=await Notification.requestPermission()
 if(answer!=='granted')throw Error(answer==='denied'?'Allow notifications for Meyouww in your browser or phone settings, then try again.':'Call alerts stay off.')
 await subscribe()
 localStorage.setItem(wanted,'1');note('Calls will reach you here, even when Meyouww is closed.')
}
export async function alertsOff(){
 localStorage.removeItem(wanted)
 if(!able())return
 const sub=await (await ready()).pushManager.getSubscription()
 if(!sub)return
 await rpc('web_push',{op:'drop',arg:{endpoint:sub.endpoint}}).catch(()=>{})
 await sub.unsubscribe().catch(()=>{})
}
/** Browsers replace subscriptions now and then, so say where this one is each time the app opens. */
export function keepAlerts(){if(alertState()==='on')subscribe().catch(()=>{})}
/** The next person to sign in here must not get this person's calls. */
export async function leaveAlerts(){
 if(!able()||localStorage.getItem(wanted)!=='1')return
 await Promise.race([alertsOff(),new Promise(ok=>setTimeout(ok,1500))]).catch(()=>{})
}
export const quiet=()=>navigator.serviceWorker?.getRegistration().then(async r=>{for(const n of await r?.getNotifications({tag:'call'})||[])n.close()}).catch(()=>{})
export const alertWords={on:'Calls ring here, even when Meyouww is closed.',off:'Get voice and video calls here, even when Meyouww is closed.',
 blocked:'Notifications are blocked. Allow them for Meyouww in your browser or phone settings.',install:'On iPhone and iPad, install Meyouww first. Then it can alert you about calls.',none:'This browser can’t alert you about calls. They ring while Meyouww is open.'}
export const alertButton=()=>{const s=alertState();return s==='on'?btn('alerts-off','Turn off call alerts'):s==='off'?btn('alerts-on',icon('inbox')+' Turn on call alerts','primary'):s==='install'?btn('install',icon('download')+' Install Meyouww','primary'):''}
