// The Android app's CycleMath, day for day, so both show the same dates from the same marked days.
const MIN_CYCLE=18,MAX_CYCLE=60,MIN_PERIOD=1,MAX_PERIOD=14,LEARN_AFTER=3,HISTORY=6,LUTEAL=14,FERTILE_BEFORE=5
const DAY=86400000
const num=s=>Date.UTC(+s.slice(0,4),+s.slice(5,7)-1,+s.slice(8,10))/DAY
const day=n=>new Date(n*DAY).toISOString().slice(0,10)
const clamp=(n,a,b)=>Math.min(b,Math.max(a,n))
const mean=a=>Math.round(a.reduce((x,y)=>x+y,0)/a.length)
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
export function outlook(days,setupCycle,setupPeriod,today){
 const now=num(today),runs=periods(days.filter(d=>num(d)<=now+1)).map(r=>[num(r.start),num(r.end)])
 if(!runs.length)return null
 const cycles=runs.slice(1).map((r,i)=>r[0]-runs[i][0]).filter(n=>n>=MIN_CYCLE&&n<=MAX_CYCLE).slice(-HISTORY)
 const lengths=runs.slice(0,-1).map(r=>r[1]-r[0]+1).filter(n=>n>=MIN_PERIOD&&n<=MAX_PERIOD).slice(-HISTORY)
 const learned=cycles.length>=LEARN_AFTER
 const cycleDays=clamp(learned?mean(cycles):setupCycle,MIN_CYCLE,MAX_CYCLE)
 const periodDays=clamp(lengths.length>=LEARN_AFTER?mean(lengths):setupPeriod,MIN_PERIOD,MAX_PERIOD)
 const [last,lastEnd]=runs.at(-1),next=last+cycleDays,earliest=last+periodDays
 const ovulation=Math.max(next-LUTEAL,earliest),fertile=Math.max(ovulation-FERTILE_BEFORE,earliest)
 const phaseOn=date=>{
  const n=num(date),k=n-last+1
  return n<last?null:k<=periodDays?'period':n>=fertile&&n<=ovulation?'fertile':n<fertile?'follicular':k<=cycleDays?'luteal':'late'
 }
 const expectedOn=date=>[next,next+cycleDays].some(s=>num(date)>=s&&num(date)<s+periodDays)
 return {lastStart:day(last),cycleDays,periodDays,learned,recentCycles:cycles,day:now-last+1,
  phase:now<=lastEnd?'period':phaseOn(today)||'follicular',nextStart:day(next),nextEnd:day(next+periodDays-1),
  daysUntil:next-now,lateBy:Math.max(0,now-next),ovulation:day(ovulation),fertileFrom:day(fertile),fertileTo:day(ovulation),phaseOn,expectedOn}
}
