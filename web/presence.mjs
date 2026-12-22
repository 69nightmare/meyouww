// Online, last seen and typing, shared with the Android app. Friends only.
import {rpc} from './api.mjs'
let chat=null,typedAt=0,sent=0
const beat=typing=>{sent=Date.now();return rpc('set_presence',{p_open_chat:chat,p_typing:!!typing&&!!chat}).catch(()=>{})}
export function heartbeat(){
 const tick=()=>{if(!document.hidden&&Date.now()-sent>20000)beat(false)}
 beat(false);setInterval(tick,25000)
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)beat(false)})
}
/** Which conversation is on screen (null: none). */
export function looking(id){if(id===chat)return;chat=id;if(!document.hidden)beat(false)}
export function typing(){if(!chat||Date.now()-typedAt<3500)return;typedAt=Date.now();beat(true)}
export const presence=async id=>{const r=await rpc('peer_presence',{p_user:id}).catch(()=>null);return r?.status==='ok'?r:null}
export function lastSeen(at){
 const d=new Date(at),mins=Math.round((Date.now()-d)/60000)
 if(!at||!Number.isFinite(mins))return ''
 if(mins<60)return 'Last seen '+Math.max(1,mins)+' min ago'
 const today=d.toDateString()===new Date().toDateString()
 return 'Last seen '+d.toLocaleString([],today?{hour:'numeric',minute:'2-digit'}:{month:'short',day:'numeric',hour:'numeric',minute:'2-digit'})
}
/** Marks every [data-person] inside root that is online now. */
export async function markOnline(root,people){
 const list=people.slice(0,24)
 for(let i=0;i<list.length;i+=6)await Promise.all(list.slice(i,i+6).map(async p=>{
  const r=await presence(p.id)
  if(r&&root.isConnected)for(const el of root.querySelectorAll('[data-person="'+p.id+'"]'))el.classList.toggle('is-online',!!r.online)
 }))
}
