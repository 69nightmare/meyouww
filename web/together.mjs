// Time together with one friend: how long, and on which dates. The phones measure it; here it can be seen and stopped.
import {rpc,run,me} from './api.mjs'
import {$,btn,ib,icon,esc,modal,sheet,note,face,avatar} from './ui.mjs'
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
const steps=[1,5,10,25,50,100,150,200,300,400,500,750,1000]
/** The next round number of hours, how long until then, and how far along it is. The app's TogetherSummary.milestone. */
export function milestone(ms){
 const h=Math.floor(ms/36e5),to=steps.find(n=>n>h)??(Math.floor(h/500)+1)*500,past=steps.filter(n=>n<=h).at(-1)||0,from=past===1000?Math.floor(h/500)*500:past
 return {hours:to,left:to*36e5-ms,part:Math.min(1,Math.max(0,(ms/36e5-from)/(to-from)))}
}
/** Bars next to each other: [label, size, what is read out, whether it is the one now]. */
export const bars=(list,strong)=>{const most=Math.max(1,...list.map(x=>x[1]));return '<div class="tg-bars">'+list.map(([label,n,said,now])=>'<span role="img" aria-label="'+esc(said)+'"'+(now?' class="now"':'')+'><i class="'+(n?(strong==='most'?n===most:now)?'most':'':'none')+'" style="height:'+(n?Math.max(8,Math.round(100*n/most)):4)+'%"></i><small>'+esc(label)+'</small></span>').join('')+'</div>'}
export const facts=list=>'<div class="tg-facts">'+list.map(([value,label])=>'<div><strong>'+esc(value)+'</strong><small>'+esc(label)+'</small></div>').join('')+'</div>'
const toneOf=p=>p.level==='partner'?'pink':p.level==='best_friend'?'lilac':'mint'
export async function timeTogether(p){
 const [s,all,friends]=await Promise.all([rpc('together_state',{p_friend:p.id}),rpc('together_all').catch(()=>null),rpc('list_friends').catch(()=>[])])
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
 const best=[...days.values()].sort((a,b)=>b.ms-a.ms)[0],now=key(today).slice(0,7),on=s.mine&&s.theirs,next=milestone(total)
 const week=Array.from({length:7},(_,i)=>{const d=new Date(today.getFullYear(),today.getMonth(),today.getDate()-6+i),ms=days.get(key(d))?.ms||0;return [d.toLocaleDateString([],{weekday:'short'}),ms,d.toLocaleDateString([],{dateStyle:'full'})+', '+length(ms),i===6]})
 const others=(all?.friends||[]).filter(o=>o.id!==p.id&&(o.seconds>0||o.mine&&o.theirs)).map(o=>[o,friends.find(f=>f.id===o.id)]).filter(([,f])=>f)
 const lastly=k=>k===key(today)?'Last time: today':'Last time: '+long(k)
 modal('Time together','<div class="together"><section class="tg-hero" data-tone="'+toneOf(p)+'"><div class="tg-two'+(s.now?' met-up':'')+'">'+avatar(me)+'<i>'+icon('hearts')+'</i>'+face(p)+'</div><span class="met-now'+(s.now?' on':'')+'">'+(s.now?icon('hearts')+' Together right now':on?'Counting':'Not counting now')+'</span>'+
  (dates.length?'<strong class="tg-sum" aria-label="'+length(total)+'">'+length(total).replace(/[^\d]+/g,x=>'<small>'+x+'</small>')+'</strong><span>together with '+name+'</span>'+
   facts([[length(dates.filter(d=>d.startsWith(now)).reduce((n,d)=>n+days.get(d).ms,0)),'This month'],[dates.length+(dates.length===1?' date':' dates'),'You met'],[length(best.ms),'Longest day']])+(s.now?'':'<small>'+lastly(dates.at(-1))+'</small>'):
   '<strong class="none">Nothing yet</strong><span>'+(on?'Meet up! Your time shows here after about 15 to 30 minutes with '+name+'.':'Your time with '+name+' counts by itself once you have both said yes.')+'</span>')+'</section>'+
  (on?(s.my_phone_ok&&s.their_phone_ok?'':'<p class="tg-soft">'+(s.my_phone_ok?name+'’s phone':'Your phone')+' hasn’t looked lately, so nothing counts right now. It needs location allowed all the time.</p>'):
   s.mine?'<p class="tg-soft">'+name+'’s phone isn’t counting yet. It starts by itself once they say yes, in version 0.51 or newer.</p>':
   s.everyone?'<p class="tg-soft">You left '+name+' out. Count with them again in the Android app.</p>':
   '<section class="tg-ask"><h3>Count your time together?</h3><p>See how long you and your friends have been together, and on which dates. It counts by itself with every friend who says yes too, while your phones are within about 50 metres of each other. Nobody has to send a request, and nobody sees where you were.</p><p>Say yes in the Android app: open '+name+'’s page and choose <strong>Time together</strong>.</p></section>')+
  (dates.length?'<section class="tg-next"><img src="/assets/whity_love.webp" alt=""><div><h3>Next: '+next.hours+' h</h3><div class="tg-way"><i style="width:'+Math.max(4,Math.round(next.part*100))+'%"></i></div><span>'+length(next.left)+' to go</span></div></section>'+
   '<section class="tg-week"><div class="row between"><h3>Last 7 days</h3><strong>'+length(week.reduce((n,d)=>n+d[1],0))+'</strong></div>'+bars(week,'most')+'</section><section class="met-month">'+calendar()+'</section>':'')+
  (others.length?'<section class="tg-others"><h3>With your other friends</h3><div class="lines">'+others.map(([o,f])=>'<button type="button" class="line-row" data-act="with:'+f.id+'">'+face(f)+'<span class="grow"><strong>'+esc(f.display_name)+'</strong><small>'+(o.now?'Together right now':o.last?lastly(key(new Date(o.last))):'Nothing yet')+'</small></span><strong>'+length(o.seconds*1000)+'</strong>'+icon('next')+'</button>').join('')+'</div></section>':'')+
  '<p class="tg-soft">Times are about right: phones look every 15 minutes, less often while they lie still. Only you two see this.</p>'+
  '<div class="row">'+(s.mine?btn('stop','Leave '+name+' out','light'):'')+(s.everyone?btn('stop-all','Stop with everyone','plain'):'')+(dates.length?btn('forget','Clear these times','plain'):'')+'</div></div>',async(a,k)=>{
   if(a==='before')back++
   if(a==='after')back--
   if(a==='day')chosen=chosen===k?'':k
   if(['before','after','day'].includes(a)){if(a!=='day')chosen='';$('.met-month',sheet).innerHTML=calendar();return}
   if(a==='with')return timeTogether(friends.find(f=>f.id===k))
   if(a==='stop'){await run('together_set',{p_friend:p.id,p_on:false});note('Your time with '+p.display_name+' isn’t counted any more');return timeTogether(p)}
   if(a==='stop-all'&&confirm('Stop counting with every friend? What was counted stays. You can say yes again in the Android app.')){await run('together_everyone',{p_on:false});note('Your phone stopped counting');return timeTogether(p)}
   if(a==='forget'&&confirm('Clear all times? They disappear for you and '+p.display_name+', for good.')){await run('together_forget',{p_friend:p.id});return timeTogether(p)}
  },null,'fullpage')
}
