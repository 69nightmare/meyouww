// The Android app's CycleEngine, day for day: chances for each day, what may be felt, trends, self-checks, the pill, pregnancy
// tools, stories and courses. It runs in the browser from what she marked and wrote. scripts/cycle_cases.json checks both.
import {num,day,periods,usual,seenOvulation} from './cycle.mjs'
const MIN_CYCLE=18,MAX_CYCLE=60,HISTORY=6,round=Math.round,sum=a=>a.reduce((x,y)=>x+y,0),mean=a=>sum(a)/a.length,clamp=(n,a,b)=>Math.min(b,Math.max(a,n))
const middle=a=>{const s=[...a].sort((x,y)=>x-y),n=s.length;return n%2?s[n>>1]:(s[n/2-1]+s[n/2])/2}
/** Why ovulation and fertile days are not shown: hormones, or cycles of a length where a guess is worth nothing. */
export const hidden=(o,hormonal)=>hormonal?'hormones':o.cycleDays<20||o.cycleDays>60?'length':null
export function scatter(o){
 if(o.ovulationSeen)return 1.2
 const lengths=usual(o.recentCycles),prior=3
 if(lengths.length<2)return prior+.5
 const m=mean(lengths),s=sum(lengths.map(n=>(n-m)**2))
 return clamp(Math.sqrt((s+2*prior*prior)/(lengths.length+1)),1,9)
}
/** The chance of a start on each day from today on, the days that hold 80 % of it, and how sure that is. */
export function startForecast(o,today){
 const sd=scatter(o),reach=Math.max(3,round(sd*3)),now=num(today),next=num(o.nextStart)
 const first=Math.max(next-reach,o.lateBy>0?now:Math.min(now,next)),last=Math.max(next+reach,first+6),raw=[]
 for(let d=Math.max(first,now);d<=last;d++){const z=(d-next)/sd;raw.push([d,Math.exp(-.5*z*z*(z>0?.8:1))])}
 const all=sum(raw.map(r=>r[1])),days=raw.map(([d,c])=>({date:day(d),chance:c/all}));let best=[0,days.length-1]
 for(let a=0;a<days.length;a++){let s=0;for(let b=a;b<days.length;b++){s+=days[b].chance;if(s>=.8){if(b-a<best[1]-best[0])best=[a,b];break}}}
 const sureness=o.ovulationSeen||o.recentCycles.length>=4&&sd<=2.5?'high':o.learned&&sd<=4.5?'medium':'low'
 return {days,from:days[best[0]].date,to:days[best[1]].date,sureness,cycles:o.recentCycles.length}
}
export function fertileDays(o,hormonal=false){
 if(hidden(o,hormonal))return null
 const extra=o.ovulationSeen?0:clamp(o.learned?round(scatter(o)-2.5):3,0,3),earliest=num(o.lastStart)+o.periodDays,ov=num(o.ovulation)
 return [day(Math.max(ov-5-extra,earliest)),day(Math.max(ov+1+extra,earliest))]
}
const STUDY={5:.10,4:.16,3:.14,2:.27,1:.31,0:.33}
/** The chance of a pregnancy from sex that day, in percent (Wilcox, 1995), smoothed by how unsure the day of ovulation is. */
export function conception(o,date,hormonal=false){
 if(hidden(o,hormonal))return null
 const sd=o.ovulationSeen?.7:clamp(scatter(o)*.8,1,5),ov=num(o.ovulation),d=num(date);let s=0,weight=0
 for(let off=-12;off<=12;off++){const w=Math.exp(-.5*(off/sd)*(off/sd));s+=w*(STUDY[ov+off-d]||0);weight+=w}
 return round(s/weight*100)
}
/** What she may feel over the next days. A day without a page is unknown, not "nothing". Newer cycles count more. */
export function felt(days,logs,o,today,ahead=14){
 const starts=periods(days).map(r=>num(r.start)),past=starts.slice(0,-1).map((a,i)=>[a,starts[i+1]]).filter(([a,b])=>b-a>=MIN_CYCLE&&b-a<=MAX_CYCLE).slice(-HISTORY)
 if(past.length<2)return []
 const pages=new Map(logs.map(l=>[num(l.day),new Set([...l.symptoms||[],...l.feelings||[]].filter(w=>w!=='fine'&&w!=='calm'))])),count=new Map()
 for(const p of pages.values())for(const w of p)count.set(w,(count.get(w)||0)+1)
 const last=num(o.lastStart),next=num(o.nextStart),now=num(today),out=[]
 for(const [name,times] of count){
  if(times<2)continue
  let seenMost=0,of=0
  const chances=Array.from({length:ahead},(_,i)=>{
   const date=now+i,since=date-last,left=next-date;let yes=0,known=0,seen=0,counted=0
   past.forEach(([a,b],k)=>{
    // The second half of a cycle follows the next period, the first half the last one.
    const at=left<=13?b-left:a+since,near=[-1,0,1].filter(d=>pages.has(at+d)).map(d=>pages.get(at+d).has(name)?d===0?1:.75:0)
    if(!near.length)return
    const weight=1+.25*k,hit=Math.max(...near);yes+=weight*hit;known+=weight;counted++;if(hit>0)seen++
   })
   if(seen>seenMost){seenMost=seen;of=counted}
   return {date:day(date),chance:counted?yes/(known+1):0}
  }),peak=chances.reduce((m,d)=>d.chance>m.chance?d:m)
  if(seenMost>=2&&peak.chance>=.35)out.push({name,days:chances,peak,seen:seenMost,cycles:of})
 }
 return out.sort((x,y)=>y.peak.chance-x.peak.chance||(x.name<y.name?-1:1))
}
/** Her last whole cycles next to her own middle: more than a week from it stands out. */
export function trend(cycles,last=6){
 const whole=cycles.filter(c=>c.length!=null).slice(-last);if(whole.length<2)return null
 const lengths=whole.map(c=>c.length),m=middle(lengths)
 return {points:whole.map(c=>{const off=c.length-m;return {cycle:c,from:round(off),stands:off>7?'longer':off<-7?'shorter':'usual',outside:c.length<24||c.length>38}}),middle:m,spread:Math.max(...lengths)-Math.min(...lengths),periodMiddle:middle(whole.map(c=>c.period))}
}
// ---- self-checks: rules anyone can read. The Rotterdam criteria, NICE NG73 and NG88, and DSM-5.
export const conditions={
 pcos:['irregular','extra_hair','acne_lasting','hair_thinning','scan_ovaries'],
 endometriosis:['period_pain_stops_me','pelvic_pain_long','pain_sex','pain_bowel','pain_bladder','trying_long'],
 fibroids:['heavy','long_period','pressure_belly','pee_often','back_or_bowel','told_fibroids'],
 pmdd:['mood_before','mood_strong','body_before','gone_after','gets_in_way','most_cycles'],
 heavy_periods:['heavy','clots_large','soaks_hourly','long_period','worn_out','breathless']
}
/** What her pages and dates already show, before any question is asked. */
export function noticed(cycles,logs,today){
 const out=[],now=num(today),lengths=cycles.map(c=>c.length).filter(n=>n!=null).slice(-6),recent=logs.filter(l=>now-num(l.day)>=0&&now-num(l.day)<=180)
 const months=test=>new Set(recent.filter(test).map(l=>l.day.slice(0,7))).size,has=(l,k,w)=>(l[k]||[]).includes(w)
 if(lengths.length>=3&&(lengths.filter(n=>n>35||n<21).length>=2||Math.max(...lengths)-Math.min(...lengths)>9))out.push('irregular')
 if(cycles.slice(-6).filter(c=>c.length!=null&&c.period>7).length>=2)out.push('long_period')
 if(months(l=>l.flow==='heavy')>=3)out.push('heavy')
 if(months(l=>has(l,'symptoms','acne'))>=4)out.push('acne_lasting')
 if(recent.filter(l=>has(l,'symptoms','tired')||has(l,'feelings','low_energy')).length>=20)out.push('worn_out')
 const low=['sad','anxious','irritable','mood_swings'],lowDays=from=>logs.filter(l=>{const n=num(l.day)-from;return n>=0&&n<=6&&(l.feelings||[]).some(f=>low.includes(f))}).length
 if(cycles.map(c=>num(c.start)).slice(-4).slice(1).filter(s=>lowDays(s-7)>=3&&lowDays(s+3)<=1).length>=2)out.push('mood_before','gone_after')
 return out
}
/** `hormonal`: with a pill, ring or patch the bleeding says nothing about her own cycle. */
export function check(condition,seen,answers,hormonal=false){
 const list=conditions[condition],signs=Object.fromEntries(list.map(s=>[s,answers[s]==='yes'?'confirmed':answers[s]==='no'?'rejected':seen.includes(s)&&!(hormonal&&s==='irregular')?'noticed':'unknown']))
 const has=s=>['confirmed','noticed'].includes(signs[s]),count=(...n)=>n.filter(has).length,answered=Object.values(signs).filter(s=>s!=='unknown').length;let match
 if(condition==='pcos'){const of=[has('irregular'),count('extra_hair','acne_lasting','hair_thinning')>0,has('scan_ovaries')].filter(Boolean).length;match=of>=2?'strong':of?'some':'no'}
 if(condition==='endometriosis'){const pain=count('period_pain_stops_me','pelvic_pain_long','pain_sex','pain_bowel','pain_bladder');match=pain>=2||pain===1&&has('trying_long')?'strong':pain?'some':'no'}
 if(condition==='fibroids'){const bleeding=count('heavy','long_period')>0,pressing=count('pressure_belly','pee_often','back_or_bowel');match=has('told_fibroids')||bleeding&&pressing>=1||pressing>=3?'strong':bleeding||pressing?'some':'no'}
 if(condition==='pmdd'){const timed=has('mood_before')&&has('gone_after');match=timed&&has('mood_strong')&&has('gets_in_way')&&has('most_cycles')&&has('body_before')?'strong':timed||has('mood_before')&&has('gets_in_way')?'some':'no'}
 if(condition==='heavy_periods'){const much=count('heavy','clots_large','soaks_hourly','long_period');match=has('soaks_hourly')||much>=2?'strong':much?'some':'no'}
 // "No" needs most of it answered. Silence is not a no.
 if(match==='no'&&answered*2<list.length)match='none'
 return {match,signs,answered,soon:has('soaks_hourly')||condition==='heavy_periods'&&has('breathless')}
}
// ---- pill, ring and patch
export const methods={pill21:[21,7],pill24:[24,4],pill28:[28,0],pill91:[84,7],mini_pill:[28,0],ring:[21,7],patch:[21,7],injection:[91,0]}
export const daily=type=>type.startsWith('pill')||type==='mini_pill'
export function methodDay(type,start,today){
 const n=num(today)-num(start);if(n<0)return null
 const [on,off]=methods[type],length=on+off,at=n%length
 return {day:at+1,resting:at>=on,nextRound:day(num(today)+length-at),changeToday:type==='patch'?at%7===0&&at<=21:type==='ring'?at===0||at===21:at===0}
}
/** The last time pills were left out, if it still matters. One forgotten pill, then the next on time, needs nothing. */
export function trouble(type,start,taken,today){
 if(!daily(type))return null
 const now=num(today),due=Array.from({length:21},(_,i)=>day(now-21+i)).filter(d=>d>=start&&!methodDay(type,start,d).resting),from=due.findIndex(d=>taken.has(d));if(from<0)return null
 const end=due.findLastIndex(d=>!taken.has(d));if(end<from)return null
 let first=end;while(first>from+1&&!taken.has(due[first-1]))first--
 const days=due.slice(first,end+1),since=due.length-1-end+(taken.has(today)?1:0),still=since===0
 return still||(type==='mini_pill'?since<2:days.length>=2&&since<7)?{days,late:days.length*24,week:Math.floor((methodDay(type,start,days[0]).day-1)/7)+1,now:still}:null
}
/** The FSRH's rules. The leaflet of her own pill comes first, and the page says so. */
export function missed(type,late,week,sex){
 if(!daily(type))return []
 const out=['take_now']
 if(type==='mini_pill'){if(late>=3){out.push('take_now_and_backup');if(sex)out.push('ask_about_emergency')}}
 else if(late>=48){out.push('take_now_and_backup');if(week>=3)out.push('skip_break');if(week<=1&&sex)out.push('ask_about_emergency')}
 return out
}
// ---- pregnancy
const SIZES={6:[.5,1],7:[1,1],8:[1.6,1],9:[2.3,2],10:[3.1,4],11:[4.1,7],12:[5.4,14],13:[7.4,23],14:[8.7,43],15:[10.1,70],16:[11.6,100],17:[13,140],18:[14.2,190],19:[15.3,240],20:[25.6,300],21:[26.7,360],22:[27.8,430],23:[28.9,500],24:[30,600],25:[34.6,660],26:[35.6,760],27:[36.6,875],28:[37.6,1005],29:[38.6,1153],30:[39.9,1319],31:[41.1,1502],32:[42.4,1702],33:[43.7,1918],34:[45,2146],35:[46.2,2383],36:[47.4,2622],37:[48.6,2859],38:[49.8,3083],39:[50.7,3288],40:[51.2,3462],41:[51.7,3597],42:[52,3685]}
export const babySize=week=>SIZES[week]||null
/** From the last hour (`all`: [start in ms, seconds]): about every five minutes, a minute long, for an hour is when most clinics want a call. */
export function labour(all,now){
 const list=all.filter(([s])=>now-s>=0&&now-s<=75*6e4).sort((a,b)=>a[0]-b[0]);if(list.length<3)return null
 const every=Math.floor(mean(list.slice(1).map((c,i)=>Math.floor((c[0]-list[i][0])/1000)))),lasting=round(mean(list.map(c=>c[1]))),span=list.at(-1)[0]-list[0][0]
 return {every,lasting,time:every<=330&&lasting>=50&&span>=55*6e4}
}
export const movementsLow=(count,minutes)=>count<10&&minutes>=120
// ---- the month, stories and courses
export function month(ym,days,logs,cycles){
 const pages=logs.filter(l=>l.day.startsWith(ym)&&Object.keys(l).some(k=>k!=='day')),avg=k=>{const v=pages.map(p=>p[k]).filter(n=>n!=null);return v.length?mean(v):null}
 const most=k=>{const c=new Map();for(const p of pages)for(const w of p[k]||[])if(w!=='fine')c.set(w,(c.get(w)||0)+1);return [...c].sort((a,b)=>b[1]-a[1]||(a[0]<b[0]?-1:1)).slice(0,5)}
 const ended=cycles.filter(c=>c.length!=null&&day(num(c.start)+c.length).startsWith(ym)),cycle=ended.at(-1)||null
 return {pages:pages.length,periodDays:days.filter(d=>d.startsWith(ym)).length,top:most('symptoms'),feelings:most('feelings'),sleep:avg('sleep'),water:avg('water'),active:pages.filter(p=>(p.activity||[]).some(a=>a!=='rest')).length,cycle,before:cycle&&cycles[cycles.indexOf(cycle)-1]||null}
}
/** Java's String.hashCode, so the app and the website shuffle alike. */
const hash=s=>{let h=0;for(let i=0;i<s.length;i++)h=Math.imul(31,h)+s.charCodeAt(i)|0;return h}
/** Today's stories: about what she wrote today, then what she may feel, where she is and what she tracks for. The same all day. */
export function stories(all,today,goal,phase,log,soon,read,count=5){
 const now=new Set([...log?.symptoms||[],...log?.feelings||[]]),likely=new Set(soon.filter(f=>f.days[0].chance>=.35).map(f=>f.name)),t=num(today)
 const score=s=>{
  if(s.goals.length&&!s.goals.includes(goal))return -1
  const topics=[...new Set(s.topics)];let n=1+6*topics.filter(x=>now.has(x)).length+4*topics.filter(x=>likely.has(x)).length
  if(phase&&topics.includes(phase))n+=3
  if(s.goals.includes(goal))n+=2
  const last=read[s.id];if(last&&last!==today&&t-num(last)<30)n-=20
  return n
 }
 return all.map(s=>[s,score(s),hash(s.id+t)&0xffff]).filter(([,n])=>n>0||n>=-19&&n<=-10).sort((a,b)=>b[1]-a[1]||a[2]-b[2]).map(x=>x[0]).slice(0,count)
}
/** One session a day: the next opens at midnight after the last was finished. Times are on her clock: 2026-12-31T21:00. */
export function journey(sessions,finished,now){
 const done=Math.min(finished.length,sessions);if(done>=sessions)return {done,open:false}
 const last=finished.reduce((m,t)=>t>m?t:m,'');return {done,open:!last||now.slice(0,10)>last.slice(0,10)}
}
/** Everything she wrote as a table, one line for each day. A note that begins like a formula must stay words. */
export function table(days,logs){
 const period=new Set(days),byDay=new Map(logs.map(l=>[l.day,l])),cell=v=>{let s=String(v??'');if(/^[=+\-@\t\r]/.test(s))s="'"+s;return /[,"\r\n]/.test(s)?'"'+s.replaceAll('"','""')+'"':s},list=v=>(v||[]).join(' ')
 return [['day','period','flow','symptoms','feelings','discharge','sex','ovulation test','pregnancy test','pill','activity','life','water','sleep','temperature','weight','note'],...[...new Set([...period,...byDay.keys()])].sort().map(d=>{const l=byDay.get(d)||{};return [d,period.has(d)?'yes':'',l.flow,list(l.symptoms),list(l.feelings),l.discharge,list(l.sex),l.ovulation,l.pregnancy,l.pill?'yes':'',list(l.activity),list(l.life),l.water,l.sleep,l.temperature,l.weight,l.note]})].map(r=>r.map(cell).join(',')).join('\r\n')+'\r\n'
}
/** What Whity may read before she answers: the same short lines as in the app (CycleAsk.kt), and only what she switched on.
 *  Her notes, sex, tests, weight and temperature are never among them. */
export function facts(diary,cycles,o,today,{dates,felt}){
 const out=[],goal=diary.goal,days=n=>n+' '+(n===1?'day':'days')
 if(dates){
  out.push('Today is '+today+'.')
  if(goal==='pregnant'&&diary.since)out.push('She is pregnant, week '+Math.trunc((num(today)-num(diary.since))/7)+'.')
  else{
   out.push(goal==='conceive'?'She is trying for a baby.':goal==='contraception'?'She uses hormonal contraception.':'She tracks her cycle.')
   const plan=goal==='contraception'&&diary.extras?.method,at=plan&&methods[plan.type]?methodDay(plan.type,plan.start,today):null
   if(at)out.push('Method: '+plan.type.replaceAll('_',' ')+', day '+at.day+' of the round'+(at.resting?', in the break':'')+'.')
   if(o){
    out.push('Cycle day '+o.day+'.'+(goal==='contraception'?'':' Phase: '+o.phase+'.'))
    if(o.lateBy>0)out.push('Her period is '+days(o.lateBy)+' late.')
    else{const f=startForecast(o,today);out.push('Next period most likely '+f.from+' to '+f.to+'.')}
    const f=goal==='conceive'&&fertileDays(o);if(f)out.push('Fertile days, an estimate: '+f[0]+' to '+f[1]+'.')
   }
   const last=cycles.map(c=>c.length).filter(n=>n!=null).slice(-6);if(last.length)out.push('Last cycle lengths in days: '+last.join(', ')+'.')
   if(cycles.length)out.push('Days marked in her latest period: '+cycles.at(-1).period+'.')
  }
 }
 if(felt){
  const count=new Map();for(const l of diary.logs.slice().sort((a,b)=>a.day<b.day?-1:a.day>b.day?1:0)){const ago=num(today)-num(l.day);if(ago>=0&&ago<=13)for(const w of [...(l.symptoms||[]),...(l.feelings||[])])if(w!=='fine')count.set(w,(count.get(w)||0)+1)}
  const most=[...count].sort((a,b)=>b[1]-a[1]).slice(0,8);if(most.length)out.push('Felt in the last 14 days: '+most.map(([w,n])=>w.replaceAll('_',' ')+' '+n+'x').join(', ')+'.')
 }
 return out
}
