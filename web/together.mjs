// Time together with one friend: how long, and on which dates. The phones measure it; here it can be seen and stopped.
import {rpc,run} from './api.mjs'
import {$,btn,ib,icon,esc,modal,sheet,note} from './ui.mjs'
const minutes=ms=>Math.floor(ms/60000)
/** "5 h 30 min", "45 min", "126 h", as in the app. */
export const length=ms=>{const m=minutes(ms),h=Math.floor(m/60);return !h?m+' min':m%60===0||h>=100?h+' h':h+' h '+m%60+' min'}
const key=d=>d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0')
/** The times by date in this browser's time zone. A night belongs to both of its dates. */
export function byDate(times){
 const days=new Map();let total=0
 for(const [a,b] of times||[]){
  let from=new Date(a);const end=new Date(b);if(!(end>from))continue
  total+=end-from
  while(from<end){
   const next=new Date(from.getFullYear(),from.getMonth(),from.getDate()+1),to=next<end?next:end,k=key(from)
   const day=days.get(k)||{date:k,ms:0,spans:[]};day.ms+=to-from;day.spans.unshift([from,to]);days.set(k,day);from=to
  }
 }
 for(const d of days.values())d.spans.sort((x,y)=>x[0]-y[0])
 return {days,total}
}
export async function timeTogether(p){
 const s=await rpc('together_state',{p_friend:p.id})
 if(s?.status!=='ok')throw Error('Couldn’t load your time together.')
 const {days,total}=byDate(s.times),name=esc(p.display_name),today=new Date(),dates=[...days.keys()].sort(),clock=d=>d.toLocaleTimeString([],{hour:'numeric',minute:'2-digit'})
 const latest=dates.length&&dates.at(-1)>key(today)?new Date(dates.at(-1)+'T12:00'):today,month=n=>new Date(latest.getFullYear(),latest.getMonth()-n,1),long=k=>new Date(k+'T12:00').toLocaleDateString([],{dateStyle:'medium'})
 let back=0,chosen=''
 const calendar=()=>{
  const m=month(back),prefix=key(m).slice(0,7),mine=dates.filter(d=>d.startsWith(prefix)).reverse(),lead=(m.getDay()+6)%7,last=new Date(m.getFullYear(),m.getMonth()+1,0).getDate(),shown=mine.filter(d=>!chosen||d===chosen)
  return '<div class="row between"><div><h3>'+m.toLocaleDateString([],{month:'long',year:'numeric'})+'</h3><span>'+length(mine.reduce((n,d)=>n+days.get(d).ms,0))+'</span></div><div class="row">'+(dates[0].slice(0,7)<prefix?ib('before','back','Month before'):'')+(back?ib('after','next','Month after'):'')+'</div></div>'+
   '<div class="month">'+['Mo','Tu','We','Th','Fr','Sa','Su'].map(d=>'<b>'+d+'</b>').join('')+'<i></i>'.repeat(lead)+Array.from({length:last},(_,i)=>{const k=prefix+'-'+String(i+1).padStart(2,'0'),d=days.get(k),h=d?d.ms/36e5:0;return '<button type="button" data-act="day:'+k+'" class="'+(d?'met met'+(h<1?1:h<4?2:h<8?3:4):'')+(k===chosen?' chosen':'')+(k===key(today)?' today':'')+'" '+(d?'aria-label="'+long(k)+', '+length(d.ms)+'" aria-pressed="'+(k===chosen)+'"':'disabled')+'>'+(i+1)+'</button>'}).join('')+'</div>'+
   (shown.map(k=>'<div class="item"><div class="grow"><strong>'+new Date(k+'T12:00').toLocaleDateString([],{weekday:'short',day:'numeric',month:'short'})+'</strong><small>'+days.get(k).spans.map(([a,b])=>clock(a)+' – '+clock(b)).join(', ')+'</small></div><strong>'+length(days.get(k).ms)+'</strong></div>').join('')||'<p>You didn’t meet this month.</p>')
 }
 const best=[...days.values()].sort((a,b)=>b.ms-a.ms)[0],now=key(today).slice(0,7),on=s.mine&&s.theirs
 modal('Time together','<div class="together">'+
  (dates.length?'<section class="total"><span class="met-now">'+(s.now?icon('hearts')+' Together right now':on?'Counting':'Not counting now')+'</span><strong class="big">'+length(total)+'</strong><span>together with '+name+'</span><div class="row"><div><small>This month</small><strong>'+length(dates.filter(d=>d.startsWith(now)).reduce((n,d)=>n+days.get(d).ms,0))+'</strong></div><div><small>You met on</small><strong>'+dates.length+(dates.length===1?' date':' dates')+'</strong></div></div><small>Longest: '+long(best.date)+', '+length(best.ms)+'</small></section><div class="met-month">'+calendar()+'</div>':
   on?'<p><strong>Nothing yet.</strong> Meet up! Your time shows here after about 15 to 30 minutes with '+name+'.</p>':'')+
  (on?(s.my_phone_ok&&s.their_phone_ok?'':'<p>'+(s.my_phone_ok?name+'’s phone':'Your phone')+' hasn’t looked lately, so nothing counts right now. It needs location allowed all the time.</p>'):
   s.mine?'<p>Waiting for '+name+' to say yes. Their app needs version 0.46 or newer.</p>':
   '<p>'+(s.theirs?'<strong>'+name+' wants to count your time together.</strong> ':'See how long you and '+name+' have been together, and on which dates. ')+'It counts while your phones are within about 50 metres of each other, once you have both said yes. Nobody sees where you were.</p><p>Switch it on in the Android app: <strong>Friends → '+name+' → Time together</strong>.</p>')+
  '<div class="row">'+(s.mine?btn('stop','Stop counting','light'):'')+(dates.length?btn('forget','Clear these times','plain'):'')+'</div></div>',async(a,k)=>{
   if(a==='before')back++
   if(a==='after')back--
   if(a==='day')chosen=chosen===k?'':k
   if(['before','after','day'].includes(a)){if(a!=='day')chosen='';$('.met-month',sheet).innerHTML=calendar();return}
   if(a==='stop'){await run('together_set',{p_friend:p.id,p_on:false});note('Your phone stopped counting');return timeTogether(p)}
   if(a==='forget'&&confirm('Clear all times? They disappear for you and '+p.display_name+', for good.')){await run('together_forget',{p_friend:p.id});return timeTogether(p)}
  })
}
