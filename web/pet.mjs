// Whity to pet, as on the phone: tap her for a happy hop, stroke her and she shuts her eyes, tap a lot and she gets
// dizzy, hold her (or right-click) for her corner with the treat jar and her outfits. She naps at night.
import {me,rpc} from './api.mjs'
import {$,esc,btn,icon,modal,sheet,calm} from './ui.mjs'
import {phaseAt,minute} from './sky.mjs'
import {tracks,lasts} from './pet-data.mjs'
import * as rules from './pet-rules.mjs'
const place=()=>'mw-pet:'+me.id
const read=()=>{try{const s=JSON.parse(localStorage.getItem(place()));return s&&typeof s==='object'?{...rules.fresh,...s}:rules.fresh}catch{return rules.fresh}}
const homes=new Set()
/** Brings her up to now, changes something, keeps it, and shows it wherever she is. */
export function update(change=s=>s){
 const next=change(rules.settle(read(),new Date()))
 try{localStorage.setItem(place(),JSON.stringify(next))}catch{}
 for(const h of homes)h.sync(next)
 return next
}
/** Something else that shows her: `sync` gets her state after every change, for as long as `host` is on the page. */
export function watch({host,sync}){const w={host,sync:s=>host.isConnected?sync(s):homes.delete(w)};homes.add(w)}
export const petState=()=>rules.settle(read(),new Date())
let sweet=false
/** A day to be extra sweet (care.mjs). She doesn't know why, and it isn't kept. */
export const setSweet=on=>{sweet=on}
let told=0,telling
/** Days in a row and outfits, put together with the person's other devices. Quietly: she is fine without it. */
export function together(now){
 if(telling||!now&&Date.now()-told<18e5)return telling
 const s=update(s=>({...s,asked:s.outfit}))
 return telling=rpc('sync_whity',rules.share(s)).then(r=>{told=Date.now();if(r&&typeof r.best==='number')update(s=>rules.join(s,r))}).catch(()=>{}).finally(()=>{telling=null})
}
export const earn=kind=>{update(s=>rules.earn(s,kind))}
export const setShown=on=>{update(s=>({...s,shown:on}))}
export const setRoams=on=>{update(s=>({...s,roams:on}))}
const file=n=>'assets/pet/'+n+'.webp',copies=new Map()
/** A new address each time makes an animated picture start from its first frame. */
function fetched(n){
 if(!copies.has(n))copies.set(n,fetch(file(n)).then(r=>{if(!r.ok)throw Error();return r.blob()}).catch(e=>{copies.delete(n);throw e}))
 return copies.get(n)
}
/** One of the phone's tracks as keyframes. */
function frames(name,make){
 const t=tracks[name],step=name==='treat_path'?4:6,all=[];if(!t)return null
 let total=0,at=0;for(let i=0;i<t.length;i+=step)total+=t[i]
 for(let i=0;i<t.length;i+=step){all.push({offset:at/total,transform:make(t.slice(i+1,i+step))});at+=t[i]}
 all.push({...all.at(-1),offset:1});return {all,total}
}
const move=([w,h,x,y,turn])=>'translate('+x*100+'%,'+y*100+'%) rotate('+turn+'deg) scale('+w+','+h+')'
// The treat's picture is as wide as she is, so its place is a share of its own size.
const fly=([x,y,r])=>'translate('+(x*100-50)+'%,'+(y*247/330*100-50)+'%) scale('+r*2.3+')'
const buzz=n=>{try{navigator.vibrate?.(n)}catch{}}
/**
 * Puts her in `host`. `chatty`: she says something now and then. `next()`: what is coming up, in words. `idle`: what
 * she does when nothing happens. `corner`: holding her opens it. `label`: more for screen readers.
 */
export function whityPet(host,{chatty=false,next,idle,corner=true,label=''}={}){
 host.classList.add('pet-home')
 host.innerHTML='<span class="say" role="status" hidden></span><button type="button" class="pet"><span class="pose"><img class="react" alt="" draggable="false"><img class="wear" alt="" draggable="false" hidden><img class="snack" alt="" draggable="false" hidden></span></button>'
 const self=$('.pet',host),pose=$('.pose',host),react=$('.react',host),wearing=$('.wear',host),snack=$('.snack',host),say=$('.say',host)
 let turn=0,resting='',playing=false,after=0,quiet=0,first=0,url,moving=[]
 const alive=()=>host.isConnected
 const rest=()=>idle||(phaseAt(minute())==='night'||rules.level(petState().mood)==='sleepy'?'sleepy':'watch')
 async function show(name,loop){
  const mine=++turn;clearTimeout(after);resting=loop?name:'';playing=!loop
  const still=calm()
  let src=file(name+'_still')
  if(!still)try{src=URL.createObjectURL(await fetched(name))}catch{}
  if(mine!==turn||!alive())return src.startsWith('blob:')&&URL.revokeObjectURL(src)
  const pic=new Image();pic.src=src;await pic.decode().catch(()=>{})
  if(mine!==turn||!alive())return src.startsWith('blob:')&&URL.revokeObjectURL(src)
  if(url)URL.revokeObjectURL(url)
  url=src.startsWith('blob:')?src:null
  react.src=src;self.dataset.doing=name
  for(const a of moving)a.cancel();moving=[];snack.hidden=name!=='treat'
  if(name==='treat'){snack.src=file('treat_'+rules.treatOn(new Date()));snack.style.transform=fly(tracks.treat_path.slice(12*4+1,12*4+4))}
  if(!still){
   const run=(el,f,once)=>{if(f)moving.push(el.animate(f.all,{duration:f.total,iterations:once?1:Infinity,fill:'forwards'}))}
   run(pose,frames(name,move),!loop);if(name==='treat')run(snack,frames('treat_path',fly),true)
  }
  if(!loop)after=setTimeout(()=>{playing=false;show(rest(),true)},still?1400:lasts[name])
 }
 function speak(words){
  clearTimeout(quiet);say.textContent=words;say.hidden=false
  quiet=setTimeout(()=>say.hidden=true,Math.min(7000,2400+words.length*55))
 }
 /** Says something: always when tapped, else only if it is time. */
 function talk(force){
  if(!force&&!rules.mayTalk(petState(),new Date()))return false
  update(s=>{const [words,then]=rules.pick(s,new Date(),next?.(),sweet);speak(words);return then});return true
 }
 let taps=[]
 function tap(){
  const now=performance.now();taps=[...taps.filter(t=>now-t<2500),now]
  if(taps.length>=6){taps=[];buzz([30,40,30]);return show('dizzy')}
  buzz(10);show('tap')
  const s=update(s=>rules.pet(s,1))
  if(!say.hidden)return
  if(corner&&s.hints<3){update(s=>({...s,hints:s.hints+1}));speak('Hold me for my corner 🍪')}
  else if(chatty)talk(true)
 }
 let petted=-9e9
 function stroke(){
  if(performance.now()-petted<2400)return
  petted=performance.now();show('pet');update(s=>rules.pet(s))
 }
 const open=()=>{if(!corner)return;buzz(25);say.hidden=true;whityCorner()}
 // A press is a tap, a hold or a stroke. With a mouse, rubbing her without pressing is a stroke too.
 let press=null,rub={far:0,at:0},held=0,ignore=0
 const far=(e,o)=>Math.hypot(e.clientX-o.x,e.clientY-o.y)
 self.onpointerdown=e=>{
  if(e.button)return
  ignore=0;press={id:e.pointerId,x:e.clientX,y:e.clientY,went:0,purred:0}
  try{self.setPointerCapture(e.pointerId)}catch{}
  clearTimeout(held);held=setTimeout(()=>{if(press&&press.went<10){press=null;ignore=Infinity;open()}},500)
 }
 self.onpointermove=e=>{
  if(press?.id===e.pointerId){
   press.went+=far(e,press);press.x=e.clientX;press.y=e.clientY
   if(press.went>=36)stroke()
   if(press.went-press.purred>=26){press.purred=press.went;buzz(4)}
   return
  }
  if(e.pointerType!=='mouse')return
  const now=performance.now();if(now-rub.at>350)rub={far:0}
  if(rub.x!=null)rub.far+=far(e,rub)
  Object.assign(rub,{at:now,x:e.clientX,y:e.clientY});if(rub.far>self.clientWidth*3){rub.far=0;stroke()}
 }
 self.onpointerup=self.onpointercancel=e=>{
  clearTimeout(held);const p=press;press=null
  if(p&&p.went>=10)ignore=performance.now()
 }
 // The click after a stroke or a hold is not a tap. Keyboards and screen readers only send clicks.
 self.onclick=e=>{e.stopPropagation();if(performance.now()-ignore<400&&e.detail)return;tap()}
 self.oncontextmenu=e=>{e.preventDefault();if(ignore!==Infinity){ignore=Infinity;press=null;clearTimeout(held);open()}}
 self.onkeydown=e=>{if(corner&&(e.key==='ContextMenu'||e.key==='F10'&&e.shiftKey)){e.preventDefault();open()}}
 say.onclick=()=>say.hidden=true
 const home={host,sync(s){
  if(!alive()){end();return}
  host.classList.toggle('pet-away',corner&&!s.shown)
  const o=rules.outfitOn(s,new Date());wearing.hidden=!o;if(o&&!wearing.src.endsWith(file('wear_'+o)))wearing.src=file('wear_'+o)
  self.setAttribute('aria-label','Pet Whity. '+rules.moods[rules.level(s.mood)][0].replace(/ \S+$/,'')+(label?'. '+label:''))
  if(!playing&&resting!==rest())show(rest(),true)
 }}
 function end(){homes.delete(home);clearTimeout(after);clearTimeout(quiet);clearTimeout(held);clearTimeout(first);turn++;if(url)URL.revokeObjectURL(url);url=null}
 for(const h of [...homes])if(!h.host.isConnected)h.sync()
 homes.add(home);update();together()
 // Only where she can be seen: not in a corner that was closed again, or while she is hidden.
 if(chatty)first=setTimeout(()=>{if(host.getClientRects().length&&say.hidden&&!document.hidden)talk()},1500)
 return {react:name=>show(name),talk,speak,end,idle(name){idle=name;if(!playing&&resting!==rest())show(rest(),true)}}
}
setInterval(()=>{if(homes.size&&!document.hidden){update();together()}},60000)
/** Whity's corner: her mood, the treat jar, her outfits and how often she has been petted. */
export function whityCorner(){
 const now=new Date(),treat=rules.treatOn(now),n=(x,one,many)=>x+' '+(x===1?one:many)
 modal('Whity’s corner','<div class="corner"><p class="days"></p><div class="hearts" role="img"></div><div class="stage"></div><p class="how">Tap her, stroke her to pet her, or give her a treat. Lots of quick taps make her dizzy!</p>'+
  '<section class="jar"><div class="snacks" aria-hidden="true"></div><div><h3></h3><p>Today’s treat: '+rules.treatNames[treat]+'</p>'+btn('treat','Give her a treat','primary')+'</div><p class="earns"></p></section>'+
  '<section><h3>Outfits</h3><p class="dressed"></p><div class="wardrobe"></div><small></small></section>'+
  '<div class="counts"></div>'+btn('hide','Hide Whity from my screens','plain')+'<small>You can bring her back in Profile.</small></div>',async(a,o)=>{
   if(a==='treat'){let fed;update(s=>{const f=rules.feed(s);fed=!!f;return f||s});if(fed){buzz(20);whity.react('treat')}return draw()}
   if(a==='wear'){update(s=>rules.wear(s,o));whity.react('tap');together(true);return draw()}
   if(a==='hide'){setShown(false);sheet.close()}
  })
 const root=$('.corner',sheet),whity=whityPet($('.stage',root),{corner:false,chatty:true})
 function draw(){
  const s=petState(),[mood,tip]=rules.moods[rules.level(s.mood)],full=Math.min(3,Math.ceil(s.mood*3/rules.MAX)),open=rules.unlocked(s),dressed=rules.festival(new Date())?.[1]
  $('.days',root).textContent=n(s.streak,'day','days')+' in a row together!'
  const hearts=$('.hearts',root);hearts.setAttribute('aria-label',mood+'. '+tip);hearts.innerHTML=[0,1,2].map(i=>'<i class="'+(i<full?'on':'')+'">'+icon('hearts')+'</i>').join('')+esc(mood)
  $('.snacks',root).innerHTML=Array.from({length:rules.JAR},(_,i)=>i<s.treats?'<img src="'+file('treat_'+treat)+'" alt="">':'<i></i>').join('')
  $('.jar h3',root).textContent='Treat jar · '+s.treats+' of '+rules.JAR
  $('[data-act=treat]',root).disabled=!s.treats
  $('.earns',root).innerHTML='Earn one a day for: '+[['message','Chat'],['doodle','Doodle'],['reminder','Reminder']].map(([k,l])=>'<span class="'+(s.earned[k]?'done':'')+'">'+l+(s.earned[k]?' ✓':'')+'</span>').join(' ')
  $('.dressed',root).textContent=dressed?'Today she’s dressed for the day: '+rules.outfitNames[dressed]:'Tap one to put it on, again to take it off.'
  $('.wardrobe',root).innerHTML=Object.entries(rules.outfits).map(([o,days])=>{
   const has=open.includes(o),on=s.outfit===o
   return '<button type="button" data-act="wear:'+o+'" aria-pressed="'+on+'"'+(has?'':' disabled')+'><span><img src="'+file('watch_still')+'" alt=""><img src="'+file('wear_'+o)+'" alt=""></span>'+(on?'Wearing it':has?rules.outfitNames[o]:n(days,'day','days'))+(has?'':'<em> to unlock '+rules.outfitNames[o]+'</em>')+'</button>'
  }).join('')
  $('.wardrobe+small',root).textContent='Best so far: '+n(s.bestStreak,'day','days')+'. Miss a day and she’ll wait for you.'
  $('.counts',root).innerHTML=[[s.petsToday,'pet today','pets today'],[s.totalPets,'pet in all','pets in all'],[s.totalTreats,'treat in all','treats in all']].map(([x,a,b])=>'<div><b>'+x+'</b>'+(x===1?a:b)+'</div>').join('')
 }
 homes.add({host:root,sync(){if(root.isConnected&&sheet.open)draw();else{homes.delete(this);whity.end()}}});draw()
}
let visiting
/** Now and then she pops up from the bottom of a page she doesn't live on, says something and ducks back down. */
export function visit(page,on){
 clearTimeout(visiting);$('.visit')?.remove()
 if(!on)return
 visiting=setTimeout(()=>{
  if(document.hidden||sheet.open||page.querySelector(':is(input,textarea):focus')||!rules.mayTalk(petState(),new Date()))return
  const box=document.createElement('div');box.className='visit';document.getElementById('workspace').append(box)
  // Beside the menu on a computer, on top of it on a phone.
  const menu=document.getElementById('rail').getBoundingClientRect(),low=menu.width>innerWidth/2
  box.style.left=(low?14:page.getBoundingClientRect().left+18)+'px';if(low)box.style.bottom=innerHeight-menu.top-6+'px'
  const pet=whityPet(box);pet.talk()
  const leave=()=>{if(box.classList.contains('leaving'))return;box.classList.add('leaving');setTimeout(()=>{pet.end();box.remove()},320)}
  $('.say',box).onclick=leave
  setTimeout(leave,Math.min(7000,2400+$('.say',box).textContent.length*55)+1200)
 },1800)
}
