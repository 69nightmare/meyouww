// Lets Meyouww be installed, and rings for calls while it is closed. It keeps no copy of the app, so an update
// is there the next time it opens. Only the offline page is stored.
const store='mw-offline-1',offline='/offline.html'
self.addEventListener('install',e=>e.waitUntil(caches.open(store).then(c=>c.addAll([offline,'/assets/icon-192.png'])).then(()=>self.skipWaiting())))
self.addEventListener('activate',e=>e.waitUntil((async()=>{
 for(const k of await caches.keys())if(k.startsWith('mw-offline-')&&k!==store)await caches.delete(k)
 await self.clients.claim()
})()))
self.addEventListener('fetch',e=>{
 const url=new URL(e.request.url)
 if(e.request.mode==='navigate')e.respondWith(fetch(e.request).catch(()=>caches.match(offline)))
 else if(url.origin===location.origin&&url.pathname==='/assets/icon-192.png')e.respondWith(fetch(e.request).catch(()=>caches.match(e.request)))
})
const apple=/iP(hone|ad|od)|Macintosh.*Safari/.test(navigator.userAgent)&&!/Chrome|Firefox/.test(navigator.userAgent)
const over=new Map()
const wait=ms=>new Promise(ok=>setTimeout(ok,ms))
const windows=()=>self.clients.matchAll({type:'window',includeUncontrolled:true})
async function ring(call){
 const type=call.video?'video call':'voice call'
 const show=quiet=>self.registration.showNotification(call.group?call.name+' started a group '+type:call.name,{
  body:call.group?'Tap to join':'Incoming '+type+' · tap to answer',tag:'call',renotify:!quiet,silent:quiet,requireInteraction:true,
  icon:'/assets/icon-192.png',badge:'/assets/badge.png',vibrate:quiet?undefined:[500,250,500,250,500],timestamp:Date.now(),data:{kind:'invite',room:call.room}})
 const watching=(await windows()).some(c=>c.visibilityState==='visible')
 for(const c of await windows())c.postMessage({type:'call'})
 // An open Meyouww rings by itself. Safari still wants every message to show something.
 if(watching&&!apple)return
 await show(watching)
 if(watching||apple)return
 // Ring again until someone answers, dismisses it, or the call ends.
 const until=Date.now()+Math.min(call.left,38000)
 while(Date.now()+4500<until){
  await wait(4500)
  if(over.has(call.room)||(await windows()).some(c=>c.visibilityState==='visible'))return
  if(!(await self.registration.getNotifications({tag:'call'})).some(n=>n.data?.room===call.room&&n.data.kind==='invite'))return
  await show(false)
 }
}
async function finish(call){
 over.set(call.room,Date.now())
 for(const [room,at] of over)if(Date.now()-at>120000)over.delete(room)
 for(const c of await windows())c.postMessage({type:'call'})
 const missed=call.kind==='missed',type=call.video?'video call':'voice call'
 if(!missed&&!apple){
  for(const n of await self.registration.getNotifications({tag:'call'}))if(n.data?.room===call.room)n.close()
  return
 }
 await self.registration.showNotification(call.name,{body:missed?'Missed '+(call.group?'group ':'')+type:'Answered on another device',tag:'call',silent:true,
  icon:'/assets/icon-192.png',badge:'/assets/badge.png',data:{kind:call.kind,room:call.room}})
 if(!missed){await wait(1500);for(const n of await self.registration.getNotifications({tag:'call'}))if(n.data?.room===call.room)n.close()}
}
self.addEventListener('push',e=>{
 let call=null
 try{call=e.data?.json()}catch{}
 if(!call?.room)return
 e.waitUntil(call.kind==='invite'?ring(call):finish(call))
})
self.addEventListener('notificationclick',e=>{
 e.notification.close()
 e.waitUntil((async()=>{
  const open=await windows(),here=open.find(c=>new URL(c.url).pathname==='/')||open[0]
  if(here){here.postMessage({type:'call'});try{return await here.focus()}catch{}}
  return self.clients.openWindow('/')
 })())
})
