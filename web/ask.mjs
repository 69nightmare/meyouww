// Ask Whity: she answers questions about the cycle in her own voice, with one of her stickers over every reply. The question
// goes to our server and from there to OpenAI, without a name or account. Nothing is kept: the talk is gone once it is closed.
// The app has the same page (feature/cycle/AskPage.kt); warning signs are found by fixed rules on the server (_shared/ask.ts).
import {api,me} from './api.mjs'
import {btn,esc,modal,sheet,toggle,$,$$} from './ui.mjs'
const slot=()=>'mw-ask:'+me.id
const read=()=>{try{return {ok:false,dates:true,felt:false,...JSON.parse(localStorage.getItem(slot())||'{}')}}catch{return {ok:false,dates:true,felt:false}}}
const write=v=>{try{localStorage.setItem(slot(),JSON.stringify(v))}catch{}}
/** Her sticker for each mood: moving in the newest reply, still in the ones before. */
const moods={listening:'pet/watch',happy:'pet/tap',love:'pet/love',comfort:'pet/pet',treat:'pet/treat',sleepy:'pet/sleepy',puzzled:'pet/dizzy',laugh:'whity_laugh',thinking:'whity_thinking'}
const still=()=>matchMedia('(prefers-reduced-motion:reduce)').matches||document.documentElement.dataset.motion==='off'
const face=(mood,moving)=>'assets/'+(moods[mood]||moods.listening)+(moving&&!still()?'':'_still')+'.webp'
/** What she does when she is petted, by turns; too much of it makes her dizzy. */
const boops=[['happy','Woof!'],['comfort','Hihi, that tickles'],['love','I love you too'],['happy','Again!'],['puzzled','Whoa, dizzy']]
export const lines={
 limited:['sleepy','Phew, that was a lot of questions. Let me nap a little, then ask me again.'],
 busy:['puzzled','I couldn’t fetch an answer just now. Try again in a moment?'],
 off:['sleepy','I’m not ready to answer yet. Please try again another day.'],
 lost:['puzzled','I can’t reach the internet. Try again when you’re back online?']}
const calls={crisis:['112','14416'],violence:['112','181']}
export const starters=(goal,o)=>goal==='pregnant'?['What helps against nausea?','What should I not eat?','Is spotting normal?']:goal==='conceive'?['How do I notice ovulation?','How long does it usually take?','What can I do to help it?']:
 goal==='contraception'?['I forgot a pill. What now?','Can I skip the break?','Why do I spot on the pill?']:o?.lateBy>0?['Why is my period late?','When should I take a test?','When should I worry?']:
 o?.phase==='period'?['What helps against cramps?','Is my flow normal?','Can I do sports now?']:o?.phase==='luteal'?['Why am I so moody?','Why do I crave sweets?','What helps before a period?']:['What is a normal cycle?','What does my discharge mean?','How do I notice ovulation?']
/** `facts(what)`: the lines she may read, for what is switched on. */
export function ask({goal,outlook,facts}){
 let may=read(),talk=[],next=starters(goal,outlook),busy=false,looking=false,petted=0
 const name=(me.display_name||'').trim().split(/\s+/)[0],hello={who:'whity',mood:'happy',text:'Hi'+(name?' '+name:'')+'! Ask me anything about your cycle, your mood or your body. I’m a dog, not a doctor, but I listen well.',shown:true}
 const known=()=>facts({dates:may.dates,felt:may.felt})
 const switches=()=>'<section class="stack askmay"><h3>What I may read</h3>'+toggle('dates','Cycle dates',may.dates)+toggle('felt','Symptoms and moods',may.felt)+'<details><summary>See exactly what I get</summary><ul></ul></details><small>Never your notes, sex, tests, weight or temperature.</small></section>'
 const list=()=>{const u=$('.askmay ul',sheet);if(u)u.innerHTML=known().map(f=>'<li>'+esc(f)+'</li>').join('')||'<li>Nothing.</li>'}
 const says=(t,i,last)=>(t.warning?'<section class="stack warncard" role="alert"><h3>🚨 '+esc(t.warning.title)+'</h3><p>'+esc(t.warning.text)+'</p><div class="row">'+(calls[t.warning.kind]||['112']).map(n=>'<a class="button" href="tel:'+n+'">Call '+n+'</a>').join('')+'</div></section>':'')+
  (t.text==null?'':'<article class="whitysays"><button type="button" class="over" data-act="boop:'+i+'" aria-label="Whity. Tap to pet her"><img src="'+face(t.mood,last)+'" alt=""></button><p>'+esc(t.text)+'</p></article>')
 const draw=()=>{
  const box=$('.asktalk',sheet);if(!box)return
  const all=[hello,...talk];box.innerHTML=all.map((t,i)=>t.who==='me'?'<p class="mesays">'+esc(t.text)+'</p>':says(t,i,!busy&&i===all.length-1)).join('')+
   (busy?'<article class="whitysays thinking"><span class="over"><img src="'+face('thinking',true)+'" alt="Whity is thinking"></span></article>':'<div class="tags next">'+next.map((n,i)=>'<button type="button" class="tag" data-act="say:'+i+'">'+esc(n)+'</button>').join('')+'</div>')
  $('.askbox button',sheet).disabled=busy
  const turn=all.findLastIndex(t=>t.who==='me'),at=box.children;if(turn>0){const e=$$('.mesays',box).at(-1);e.scrollIntoView({block:'start',behavior:still()?'auto':'smooth'})}else if(at.length)sheet.scrollTop=0
 }
 async function send(question){
  question=question.trim().slice(0,500);if(!question||busy)return
  // What went wrong, and what only the card answered, isn't told again.
  const turns=talk.filter(t=>t.text&&!t.off).slice(-6).map(({who,text})=>({who,text:text.slice(0,1500)})),mine={who:'me',text:question};talk.push(mine);busy=true;draw()
  let r;try{r=await api('functions/v1/ask-whity',{question,turns,facts:known()},undefined,AbortSignal.timeout(45000))}catch(e){r={status:navigator.onLine===false||e instanceof TypeError?'lost':'busy'}}
  busy=false;if(!$('.asktalk',sheet))return
  if(r.status==='ok'){const off=r.text==null;mine.off=off;talk.push({who:'whity',mood:r.mood,text:r.text??null,warning:r.warning,off});next=(r.next||[]).slice(0,3)}
  else{const [mood,text]=lines[r.status]||lines.busy;mine.off=true;talk.push({who:'whity',mood,text,warning:r.warning,off:true});next=r.status==='off'||r.status==='limited'?[]:[question]}
  draw()
 }
 function boop(i,b){
  const [mood,word]=boops[petted++%boops.length],img=$('img',b),t=[hello,...talk][i],last=i===talk.length;navigator.vibrate?.(12);$('.word',b)?.remove()
  // A new address starts the picture from its beginning.
  img.src=face(mood,true)+'?'+petted;b.insertAdjacentHTML('beforeend','<span class="word" role="status">'+word+'</span>');b.classList.remove('booped');void b.offsetWidth;b.classList.add('booped')
  const mark=b.dataset.at=String(petted);setTimeout(()=>{if(b.dataset.at===mark&&b.isConnected){img.src=face(t.mood,last);$('.word',b)?.remove()}},1500)
 }
 const page=()=>{
  if(!may.ok){
   modal('Ask Whity','<div class="cypage askpage"><section class="stack tone askhi" data-tone="pink"><img src="'+face('happy',true)+'" alt=""><h3>Hi! I can answer questions about your cycle</h3></section><section class="stack"><h3>Before you ask</h3><ul><li>Your question goes to an <strong>AI by OpenAI</strong>, without your name or account.</li><li>OpenAI says it doesn’t train on it, and keeps it for up to 30 days to check for misuse.</li><li>Meyouww keeps nothing. Our talk is gone when you close it.</li><li>I can be wrong. I’m <strong>not a doctor</strong>.</li></ul></section>'+switches()+btn('agree','OK, let’s talk','primary')+'<small class="askfoot">Very unwell? Don’t ask here: call 112.</small></div>',a=>{if(a==='agree'){may.ok=true;write(may);page()}})
  }else modal('Ask Whity','<div class="cypage askpage"><div class="row askbar">'+btn('look','🔒 What I may read','plain')+'</div><div class="asklook"'+(looking?'':' hidden')+'>'+switches()+btn('leave','Stop asking Whity','plain')+'</div><div class="asktalk" aria-live="polite"></div><form class="askbox"><input name="q" maxlength="500" autocomplete="off" placeholder="Ask something…" aria-label="Ask Whity something"><button class="primary" type="submit" aria-label="Send">➤</button></form><small class="askfoot">Whity can be wrong. Very unwell? Call 112.</small></div>',(a,v,b)=>{
   if(a==='look'){looking=!looking;$('.asklook',sheet).hidden=!looking}
   if(a==='leave'){may={ok:false,dates:true,felt:false};write(may);talk=[];looking=false;page()}
   if(a==='say')return send(next[+v])
   if(a==='boop')boop(+v,b)
  },(d,f)=>{const q=String(d.get('q')||'');f.reset();return send(q)})
  sheet.scrollTop=0;list();draw()
  for(const k of ['dates','felt'])$('.askmay [name='+k+']',sheet).onchange=e=>{may[k]=e.target.checked;write(may);list()}
 }
 page()
}
