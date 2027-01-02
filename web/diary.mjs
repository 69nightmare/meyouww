// The cycle diary's pieces, as in the app (feature/cycle: DiaryCards.kt, LogSheet.kt): the week, today's page, what the
// days and notes say, and a report to print. planner.mjs puts them on the page. Only its owner ever gets any of this.
import {btn,ib,icon,esc,modal,sheet,toggle,$,$$} from './ui.mjs'
import {groups,tips,signWords,sizes,trimesters,nameOf,pictureOf} from './cycle-log.mjs'
import {num,day,history,chance,patterns,signs,pregnancy} from './cycle.mjs'
const at=s=>new Date(s+'T12:00:00'),many=(n,one,more=one+'s')=>n+' '+(n===1?one:more)
export const long=s=>at(s).toLocaleDateString([],{weekday:'long',day:'numeric',month:'long'})
const short=s=>at(s).toLocaleDateString([],{day:'numeric',month:'short'})
const felt=w=>groups.find(g=>g[0]==='symptoms')[3].find(x=>x[0]===w)||groups.find(g=>g[0]==='feelings')[3].find(x=>x[0]===w)
const blank=log=>!log||!Object.keys(log).some(k=>k!=='day')
const listOf=v=>v==null?[]:Array.isArray(v)?v:[v]
const chances={low:'Low',medium:'Medium',high:'High',peak:'Highest'},parts={period:'Period',follicular:'Follicular',fertile:'Fertile',luteal:'Luteal'}
export const goals={track:'🌸 My cycle',conceive:'🌷 I’d like to get pregnant',contraception:'💊 I use hormonal birth control',pregnant:'🤰 I’m pregnant'}
/** This week: what each day is, whether something is written down, and its page a click away. */
export function week(o,marked,diary,today){
 const written=new Set(diary.logs.filter(l=>!blank(l)).map(l=>l.day)),quiet=['contraception','pregnant'].includes(diary.goal)
 return '<section class="days7" aria-label="This week">'+[-3,-2,-1,0,1,2,3].map(i=>{
  const d=day(num(today)+i),kind=marked.has(d)?'logged':quiet||!o?'':i>0&&o.expectedOn(d)?'expected':o.phaseOn(d)==='fertile'?'fertile':''
  const say=long(d)+({logged:', period',expected:', period expected',fertile:', fertile'}[kind]||'')+(written.has(d)?', something is written down':'')
  return '<button type="button" data-act="page:'+d+'" class="'+kind+(i?'':' now')+(written.has(d)?' written':'')+'" aria-label="'+esc(say)+'"'+(i>0?' disabled':'')+(i?'':' aria-current="date"')+'><small>'+at(d).toLocaleDateString([],{weekday:'narrow'})+'</small><b>'+at(d).getDate()+'</b><i></i></button>'
 }).join('')+'</section>'
}
const tag=(p,t)=>'<span class="tag">'+p+' '+esc(t)+'</span>'
/** What is on a page, as little tags. */
export function tagsOf(log){
 const numbers=[log.water&&tag('💧',many(log.water,'glass','glasses')),log.sleep!=null&&tag('😴',log.sleep+' h'),log.temperature&&tag('🌡️',log.temperature.toFixed(2)+' °C'),log.weight&&tag('⚖️',log.weight+' kg'),log.pill&&tag('💊','Took my medicine'),log.note&&tag('📝',log.note.length>40?log.note.slice(0,39)+'…':log.note)]
 return '<div class="tags">'+groups.flatMap(([f])=>listOf(log[f]).filter(w=>nameOf(f,w)).map(w=>tag(pictureOf(f,w),nameOf(f,w)))).join('')+numbers.filter(Boolean).join('')+'</div>'
}
export function pageCard(log,today){
 const none=blank(log)
 return '<section class="stack"><h2>How are you today?</h2>'+(none?'<p>Flow, mood, symptoms, sleep and more. The more you note, the better Meyouww knows your rhythm.</p>':
  tagsOf(log))+
  btn('page:'+today,icon('draw')+(none?' Write it down':' Change today’s page'),'primary')+'</section>'
}
export function dayCards(o,diary,today){
 const t=tips[o.phase],card=(tone,p,title,big,small)=>'<article class="mini" data-tone="'+tone+'"><small>'+p+' '+title+'</small><strong>'+esc(big)+'</strong>'+(small?'<small>'+esc(small)+'</small>':'')+'</article>'
 return '<div class="minis">'+(diary.goal==='contraception'?'':card('lilac','🌷','Chance of pregnancy',chances[chance(o,today)],(o.ovulationSeen?'From the ovulation you noted.':'An estimate from your dates.')+' Never use it as birth control.'))+
  (diary.goal==='contraception'?'':card('mint','💡','Good to know',t[((num(today)%t.length)+t.length)%t.length]))+'</div>'
}
export function historyCard(o,days,diary,today,all){
 const cycles=history(days,diary.logs,today),newest=[...cycles].reverse(),shown=all?newest:newest.slice(0,4),whole=cycles.map(c=>c.length).filter(n=>n>=18&&n<=60).slice(-6)
 const most=Math.min(60,Math.max(...shown.map(c=>c.length??Math.max(o.day,o.cycleDays)))),pct=n=>(Math.min(n,most)/most*100).toFixed(2)+'%'
 const lo=Math.min(...whole),hi=Math.max(...whole)
 return '<section class="stack cycles"><h2>Your cycles</h2>'+(whole.length>1?'<p>'+(hi-lo<=9?'Regular: between '+lo+' and '+hi+' days.':'They change a lot: between '+lo+' and '+hi+' days. Dates are less certain then.')+'</p>':'')+
  shown.map(c=>{
   const going=c.length==null,length=c.length??o.day,end=going?Math.max(length,o.cycleDays):length,ov=num(c.ovulation??(going?o.ovulation:day(num(c.start)+length-o.luteal)))-num(c.start),from=Math.max(ov-5,c.period)
   return '<div class="cyc"><div class="row between"><strong>'+(going?'This cycle: day '+length:many(length,'day'))+'</strong><small>'+short(c.start)+' · period '+many(c.period,'day')+'</small></div><div class="bar'+(going?' going':'')+'" aria-hidden="true"><i class="all" style="width:'+pct(end)+'"></i>'+
    (diary.goal!=='contraception'&&ov>=c.period&&ov<end?'<i class="fertile" style="left:'+pct(from)+';width:'+pct(ov-from+1)+'"></i>':'')+'<i class="logged" style="width:'+pct(c.period)+'"></i></div></div>'
  }).join('')+'<div class="row">'+(newest.length>4?btn('allcycles',all?'Show fewer':'Show all','light'):'')+btn('report',icon('download')+' Report for a doctor','light')+'</div></section>'
}
export function patternCard(o,days,diary){
 const list=patterns(days,diary.logs,o).filter(p=>p.total>1&&felt(p.name));if(!list.length)return ''
 return '<section class="stack"><h2>Your patterns</h2><p>When in your cycle things came up, from what you wrote down.</p><table class="patterns"><thead><tr><td></td>'+Object.values(parts).map(n=>'<th scope="col">'+n+'</th>').join('')+'</tr></thead><tbody>'+
  list.map(p=>{const w=felt(p.name),top=Math.max(...Object.keys(parts).map(k=>p[k]));return '<tr><th scope="row">'+w[2]+' '+esc(w[1])+'</th>'+Object.keys(parts).map(k=>'<td data-part="'+k+'"'+(p[k]/top<.35?' class="faint"':'')+' style="--much:'+(p[k]?Math.round(30+70*p[k]/top):10)+'%">'+(p[k]||'')+'</td>').join('')+'</tr>'}).join('')+'</tbody></table></section>'
}
const series=[['temperature','Temp.','°C',2],['weight','Weight','kg',1],['sleep','Sleep','h',1]]
export function chartCard(days,diary,today,picked){
 const from=num(today)-89,have=series.map(([k,...r])=>[k,...r,diary.logs.filter(l=>l[k]!=null&&num(l.day)>=from).map(l=>[num(l.day),l[k]])]).filter(s=>s[4].length>1);if(!have.length)return ''
 const [k,name,unit,digits,pts]=have.find(s=>s[0]===picked)||have[0],lo=Math.min(...pts.map(p=>p[1])),hi=Math.max(...pts.map(p=>p[1])),a=pts[0][0],span=Math.max(1,pts.at(-1)[0]-a)
 const W=600,H=170,x=d=>((d-a)/span*W).toFixed(1),y=n=>(hi===lo?H/2:(hi-n)/(hi-lo)*(H-20)+10).toFixed(1),wide=W/(span+1)
 return '<section class="stack"><h2>Your numbers</h2>'+(have.length>1?'<div class="filters" role="group" aria-label="Which numbers">'+have.map(s=>'<button type="button" data-act="chart:'+s[0]+'" aria-pressed="'+(s[0]===k)+'">'+s[1]+'</button>').join('')+'</div>':'')+
  '<div class="chart"><div><small>'+hi.toFixed(digits)+'</small><small>'+lo.toFixed(digits)+'</small></div><svg viewBox="0 0 '+W+' '+H+'" preserveAspectRatio="none" role="img" aria-label="'+name+' from '+pts[0][1].toFixed(digits)+' to '+pts.at(-1)[1].toFixed(digits)+' '+unit+'">'+
  days.map(num).filter(d=>d>=a&&d<=a+span).map(d=>'<rect x="'+(x(d)-wide/2).toFixed(1)+'" y="0" width="'+wide.toFixed(1)+'" height="'+H+'"/>').join('')+'<path class="grid" d="M0 10H'+W+'M0 '+H/2+'H'+W+'M0 '+(H-10)+'H'+W+'"/><polyline points="'+pts.map(p=>x(p[0])+','+y(p[1])).join(' ')+'"/></svg></div>'+
  '<div class="row between"><small>'+short(day(a))+'</small><small>'+short(day(a+span))+'</small></div></section>'
}
export function signCard(o,days,diary,today){
 const list=signs(history(days,diary.logs,today),diary.logs,o,today);if(!list.length)return ''
 return '<section class="stack signs"><h2>🩺 Worth asking a doctor about</h2>'+list.map(s=>'<div><strong>'+signWords[s][0]+'</strong><p>'+signWords[s][1]+'</p></div>').join('')+'<small>Often there is a harmless reason. This is not a diagnosis, and the report helps to explain it.</small></section>'
}
export function pregnancyCard(since,today){
 const p=pregnancy(since,today),s=sizes[Math.max(4,Math.min(40,p.week))]
 return '<section class="petals pregnant"><span class="size" aria-hidden="true">'+s[1]+'</span><h2>Week '+p.week+'</h2><p>and '+many(p.day,'day')+' · trimester '+p.trimester+'</p>'+(sizes[p.week]?'<strong>Your baby is about as big as '+s[0]+'</strong>':'')+
  '<div class="bar" aria-hidden="true"><i class="logged" style="width:'+Math.min(100,Math.max(3,(280-p.left)/2.8)).toFixed(1)+'%"></i></div><p><strong>Due around '+long(p.due)+'</strong> · '+many(p.left,'day')+' to go</p><p>'+trimesters[p.trimester-1]+'</p>'+
  '<small>Counted from your last period. A scan is more exact: go by the date your doctor gives you. Bleeding or strong pain? Call a doctor straight away.</small></section>'
}
/** "None" and "Everything's fine" don't go together with anything else. */
export function choose(field,one,chosen,word,on){
 const drive=w=>w.endsWith('_drive')
 if(!on)return chosen.filter(w=>w!==word)
 if(one)return [word]
 if(field==='sex')return [...chosen.filter(w=>word==='none'||drive(word)?drive(word)!==drive(w):w!=='none'),word]
 return word==='none'||word==='fine'?[word]:[...chosen.filter(w=>w!=='none'&&w!=='fine'),word]
}
const numbers=[['water','💧','Glasses of water',1,1,30,1,0],['sleep','😴','Hours of sleep',.5,0,24,8,1],['temperature','🌡️','Waking temperature (°C)',.05,34,42,36.5,2],['weight','⚖️','Weight (kg)',.1,20,400,55,1]]
/** One day's page. `last`: her latest numbers, so weight and temperature start near where they were. */
export function writePage(log,last,pill,save){
 const has=(f,w)=>listOf(log[f]).includes(w),FEW=9
 modal(long(log.day),'<form class="diary"><small>Only you can see this. Your partner never can, even if you share your dates.</small>'+
  '<label class="find"><span class="sr">Search</span><input type="search" placeholder="🔍 Search: cramps, sleep, pill…"></label>'+groups.map(([f,t,one,words])=>'<fieldset data-field="'+f+'"'+(one?' data-one':'')+'><legend>'+t+'</legend><div class="tags">'+words.map(([w,n,p],i)=>'<button type="button" class="tag'+(words.length>FEW+2&&i>=FEW&&!has(f,w)?' later':'')+'" data-word="'+w+'" aria-pressed="'+has(f,w)+'">'+p+' '+esc(n)+'</button>').join('')+(words.length>FEW+2?'<button type="button" class="tag rest">➕ '+words.filter(([w],i)=>i>=FEW&&!has(f,w)).length+' more</button>':'')+'</div></fieldset>').join('')+
  '<fieldset><legend>Numbers</legend>'+numbers.map(([k,p,n,step,lo,hi,from,digits])=>'<label class="number">'+p+' <span class="grow">'+n+'</span>'+'<button type="button" class="icon" data-act="less" aria-label="Less: '+n+'"><b>−</b></button>'+'<input name="'+k+'" type="number" inputmode="decimal" min="'+lo+'" max="'+hi+'" step="any" data-step="'+step+'" data-from="'+(last[k]??from)+'" data-digits="'+digits+'" value="'+(log[k]??'')+'" placeholder="–">'+ib('more','plus','More: '+n)+'</label>').join('')+'</fieldset>'+
  toggle('pill',pill?'Took my pill':'Took my medicine',log.pill)+'<label>Note<textarea name="note" maxlength="500" rows="3">'+esc(log.note||'')+'</textarea></label><button class="primary">Save</button></form>',(a,...r)=>{
   const input=$('input',r.at(-1).closest('label')),step=+input.dataset.step,has=input.value!==''
   if(a==='less'&&!has)return
   const next=has?+input.value+(a==='more'?step:-step):+input.dataset.from
   input.value=+Math.min(+input.max,Math.max(+input.min,next)).toFixed(+input.dataset.digits)
  },async f=>{
   const page={}
   for(const set of $$('fieldset[data-field]',sheet)){const on=$$('[aria-pressed=true]',set).map(b=>b.dataset.word);if(on.length)page[set.dataset.field]='one' in set.dataset?on[0]:on}
   for(const [k] of numbers){const v=f.get(k);if(v!=='')page[k]=k==='water'?Math.round(+v):+v}
   if(f.get('pill'))page.pill=true
   const words=String(f.get('note')).trim();if(words)page.note=words
   await save(page)
  })
 // Typing finds a word anywhere on the page. A long list starts with its first words.
 const find=$('.find input',sheet);find.oninput=()=>{const q=find.value.trim().toLowerCase();for(const set of $$('fieldset[data-field]',sheet)){const whole=q&&$('legend',set).textContent.toLowerCase().includes(q);set.classList.toggle('open',!!q);let any=false;for(const b of $$('[data-word]',set)){b.hidden=!!q&&!whole&&!b.textContent.toLowerCase().includes(q);any||=!b.hidden}set.hidden=!any}}
 find.onkeydown=e=>{if(e.key==='Enter')e.preventDefault()}
 for(const set of $$('fieldset[data-field]',sheet))set.onclick=e=>{
  if(e.target.closest('.rest'))return set.classList.add('open')
  const b=e.target.closest('[data-word]');if(!b)return
  const all=$$('[data-word]',set),on=choose(set.dataset.field,'one' in set.dataset,all.filter(x=>x.getAttribute('aria-pressed')==='true').map(x=>x.dataset.word),b.dataset.word,b.getAttribute('aria-pressed')!=='true')
  for(const x of all)x.setAttribute('aria-pressed',on.includes(x.dataset.word))
 }
}
/** A plain page about her last cycles, for the printer or a PDF. It never leaves the browser by itself.
 *  `more`: what the pages add, the self-checks she answered. */
export function report(o,days,diary,today,more=''){
 const cycles=history(days,diary.logs,today),whole=cycles.filter(c=>c.length!=null).slice(-12),lengths=whole.map(c=>c.length),mean=a=>+(a.reduce((x,y)=>x+y,0)/a.length).toFixed(1),full=s=>at(s).toLocaleDateString([],{day:'numeric',month:'long',year:'numeric'})
 const found=signs(cycles,diary.logs,o,today),tests=diary.logs.filter(l=>(l.ovulation||l.pregnancy)&&num(today)-num(l.day)<=180)
 const box=document.createElement('article');box.id='report'
 box.innerHTML='<h1>Cycle report</h1><small>Made with Meyouww on '+full(today)+', from what was marked and noted in the app.</small><h2>Summary</h2><p>Last period started on '+full(o.lastStart)+'</p>'+
  (lengths.length?'<p>Cycle length: '+mean(lengths)+' days on average ('+Math.min(...lengths)+' to '+Math.max(...lengths)+', over '+many(lengths.length,'cycle')+')</p><p>Period length: '+mean(whole.map(c=>c.period))+' days on average</p>':'')+
  (found.length?'<h2>Worth asking a doctor about</h2><ul>'+found.map(s=>'<li>'+signWords[s][1]+'</li>').join('')+'</ul>':'')+
  (whole.length?'<h2>Cycles</h2><table><tr><th>Start</th><th>Cycle</th><th>Period</th><th>Ovulation seen</th></tr>'+[...whole].reverse().map(c=>'<tr><td>'+full(c.start)+'</td><td>'+many(c.length,'day')+'</td><td>'+many(c.period,'day')+'</td><td>'+(c.ovulation?full(c.ovulation):'–')+'</td></tr>').join('')+'</table>':'')+
  (patterns(days,diary.logs,o).length?'<h2>Symptoms and moods</h2><ul>'+patterns(days,diary.logs,o).filter(p=>felt(p.name)).map(p=>'<li>'+esc(felt(p.name)[1])+': '+many(p.total,'time')+'</li>').join('')+'</ul>':'')+
  (tests.length?'<h2>Tests in the last six months</h2><ul>'+tests.flatMap(l=>['ovulation','pregnancy'].filter(k=>l[k]).map(k=>'<li>'+full(l.day)+': '+(k==='ovulation'?'ovulation':'pregnancy')+' test, '+nameOf(k,l[k]).toLowerCase()+'</li>')).join('')+'</ul>':'')+
  more+'<small>These are personal notes and estimates, not a medical record or a diagnosis.</small>'
 $('#report')?.remove();document.body.append(box);addEventListener('afterprint',()=>box.remove(),{once:true});print()
}
