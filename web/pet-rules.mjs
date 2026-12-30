// The rules of Whity's day, as on the phone (WhityPetState.kt and WhityTalk.kt): her mood, the treat jar, days in
// a row, what they unlock, and what she says. Her days in a row and outfits are the same on all of a person's devices.
import {festivals,facts} from './pet-data.mjs'
import {sweet as sweets} from './care-data.mjs'
const HOUR=3600000
export const MAX=100,JAR=6,DAILY=3
export const fresh={mood:70,moodAt:0,treats:DAILY,day:-1,petsToday:0,totalPets:0,totalTreats:0,hints:0,shown:true,streak:0,bestStreak:0,earned:{},week:-1,weekly:{message:0,doodle:0,reminder:0},news:'',outfit:'',roams:true,talkedAt:0,talksToday:0,greetedDay:-1,fact:0,agreed:''}
/** Days in a row that unlock each outfit. Festival clothes she puts on by herself. */
export const outfits={bow:2,party_hat:4,flower_crown:7,cool_shades:14,beanie:30}
export const outfitNames={bow:'Bow',party_hat:'Party hat',flower_crown:'Flower crown',cool_shades:'Cool shades',beanie:'Cosy beanie',santa_hat:'Santa hat',diyas:'Diwali diyas',holi:'Holi colours',kite:'Kite'}
export const treatNames={cookie:'cookie',momo:'momo',ice_cream:'ice cream',bone:'bone biscuit',laddoo:'laddoo',gujiya:'gujiya',cupcake:'cupcake'}
export const level=mood=>mood>=85?'over':mood>=60?'happy':mood>=35?'cosy':'sleepy'
export const moods={sleepy:['Sleepy 💤','She’s a bit sleepy. A pet or a treat will cheer her up.'],cosy:['Cosy ☁️','Comfy and calm. She’d love a pet.'],happy:['Happy 💛','So happy to see you!'],over:['Over the moon 🌙','Best day ever!']}
/** The local day as a number, and as 2026-12-24. */
export const dayOf=date=>Math.round(Date.UTC(date.getFullYear(),date.getMonth(),date.getDate())/864e5)
export const keyOf=date=>new Date(dayOf(date)*864e5).toISOString().slice(0,10)
export const unlocked=s=>Object.keys(outfits).filter(o=>outfits[o]<=s.bestStreak)
/** Brings her up to now: her mood drifts down, and a new day fills the jar and moves the days in a row on. */
export function settle(s,date){
 const now=date.getTime(),today=dayOf(date);s={...s}
 if(!s.moodAt||now<s.moodAt)s.moodAt=now
 else{
  const hours=Math.floor((now-s.moodAt)/HOUR)
  if(hours){s.mood=Math.max(Math.min(s.mood,10),s.mood-Math.min(MAX,hours*2));s.moodAt+=hours*HOUR}
 }
 if(s.day!==today){
  const gap=today-s.day,streak=s.day<0?1:gap<0?s.streak:gap<=2?s.streak+1:1,best=Math.max(s.bestStreak,streak)
  if(Object.values(outfits).some(n=>n>s.bestStreak&&n<=best))s.news='unlocked'
  Object.assign(s,{day:today,treats:Math.max(s.treats,DAILY),petsToday:0,earned:{},talksToday:0,streak,bestStreak:best})
 }
 const monday=Math.floor((today+3)/7)*7-3
 if(s.week!==monday)Object.assign(s,{week:monday,weekly:{...fresh.weekly}})
 return s
}
/** A stroke (3) or a tap (1). Only the day's first 20 lift her mood. */
export const pet=(s,lift=3)=>({...s,petsToday:s.petsToday+1,totalPets:s.totalPets+1,mood:s.petsToday<20?Math.min(MAX,s.mood+lift):s.mood})
export const feed=s=>s.treats>0?{...s,treats:s.treats-1,totalTreats:s.totalTreats+1,mood:Math.min(MAX,s.mood+18)}:null
/** She gives you one of hers. Sharing makes her happy, too, but she didn’t eat it. */
export const give=s=>s.treats>0?{...s,treats:s.treats-1,mood:Math.min(MAX,s.mood+6)}:null
/** Chatting, a doodle or a reminder: one treat for each, every day. */
export function earn(s,kind){
 s={...s,weekly:{...s.weekly,[kind]:s.weekly[kind]+1}}
 if(s.earned[kind]||s.treats>=JAR)return s
 return {...s,treats:s.treats+1,earned:{...s.earned,[kind]:true},news:s.news==='unlocked'?s.news:kind}
}
export const wear=(s,o)=>s.outfit===o?{...s,outfit:''}:unlocked(s).includes(o)?{...s,outfit:o}:s
/** What this device tells the account about her. Something put on here since the last time counts as a choice. */
export const share=s=>({p_day:s.day,p_streak:s.streak,p_best:s.bestStreak,p_outfit:s.outfit,p_chosen:s.outfit!==s.agreed})
/** What the account says about her, with everything from the other devices. */
export function join(s,r){
 const outfit=r.outfit in outfits?r.outfit:''
 // Changed here while the answer was on its way: that stays, and is told next time.
 return {...s,streak:r.day===s.day?Math.max(s.streak,r.streak):s.streak,bestStreak:Math.max(s.bestStreak,r.best),outfit:s.outfit===(s.asked??s.outfit)?outfit:s.outfit,agreed:outfit,asked:undefined}
}
export const festival=date=>festivals[keyOf(date)]
export const outfitOn=(s,date)=>festival(date)?.[1]||(unlocked(s).includes(s.outfit)?s.outfit:'')
export const treatOn=date=>festival(date)?.[2]||['cookie','momo','ice_cream','bone'][((dayOf(date)%4)+4)%4]
/** She talks by herself at most every half hour and eight times a day. News can't wait that long. */
export function mayTalk(s,date){
 if(!s.shown||!s.roams)return false
 const gap=date.getTime()-s.talkedAt
 if(gap<0)return true
 return s.news||festival(date)&&s.greetedDay!==dayOf(date)?gap>=60000:gap>=HOUR/2&&s.talksToday<8
}
const count=(n,one,many)=>n+' '+(n===1?one:many)
const thanks={message:'Thanks for chatting! That earned me a treat 🍪',doodle:'Ooh, a doodle! You earned me a treat 🍪',reminder:'A reminder? So organised! +1 treat 🍪'}
/** What she says now, and her state after saying it. */
export function pick(s,date,next,sweet=false){
 const said={...s,talkedAt:date.getTime(),talksToday:s.talksToday+1,news:''},today=dayOf(date)
 if(thanks[s.news])return [thanks[s.news],said]
 if(s.news==='unlocked'){const newest=unlocked(s).at(-1);if(newest)return [count(outfits[newest],'day','days')+' in a row! I unlocked a new outfit: '+outfitNames[newest]+'. Hold me to try it on 🎀',said]}
 const wish=festival(date)
 if(wish&&s.greetedDay!==today)return [wish[0],{...said,greetedDay:today}]
 const turn=s.talksToday
 if(next&&turn%2===0)return [next,said]
 const slot=next?turn>>1:turn,hour=date.getHours(),own=[]
 if(s.treats>0&&s.mood<50)own.push('Psst… I can smell a treat in my jar 🍪')
 if(s.streak>=2)own.push(s.streak+' days in a row together 💛')
 if(s.weekly.doodle>=2)own.push('You sent '+s.weekly.doodle+' doodles this week! 🎨')
 if(s.weekly.message>=10)own.push(s.weekly.message+' messages this week. So chatty! 💬')
 if(s.weekly.reminder>=2)own.push(s.weekly.reminder+' reminders set this week. Nothing gets missed! ⏰')
 if(hour>=5&&hour<=10)own.push('Good morning! ☀️')
 else if(hour>=17&&hour<=20)own.push('How was your day? 🌇')
 else if(hour>=22||hour<=4)own.push('It’s late… sleepy time soon 🌙')
 if(own.length&&slot%2===0)return [own[(slot>>1)%own.length],said]
 // Silly facts can wait for a better day.
 if(sweet)return [sweets[(((today+turn)%sweets.length)+sweets.length)%sweets.length],said]
 return [facts[s.fact%facts.length],{...said,fact:s.fact+1}]
}
