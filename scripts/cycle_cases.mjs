// Writes scripts/cycle_cases.json: made-up cycles, and what web/cycle.mjs says about them. The website's tests and the
// app's CycleCasesTest both check against it, so the two can't drift apart. Run it again after changing the rules, and
// read the difference before keeping it.
import {readFileSync,writeFileSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
import * as E from '../web/cycle-engine.mjs'
import {outlook,history,chance,expected,patterns,signs,pregnancy,day,num} from '../web/cycle.mjs'
// What the engine makes of the same cycles, in numbers that can be compared to the last digit that matters.
const content=JSON.parse(readFileSync(new URL('../feature/cycle/src/main/assets/cycle/content.json',import.meta.url),'utf8'))
export function engine(c,all=content.stories){
 const o=outlook(c.days,...c.setup,c.today,c.logs),h=history(c.days,c.logs,c.today),six=n=>Math.round(n*1e6),f=E.startForecast(o,c.today),felt=E.felt(c.days,c.logs,o,c.today),seen=E.noticed(h,c.logs,c.today),t=E.trend(h),now=num(c.today)
 const m=E.month(c.today.slice(0,7),c.days,c.logs,h),answers={extra_hair:'yes',mood_strong:'yes',gets_in_way:'no',pee_often:'yes',pain_sex:'unsure'}
 return {start:[f.from,f.to,f.sureness,six(f.days[0].chance)],fertile:E.fertileDays(o),conception:[-2,0,1,2,3,5,8,12].map(n=>E.conception(o,day(now+n))),
  felt:felt.map(x=>[x.name,x.seen,x.cycles,x.peak.date,six(x.peak.chance),six(x.days[0].chance)]),
  trend:t&&[t.middle*2,t.spread,t.periodMiddle*2,...t.points.map(p=>p.from+p.stands+p.outside)],noticed:seen,
  checks:Object.keys(E.conditions).map(k=>{const r=E.check(k,seen,answers);return [r.match,r.answered,r.soon,...Object.values(r.signs)].join()}),
  month:[m.pages,m.periodDays,m.top.join(),m.feelings.join(),m.cycle?.start??null,m.before?.start??null],
  stories:['track','conceive','contraception','pregnant'].map(g=>E.stories(all,c.today,g,g==='pregnant'?null:o.phase,c.logs.find(l=>l.day===c.today),felt,{cramps:day(now-3),tired:c.today,pcos:day(now-40)}).map(s=>s.id).join()),
  facts:['track','conceive','contraception','pregnant'].map(goal=>E.facts({goal,since:day(now-70),logs:c.logs,extras:{method:{type:'pill21',start:day(now-c.setup[0]),at:'21:00'}}},h,o,c.today,{dates:true,felt:true}).join('|'))}
}
if(process.argv[1]===fileURLToPath(import.meta.url)){
let seed=20261225
const dice=()=>(seed=(seed*1103515245+12345)%2147483648)/2147483648,pick=(a,b)=>a+Math.floor(dice()*(b-a+1))
const feelings=['calm','happy','sad','irritable'],symptoms=['cramps','headache','bloating','tired','acne','fine'],cases=[]
for(let c=0;c<60;c++){
 const today=num('2026-12-25')-pick(0,200),usual=pick(22,38),wobble=[0,1,2,6,12][c%5],count=pick(1,9),days=[],logs=new Map()
 let at=today-pick(0,45)
 const starts=[];for(let i=0;i<count;i++){starts.unshift(at);at-=usual+pick(-wobble,wobble)}
 const log=n=>{if(!logs.has(n))logs.set(n,{day:day(n)});return logs.get(n)}
 for(const [i,s] of starts.entries()){
  for(let k=0,l=pick(3,c%7===0?10:6);k<l;k++)if(s+k<=today&&!(k===2&&dice()<.2))days.push(day(s+k))
  const next=starts[i+1]??s+usual,ovulation=next-pick(12,15)
  if(c%3===0&&ovulation-1<=today&&dice()<.8)log(ovulation-1).ovulation='positive'
  if(c%4===1)for(let n=s+5;n<next&&n<=today;n++)if(dice()<.95)log(n).temperature=Math.round((36.3+(n>ovulation?.35:0)+dice()*.1)*100)/100
  for(let n=s;n<next&&n<=today;n++){
   if(next-n<=3&&dice()<.7)log(n).symptoms=['bloating','cramps'].slice(0,pick(1,2))
   else if(dice()<.12)log(n).symptoms=[symptoms[pick(0,5)]]
   if(dice()<.1)log(n).feelings=[feelings[pick(0,3)]]
   if(c%6===2&&n-s>9&&dice()<.15)log(n).flow='spotting'
  }
 }
 const list=[...logs.values()].sort((a,b)=>a.day<b.day?-1:1),now=day(today),set=[pick(24,34),pick(3,6)],o=outlook(days,...set,now,list)
 const {phaseOn,expectedOn,...plain}=o,near=[-3,0,4,9,15,26].map(n=>day(today+n))
 cases.push({days,logs:list,setup:set,today:now,says:{...plain,history:history(days,list,now),signs:signs(history(days,list,now),list,o,now),patterns:patterns(days,list,o),
  days:near.map(d=>({day:d,phase:phaseOn(d),expected:expectedOn(d),chance:chance(o,d),feels:expected(days,list,o,d)}))}})
}
for(const c of cases)c.engine=engine(c)
/** The pill: gaps of every kind, for every method. */
const packs=[];for(const type of Object.keys(E.methods))for(let k=0;k<40;k++){
 const start='2026-10-0'+pick(1,9),today=day(num(start)+pick(0,95)),taken=[];for(let n=num(start);n<=num(today);n++)if((n<num(today)-7||dice()<(k%3?.62:.9))&&!E.methodDay(type,start,day(n)).resting)taken.push(day(n))
 const d=E.methodDay(type,start,today),t=E.trouble(type,start,new Set(taken),today);packs.push({type,start,today,taken,says:[d.day,d.resting,d.nextRound,d.changeToday,...t?[t.days.join(),t.late,t.week,t.now,...E.missed(type,t.late,t.week,k%2===0)]:[]].join('|')})
}
const weeks=[0,6,7,90,91,195,196,280,290].map(n=>({since:'2026-01-10',today:day(num('2026-01-10')+n),...pregnancy('2026-01-10',day(num('2026-01-10')+n))}))
writeFileSync(new URL('./cycle_cases.json',import.meta.url),JSON.stringify({cases,weeks,packs})+'\n')
console.log(cases.length+' cases, ovulation seen in '+cases.filter(c=>c.says.ovulationSeen).length+', learned in '+cases.filter(c=>c.says.learned).length+', signs in '+cases.filter(c=>c.says.signs.length).length)
}
