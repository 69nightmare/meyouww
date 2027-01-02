// The person behind a chat: what you share, your calls, and what they may do on your phone.
import {rpc,run,check} from './api.mjs'
import {$,$$,esc,btn,ib,icon,face,avatar,empty,modal,sheet,note,opt,toggle,bondOf,guard} from './ui.mjs'
import {me} from './api.mjs'
import {mediaUrl,fileOf} from './media.mjs'
import {startCall} from './calls.mjs'
import {timeTogether,bars,facts,length} from './together.mjs'
const row=(act,i,label,more='')=>'<button type="button" class="line-row" data-act="'+act+'">'+icon(i)+'<span class="grow">'+label+'</span>'+more+icon('next')+'</button>'
const disc=(act,i,label,on)=>'<button type="button" class="round-one" data-act="'+act+'"'+(on==null?'':' aria-pressed="'+on+'"')+'><i>'+icon(i)+'</i><span>'+label+'</span></button>'
const pictureIn=r=>{const o=r.content,f=fileOf(r);return f&&/^image/.test(f.mime)?mediaUrl(r.id)||(/^data:image\/jpeg;base64,/.test(o.photo||'')?o.photo:''):/^data:image\/(jpeg|png|webp);base64,/.test(o.photo||'')?o.photo:''}
const linksIn=r=>String(r.content.text||'').match(/https?:\/\/[^\s<>"']+/g)||[]
/** Everything about the chat that is open: pictures, calls, search, and the way to what you allow each other. */
export function about(p,{name,self,rows,go,find,jump,pinned,pinChat}){
 const shared=rows.filter(r=>pictureIn(r)).reverse(),links=rows.filter(r=>linksIn(r).length).reverse(),bond=bondOf(p)
 const strip=shared.slice(0,4).map(r=>'<button type="button" data-act="show:'+r.id+'" aria-label="Shared picture"><img alt="" src="'+esc(pictureIn(r))+'"></button>').join('')
 modal('About','<div class="about"><div class="who">'+(self?'<span class="avatar notes" data-tone="butter">'+icon('draw')+'</span>':face(p))+'<h2>'+esc(name)+'</h2><p>'+(self?'Only you':p.group?p.members.length+' members':'@'+esc(p.username)+(bond?' · '+esc(bond):''))+'</p></div>'+
  '<div class="rounds">'+(self?'':disc('voice','calls','Call')+disc('video','video','Video'))+disc('find','search','Search')+disc('pinchat','pin',pinned?'Unpin':'Pin',!!pinned)+'</div>'+
  '<div class="shared"><header class="row between"><h3>Photos and links</h3>'+(shared.length||links.length?btn('all','See all','plain'):'')+'</header>'+(strip?'<div class="strip">'+strip+'</div>':empty(links.length?links.length+(links.length===1?' link':' links')+' in this chat':'Nothing shared here yet.'))+'</div>'+
  (self?'':'<div class="lines">'+(p.group?'':row('together','together','Time together','<span class="tg-hours"></span>'))+row('calls','clock','Call history')+(p.group?'':row('bond','hearts','Relationship and permissions'))+'</div>')+'</div>',
  (a,id)=>{
   if(a==='voice'||a==='video'){sheet.close();return startCall(p,a==='video')}
   if(a==='find'){sheet.close();return find()}
   if(a==='pinchat'){pinChat(!pinned);sheet.close();return note(pinned?'Unpinned':'Pinned to the top on this browser')}
   if(a==='calls')return callsWith(p,name,startCall)
   if(a==='bond')return bondSheet(p,{go})
   if(a==='together')return timeTogether(p)
   if(a==='show'){sheet.close();return jump(id)}
   if(a==='all')return modal('Shared with '+name,(shared.length?'<div class="strip all">'+shared.map(r=>'<button type="button" data-act="show:'+r.id+'" aria-label="Shared picture"><img alt="" loading="lazy" src="'+esc(pictureIn(r))+'"></button>').join('')+'</div>':'')+
    (links.length?'<h3>Links</h3><div class="lines">'+links.flatMap(r=>linksIn(r).map(l=>'<a class="line-row" target="_blank" rel="noopener noreferrer" href="'+esc(l)+'">'+icon('share')+'<span class="grow">'+esc(l.replace(/^https?:\/\//,''))+'</span></a>')).join('')+'</div>':''),(_,id)=>{sheet.close();jump(id)},null,'fullpage')
  },null,'fullpage')
 if(!self&&!p.group)rpc('together_all').then(r=>{const one=r?.friends?.find(f=>f.id===p.id),at=$('.tg-hours',sheet);if(at&&one?.seconds)at.textContent=length(one.seconds*1000)}).catch(()=>{})
}
// Calls
const spell=s=>{s=Number(s)||0;return s<60?s+' s':s<3600?Math.round(s/60)+' min':Math.floor(s/3600)+' h '+Math.round(s%3600/60)+' min'}
const kind=c=>c.video?'video call':'voice call',big=s=>s[0].toUpperCase()+s.slice(1)
const missed=c=>c.state==='missed'&&!c.outgoing
const ended=c=>c.seconds>0?spell(c.seconds):c.outgoing&&c.state==='missed'?'No answer':{missed:'',declined:'Declined',busy:'Busy',cancelled:'Cancelled',failed:'Failed'}[c.state]??''
/** The calls with this person or group, oldest first, as rows that stand between the messages. */
export async function pastCalls(p){
 const r=await rpc('call_command',{op:'history',room_id:null,peer:p.id,arg:{group:!!p.group}})
 return (r?.items||[]).map(c=>({id:'call-'+c.id,at:c.created,by:null,content:{},call:c})).reverse()
}
/** One quiet line in the chat. The newest one can be called again. */
export const callLine=(c,last)=>'<div class="call-line'+(missed(c)?' missed':'')+'"><button type="button" class="plain" data-act="calls" aria-label="Call history">'+icon(c.video?'video':'calls')+esc(missed(c)?'Missed '+kind(c):big(kind(c))+(ended(c)?', '+ended(c).toLowerCase():''))+'</button>'+(last?btn('callagain'+(c.video?':video':''),c.outgoing?'Call again':'Call back','plain'):'')+'</div>'
export async function callsWith(p,name){
 const list=(await pastCalls(p)).reverse().map(x=>x.call);let only=false
 // How long you have talked: in all and by month, as on the phone.
 const t=await rpc('call_times',{p_peer:p.id,p_group:!!p.group,p_zone:Intl.DateTimeFormat().resolvedOptions().timeZone}).catch(()=>null),talked=s=>length(s*1000)
 const sum=t?.status==='ok'&&t.seconds?'<section class="tg-talked" data-tone="pink"><strong class="tg-sum">'+talked(t.seconds)+'</strong><span>on calls together</span>'+
  bars(t.months.map(([m,s],i)=>{const d=new Date(m+'-15T12:00');return [d.toLocaleDateString([],{month:'short'}),s,d.toLocaleDateString([],{month:'long'})+', '+talked(s),i===t.months.length-1]}))+
  facts([[talked(t.months.at(-1)[1]),'This month'],[talked(t.longest),'Longest call'],[t.voice+t.video,'Calls']])+'</section>':''
 const clock=new Intl.DateTimeFormat([],{hour:'numeric',minute:'2-digit'}),today=new Date(),before=new Date();before.setDate(today.getDate()-1)
 const day=d=>d.toDateString()===today.toDateString()?'Today':d.toDateString()===before.toDateString()?'Yesterday':d.toLocaleDateString([],{weekday:'long',day:'numeric',month:'long'})
 const body=()=>{
  const days=new Map()
  for(const c of list)if(!only||missed(c)){const k=day(new Date(c.created));days.set(k,[...days.get(k)||[],c])}
  return [...days].map(([k,l])=>'<section><h3>'+esc(k)+'</h3><div class="lines">'+l.map(c=>'<div class="line-row'+(missed(c)?' missed':'')+'">'+icon(c.outgoing?'callOut':'callIn').replace('aria-hidden="true"','role="img" aria-label="'+(c.outgoing?'Outgoing':'Incoming')+'"')+'<span class="grow"><strong>'+(missed(c)?'Missed '+kind(c):big(kind(c)))+'</strong><small>'+clock.format(new Date(c.created))+(ended(c)?' · '+ended(c):'')+'</small></span>'+ib(c.video?'video':'voice',c.video?'video':'calls',(c.video?'Video call ':'Call ')+name)+'</div>').join('')+'</div></section>').join('')||empty(only?'No missed calls.':'No calls yet.')
 }
 modal('Calls with '+name,sum+'<div class="segments" role="group" aria-label="Show">'+btn('all','All')+btn('missed','Missed')+'</div><div class="calls-list"></div>',a=>{
  if(a==='all'||a==='missed'){only=a==='missed';return draw()}
  sheet.close();return startCall(p,a==='video')
 },null,'fullpage')
 const draw=()=>{$('.calls-list',sheet).innerHTML=body();for(const b of $$('.segments button',sheet))b.setAttribute('aria-pressed',String((b.dataset.act==='missed')===only))}
 draw()
}
// What they may do on your phone: four switches, each saved at once.
const may=p=>[
 ['wallpaper','wallpaper','blue','Wallpaper',p.level==='partner'?'Change it without asking':'Send one, you say yes',v=>p.level==='partner'?v.wallpaper_mode==='auto':v.wallpaper_mode==='ask',on=>({wallpaper_mode:p.level==='partner'?(on?'auto':'ask'):on?'ask':'never'})],
 ['alarm','alarms','peach','Alarms',p.level!=='friend'?'Set one, you can remove it':'Ask to set one',v=>p.level!=='friend'?v.alarm_auto:v.alarm_requests,on=>p.level!=='friend'?{alarm_auto:on}:{alarm_requests:on}],
 ['reminder','calendar','mint','Reminders','Suggest them for your calendar',v=>v.reminder_suggestions,on=>({reminder_suggestions:on})],
 ['sound','sound','lilac','Phone sound',p.level==='partner'?'Switch to ring, vibrate or mute':'For your girlfriend or boyfriend',v=>p.level==='partner'&&v.ringer_allowed,on=>({ringer_allowed:on})]]
async function save(p,v,changes){
 const saved=await rpc('update_contact_permissions',{p_contact:p.id,p_changes:changes,p_expected_version:v.version})
 if(saved.status==='needs_notifications')throw Error('Turn on Meyouww notifications on your phone first.')
 if(saved.status==='conflict')throw Error('These changed on your phone. Open them again.')
 check(saved)
}
const allowedNow=async p=>{const r=await rpc('get_contact_permissions',{p_contact:p.id});if(!r.permissions)throw Error('Couldn’t load these permissions.');return r.permissions}
export const bond=(p,more)=>bondSheet(p,more)
async function bondSheet(p,{go}){
 let v=await allowedNow(p);const name=p.display_name
 modal('You and '+name,'<div class="bond-sheet"><div class="pair">'+avatar(me)+avatar(p)+'</div><h2>You and '+esc(name)+'</h2><p>'+esc(bondOf(p)||'Friends')+'</p><h3>On your phone, '+esc(name)+' can</h3><div class="lines">'+
  may(p).map(([k,i,tone,title,words,read])=>{const shut=k==='sound'&&p.level!=='partner';return '<label class="line-row may"><span class="coin" data-tone="'+tone+'">'+icon(shut?'lock':i)+'</span><span class="grow"><strong>'+title+'</strong><small>'+words+'</small></span><input type="checkbox" role="switch" name="'+k+'"'+(read(v)?' checked':'')+(shut?' disabled':'')+'></label>'}).join('')+
  '</div><p class="same">'+esc(name)+' has the same switches for you.</p>'+btn('allow','More settings')+btn('relation','Change relationship')+'</div>',
  a=>a==='allow'?permissions(p):a==='relation'?friendSheet(p,{go,refresh:()=>go('people')}):0,null,'rise bond')
 const box=$('.bond-sheet .lines',sheet)
 box.onchange=e=>guard(async()=>{
  const input=e.target,[,,,title,,,change]=may(p).find(x=>x[0]===input.name);input.disabled=true
  try{await save(p,v,change(input.checked));v=await allowedNow(p);note(title+(input.checked?' is on':' is off')+' for '+name)}catch(err){input.checked=!input.checked;v=await allowedNow(p).catch(()=>v);throw err}finally{input.disabled=false}
 })
}
/** The person's own page: your relationship, and the ways out of it. */
export function friendSheet(p,{go,refresh}){
 const inv=p.invite,apply=async(name,args)=>{await run(name,args);refresh()}
 modal(p.display_name,'<p>@'+esc(p.username)+' · '+esc(p.label||p.level.replace('_',' '))+'</p><div class="row">'+btn('voice',icon('calls')+' Call')+btn('video',icon('video')+' Video')+'</div>'+
  (inv?'<p>'+esc(inv.label||inv.level)+' invite</p><div class="row">'+(inv.direction==='in'?btn('accept','Accept')+btn('decline','Decline'):btn('cancel','Cancel invite'))+'</div>':
  '<form><label>Relationship<select name="relation"><option value="best_friend">Best friend</option><option value="girlfriend">Girlfriend</option><option value="boyfriend">Boyfriend</option></select></label><button>Send invitation</button></form>')+
  (p.level==='partner'?'<div class="row">Ringer '+['ring','vibrate','mute'].map(m=>btn('ring:'+m,m)).join('')+'</div>':'')+
  btn('allow',icon('lock')+' What '+esc(p.display_name)+' may do on my phone')+btn('wallpaper',icon('photo')+' Send a wallpaper')+btn('together',icon('hearts')+' Time together')+
  (p.level!=='friend'?btn('friend','Go back to just friends','plain'):'')+
  '<div class="row">'+btn('remove','Remove friend')+btn('block','Block','plain')+'</div>',
  (op,param)=>{
   if(['voice','video'].includes(op)){sheet.close();return startCall(p,op==='video')}
   if(op==='allow')return permissions(p)
   if(op==='together')return timeTogether(p)
   if(op==='wallpaper')return go('draw',p.id)
   if(op==='friend'){if(confirm('Go back to just friends with '+p.display_name+'? Automatic permissions turn off.'))return apply('set_relationship_level',{p_user:p.id,p_level:'friend',p_label:null});return}
   if(op==='ring')return apply('set_ringer',{p_recipient:p.id,p_mode:param})
   if(['remove','block'].includes(op)){if(confirm((op==='block'?'Block ':'Remove ')+p.display_name+'?'))return apply(op==='block'?'block_user':'remove_friend',{p_user:p.id});return}
   if(op==='cancel')return apply('cancel_relationship_invite',{p_request_id:inv.id})
   return apply('respond_relationship_invite',{p_request_id:inv.id,p_accept:op==='accept'})
  },d=>{const value=d.get('relation'),best=value==='best_friend';return apply('send_relationship_invite',{p_user:p.id,p_level:best?value:'partner',p_label:best?null:value})})
}
// The same switches as Android's "What they may do on my phone".
const allowed=[['wallpaper_lock','Change my lock screen'],['wallpaper_home','Change my home screen'],['doodle_wallpapers','Send doodle wallpapers'],['receipts','See when a wallpaper is applied'],['alarm_requests','Ask to set alarms'],['alarm_auto','Set alarms by themselves'],['reminder_suggestions','Suggest reminders'],['ringer_allowed','Switch my phone to ring, vibrate or mute'],['share_screen_specs','See my screen size for previews']]
async function permissions(p){
 const v=await allowedNow(p)
 const near={alarm_auto:p.level!=='friend',ringer_allowed:p.level==='partner'},rows=allowed.filter(([k])=>near[k]!==false)
 const modes=[['ask','Ask me every time'],...(p.level==='partner'?[['auto','Put it on automatically']]:[]),...(v.wallpaper_mode==='paused'?[['paused','Paused']]:[]),['never','Never allow']]
 modal('What '+p.display_name+' may do','<form><p>These apply on your phone with the Android app.</p><label>When they send a wallpaper<select name="wallpaper_mode">'+modes.map(([k,l])=>opt(k,l,v.wallpaper_mode===k)).join('')+'</select></label>'+
  rows.map(([k,label])=>toggle(k,label,v[k])).join('')+'<label>Wallpapers a day, at most<input type="number" name="wallpaper_daily_limit" min="1" max="20" required value="'+v.wallpaper_daily_limit+'"></label><button class="primary">Save</button></form>',null,async f=>{
   const changes={}
   if(f.get('wallpaper_mode')!==v.wallpaper_mode)changes.wallpaper_mode=f.get('wallpaper_mode')
   if(+f.get('wallpaper_daily_limit')!==v.wallpaper_daily_limit)changes.wallpaper_daily_limit=+f.get('wallpaper_daily_limit')
   for(const [k] of rows)if(!!f.get(k)!==!!v[k])changes[k]=!!f.get(k)
   if(Object.keys(changes).length)await save(p,v,changes)
   sheet.close();note('Saved')
  })
}
