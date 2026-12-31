import {earn} from './pet.mjs'
import {me,rpc,run} from './api.mjs'
import {outlook,history} from './cycle.mjs'
import {tearOff} from './pad.mjs'
import * as diaries from './diary.mjs'
import {careCard,careOn,due,setCare,tell} from './care.mjs'
import {words as careWords} from './care-data.mjs'
import {$,btn,ib,icon,choices,esc,empty,form,guard,handle,modal,note,opt,page,sheet,title,toggle,when,whity,$$} from './ui.mjs'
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
const order=(a,b)=>Number(b.all_day)-Number(a.all_day)||Date.parse(a.starts_at)-Date.parse(b.starts_at)
const clock=t=>new Date(t).toLocaleTimeString([],{hour:'numeric',minute:'2-digit'})
function plan(e,detail){
 const sub=detail?[e.mine?'':e.owner.display_name,e.note].filter(Boolean).join(' · '):''
 return '<div class="item plan">'+icon('clock')+'<div class="grow">'+esc(e.title)+(sub?'<small>'+esc(sub)+'</small>':'')+'</div><strong>'+esc(e.all_day?'All day':clock(e.starts_at))+'</strong>'+
  (e.mine?ib('cancel:'+e.id,'trash','Cancel '+e.title):'')+
  (detail&&!e.mine&&e.my_status==='invited'?'<div class="row answer">'+btn('accept:'+e.id,'Going','light')+btn('decline:'+e.id,'Decline')+'</div>':'')+'</div>'
}
export async function cancelEvent(id){
 if(!confirm('Cancel this event for everyone?'))return false
 await run('cancel_event',{p_event:id})
 return true
}
export async function addEvent(friends,day,done){
 const zone=await rpc('web_timezone')
 modal('Add a plan','<form><label>Title<input name="title" required maxlength="60"></label><label>Local date and time<input type="datetime-local" name="start" required value="'+(day||date(new Date()))+'T12:00"></label>'+toggle('day','All day')+'<label>Note<textarea name="note" maxlength="200"></textarea></label><label>Remind me<select name="mins"><option value="">Off</option><option value="0">At the start</option><option value="15">15 minutes before</option><option value="60">An hour before</option></select></label>'+
  (friends.length?'<label>Invite friends<select name="who" multiple>'+choices(friends)+'</select></label>':'')+'<button class="primary">Add plan</button></form>',null,async f=>{
   await run('create_event',{p_title:f.get('title'),p_start_local:f.get('day')?f.get('start'):zoned(new Date(f.get('start')),zone),p_all_day:!!f.get('day'),p_note:f.get('note'),p_invitees:f.getAll('who'),p_remind_minutes:f.get('mins')===''?null:+f.get('mins')})
   earn('reminder')
   await done()
  })
}
// Use the same local-day rules here and in the full calendar.
let ahead=''
/** What is coming up in the next week, for Whity to say. */
export const upNext=()=>ahead
export async function week(){
 const today=date(new Date()),monday=shift(today,-((local(today).getDay()+6)%7))
 const dates=days.map((label,i)=>({label,key:shift(monday,i)}))
 const items=await rpc('list_events',{p_from:monday,p_to:shift(today,7)>dates[6].key?shift(today,7):dates[6].key}).catch(()=>null)
 const events=key=>items?.filter(e=>eventDate(e)===key)||[]
 const soon=items?.filter(e=>!e.cancelled&&e.my_status!=='declined'&&eventDate(e)>=today&&eventDate(e)<=shift(today,7)).sort((a,b)=>eventDate(a)<eventDate(b)?-1:eventDate(a)>eventDate(b)?1:order(a,b))[0]
 const wait=soon?Math.round((local(eventDate(soon))-local(today))/864e5):0
 ahead=soon?((soon.emoji||'')+' '+soon.title).trim()+(wait>1?' is in '+wait+' days!':wait?' is tomorrow!':' is today!'):''
 const strip=dates.map(({label,key})=>{
  const day=local(key),current=key===today,has=events(key).length
  const accessible=day.toLocaleDateString([],{dateStyle:'full'})+(has?', with events':'')
  return '<button data-act="calendar:'+key+'" aria-label="'+esc(accessible)+'" '+(current?'aria-current="date" ':'')+'class="'+(has?'planned':'')+'">'+label+'<b>'+day.getDate()+'</b></button>'
 }).join('')
 const agenda=events(today).sort(order)
 return '<div class="week">'+strip+'</div>'+
  (agenda.slice(0,3).map(e=>plan(e)).join('')||'<p class="empty">'+(items?'No plans for today.':'Couldn’t load your plans.')+'</p>')+
  (agenda.length>3?btn('calendar:'+today,'See all '+agenda.length+' plans','plain'):'')
}
const phases={period:'Period',follicular:'Follicular phase',fertile:'Fertile window',luteal:'Luteal phase',late:'Late'}
const short=s=>local(s).toLocaleDateString([],{day:'numeric',month:'short'})
function ring(info,today,diary){
 const o=info.set_up===false?null:outlook(info.days.map(x=>x.day),info.cycle_days,info.period_days,today,diary?.logs),quiet=diary?.goal==='contraception'
 if(!o)return {html:'<div class="cycleRing" style="--pct:0deg"><div><small>Cycle day</small><b>–</b><small>'+(info.mine?'Save your settings and mark a day':'Nothing marked yet')+'</small></div></div>',text:''}
 const whole=Math.round((local(o.nextStart)-local(o.lastStart))/86400000),part=n=>Math.min(1,Math.max(0,n)/whole)*360+'deg'
 const from=local(o.fertileFrom)-local(o.lastStart),to=local(o.fertileTo)-local(o.lastStart)
 const until=o.lateBy?o.lateBy+(o.lateBy===1?' day late':' days late'):o.daysUntil===0?'Expected today':'In '+o.daysUntil+(o.daysUntil===1?' day':' days')
 return {o,html:'<div class="cycleRing" style="--pct:'+part(o.day)+(quiet?'':';--f1:'+part(Math.round(from/86400000))+';--f2:'+part(Math.round(to/86400000)+1))+'"><div><small>Cycle day</small><b>'+o.day+'</b><small>of '+whole+'</small></div></div>',
  text:'<strong class="phase">'+(quiet&&['fertile','follicular','luteal'].includes(o.phase)?'Between periods':phases[o.phase])+'</strong><p>Next period <strong>'+short(o.nextStart)+' – '+short(o.nextEnd)+'</strong><br>'+until+(o.lateBy?'':' · give or take '+(o.spread===1?'a day':o.spread+' days'))+'</p>'+
   (quiet?'':'<p>Fertile window '+short(o.fertileFrom)+' – '+short(o.fertileTo)+'</p>')+'<small>'+(o.learned?'Learned from your last '+o.recentCycles.length+' cycles. ':'Based on your settings until 3 cycles are marked. ')+'Estimates can vary.</small>'}
}
const monthOf=key=>key.slice(0,7),after=(ym,n)=>{const d=local(ym+'-01');d.setMonth(d.getMonth()+n);return date(d).slice(0,7)}
// A note pinned on the web is an all-day event of your own. Its emoji carries the colour, so it looks the same everywhere.
const paper={yellow:'📌',pink:'🌸',mint:'🌿',sky:'💙'},colorOf=e=>Object.keys(paper).find(c=>paper[c]===e.emoji)
const isNote=e=>e.mine&&e.all_day&&!!colorOf(e)&&!e.participants?.length&&!e.note&&e.remind_minutes==null
export const planner=(ctx,cycle,day)=>cycle?tracker(ctx):events(ctx,day)
async function events({friends,alive,remind},day){
 const today=date(new Date()),months=new Map()
 let picked=/^\d{4}-\d{2}-\d{2}$/.test(day)?day:today,pad
 // Two months at a time: the one on top and the one that shows when it is torn off.
 async function load(ym,again){
  const from=again?after(ym,-1):ym,want=[from,after(from,1),after(from,2)].filter(m=>again||!months.has(m))
  if(!want.length)return
  if(!again)for(const m of want)months.set(m,months.get(m)||[])
  let list
  try{list=await rpc('list_events',{p_from:want[0]+'-01',p_to:shift(after(want.at(-1),1)+'-01',-1)})}
  catch(e){if(!again)for(const m of want)months.delete(m);throw e}
  if(!alive())return
  if(again)months.clear()
  for(const m of want)months.set(m,list.filter(e=>monthOf(eventDate(e))===m).sort(order))
  if(pad){pad.refresh();agenda()}
 }
 const on=key=>(months.get(monthOf(key))||[]).filter(e=>eventDate(e)===key)
 const words=e=>(e.all_day?'':clock(e.starts_at)+' ')+e.title
 const notes=key=>on(key).map(e=>({id:e.id,text:isNote(e)?e.title:words(e),color:colorOf(e)||(e.mine?'yellow':'sky'),edit:isNote(e)}))
 await load(monthOf(picked));if(!alive())return
 page.innerHTML=title('Calendar','',btn('add',icon('plus')+' Add plan','primary'))+'<div class="pad-host"></div><section class="agendaView"></section>'
 const box=$('.agendaView',page)
 function agenda(){
  const list=on(picked)
  box.innerHTML='<h2>'+esc(local(picked).toLocaleDateString([],{weekday:'long',month:'long',day:'numeric'}))+'</h2>'+(list.map(e=>plan(e,true)).join('')||empty('No plans for this day.'))
 }
 const changed=async()=>{remind();await load(monthOf(picked),true)}
 pad=tearOff($('.pad-host',page),{accent:'#e02f42',today,picked,notes,cell:()=>'',say:()=>'',
  // The server keeps plans from a year back to five years ahead.
  can:key=>key>shift(today,-365)&&key<shift(today,1820),
  panel(ym){
   const list=months.get(ym)||[]
   return {title:'Pinned this month',count:list.length?list.length+' pinned':'',empty:'Nothing pinned in '+local(ym+'-01').toLocaleDateString([],{month:'long'})+' yet.',rows:list.map(e=>({key:eventDate(e),color:colorOf(e)||(e.mine?'yellow':'sky'),text:words(e)}))}
  },
  pinWords:{ghost:'Pin a note',button:(key,list)=>(list.some(n=>n.edit)?'Edit the note':'Pin a note')+' on the '+ +key.slice(8)},
  async save(key,note,old){
   await run('create_event',{p_title:note.text,p_start_local:key+'T00:00',p_all_day:true,p_emoji:paper[note.color]||paper.yellow})
   // The new one is safe before the old one goes.
   if(old)await run('cancel_event',{p_event:old.id})
   await changed()
  },
  async drop(key,note){await run('cancel_event',{p_event:note.id});await changed()},
  pick(key){if(key!==picked){picked=key;agenda()}},month:ym=>guard(()=>load(ym))})
 agenda()
 handle(page,async(a,id)=>{
  if(a==='add')return addEvent(friends,picked,async()=>{if(!alive())return;sheet.close();await changed()})
  if(a==='cancel'){if(await cancelEvent(id)&&alive())await changed();return}
  await run('respond_event',{p_event:id,p_going:a==='accept'});if(alive())await changed()
 })
}
async function tracker({friends,alive}){
 const today=date(new Date())
 let owner=null,settled=false,info,shared,now,marked,pad,diary=null,all=false,chart='',first,tab='today',shelf='',back=0,chosen=today,pages,list=[],felts=[],count
 async function load(){
  const [i,list,d]=await Promise.all([rpc('cycle_get',{p_owner:owner}),rpc('cycle_shared_with_me'),owner?null:rpc('cycle_diary').catch(()=>null)])
  if(!alive())return false
  if(i.status==='not_shared'){owner=null;return load()}
  // As in the app: someone who doesn't track their own cycle lands on the one shared with them.
  if(!settled){settled=true;if(me.gender!=='female'&&!i.days.length&&list.length){owner=list[0].owner.id;return load()}}
  info=i;shared=list;marked=new Set(i.days.map(x=>x.day));diary=i.mine&&Array.isArray(d?.logs)?d:null;now=ring(i,today,diary);if(diary)diary.extras||={}
  // The pages and all there is to read come only to who needs them.
  if(diary||!i.mine)pages||=await import('./cycle-pages.mjs');return alive()
 }
 const can=()=>info.mine||info.partner_edits,expecting=()=>diary?.goal==='pregnant'&&diary.since
 const state=s=>marked.has(s)?'logged':now.o&&s>today&&now.o.expectedOn(s)?'expected':diary?.goal!=='contraception'&&now.o?.phaseOn(s)==='fertile'?'fertile':''
 const says={logged:'Period',expected:'Period expected',fertile:'Fertile window'}
 const days=()=>info.days.map(x=>x.day),hormonal=()=>diary?.goal==='contraception',cycles=()=>history(days(),diary.logs,today),seen=()=>pages.engine.noticed(cycles(),diary.logs,today)
 /** Keeps a part of what the pages remember, at once here and then on the server. */
 const keep=async(key,value)=>{const was=diary.extras;diary.extras={...was,[key]:value};if(value==null)delete diary.extras[key];try{await run('cycle_keep',{p_key:key,p_value:value})}catch(e){diary.extras=was;throw e}finally{if(alive())extras()}}
 const report=()=>diaries.report(now.o,days(),diary,today,pages.checksIn(cycles(),diary,today))
 /** Everything the diary adds, drawn again after each change. */
 function extras(){
  if(!diary)return
  const d=days(),o=now.o,x=diary.extras,put=(q,h)=>{const e=$(q,page);if(e)e.innerHTML=h},some=o&&!expecting(),log=diary.logs.find(l=>l.day===today)
  felts=some?pages.engine.felt(d,diary.logs,o,today):[];list=pages.engine.stories(pages.content.stories,today,diary.goal,some?o.phase:null,log,felts,x.read||{})
  put('.x-tabs',pages.tabBar(tab))
  put('.x-week',diaries.week(o,marked,diary,today));put('.x-stories',pages.storiesRow(list,x,today))
  put('.x-goal',some&&hormonal()?pages.methodCard(x.method,diary,today):some&&diary.goal==='conceive'?pages.tryingCard(o,diary,today):'')
  put('.x-today',(some?pages.feltCard(felts):'')+diaries.pageCard(log,today)+pages.askCard()+(some?diaries.dayCards(o,diary,today):expecting()?pages.pregnancyCards(diary.since,today):''))
  if(expecting())count=pages.counters(page,diary.since,today)
  put('.x-day',pages.dayPage(chosen,diary.logs.find(l=>l.day===chosen),o,!!expecting()||hormonal(),today,diaries.tagsOf))
  const c=cycles()
  put('.x-left',pages.trendCard(c,diary.logs)+(some?pages.feltCard(felts):'')+pages.monthCard(d,diary,c,today,back)+(some?diaries.patternCard(o,d,diary):''))
  put('.x-right',(some?diaries.signCard(o,d,diary,today):'')+pages.checksCard(seen(),x.checks||{},hormonal())+diaries.chartCard(d,diary,today,chart)+(some?diaries.historyCard(o,d,diary,today,all):''))
  put('.x-learn',pages.learn(list,x,diary.goal,shelf,pages.clock()))
  for(const part of $$('.cytab',page))part.hidden=part.dataset.tab!==tab
 }
 const key='<small class="toc-key"><i class="logged"></i>Logged <i class="expected"></i>Expected <i class="fertile"></i>Fertile</small>'
 /** Draws it all again. For a moment the page is shorter: it goes back to where it was, so nothing jumps under a finger. */
 function details(){const top=page.scrollTop;parts();page.scrollTop=top}
 function parts(){
  extras()
  if(info.mine){const o=expecting()?null:now.o;tell(o)
   // On top when this was a period day already. Marked just now, she comes below the calendar: it must not jump away under a finger.
   first??=due(o);careCard($(first?'.x-care':'.x-care-later',page),o,today)}
  if(expecting()){$('.petals',page).outerHTML=diaries.pregnancyCard(diary.since,today);return}
  $('.petals',page).innerHTML=now.html+'<h2>'+esc(info.mine?'My cycle':info.owner.display_name)+'</h2>'+now.text+(diary&&now.o&&!hormonal()?pages.sureLine(now.o,today):'')+(can()?'<div class="row quick">'+btn('begin','Started today')+btn('finish','Ended today')+'</div>':'')+
   (diary?'':key)
  const p=$('.x-partner',page);if(p)p.innerHTML=now.o?pages.partnerCards(now.o,today)+pages.never(info.owner.display_name):''
 }
 async function mark(list,on){
  if(info.set_up===false&&info.mine)throw Error('Save your cycle settings first.')
  await run('cycle_mark',{p_owner:owner,p_days:list,p_on:on});if(await load()){details();pad?.refresh()}
 }
 async function show(){
  if(!await load())return
  page.innerHTML=title('Cycle tracker')+(shared.length?'<select aria-label="Choose cycle" id="owner">'+opt('','My cycle',!owner)+shared.map(i=>opt(i.owner.id,i.owner.display_name,owner===i.owner.id)).join('')+'</select>':'')+
   (diary?'<div class="x-tabs"></div><div class="cytab" data-tab="today"><div class="x-care"></div><div class="x-week"></div><div class="x-stories"></div><div class="split"><div class="col"><div class="col x-goal"></div><section class="petals"></section></div><div class="col x-today"></div></div><div class="x-care-later"></div></div>'+
     '<div class="cytab" data-tab="calendar"><div class="pad-host"></div><div class="x-key">'+key+'</div><div class="x-day"></div></div><div class="cytab" data-tab="insights"><div class="split"><div class="col x-left"></div><div class="col x-right"></div></div></div><div class="cytab x-learn" data-tab="learn"></div><div class="cytab" data-tab="settings"><div class="split">':
    '<div class="x-care"></div><div class="pad-host"></div><div class="x-care-later"></div><div class="split"><section class="petals"></section>')+(info.mine?'':'<div class="col x-partner"></div>')+
   (info.mine?'<div class="col"><section><h2>Cycle settings</h2><form><label>Cycle length in days<input name="cycle" type="number" required min="18" max="60" value="'+info.cycle_days+'"></label><label>Period length in days<input name="period" type="number" min="1" max="14" required value="'+info.period_days+'"></label><button class="primary">Save</button></form></section><section class="stack">'+toggle('care',careWords.setting,careOn())+'<small>'+careWords.setting_detail+'.</small></section>'+(diary?'<section class="stack goals"><h2>What do you track for?</h2>'+Object.entries(diaries.goals).filter(([k])=>k!=='pregnant'||now.o).map(([k,n])=>'<button type="button" data-act="goal:'+k+'" aria-pressed="'+(k===diary.goal)+'">'+n+'</button>').join('')+'</section>':'')+
    (diary?'</div><div class="col">':'')+'<section class="stack"><h2>Sharing</h2><p>'+esc(info.shared_with?'Shared with '+info.shared_with.display_name+(info.partner_edits?' · Can edit':' · View only'):'Only you can see this.')+'</p>'+btn('share',icon('people')+' Change sharing')+(diary?btn('takeout',icon('download')+' Take it all out (table)','light'):'')+btn('erase',icon('trash')+' Delete cycle data','plain')+'</section></div>':'')+'</div>'+(diary?'</div>':'')
  pad=null;details();if(!diary||tab==='calendar')openPad()
  const care=$('[name=care]',page);if(care)care.onchange=()=>{setCare(care.checked);details()}
  if($('#owner'))$('#owner').onchange=e=>{owner=e.target.value||null;tab='today';guard(show)}
  act()
 }
 // Drawn when it is first looked at: hidden, it couldn't measure itself.
 function openPad(){
  if(pad)return pad.refresh()
  pad=tearOff($('.pad-host',page),{accent:'#c7386b',today,picked:today,cell:state,pick:s=>{chosen=s;if(diary)extras()},say:s=>says[state(s)]||'',
   notes:s=>marked.has(s)?[{id:s,text:'Period',color:'pink',remove:can()&&s<=today&&s>=shift(today,-730)}]:[],
   can:s=>can()&&!marked.has(s)&&s<=today&&s>=shift(today,-730),
   panel(ym){
    const o=now.o,n=[...marked].filter(s=>monthOf(s)===ym).length
    return {title:o?diary?.goal==='contraception'&&!['period','late'].includes(o.phase)?'Between periods':phases[o.phase]:'Your cycle',count:n?n+(n===1?' day logged':' days logged'):'',empty:info.mine?'Save your settings and log a day to see what comes next.':'Nothing logged yet.',
     rows:o?[{color:'pink',text:'Next period '+short(o.nextStart)+' – '+short(o.nextEnd)},...(diary?.goal==='contraception'?[]:[{color:'#e6dcff',text:'Fertile '+short(o.fertileFrom)+' – '+short(o.fertileTo)}])]:[]}
   },
   pinWords:{ghost:'Log period',button:s=>'Log period on the '+ +s.slice(8)},
   pin:s=>mark([s],true),drop:s=>mark([s],false)})
  }
 function act(){
  const apply=async(n,args)=>{await run(n,args);if(!alive())return;sheet.close();await show()}
  form(page,async f=>{await apply('cycle_setup',{p_cycle_days:+f.get('cycle'),p_period_days:+f.get('period')});note('Saved')})
  handle(page,async(a,id)=>{
   if(a==='page'){
    const before=diary.logs.filter(l=>l.day<=id),latest=k=>before.findLast(l=>l[k]!=null)?.[k]
    return diaries.writePage(diary.logs.find(l=>l.day===id)||{day:id,...(marked.has(id)?{flow:'medium'}:{})},{temperature:latest('temperature'),weight:latest('weight')},diary.goal==='contraception',async words=>{
     await run('cycle_write',{p_day:id,p_data:words});if(!alive())return
     sheet.close();if(await load()){details();pad?.refresh()}note('Saved')
    })
   }
   if(a==='tab'){tab=id;extras();page.scrollTop=0;if(id==='calendar')openPad();$('.cytabs [aria-pressed=true]',page)?.focus({preventScroll:true});return}
   if(a==='story'||a==='read'){const all=a==='story'?list:pages.shown(list,diary.extras,diary.goal,shelf);return pages.story(all,+id,()=>diary.extras,{read:s=>guard(()=>keep('read',{...diary.extras.read,[s]:today})),save:s=>guard(()=>keep('saved',s))})}
   if(a==='forecast')return pages.forecast(felts,today)
   if(a==='method')return pages.methodPage(diary.extras.method,today,async plan=>{await keep('method',plan);if(alive())sheet.close()})
   if(a==='took'){for(const day of id.split('_')){const {day:_,...old}=diary.logs.find(l=>l.day===day)||{},{pill,...rest}=old;await run('cycle_write',{p_day:day,p_data:pill&&!id.includes('_')&&day===today?rest:{...rest,pill:true}})}if(alive()&&await load())details();return}
   if(a==='check')return pages.checkPage(id,seen(),diary.extras.checks||{},hormonal(),{keep:c=>guard(()=>keep('checks',c)),report:now.o?report:null})
   if(a==='month'){back=+id;return extras()}
   if(a==='shelf'){shelf=id;return extras()}
   if(a==='course')return pages.course(id,()=>diary.extras.journeys?.[id]||[],times=>keep('journeys',{...diary.extras.journeys,[id]:times}))
   if(a==='calm')return pages.calm()
   if(a==='ask'){const o=expecting()?null:now.o,{ask}=await import('./ask.mjs');return ask({goal:diary.goal,outlook:o,facts:what=>pages.engine.facts(diary,cycles(),o,today,what)})}
   if(a==='takeout')return pages.takeOut(days(),diary.logs,today)
   if(['kick','kicksover','contraction','labourover'].includes(a))return count?.(a)
   if(a==='goal'){await run('cycle_goal',{p_goal:id,p_since:id==='pregnant'?now.o.lastStart:null});if(alive())await show();return}
   if(a==='allcycles'){all=!all;return extras()}
   if(a==='chart'){chart=id;return extras()}
   if(a==='report')return report()
   if(a==='begin'||a==='finish'){
    // "Ended today" fills any gap back to the day this period started.
    let list=[today]
    if(a==='finish'&&now.o){list=[];for(let d=today;d>=now.o.lastStart&&list.length<14;d=shift(d,-1))list.push(d)}
    if(a==='finish'&&(!now.o||list.length===14&&list.at(-1)>now.o.lastStart))throw Error('Mark the day this period started first.')
    return mark(list,true)
   }
   if(a==='share')return modal('Cycle sharing','<form><p>A partner you choose can see your period dates, never your diary. You can stop sharing here.</p><label>Who can see it<select name="partner">'+opt('','Only me')+friends.filter(p=>p.level==='partner').map(p=>opt(p.id,p.display_name,info.shared_with?.id===p.id)).join('')+'</select></label>'+toggle('edit','Allow this partner to edit',info.partner_edits)+'<button class="primary">Save sharing</button></form>',null,f=>apply('cycle_share_access',{p_partner:f.get('partner')||null,p_allow_edit:!!f.get('edit')}))
   if(a==='erase'&&confirm('Permanently delete all your cycle dates, your diary and your settings on every device?'))return apply('cycle_forget',{})
  })
 }
 await show()
}
const refused={'in past':'That time has passed. Choose a later one.',limit:'You’ve set as many alarms for them today as they allow.',unavailable:'They aren’t taking alarms right now.','not friends':'You can set alarms for friends only.'}
/** The alarm form, for yourself or, with `to`, for that friend. */
export async function setAlarm({friends,to,done}){
 const zone=await rpc('web_timezone'),now=new Date(Date.now()+600000)
 modal('Set alarm','<form><label>Who<select name="who">'+opt(me.id,'Me',!to)+friends.map(p=>opt(p.id,p.display_name+' · @'+p.username,p.id===to)).join('')+'</select></label><label>Title<input required maxlength="60" name="title" placeholder="Wake up"></label><label>Time<input type="datetime-local" name="time" required value="'+date(now)+'T'+pad(now.getHours())+':'+pad(now.getMinutes())+'"></label><small>For friends, use their local time.</small><label>Message<input name="message" maxlength="200"></label><div class="row">'+days.map((s,i)=>'<label><input type="checkbox" name="days" value="'+(1<<i)+'"> '+s+'</label>').join('')+'</div><button class="primary">Save alarm</button></form>',null,async f=>{
  const who=f.get('who'),friend=friends.find(p=>p.id===who),at=f.get('time')
  const r=await run('create_alarm',{p_recipient:who,p_title:f.get('title'),p_message:f.get('message'),p_ring_local:who===me.id?zoned(new Date(at),zone):at,p_repeat_days:f.getAll('days').reduce((n,i)=>n+Number(i),0)}).catch(e=>{throw Error(refused[e.message]||e.message)})
  sheet.close();earn('reminder')
  const time=clock(new Date(at))
  note(!friend?'Alarm set for '+time+'.':r?.status==='sent'?friend.display_name+' needs to accept the alarm for '+time+'.':'Alarm set for '+friend.display_name+' at '+time+'.')
  done?.()
 })
}
export async function alarms({alive,refresh,friends,remind}){
 const [received,sent,zone]=await Promise.all([rpc('list_my_alarms'),rpc('list_sent_alarms'),rpc('web_timezone')])
 if(!alive())return
 const items=[...received,...sent.filter(a=>!a.to_me)]
 const open=a=>['pending','accepted'].includes(a.status)
 const row=a=>{
  const repeat=days.filter((_,i)=>a.repeat_days&(1<<i)).join(' ')
  const status={pending:a.to_me?'Needs your answer':'Waiting for an answer',accepted:'On'}[a.status]||a.status
  return '<div class="item'+(open(a)?'':' off')+'"><div class="grow"><h2>'+esc(clock(a.ring_at))+'</h2><strong>'+esc(a.title)+'</strong><small>'+
   esc([repeat||new Date(a.ring_at).toLocaleDateString([],{weekday:'short',month:'short',day:'numeric'}),!a.to_me?'For '+a.recipient.display_name:a.sender.id===me.id?'':'From '+a.sender.display_name,status].filter(Boolean).join(' · '))+'</small></div>'+
   (a.to_me&&a.status==='pending'?btn('accept:'+a.id,'Accept','pill')+btn('decline:'+a.id,'Decline','pill'):open(a)?ib('cancel:'+a.id,'trash','Cancel alarm '+a.title):'')+'</div>'
 }
 const asks=window.Notification?.permission==='default'
 page.innerHTML=title('Alarms','',btn('new',icon('plus')+' Set alarm','primary'))+
 '<div class="split"><section>'+(items.map(row).join('')||empty('No alarms set.'))+'<small class="tip">Keep this tab open for web alarms and reminders.</small>'+(asks?btn('notify',icon('inbox')+' Enable browser notifications'):'')+'</section>'+
 '<section class="nap">'+whity('burrito')+'<h2>Sweet dreams</h2></section></div>'
 handle(page,async(a,id)=>{
  if(a==='notify'){
   const answer=await Notification.requestPermission()
   note(answer==='granted'?'Notifications are on.':'Notifications stay off. You can change this in your browser settings.');return refresh()
  }
  if(a==='new')return setAlarm({friends,done(){refresh();remind()}})
  if(a==='cancel'){if(!confirm('Cancel this alarm?'))return;await run('cancel_alarm',{p_alarm:id})}
  else await run('respond_alarm',{p_alarm:id,p_accept:a==='accept'})
  refresh();remind()
 })
}
let sound
/** Three notes. [loud]: for a call, which has to be heard from the next room. */
export function chime(loud=false){
 if(!sound||sound.state!=='running')return
 for(const [i,hz] of (loud?[659,784,1047,784,1047]:[523,659,784]).entries()){
  const o=sound.createOscillator(),v=sound.createGain(),t=sound.currentTime+i*.18
  if(loud)o.type='triangle'
  o.frequency.value=hz;v.gain.setValueAtTime(loud?.55:.09,t);v.gain.exponentialRampToValueAtTime(.001,t+.46)
  o.connect(v).connect(sound.destination);o.start(t);o.stop(t+.5)
 }
}
/** What someone hears while the other phone rings: one long tone, as on any phone. */
export function ringback(){
 if(!sound||sound.state!=='running')return ()=>{}
 const v=sound.createGain(),t=sound.currentTime,notes=[400,450].map(hz=>{const o=sound.createOscillator();o.frequency.value=hz;o.connect(v);o.start(t);o.stop(t+1.25);return o})
 v.gain.setValueAtTime(0,t);v.gain.linearRampToValueAtTime(.3,t+.03);v.gain.setValueAtTime(.3,t+1.2);v.gain.linearRampToValueAtTime(0,t+1.25);v.connect(sound.destination)
 return ()=>{for(const o of notes)try{o.stop()}catch{}}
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
