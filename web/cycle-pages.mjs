// The four parts of My cycle on the website, as in the app (feature/cycle: TodayCards, InsightCards, LearnPages, StagePages).
// planner.mjs puts them on the page; cycle-engine.mjs works everything out, here in the browser.
import {btn,ib,icon,esc,modal,sheet,toggle,note,$,$$} from './ui.mjs'
import {groups,nameOf,pictureOf} from './cycle-log.mjs'
import {num,day,pregnancy,seenOvulation} from './cycle.mjs'
import * as E from './cycle-engine.mjs'
import content from './cycle-content.mjs'
export {content,E as engine}
const at=s=>new Date(s+'T12:00:00'),many=(n,one,more=one+'s')=>n+' '+(n===1?one:more),short=s=>at(s).toLocaleDateString([],{day:'numeric',month:'short'}),long=s=>at(s).toLocaleDateString([],{weekday:'long',day:'numeric',month:'long'})
const span=(a,b)=>a===b?short(a):short(a)+' – '+short(b),felt=w=>['symptoms','feelings'].map(g=>groups.find(x=>x[0]===g)[3].find(x=>x[0]===w)).find(Boolean),pct=n=>Math.floor(n*100)
const tints=['#e5547d','#f0a05a','#a58be8','#4fa3e0','#3da27e'],whity=a=>'<img src="assets/'+a.replace(/^whity_treat_/,'pet/treat_').replace(/^whity_react_/,'pet/')+'.webp" alt="" decoding="async">'
export const tabs=[['today','Today'],['calendar','Calendar'],['insights','Insights'],['learn','Learn'],['settings','Settings']]
export const tabBar=on=>'<div class="segments cytabs" role="group" aria-label="My cycle">'+tabs.map(([k,n])=>'<button type="button" data-act="tab:'+k+'" aria-pressed="'+(k===on)+'">'+n+'</button>').join('')+'</div>'
const card=(tone,html,cls='')=>'<section class="stack tone '+cls+'" data-tone="'+tone+'">'+html+'</section>'
const meter=(p,name,v,c)=>'<div class="meter"><span>'+p+' '+esc(name)+'</span><i aria-hidden="true"><b style="width:'+Math.max(3,pct(v))+'%;background:'+c+'"></b></i><strong>'+pct(v)+'%</strong></div>'
/** A soft hill over some days. `mark`: the day to point at. */
function curve(values,color,{top=Math.max(...values),floor=0,mark=-1,label='',tall=90}={}){
 const W=600,H=120,high=top-floor||1,x=i=>i/(values.length-1)*W,y=i=>6+(H-12)*(1-Math.min(1,Math.max(0,(values[i]-floor)/high)));if(values.length<2)return ''
 let d='M0 '+y(0).toFixed(1);for(let i=1;i<values.length;i++){const m=((x(i-1)+x(i))/2).toFixed(1);d+='C'+m+' '+y(i-1).toFixed(1)+' '+m+' '+y(i).toFixed(1)+' '+x(i).toFixed(1)+' '+y(i).toFixed(1)}
 return '<div class="curve" style="--c:'+color+';height:'+tall+'px"'+(label?' role="img" aria-label="'+esc(label)+'"':' aria-hidden="true"')+'><svg viewBox="0 0 '+W+' '+H+'" preserveAspectRatio="none"><path class="hill" d="'+d+'V'+H+'H0Z"/><path class="line" d="'+d+'"/></svg>'+(mark>=0?'<i style="left:'+(x(mark)/W*100).toFixed(2)+'%;top:'+(y(mark)/H*100).toFixed(2)+'%"></i>':'')+'</div>'
}
export const ends=(a,b)=>'<div class="row between"><small>'+a+'</small><small>'+b+'</small></div>'
// ---- today
const sure={high:['Quite sure','mint'],medium:['Fairly sure','butter'],low:['Still learning your rhythm','peach']}
export function sureLine(o,today){const f=E.startForecast(o,today),[w,t]=sure[f.sureness];return '<p class="sure"><strong>Most likely '+span(f.from,f.to)+'</strong> <span class="chip" data-tone="'+t+'">'+w+'</span></p>'}
export function storiesRow(list,extras,today){
 return list.length?'<div class="storyrow" role="group" aria-label="Stories for today">'+list.map((s,i)=>{const seen=extras.read?.[s.id]===today;return '<button type="button" data-act="story:'+i+'"'+(seen?' class="seen"':'')+' aria-label="'+esc(s.title)+', '+(seen?'read':'new')+'"><i data-tone="'+s.tone+'">'+s.picture+'</i><span>'+esc(s.title)+'</span></button>'}).join('')+'</div>':''
}
export function feltCard(list){
 const now=list.filter(f=>f.days[0].chance>=.2).sort((a,b)=>b.days[0].chance-a.days[0].chance).slice(0,3).filter(f=>felt(f.name))
 if(now.length)return '<section class="stack felt"><div class="row between"><h2>You may feel today</h2><small>from your last '+many(now[0].cycles,'cycle')+'</small></div>'+now.map((f,i)=>meter(felt(f.name)[2],felt(f.name)[1],f.days[0].chance,tints[i])).join('')+btn('forecast','The next two weeks','light')+'</section>'
 const next=list.find(f=>felt(f.name));return next?'<section class="stack felt"><h2>What may come</h2><p>'+felt(next.name)[2]+' '+felt(next.name)[1]+' is likely around '+short(next.peak.date)+'.</p>'+btn('forecast','The next two weeks','light')+'</section>':''
}
export function forecast(list,today){
 modal('What may come','<div class="cypage">'+(list.length?'':'<p>Write down how you feel for two or three cycles. Then you see here what may come, and when.</p>')+list.slice(0,6).filter(f=>felt(f.name)).map((f,i)=>{
  const w=felt(f.name),off=num(f.peak.date)-num(today),when=off?off===1?'tomorrow':short(f.peak.date):'today'
  return '<section class="stack"><div class="row between"><h3>'+w[2]+' '+w[1]+'</h3><strong>'+when+' · '+pct(f.peak.chance)+'%</strong></div>'+curve(f.days.map(d=>d.chance),tints[i%5],{top:1,mark:f.days.indexOf(f.peak)})+ends('today',short(f.days.at(-1).date))+'<small>In '+f.seen+' of your last '+f.cycles+' cycles</small></section>'
 }).join('')+'<small>Worked out in this browser from what you wrote. It can be wrong.</small></div>')
}
export function tryingCard(o,diary,today){
 const c=E.conception(o,today);if(c==null)return '<section class="stack"><p>Your cycles are too short or too long for a good guess at your fertile days. Test strips tell you more. If it stays like that, ask a doctor.</p></section>'
 const days=[];for(let d=num(o.lastStart);d<=num(o.nextStart);d++)days.push(day(d))
 const v=days.map(d=>E.conception(o,d)),high=Math.max(...v),best=days.filter((d,i)=>v[i]>=high*.8),warm=diary.logs.filter(l=>l.temperature!=null&&l.day>=o.lastStart).map(l=>l.temperature),seen=seenOvulation(diary.logs,num(o.lastStart),num(today)+1)
 return card('pink','<small>Today</small><div class="big"><strong>'+(c<1?'&lt;1':c)+'%</strong><p>chance of a pregnancy from sex today'+(best.at(-1)>=today?'<br><b>Best days: '+span(best[0],best.at(-1))+'</b>':'')+'</p></div>','trying')+
  '<section class="stack"><h2>This cycle</h2>'+curve(v,tints[4],{mark:days.indexOf(today),tall:120,label:'The chance is highest from '+short(best[0])+', at about '+high+' percent'})+ends(short(days[0]),short(days.at(-1)))+
  (warm.length>2?'<h3>Waking temperature</h3>'+curve(warm,'#f27a9e',{top:Math.max(...warm)+.05,floor:Math.min(...warm)-.05,tall:70}):'')+(seen==null?'':'<p class="seen">✓ Seen in your notes: ovulation was likely '+short(day(seen))+'</p>')+btn('page:'+today,'Add a test strip or temperature','light')+'</section>'+
  card('butter','<p>Trying for a year, or six months from 36 on? A doctor can help you both.</p>')
}
/** Her pill, ring or patch: the pack, today, and what to do after a forgotten one. */
export function methodCard(plan,diary,today){
 if(!plan||!E.methods[plan.type])return card('lilac','<h2>💊 Pill, ring or patch</h2><p>Tell Meyouww what you use. Then you see your pack, and know what to do if you forget one.</p>'+btn('method','Set it up','primary'))
 const {type,start}=plan,taken=new Set(diary.logs.filter(l=>l.pill).map(l=>l.day)),d=E.methodDay(type,start,today),[on,off]=E.methods[type],length=on+off,t=E.trouble(type,start,taken,today),isDaily=E.daily(type),had=taken.has(today)
 let pack='';if(d&&isDaily){const first=length<=28?1:Math.floor((d.day-1)/28)*28+1;pack='<div class="pack" role="img" aria-label="Day '+d.day+' of '+length+'">'+Array.from({length:Math.min(28,length-first+1)},(_,i)=>{const n=first+i,got=n<=d.day&&taken.has(day(num(today)-d.day+n));return '<i class="'+(got?'got':n===d.day?'now':n>on?'rest':n<d.day?'gone':'')+'">'+(got?'✓':n)+'</i>'}).join('')+'</div>'}
 let help='';if(t){
  const sex=diary.logs.some(l=>(l.sex||[]).includes('unprotected')&&num(today)-num(l.day)>=0&&num(today)-num(l.day)<=5)
  const steps=E.missed(type,t.late,t.week,sex).filter(s=>(s!=='take_now'||t.now)&&(s!=='skip_break'||!d||num(t.days[0])>=num(today)-d.day+1))
  help=card('peach','<h2>'+(t.days.length===1?'Missed one?':'Missed '+t.days.length+'?')+'</h2><small>'+t.days.map(short).join(', ')+'</small><ul>'+steps.map(s=>'<li>'+content.missed[s]+'</li>').join('')+'</ul><strong>The leaflet in your pack comes first.</strong>'+btn('took:'+t.days.join('_'),'I did take it','light'),'missed')
 }
 return card('lilac','<div class="row between"><div><small>'+content.methods[type][0]+'</small><h2>'+(d?'Day '+d.day:'Starts '+short(start))+'</h2>'+(d?.resting?'<p>Days without</p>':'')+'</div>'+(d&&isDaily&&!d.resting?btn('took:'+today,had?'✓ Taken':'Taken',had?'light':'primary'):'')+'</div>'+pack+(d?.changeToday&&!isDaily?'<strong>🔔 Time to change it today</strong>':'')+(d?'<small>'+(off||!isDaily?'Next round: ':'New pack: ')+long(d.nextRound)+'</small>':'')+btn('method','Change','light'),'method')+help+
  card('blue','<strong>Fertile days are hidden</strong><p>Hormones change ovulation, so a guess would be wrong.</p>')
}
export function methodPage(plan,today,save){
 const pick=(k,[n,d])=>'<label class="choice"><input type="radio" name="type" value="'+k+'"'+(k===(plan?.type||'pill21')?' checked':'')+'><span><strong>'+n+'</strong><small>'+d+'</small></span></label>'
 modal('Pill, ring or patch','<form class="cypage"><fieldset><legend>What do you use?</legend>'+Object.entries(content.methods).map(([k,v])=>pick(k,v)).join('')+'</fieldset><label>First day of this pack or round<input type="date" name="start" required value="'+(plan?.start||today)+'" min="'+day(num(today)-120)+'" max="'+day(num(today)+30)+'"></label><label>Remind me on my phone at<input type="time" name="at" required value="'+(plan?.at||'21:00')+'"></label><small>The app reminds you. Switch it on there under Settings.</small><button class="primary">Save</button>'+(plan?btn('none','I don’t use any','light'):'')+'</form>',
  a=>a==='none'&&save(null),f=>save({type:f.get('type'),start:f.get('start'),at:f.get('at').slice(0,5)}))
}
// ---- insights
export function trendCard(cycles,logs){
 const t=E.trend(cycles);if(!t)return '<section class="stack"><p>After two whole cycles you see here how they compare.</p></section>'
 const most=Math.min(90,Math.max(...t.points.map(p=>p.cycle.length),Math.round(t.middle)+4)),w=n=>(Math.min(n,most)/most*100).toFixed(2)+'%',regular=t.spread<=9&&t.points.filter(p=>p.outside).length<2,m=s=>at(s).toLocaleDateString([],{month:'short'})
 const odd=t.points.findLast(p=>p.stands!=='usual');let word=''
 if(odd){
  const a=num(odd.cycle.start),b=a+odd.cycle.length,c=new Map();for(const l of logs)if(num(l.day)>=a&&num(l.day)<b)for(const x of l.life||[])if(['travel','stress','ill','late_night'].includes(x))c.set(x,(c.get(x)||0)+1)
  const life=[...c].sort((x,y)=>y[1]-x[1]).map(([x])=>nameOf('life',x).toLowerCase())
  word=card('peach','<h2>'+at(odd.cycle.start).toLocaleDateString([],{month:'long'})+' was '+many(Math.abs(odd.from),'day')+' '+odd.stands+'</h2><p>One odd cycle is common after stress, travel or illness.'+(life.length?' You wrote down: '+life.join(', ')+'.':'')+'</p>')
 }
 return '<section class="stack trend"><div class="row between"><div><h2>'+many(Math.round(t.middle),'day')+'</h2><small>your middle · differs by '+many(t.spread,'day')+'</small></div><span class="chip" data-tone="'+(regular?'mint':'butter')+'">'+(regular?'Regular':'Changes a lot')+'</span></div><div class="trendbars" style="--mid:'+w(t.middle)+'">'+
  t.points.map(p=>'<div role="img" aria-label="'+long(p.cycle.start)+', '+many(p.cycle.length,'day')+', period '+many(p.cycle.period,'day')+'"><small>'+m(p.cycle.start)+'</small><span><i class="all '+p.stands+'" style="width:'+w(p.cycle.length)+'"></i><i class="logged" style="width:'+w(p.cycle.period)+'"></i></span><b>'+p.cycle.length+'</b></div>').join('')+'</div></section>'+word
}
export function monthCard(days,diary,cycles,today,back){
 const d=at(today.slice(0,7)+'-15');d.setMonth(d.getMonth()-back);const ym=d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0'),m=E.month(ym,days,diary.logs,cycles),fact=(p,t)=>'<li><span aria-hidden="true">'+p+'</span> '+esc(t)+'</li>',words=(l,n)=>l.slice(0,n).filter(([w])=>felt(w)).map(([w,k])=>fact(felt(w)[2],felt(w)[1]+' '+k+'×')).join(''),off=m.before?m.cycle.length-m.before.length:0,one=n=>+n.toFixed(1)
 return '<section class="stack monthly"><div class="row between"><h2>'+d.toLocaleDateString([],{month:'long'})+' in short</h2>'+(back<11?ib('month:'+(back+1),'back','The month before'):'')+'</div>'+(m.pages||m.periodDays?'<ul class="facts">'+fact('🩸',many(m.periodDays,'period day'))+(m.cycle?fact('🔁','A cycle of '+many(m.cycle.length,'day')+(off?' · '+many(Math.abs(off),'day')+(off>0?' longer':' shorter')+' than before':'')):'')+words(m.top,3)+words(m.feelings,2)+(m.sleep==null?'':fact('😴','Slept '+one(m.sleep)+' hours on average'))+(m.water==null?'':fact('💧',one(m.water)+' glasses of water a day'))+(m.active?fact('🏃','Moved on '+many(m.active,'day')):'')+'</ul><small>From '+many(m.pages,'page')+'</small>':'<p>Nothing written down in this month.</p>')+(back?btn('month:0','Back to this month','light'):'')+'</section>'
}
const says={strong:'Several signs match',some:'Some of it fits',no:'Doesn’t look like it',none:'Not enough to say'},checkNames={pcos:'PCOS',endometriosis:'Endometriosis',fibroids:'Fibroids',pmdd:'PMDD',heavy_periods:'Heavy periods'}
const line=(act,p,t,d)=>'<button type="button" class="line-link" data-act="'+act+'"><span aria-hidden="true">'+p+'</span><span class="grow"><strong>'+esc(t)+'</strong>'+(d?'<small>'+esc(d)+'</small>':'')+'</span><b aria-hidden="true">›</b></button>'
export function checksCard(seen,answers,hormonal){
 return '<section class="stack checks"><h2>Self-checks</h2><p>The questions doctors ask, with what your notes already show. Never a diagnosis.</p>'+Object.keys(E.conditions).map(k=>{const r=E.check(k,seen,answers,hormonal),begun=E.conditions[k].some(s=>s in answers);return line('check:'+k,content.checks[k].picture,content.checks[k].title,begun||r.match==='strong'?says[r.match]:'A few questions')}).join('')+'</section>'
}
/** One self-check: question by question, then what it adds up to and what to ask a doctor. The rules are shown, never a score. */
export function checkPage(k,seen,answers,hormonal,{keep,report}){
 const text=content.checks[k],list=E.conditions[k];let i=0,asking=!list.some(s=>s in answers),mine={...answers}
 const show=()=>{
  const r=E.check(k,seen,mine,hormonal),s=list[i]
  modal(text.title,asking?'<div class="cypage">'+card('blue','<p>'+text.intro+'</p>')+'<section class="stack ask"><small>Question '+(i+1)+' of '+list.length+'</small><h3 aria-live="polite">'+content.signs[s].ask+'</h3>'+(seen.includes(s)&&!(hormonal&&s==='irregular')?'<strong>🟠 Your notes show this already</strong>':'')+btn('say:yes','Yes','primary')+btn('say:no','No','light')+btn('say:unsure','I don’t know','light')+'</section>'+(i?btn('before','The question before','plain'):'')+'</div>':
   '<div class="cypage">'+card({strong:'butter',some:'blue',no:'mint',none:'blue'}[r.match],'<small>From your answers and pages</small><h3>'+says[r.match]+'</h3><p>'+(r.match==='none'?'Answer a few more questions to see something here.':text[r.match])+'</p>','result')+(r.soon?card('peach','<strong>🩺 Please see a doctor today or tomorrow. If you feel faint or can’t catch your breath, get help straight away.</strong>'):'')+
   '<section class="stack"><h3>What we looked at</h3><ul class="signlist">'+list.map(s=>{const [dot,w]={noticed:['🟠','Noticed in your notes'],confirmed:['🟠','You said yes'],rejected:['⚪','You said no'],unknown:['❔','Not known']}[r.signs[s]];return '<li><span aria-hidden="true">'+dot+'</span><span><strong>'+content.signs[s].name+'</strong><small>'+w+'</small></span></li>'}).join('')+'</ul>'+btn('again','Answer again','light')+'</section>'+
   '<section class="stack"><h3>Questions to ask a doctor</h3><ul>'+text.ask.map(q=>'<li>'+q+'</li>').join('')+'</ul>'+(report?btn('report',icon('download')+' Report for a doctor','primary'):'')+'</section><section class="stack"><h3>More checks</h3><div class="tags">'+Object.keys(checkNames).filter(x=>x!==k).map(x=>'<button type="button" class="tag" data-act="other:'+x+'">'+content.checks[x].picture+' '+checkNames[x]+'</button>').join('')+'</div></section><small>This can’t tell you that you have or don’t have something.<br>'+text.source+'</small></div>',(a,v)=>{
    if(a==='say'){mine={...mine,[s]:v};keep(mine);if(i<list.length-1)i++;else asking=false;return show()}
    if(a==='before'){i--;return show()}
    if(a==='again'){i=0;asking=true;return show()}
    if(a==='other')return checkPage(v,seen,mine,hormonal,{keep,report})
    if(a==='report'){sheet.close();return report()}
   })
  sheet.scrollTop=0
 }
 show()
}
// ---- learn
/** The way to Whity's answers: ask.mjs. */
export const askCard=()=>'<button type="button" class="read askcard" data-tone="pink" data-act="ask">'+whity('whity_hi')+'<span><strong>Ask Whity</strong><small>About your cycle, your mood or your body.</small></span></button>'
export function learn(today,extras,goal,shelf,now){
 const chips=[['','For you'],...content.shelves,['saved','Kept']],list=shown(today,extras,goal,shelf)
 return '<div class="filters shelf" role="group" aria-label="What to read">'+chips.map(([k,n])=>'<button type="button" data-act="shelf:'+k+'" aria-pressed="'+(k===shelf)+'">'+n+'</button>').join('')+'</div>'+(shelf?'':askCard())+'<div class="reads">'+
  (list.map((s,i)=>'<button type="button" class="read" data-tone="'+s.tone+'" data-act="read:'+i+'">'+whity(s.art)+'<span><strong>'+s.picture+' '+esc(s.title)+'</strong><small>'+esc(s.cards[0][0])+(extras.read?.[s.id]?' · ✓ read':'')+'</small></span></button>').join('')||'<p class="empty">Tap the heart in a story to keep it here.</p>')+'</div>'+
  (shelf?'':'<h2 class="onsky">Courses</h2><div class="reads">'+content.journeys.filter(j=>!j.goals.length||j.goals.includes(goal)).map(j=>{const s=E.journey(j.sessions.length,extras.journeys?.[j.id]||[],now);return line('course:'+j.id,j.picture,j.title,s.done?s.done+' of '+j.sessions.length+' done':j.intro)}).join('')+'</div>'+
  '<button type="button" class="read calm" data-tone="lilac" data-act="calm"><span><strong>🎧 A calm minute</strong><small>Breathe along, with rain, waves or a heartbeat.</small></span></button>')
}
export const shown=(today,extras,goal,shelf)=>!shelf?today:shelf==='saved'?content.stories.filter(s=>(extras.saved||[]).includes(s.id)):content.stories.filter(s=>s.shelf===shelf&&(!s.goals.length||s.goals.includes(goal)||shelf==='baby'||shelf==='sex'))
/** Stories, card by card. */
export function story(list,first,extras,{read,save}){
 let i=first,c=0
 const show=()=>{
  const s=list[i],kept=(extras().saved||[]).includes(s.id),last=c===2&&i===list.length-1
  modal(s.picture+' '+s.title,'<div class="story"><div class="steps" aria-hidden="true">'+[0,1,2].map(k=>'<i'+(k<=c?' class="on"':'')+'></i>').join('')+'</div><article data-tone="'+s.tone+'" data-act="next" aria-live="polite">'+whity(s.art)+'<h3>'+esc(s.cards[c][0])+'</h3><p>'+esc(s.cards[c][1])+'</p>'+(c===2&&s.source?'<small>Written by us. Source: '+esc(s.source)+'</small>':'')+'</article><div class="row">'+btn('prev','Back','light')+btn('keep',icon('heart')+(kept?' Kept':' Keep'),kept?'primary':'light')+btn('next',last?'Done':'Next','primary')+'</div></div>',a=>{
   if(a==='keep'){const all=extras().saved||[];save(kept?all.filter(x=>x!==s.id):[...all,s.id]);return show()}
   if(a==='prev'){if(c)c--;else if(i){i--;c=2}return show()}
   if(c<2){c++;return show()}
   read(s.id);if(i<list.length-1){i++;c=0;return show()}
   sheet.close()
  })
  const back=$('[data-act=prev]',sheet);back.disabled=!c&&!i
 }
 show()
}
const clock=()=>{const d=new Date(),p=n=>String(n).padStart(2,'0');return d.getFullYear()+'-'+p(d.getMonth()+1)+'-'+p(d.getDate())+'T'+p(d.getHours())+':'+p(d.getMinutes())}
export {clock}
/** A course: one short session a day. The next one opens at midnight. */
export function course(id,times,keep){
 const j=content.journeys.find(x=>x.id===id);let open=null
 const show=()=>{
  const s=E.journey(j.sessions.length,times(),clock()),x=open==null?null:j.sessions[open],now=open===s.done&&s.open
  modal(x?.title||j.title,x?'<div class="cypage">'+card(j.tone,whity(j.art)+x.words.map(w=>'<p>'+w+'</p>').join(''),'session')+card('butter','<strong>Try this</strong><p>'+x.do+'</p>')+btn('done',now?'Done for today':'Back','primary')+'</div>':
   '<div class="cypage">'+card('mint','<div class="big">'+whity(j.art)+'<div><h3>'+(s.done>=j.sessions.length?'You did it all!':'Day '+(s.done+1)+' of '+j.sessions.length)+'</h3><p>'+(j.sessions[s.done]?many(j.sessions[s.done].minutes,'minute')+' today':j.intro)+'</p></div></div>')+j.sessions.map((x,i)=>i<s.done?line('open:'+i,'✓',x.title,'done'):i===s.done&&s.open?line('open:'+i,'▶',x.title,'today'):'<div class="line-link shut"><span aria-hidden="true">🔒</span><span class="grow"><strong>'+x.title+'</strong>'+(i===s.done?'<small>opens at midnight</small>':'')+'</span></div>').join('')+(s.open?btn('open:'+s.done,'Start today’s','primary'):s.done>=j.sessions.length?btn('over','Start over','light'):'')+'</div>',async(a,v)=>{
    if(a==='open')open=+v
    if(a==='done'){if(now)await keep([...times(),clock()]);open=null}
    if(a==='over')await keep([])
    show()
   });sheet.scrollTop=0
 }
 show()
}
// Quiet sounds worked out here, sample by sample, as in the app (CalmPlayer.kt): nothing to download.
const RATE=22050,LOOP=18
export function calmSound(kind,random=Math.random){
 let brown=0,low=0,high=0,drop=0,pitch=0,n=0
 return ()=>{
  const t=n++/RATE,white=random()*2-1,P=2*Math.PI;brown=(brown+.02*white)/1.02;low+=.12*(white-low);high=.85*high+.15*(white-low)
  if(kind==='rain'){if(random()<14/RATE){drop=.35*random();pitch=900+1400*random()}drop*=.9988;return high*.34+low*.12+drop*Math.sin(P*pitch*t)}
  if(kind==='waves'){const at=t%9/9,s=at<.35?Math.sin(at/.35*Math.PI/2):Math.exp(-(at-.35)*3.4);return brown*2.2*(.25+.75*s)+high*.2*s*s}
  if(kind==='wind')return (brown*2.4+low*.1)*(.55+.3*Math.sin(P*t/9)+.15*Math.sin(P*t/3+1))
  if(kind==='heart'){const at=t%1,thump=(from,deep,loud)=>at<from?0:loud*Math.exp(-(at-from)*16)*Math.sin(P*deep*(at-from));return thump(0,54,.95)+thump(.3,66,.6)+brown*.35}
  return brown*3
 }
}
let sound
export const hush=()=>{const s=sound;sound=null;if(s){try{s.gain.gain.setTargetAtTime(0,s.audio.currentTime,.2);setTimeout(()=>s.audio.close(),900)}catch{}}}
function play(kind){
 hush();const audio=new AudioContext(),next=calmSound(kind),size=RATE*LOOP,over=RATE*2,all=Float32Array.from({length:size+over},()=>Math.max(-1,Math.min(1,next()))*.7),buffer=audio.createBuffer(1,size,RATE),out=buffer.getChannelData(0)
 // The end runs over into the beginning, so the round can't be heard.
 for(let i=0;i<size;i++){const k=i<over?i/over:1;out[i]=all[i]*Math.sqrt(k)+(i<over?all[size+i]*Math.sqrt(1-k):0)}
 const from=audio.createBufferSource(),gain=audio.createGain();from.buffer=buffer;from.loop=true;gain.gain.setValueAtTime(0,audio.currentTime);gain.gain.linearRampToValueAtTime(1,audio.currentTime+1.5);from.connect(gain).connect(audio.destination);from.start();sound={audio,gain}
}
/** Where a round of breathing is: which step, seconds left, and how big the circle is. */
export function breathAt(steps,t){
 let at=t%steps.reduce((a,b)=>a+b);for(const [i,s] of steps.entries()){if(at<s){const p=at/s,e=p*p*(3-2*p);return [i,s-Math.floor(at),.6+.4*[e,1,1-e,0][i]]}at-=s}
 return [0,steps[0],.6]
}
export function calm(){
 let way=content.breaths[0],on='',start=performance.now()
 modal('A calm minute','<div class="cypage calmpage"><div class="breath"><i></i><div aria-live="polite"><strong></strong><span></span></div></div><div class="tags">'+content.breaths.map(b=>'<button type="button" class="tag" data-act="breath:'+b.id+'">'+b.title+'</button>').join('')+'</div><p class="why"></p><section class="stack"><h3>Sounds</h3><div class="tags">'+content.calm.map(s=>'<button type="button" class="tag" data-act="sound:'+s.id+'">'+s.picture+' '+s.title+'</button>').join('')+'</div></section></div>',(a,v)=>{
  if(a==='breath'){way=content.breaths.find(b=>b.id===v);start=performance.now()}
  if(a==='sound'){on=on===v?'':v;on?play(on):hush()}
  mark()
 })
 const root=$('.calmpage',sheet),word=$('.breath strong',root),left=$('.breath span',root),ring=$('.breath i',root),still=matchMedia('(prefers-reduced-motion:reduce)').matches||document.documentElement.dataset.motion==='off'
 const mark=()=>{for(const b of $$('[data-act]',root)){const [k,v]=b.dataset.act.split(':');b.setAttribute('aria-pressed',k==='breath'?v===way.id:v===on)}$('.why',root).textContent=way.why}
 const step=t=>{if(!root.isConnected||!sheet.open)return hush();const [i,s,size]=breathAt(way.steps,Math.max(0,t-start)/1000),w=['Breathe in','Hold','Breathe out','Hold'][i];if(word.textContent!==w)word.textContent=w;if(left.textContent!==String(s))left.textContent=s;if(!still)ring.style.transform='scale('+size.toFixed(4)+')';requestAnimationFrame(step)}
 mark();requestAnimationFrame(step)
}
// ---- pregnancy: what she counts stays in this browser. It is for the next hours, not for keeping.
const kept=k=>{try{return JSON.parse(localStorage.getItem('mw-count-'+k))||[]}catch{return []}},keepHere=(k,v)=>{try{v.length?localStorage.setItem('mw-count-'+k,JSON.stringify(v)):localStorage.removeItem('mw-count-'+k)}catch{}}
export function pregnancyCards(since,today){
 const p=pregnancy(since,today),w=content.weeks[Math.max(4,Math.min(41,p.week))],size=E.babySize(p.week),done=kept('week')
 return '<div class="minis two"><article class="mini plainmini"><strong>👶 Baby</strong><p>'+w.baby+'</p></article><article class="mini plainmini"><strong>🤰 You</strong><p>'+w.you+'</p></article></div>'+
  (w.todo.length?card('butter','<h2>This week</h2>'+w.todo.map((t,i)=>toggle('todo-'+i,t,done.includes(p.week+':'+i))).join(''),'todo'):'')+
  (size?card('mint','<h2>About '+size[0]+' cm and '+(size[1]<1000?size[1]+' g':(size[1]/1000).toFixed(1)+' kg')+'</h2><small>An average. Every baby grows at its own pace.</small>'):'')+(p.week>=24?'<div class="x-kicks"></div>':'')+(p.week>=36?'<div class="x-labour"></div>':'')+
  card('peach','<h2>☎️ Call your clinic now if</h2><p>You are bleeding, have strong pain, a bad headache or see flashes, have a fever, your waters break, or your baby moves less than usual.</p>')
}
let ticking
/** Brings the counters to life after they were drawn. */
export function counters(root,since,today){
 const week=pregnancy(since,today).week;clearInterval(ticking);let began=null
 for(const [i,b] of $$('.todo input',root).entries())b.onchange=()=>{const key=week+':'+i,all=kept('week').filter(x=>x!==key);keepHere('week',b.checked?[...all,key]:all)}
 const kicks=$('.x-kicks',root),labour=$('.x-labour',root),mmss=s=>Math.floor(s/60)+':'+String(Math.floor(s%60)).padStart(2,'0')
 const draw=()=>{
  if(kicks){const all=kept('kicks').filter(t=>Date.now()-t<432e5),min=all.length?Math.floor((Date.now()-all[0])/6e4):0
   kicks.innerHTML=card('pink','<h2>Your baby’s movements</h2>'+(all.length?'<strong class="count" aria-live="polite">'+many(all.length,'movement')+' · '+min+' min</strong>'+(all.length>=10?'<p>💗 Ten! Everything as it should be.</p>':E.movementsLow(all.length,min)?'<p>☎️ Less than ten in two hours, or fewer than usual for your baby? Call your clinic now, don’t wait.</p>':''):'<p>Lie on your side and tap for every kick, roll or push. Most babies get to ten within two hours.</p>')+btn('kick','It moved!','primary')+(all.length?btn('kicksover','Start again','light'):''))}
  if(labour){const all=kept('labour'),l=E.labour(all,Date.now())
   labour.innerHTML=card('lilac','<h2>Contractions</h2>'+(began?'<strong class="count">'+mmss((Date.now()-began)/1000)+'</strong>':l?'<strong>Every '+mmss(l.every)+' min, lasting '+l.lasting+' seconds</strong>':'<p>Tap when one begins and again when it ends.</p>')+(l?.time?'<p role="alert"><strong>☎️ Time to call your clinic: they come regularly, about every five minutes.</strong></p>':'')+btn('contraction',began?'It is over':'It begins','primary')+all.slice(-4).reverse().map(([s,n])=>'<small>'+new Date(s).toLocaleTimeString([],{hour:'2-digit',minute:'2-digit'})+' · '+mmss(n)+'</small>').join('')+(all.length&&!began?btn('labourover','Delete the list','light'):''))}
 }
 draw()
 return a=>{
  if(a==='kick')keepHere('kicks',[...kept('kicks').filter(t=>Date.now()-t<432e5),Date.now()])
  if(a==='kicksover')keepHere('kicks',[])
  if(a==='labourover')keepHere('labour',[])
  if(a==='contraction'){clearInterval(ticking);if(!began){began=Date.now();ticking=setInterval(()=>{const c=$('.count',labour);if(!labour.isConnected)return clearInterval(ticking);if(c)c.textContent=mmss((Date.now()-began)/1000)},250)}else{keepHere('labour',[...kept('labour'),[began,Math.max(1,Math.min(600,Math.round((Date.now()-began)/1000)))]].slice(-40));began=null}}
  draw()
 }
}
// ---- one day of the calendar, and her partner's page
export function dayPage(d,log,o,quiet,today,tags){
 const n=o?num(d)-num(o.lastStart)+1:0,open=d<=today&&num(today)-num(d)<=730,c=quiet||!o||d<o.lastStart||d>o.nextStart?null:E.conception(o,d),has=log&&Object.keys(log).some(k=>k!=='day')
 return card('pink','<h2>'+short(d)+(n>0&&n<61?' · Day '+n:'')+'</h2>'+(has?tags(log):open?'<p>Nothing written down for this day.</p>':'')+(c==null?'':'<small>Chance of a pregnancy: '+(c<1?'under 1%':'about '+c+'%')+'. An estimate, never birth control.</small>')+(open?btn('page:'+d,has?'Change this page':'Write it down','light'):''),'dayof')
}
export function partnerCards(o,today){
 const t=content.partner[o.phase],i=((num(today)%t.tips.length)+t.tips.length)%t.tips.length
 return '<section class="stack"><h2>How to help today</h2><small>'+t.title+'</small><ul>'+[...new Set([t.tips[i],t.tips[(i+1)%t.tips.length]])].map(x=>'<li>'+x+'</li>').join('')+'</ul></section>'+card('butter','<strong>Good to know</strong><p>'+t.know+'</p>')
}
export const never=name=>card('blue','<strong>What you never see</strong><p>'+esc(name)+'’s pages, symptoms, sex, tests, notes and self-checks. You only see the dates.</p>')
/** Everything as a table she can keep: opens in any spreadsheet. It never leaves the browser by itself. */
export function takeOut(days,logs,today){
 const a=document.createElement('a');a.href=URL.createObjectURL(new Blob(['\uFEFF'+E.table(days,logs)],{type:'text/csv'}));a.download='meyouww-cycle-'+today+'.csv';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),9000);note('Saved as a table.')
}
/** The self-checks she answered: what she said, and never a verdict. */
export function checksIn(cycles,diary,today){
 const answers=diary.extras?.checks||{},seen=E.noticed(cycles,diary.logs,today)
 return Object.keys(E.conditions).filter(k=>E.conditions[k].some(s=>s in answers)).map(k=>'<h2>Self-check: '+content.checks[k].title+'</h2><ul>'+Object.entries(E.check(k,seen,answers,diary.goal==='contraception').signs).filter(([,v])=>v!=='unknown').map(([s,v])=>'<li>'+content.signs[s].name+': '+{noticed:'noticed in the notes',confirmed:'yes',rejected:'no'}[v]+'</li>').join('')+'</ul>').join('')
}
