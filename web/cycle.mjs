// The Android app's CycleMath and CycleInsights, day for day, so both show the same from the same days and logs.
// scripts/cycle_cases.json holds cases that both are tested against.
const MIN_CYCLE=18,MAX_CYCLE=60,MIN_PERIOD=1,MAX_PERIOD=14,LEARN_AFTER=3,HISTORY=6,LUTEAL=14,FERTILE_BEFORE=5
const DAY=86400000
export const num=s=>Date.UTC(+s.slice(0,4),+s.slice(5,7)-1,+s.slice(8,10))/DAY
export const day=n=>new Date(n*DAY).toISOString().slice(0,10)
const clamp=(n,a,b)=>Math.min(b,Math.max(a,n))
const sum=a=>a.reduce((x,y)=>x+y,0),mean=a=>Math.round(sum(a)/a.length)
const middle=a=>{const s=[...a].sort((x,y)=>x-y),n=s.length;return n%2?s[n>>1]:(s[n/2-1]+s[n/2])/2}
/** Runs of marked days. One forgotten day inside a run doesn't split it. */
export function periods(days){
 const runs=[]
 for(const n of [...new Set(days)].map(num).sort((a,b)=>a-b)){
  const last=runs.at(-1)
  if(last&&n-last[1]<=2)last[1]=n
  else runs.push([n,n])
 }
 return runs.map(([a,b])=>({start:day(a),end:day(b)}))
}
/** Leaves out the odd one: a cycle more than nine days from the middle of the others, once there are four. */
export const usual=lengths=>{if(lengths.length<4)return lengths;const m=middle(lengths);return lengths.filter(n=>Math.abs(n-m)<=9)}
/** The newer a cycle, the more it says about the next one. */
const recent=a=>Math.floor(sum(a.map((n,i)=>n*(i+1)))/sum(a.map((_,i)=>i+1))+.5)
/**
 * Ovulation seen in what was logged between two period starts, or null. A positive test comes about a day before it.
 * Without one, the temperature tells afterwards: three days in a row at least 0.2 above the highest of the six before.
 */
export function seenOvulation(logs,from,to){
 const here=logs.filter(l=>num(l.day)>=from&&num(l.day)<to).sort((a,b)=>num(a.day)-num(b.day))
 const test=here.find(l=>l.ovulation==='positive');if(test)return num(test.day)+1
 const t=here.filter(l=>l.temperature>0)
 for(let i=6;i+2<t.length;i++){
  const low=Math.max(...t.slice(i-6,i).map(l=>l.temperature)),up=t.slice(i,i+3)
  if(up.every(l=>Math.round((l.temperature-low)*100)>=20)&&num(up[2].day)-num(up[0].day)<=3)return num(up[0].day)-1
 }
 return null
}
/** Each cycle so far, oldest first; the last one is still going. */
export function history(days,logs,today){
 const now=num(today),runs=periods(days.filter(d=>num(d)<=now+1)).map(r=>[num(r.start),num(r.end)])
 return runs.map(([a,b],i)=>{
  const next=runs[i+1]?.[0]??null,seen=seenOvulation(logs,a,next??now+1)
  return {start:day(a),period:b-a+1,length:next==null?null:next-a,ovulation:seen==null?null:day(seen)}
 })
}
export function outlook(days,setupCycle,setupPeriod,today,logs=[]){
 const now=num(today),runs=periods(days.filter(d=>num(d)<=now+1)).map(r=>[num(r.start),num(r.end)])
 if(!runs.length)return null
 const cycles=runs.slice(1).map((r,i)=>r[0]-runs[i][0]).filter(n=>n>=MIN_CYCLE&&n<=MAX_CYCLE).slice(-HISTORY)
 const lengths=runs.slice(0,-1).map(r=>r[1]-r[0]+1).filter(n=>n>=MIN_PERIOD&&n<=MAX_PERIOD).slice(-HISTORY)
 const learned=cycles.length>=LEARN_AFTER,counted=usual(cycles)
 const cycleDays=clamp(learned?recent(counted):setupCycle,MIN_CYCLE,MAX_CYCLE)
 const periodDays=clamp(lengths.length>=LEARN_AFTER?mean(lengths):setupPeriod,MIN_PERIOD,MAX_PERIOD)
 const [last,lastEnd]=runs.at(-1),earliest=last+periodDays
 // How long after ovulation the period came, where both are known.
 const after=runs.slice(1).map((r,i)=>{const o=seenOvulation(logs,runs[i][0],r[0]);return o==null?0:r[0]-o}).filter(n=>n>=9&&n<=17).slice(-HISTORY)
 const luteal=after.length?mean(after):LUTEAL
 const seen=seenOvulation(logs,last,now+1),known=seen!=null&&seen>=earliest
 // Seen this time: the period follows it, whatever the calendar says.
 const next=known?seen+luteal:last+cycleDays
 const ovulation=known?seen:Math.max(next-luteal,earliest),fertile=Math.max(ovulation-FERTILE_BEFORE,earliest)
 // How far off it may be: what her cycles usually differ by, at least a day; less once ovulation was seen.
 const spread=known?1:learned?clamp(Math.ceil((Math.max(...counted)-Math.min(...counted))/2),1,7):3
 const phaseOn=date=>{
  const n=num(date),k=n-last+1
  return n<last?null:k<=periodDays?'period':n>=fertile&&n<=ovulation?'fertile':n<fertile?'follicular':n<next?'luteal':'late'
 }
 const expectedOn=date=>[next,next+cycleDays].some(s=>num(date)>=s&&num(date)<s+periodDays)
 return {lastStart:day(last),cycleDays,periodDays,learned,recentCycles:cycles,day:now-last+1,
  phase:now<=lastEnd?'period':phaseOn(today)||'follicular',nextStart:day(next),nextEnd:day(next+periodDays-1),
  daysUntil:next-now,lateBy:Math.max(0,now-next),ovulation:day(ovulation),fertileFrom:day(fertile),fertileTo:day(ovulation),
  spread,ovulationSeen:known,luteal,phaseOn,expectedOn}
}
/** The chance of pregnancy that day, from how many days before ovulation it is. An estimate, never birth control. */
export function chance(o,date){
 const before=num(o.ovulation)-num(date)
 return before>=0&&before<=2?'peak':before>=3&&before<=5?'high':before===-1||before>=6&&before<=8?'medium':'low'
}
/** What she may feel that day: logged at the same point of at least two earlier cycles, the most frequent first. */
export function expected(days,logs,o,date){
 const runs=periods(days).map(r=>num(r.start)),d=num(date),k=d-num(o.lastStart),left=num(o.nextStart)-d
 // Near the end of a cycle, count back from the next period: that is what these feelings follow.
 const end=left>=0&&left<=8,past=runs.slice(0,-1).map((a,i)=>[a,runs[i+1]]).filter(([a,b])=>b-a>=MIN_CYCLE&&b-a<=MAX_CYCLE).slice(-HISTORY)
 if(past.length<2)return []
 const seen=new Map()
 for(const [a,b] of past){
  const at=end?b-left:a+k,here=new Set()
  for(const l of logs){const n=num(l.day);if(n>=a&&n<b+(end?1:0)&&Math.abs(n-at)<=1)for(const s of [...l.symptoms||[],...l.feelings||[]])if(s!=='fine')here.add(s)}
  for(const s of here)seen.set(s,(seen.get(s)||0)+1)
 }
 return [...seen].filter(([,n])=>n>=2&&n*2>=past.length).map(([name,n])=>({name,times:n,of:past.length})).sort((x,y)=>y.times-x.times||(x.name<y.name?-1:1)).slice(0,4)
}
/** How often something was logged in each part of the cycle, over the whole cycles so far, the most frequent first. */
export function patterns(days,logs,o){
 const runs=periods(days),starts=runs.map(r=>num(r.start)),count=new Map()
 for(const l of logs){
  const n=num(l.day),i=starts.findLastIndex(a=>a<=n);if(i<0)continue
  const a=starts[i],b=starts[i+1]??num(o.nextStart),seen=i===starts.length-1?num(o.ovulation):seenOvulation(logs,a,b)??b-o.luteal
  const part=n<=num(runs[i].end)?'period':n>=seen-FERTILE_BEFORE&&n<=seen?'fertile':n<seen?'follicular':'luteal'
  for(const s of [...l.symptoms||[],...l.feelings||[]])if(s!=='fine'){const c=count.get(s)||{name:s,total:0,period:0,follicular:0,fertile:0,luteal:0};c.total++;c[part]++;count.set(s,c)}
 }
 return [...count.values()].sort((x,y)=>y.total-x.total||(x.name<y.name?-1:1)).slice(0,6)
}
/**
 * Things worth asking a doctor about, from her last six whole cycles. The limits are those gynaecologists use (FIGO):
 * 24 to 38 days from one period to the next, a period of at most 8 days, and cycles that differ by at most 9 days.
 */
export function signs(cycles,logs,o,today){
 const whole=cycles.filter(c=>c.length!=null&&c.length<=90).slice(-HISTORY),lengths=whole.map(c=>c.length),out=[],now=num(today)
 if(lengths.filter(n=>n<24).length>=2)out.push('short')
 if(lengths.filter(n=>n>38).length>=2)out.push('long')
 if(lengths.length>=3&&Math.max(...lengths)-Math.min(...lengths)>9)out.push('varied')
 if(cycles.slice(-HISTORY).filter(c=>c.period>8).length>=2)out.push('long_period')
 const between=logs.filter(l=>l.flow==='spotting'&&now-num(l.day)<=90&&!cycles.some(c=>{const n=num(l.day)-num(c.start);return n>=-2&&n<=c.period+1}))
 if(between.length>=3)out.push('spotting')
 if(o&&o.lateBy>=7)out.push('late')
 return out
}
/** Pregnancy, counted from the first day of the last period: weeks and days, and the due date 280 days on. */
export function pregnancy(since,today){
 const n=num(today)-num(since),w=Math.floor(n/7)
 return {week:w,day:n-w*7,due:day(num(since)+280),left:Math.max(0,280-n),trimester:w<13?1:w<28?2:3}
}
