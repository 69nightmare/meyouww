import {me,rpc,run} from './api.mjs'
import {$,btn,ib,choices,esc,empty,form,guard,handle,modal,note,opt,page,sheet,title,toggle,when} from './ui.mjs'
const pad=n=>String(n).padStart(2,'0')
const date=d=>[d.getFullYear(),pad(d.getMonth()+1),pad(d.getDate())].join('-')
const local=s=>new Date(s+'T12:00:00')
const shift=(s,n)=>{const d=local(s);d.setDate(d.getDate()+n);return date(d)}
const days=['Mon','Tue','Wed','Thu','Fri','Sat','Sun']
function zoned(d,timeZone){
 const fields=new Intl.DateTimeFormat('en-GB',{timeZone,year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',hourCycle:'h23'}).formatToParts(d)
 const v=Object.fromEntries(fields.map(p=>[p.type,p.value]))
 return v.year+'-'+v.month+'-'+v.day+'T'+v.hour+':'+v.minute
}
function eventDate(e){return e.all_day?e.local_date:date(new Date(e.starts_at))}
// Use the same local-day rules here and in the full calendar.
export async function week(){
 const today=date(new Date()),monday=shift(today,-((local(today).getDay()+6)%7))
 const dates=days.map((label,i)=>({label,key:shift(monday,i)}))
 const items=await rpc('list_events',{p_from:monday,p_to:dates[6].key}).catch(()=>null)
 const events=key=>items?.filter(e=>eventDate(e)===key)||[]
 const strip=dates.map(({label,key})=>{
  const day=local(key),current=key===today,has=events(key).length
  const accessible=day.toLocaleDateString([],{dateStyle:'full'})+(has?', with events':'')
  return '<button data-act="calendar:'+key+'" aria-label="'+esc(accessible)+'" '+(current?'aria-current="date" ':'')+'class="'+(has?'planned':'')+'">'+label+'<b>'+day.getDate()+'</b></button>'
 }).join('')
 const agenda=events(today).sort((a,b)=>Number(b.all_day)-Number(a.all_day)||Date.parse(a.starts_at)-Date.parse(b.starts_at))
 const plans=agenda.slice(0,3).map(e=>{
  const time=e.all_day?'All day':new Date(e.starts_at).toLocaleTimeString([],{hour:'numeric',minute:'2-digit'})
  return btn('calendar:'+today,'<time>'+esc(time)+'</time><strong>'+esc(e.title)+'</strong>','plan')
 }).join('')
 return '<div class="week">'+strip+'</div><div class="agenda">'+
  (plans||'<p>'+(items?'No plans for today.':'Couldn’t load your plans.')+'</p>')+
  btn('calendar:'+today,agenda.length>3?'See all '+agenda.length+' events':'Open calendar','plain')+'</div>'
}
export async function planner({friends,alive,remind},cycle,day){
 const today=date(new Date())
 let picked=(!cycle&&/^\d{4}-\d{2}-\d{2}$/.test(day))?day:today,owner=null,seq=0
 const zone=cycle?null:await rpc('web_timezone')
 async function show(){
  const request=++seq
  const d=local(picked),start=picked.slice(0,7)+'-01',end=date(new Date(d.getFullYear(),d.getMonth()+1,0))
  const [info,shared]=cycle?await Promise.all([rpc('cycle_get',{p_owner:owner}),rpc('cycle_shared_with_me')]):[await rpc('list_events',{p_from:start,p_to:end}),[]]
  if(!alive()||seq!==request)return
  if(info.status==='not_shared'){owner=null;return show()}
  const marked=new Set(cycle?info.days.map(x=>x.day):info.map(eventDate))
  let next
  if(cycle&&info.days.length){
   let last=info.days.at(-1).day
   while(marked.has(shift(last,-1)))last=shift(last,-1)
   next=shift(last,info.cycle_days)
  }
  const can=!cycle||info.mine||info.partner_edits
  const head=d.toLocaleDateString([],{month:'long',year:'numeric'})
  const grid=days.map(s=>'<b>'+s+'</b>').join('')+'<span></span>'.repeat((local(start).getDay()+6)%7)+
   Array.from({length:local(end).getDate()},(_,i)=>{
    const s=shift(start,i),on=marked.has(s)
    return '<button type="button" data-act="day:'+s+'" aria-label="'+s+(on?(cycle?' logged':' with events'):'')+'" class="'+
     (s===today?'today ':'')+(on?(cycle?'period ':'has-event '):'')+(s===picked&&!cycle?'chosen':'')+'" '+(cycle&&(!can||s>today||s<shift(today,-730))?'disabled':'')+'>'+(i+1)+'</button>'
   }).join('')
  const chosen=cycle?[]:info.filter(e=>eventDate(e)===picked)
  const details=cycle?
   '<h2>'+esc(info.mine?'My cycle':info.owner.display_name)+'</h2><p>'+esc(info.mine?(info.shared_with?'Shared with '+info.shared_with.display_name+(info.partner_edits?' · Can edit':' · View only'):'Only you can see this'):(can?'Shared with editing':'View only'))+'</p>'+
   '<div class="paper"><h3>'+info.cycle_days+' day cycle</h3><p>'+info.period_days+' period days</p>'+(next?'<p>Next start estimate<br><strong>'+local(next).toLocaleDateString([],{dateStyle:'long'})+'</strong></p><small>Based on your last start and cycle length. Estimates can vary.</small>':'')+'</div>'+
   (info.mine?btn('setup','Cycle settings')+btn('share','Sharing')+btn('erase','Delete cycle data','plain'):''):
   '<h2>'+local(picked).toLocaleDateString([],{weekday:'short',month:'short',day:'numeric'})+'</h2>'+
   (chosen.map(e=>'<article class="paper"><h3>'+esc(e.title)+'</h3><p>'+esc(e.all_day?'All day':when(e.starts_at))+' · '+esc(e.owner.display_name)+'</p><p>'+esc(e.note)+'</p>'+
   (e.mine?btn('cancel:'+e.id,'Cancel event','plain'):e.my_status==='invited'?btn('accept:'+e.id,'Going')+btn('decline:'+e.id,'Decline'):'')+'</article>').join('')||empty('Nothing planned for this day.'))+btn('add','Add an event','primary')
  page.innerHTML=title(cycle?'Period tracker':'Calendar',cycle?(can?'Select a day to log or remove it. Pink marks logged days.':'Shared cycle history'):'Select a date to see your plans.',btn('today','Today'))+
   (cycle&&shared.length?'<select aria-label="Choose cycle" id="owner">'+opt('','My cycle',!owner)+shared.map(i=>opt(i.owner.id,i.owner.display_name,owner===i.owner.id)).join('')+'</select>':'')+
   '<div class="columns planner"><div class="paper"><header class="row between">'+ib('prev','back','Previous month')+'<h2>'+esc(head)+'</h2>'+ib('next','next','Next month')+'</header><div class="month">'+grid+'</div></div><div class="stack">'+details+'</div></div>'
  if($('#owner'))$('#owner').onchange=e=>{owner=e.target.value||null;guard(show)}
  async function apply(n,args){await run(n,args);if(!alive())return;sheet.close();if(!cycle)remind();await show()}
  handle(page,async(a,id)=>{
   if(a==='today')picked=today
   else if(a==='prev'||a==='next')picked=date(new Date(d.getFullYear(),d.getMonth()+(a==='prev'?-1:1),1))
   else if(a==='day'){
    picked=id
    if(cycle)return apply('cycle_mark',{p_owner:owner,p_days:[id],p_on:!marked.has(id)})
   }else if(a==='setup'){
    return modal('Cycle settings','<form><label>Cycle length in days<input name="cycle" type="number" required min="18" max="60" value="'+info.cycle_days+'"></label><label>Period length in days<input name="period" type="number" min="1" max="14" required value="'+info.period_days+'"></label><button class="primary">Save</button></form>',null,f=>apply('cycle_setup',{p_cycle_days:+f.get('cycle'),p_period_days:+f.get('period')}))
   }else if(a==='share'){
    return modal('Cycle sharing','<form><p>A partner you choose can see your cycle history. You can stop sharing here.</p><label>Who can see it<select name="partner">'+opt('','Only me')+friends.filter(p=>p.level==='partner').map(p=>opt(p.id,p.display_name,info.shared_with?.id===p.id)).join('')+'</select></label>'+toggle('edit','Allow this partner to edit',info.partner_edits)+'<button class="primary">Save sharing</button></form>',null,f=>apply('cycle_share_access',{p_partner:f.get('partner')||null,p_allow_edit:!!f.get('edit')}))
   }else if(a==='erase'){if(confirm('Permanently delete all your cycle history and settings on every device?'))return apply('cycle_forget',{});return}
   else if(a==='add'){
    return modal('New event','<form><label>Title<input name="title" required maxlength="60"></label><label>Local date and time<input type="datetime-local" name="start" required value="'+picked+'T12:00"></label>'+toggle('day','All day')+'<label>Note<textarea name="note" maxlength="240"></textarea></label><label>Remind me<select name="mins"><option value="">Off</option><option value="0">At the start</option><option value="15">15 minutes before</option><option value="60">An hour before</option></select></label>'+
     (friends.length?'<label>Invite friends<select name="who" multiple>'+choices(friends)+'</select></label>':'')+'<button class="primary">Add event</button></form>',null,f=>apply('create_event',{p_title:f.get('title'),p_start_local:f.get('day')?f.get('start'):zoned(new Date(f.get('start')),zone),p_all_day:!!f.get('day'),p_note:f.get('note'),p_invitees:f.getAll('who'),p_remind_minutes:f.get('mins')===''?null:+f.get('mins')}))
   }else if(a==='cancel'){if(confirm('Cancel this event for everyone?'))return apply('cancel_event',{p_event:id});return}
   else return apply('respond_event',{p_event:id,p_going:a==='accept'})
   await show()
  })
 }
 await show()
}
export async function alarms({alive,refresh,friends,remind}){
 const [received,sent,zone]=await Promise.all([rpc('list_my_alarms'),rpc('list_sent_alarms'),rpc('web_timezone')])
 if(!alive())return
 const items=[...received,...sent.filter(a=>!a.to_me)]
 page.innerHTML=title('Alarms','Keep this tab open for web alarms and reminders.',btn('new','Set alarm','primary'))+
 '<div class="row">'+btn('notify','Enable browser notifications')+'</div>'+
 (items.map(a=>'<div class="contact"><div class="grow"><strong>'+esc(a.title)+'</strong><p>'+when(a.ring_at)+' · '+esc(a.status)+'</p><small>'+esc(a.to_me?'From '+a.sender.display_name:'For '+a.recipient.display_name)+' '+days.filter((_,i)=>a.repeat_days&(1<<i)).join(' ')+'</small></div>'+
 (a.to_me&&a.status==='pending'?btn('accept:'+a.id,'Accept')+btn('decline:'+a.id,'Decline'):btn('cancel:'+a.id,'Cancel'))+'</div>').join('')||empty('No alarms set.'))
 handle(page,async(a,id)=>{
  if(a==='notify'){
   if(!window.Notification)throw Error('Notifications aren’t available in this browser.')
   note('Notifications '+await Notification.requestPermission());return
  }
  if(a==='new'){
   const now=new Date(Date.now()+600000)
   return modal('Set alarm','<form><label>Who<select name="who">'+opt(me.id,'Me')+choices(friends)+'</select></label><label>Title<input required maxlength="60" name="title"></label><label>Time<input type="datetime-local" name="time" required value="'+date(now)+'T'+pad(now.getHours())+':'+pad(now.getMinutes())+'"></label><small>For friends, use their local time.</small><label>Message<input name="message" maxlength="200"></label><div class="row">'+days.map((s,i)=>'<label><input type="checkbox" name="days" value="'+(1<<i)+'"> '+s+'</label>').join('')+'</div><button class="primary">Save alarm</button></form>',null,async f=>{
    const to=f.get('who')
    await run('create_alarm',{p_recipient:to,p_title:f.get('title'),p_message:f.get('message'),p_ring_local:to===me.id?zoned(new Date(f.get('time')),zone):f.get('time'),p_repeat_days:f.getAll('days').reduce((n,i)=>n+Number(i),0)})
    refresh();remind()
   })
  }
  if(a==='cancel'){if(!confirm('Cancel this alarm?'))return;await run('cancel_alarm',{p_alarm:id})}
  else await run('respond_alarm',{p_alarm:id,p_accept:a==='accept'})
  refresh();remind()
 })
}
let sound
export function chime(){
 if(!sound||sound.state!=='running')return
 for(const [i,hz] of [523,659,784].entries()){
  const o=sound.createOscillator(),v=sound.createGain(),t=sound.currentTime+i*.18
  o.frequency.value=hz;v.gain.setValueAtTime(.09,t);v.gain.exponentialRampToValueAtTime(.001,t+.46)
  o.connect(v).connect(sound.destination);o.start(t);o.stop(t+.5)
 }
}
export function reminders(){
 document.addEventListener('pointerdown',()=>{if(window.AudioContext){sound=new AudioContext();sound.resume()}},{once:true})
 let tasks=[]
 const seen=new Set()
 async function update(){
  const now=date(new Date())
  const [alarms,events]=await Promise.all([rpc('list_my_alarms'),rpc('list_events',{p_from:shift(now,-1),p_to:shift(now,8)})])
  tasks=[...alarms.filter(a=>a.status==='accepted'),...events.filter(e=>e.my_status==='going'&&e.remind_minutes!=null).map(e=>({...e,ring_at:new Date(Date.parse(e.starts_at)-e.remind_minutes*60000)}))]
 }
 const sync=()=>update().catch(()=>{})
 sync();setInterval(sync,120000)
 setInterval(()=>{
  const now=new Date()
  for(const t of tasks){
   const elapsed=now-new Date(t.ring_at),key=t.id+date(now)
   if(seen.has(key))continue
   if(t.repeat_days){
    const at=zoned(now,t.time_zone)
    if(elapsed<0||!(t.repeat_days&(1<<((local(at.slice(0,10)).getDay()+6)%7)))||at.slice(11)!==t.local_time)continue
   }else if(elapsed<0||elapsed>=60000)continue
   seen.add(key);chime();note(t.title)
   if(window.Notification?.permission==='granted')try{new Notification('Meyouww reminder',{body:t.title,tag:key})}catch{}
  }
 },5000)
 return sync
}
