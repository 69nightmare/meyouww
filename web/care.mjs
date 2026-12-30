// Whity on period days, as in the app (feature/cycle: WhityCare.kt, WhityCareCard.kt): she shares the treats of her own jar,
// with a tip to each. That is only on the cycle page. On other pages she is just sweeter and never says why: somebody may be looking at the screen, too.
import {me,rpc} from './api.mjs'
import {$,calm} from './ui.mjs'
import {whityPet,setSweet,update,petState,watch} from './pet.mjs'
import {outlook,num} from './cycle.mjs'
import * as rules from './pet-rules.mjs'
import * as said from './care-data.mjs'
// Which days these are is never kept in the browser: how far she got today goes with the tab, and only the switch stays.
const off=()=>'mw-care-off:'+me.id,kept=()=>'mw-care:'+me.id
export const careOn=()=>{try{return localStorage.getItem(off())!=='1'}catch{return true}}
export function setCare(on){try{on?localStorage.removeItem(off()):localStorage.setItem(off(),'1')}catch{}}
const read=today=>{try{const s=JSON.parse(sessionStorage.getItem(kept()));if(s?.day===today)return s.turn}catch{}return 0}
const step=today=>{const turn=read(today)+1;try{sessionStorage.setItem(kept(),JSON.stringify({day:today,turn}))}catch{}return turn}
export const due=o=>o?.phase==='period'
/** Another line each time, and each day starts somewhere else. */
export const line=(lines,today,turn)=>lines[(((num(today)+turn)%lines.length)+lines.length)%lines.length]
export const opening=n=>said.days[Math.min(Math.max(n,1),3)-1]
/** Tells Whity on the other pages. `o`: the outlook, or null when there is none (or she is pregnant). */
export const tell=o=>setSweet(careOn()&&due(o))
let asked=''
/** Once a visit, for who tracks a cycle: is this a day to be sweet? */
export async function lookUp(today=rules.keyOf(new Date())){
 if(me.gender!=='female'||!careOn()||asked===me.id+today)return
 asked=me.id+today
 const [i,d]=await Promise.all([rpc('cycle_get',{p_owner:null}),rpc('cycle_diary').catch(()=>null)]).catch(()=>[])
 if(Array.isArray(i?.days))tell(d?.goal==='pregnant'?null:outlook(i.days.map(x=>x.day),i.cycle_days,i.period_days,today,d?.logs||[]))
}
/** Her card in `host`, or nothing when it isn't the day for it: kind words, a treat out of her own jar, and a tip. */
export function careCard(host,o,today){
 if(!careOn()||!due(o)){host.innerHTML='';return}
 if(host.dataset.day===today+o.day&&host.firstChild)return
 host.dataset.day=today+o.day
 const treat=rules.treatOn(new Date()),picture='assets/pet/treat_'+treat+'.webp',W=said.words
 host.innerHTML='<section class="care"><div class="row between"><h2>'+W.title+'</h2><small>Day '+o.day+'</small></div>'+
  '<p class="words" role="status"></p><div class="scene"><div class="buddy"></div><img class="brought" src="'+picture+'" alt="" hidden></div>'+
  '<div class="jarful" role="img"></div><p class="offer"></p><button type="button" class="primary" data-care="take">'+W.take+'</button>'+
  '<div class="tip"><h3>💡 '+W.tip+'</h3><p role="status"></p><button type="button" class="light" data-care="tip">'+W.another+'</button></div></section>'
 const box=$('.care',host),words=$('.words',box),brought=$('.brought',box),pet=whityPet($('.buddy',box),{corner:false})
 let turn=read(today),shown=''
 const draw=s=>{
  const now=s.treats+'/'+turn;if(now===shown)return;shown=now
  $('.jarful',box).innerHTML=Array.from({length:rules.JAR},(_,i)=>'<i>'+(i<s.treats?'<img src="'+picture+'" alt="">':'')+'</i>').join('')
  $('.jarful',box).setAttribute('aria-label',s.treats+' of '+rules.JAR+' treats in her jar')
  $('.offer',box).textContent=s.treats?W.offer:W.empty;$('[data-care=take]',box).disabled=!s.treats
  $('.tip p',box).textContent=line(said.tips,today,turn)
 }
 words.textContent=line(opening(o.day),today,0);watch({host:box,sync:draw});draw(petState())
 box.onclick=e=>{
  const act=e.target.closest('[data-care]')?.dataset.care;if(!act)return
  // Not the page's own buttons.
  e.stopPropagation()
  if(act==='tip'){turn=step(today);return draw(petState())}
  let given;update(s=>{const g=rules.give(s);given=!!g;return g||s});if(!given)return
  turn=step(today);draw(petState());words.textContent=line(said.gives[treat],today,turn);brought.hidden=false;pet.react('love')
  if(!calm())brought.animate([{transform:'translate(-46px,10px) rotate(-40deg) scale(0)'},{transform:'translateY(-6px) rotate(4deg) scale(1.14)',offset:.6},{transform:'none'}],{duration:520,easing:'ease-out'})
  try{navigator.vibrate?.(15)}catch{}
 }
}
