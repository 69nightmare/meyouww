import {me,rpc,run} from './api.mjs'
import {$,$$,esc,btn,ib,icon,guard,handle,form,note,avatar,empty,modal,sheet,page,title,when,stickerGrid,whity,burst,bondOf,calm} from './ui.mjs'
import {about,bond,callLine,callsWith,pastCalls} from './contact.mjs'
import {seal,openBox} from './boxes.mjs'
import {recent,recentPreviews,combine,saveRecent,inkLabel} from './transfer.mjs'
import {inkSheet,sketch,stickerAt} from './ink.mjs'
import {dragStickers} from './stick.mjs'
import {stateOf,light} from './lights.mjs'
import {fetchNow,fileOf,knowFiles,mediaUrl,reveal} from './media.mjs'
import {swipeToReply} from './swipe.mjs'
import {onHold} from './hold.mjs'
import {setAlarm} from './planner.mjs'
import {anchored} from './marks.mjs'
import {phoneName,pictureOf} from './whity.mjs'
import {wallpaperPictures} from './walls.mjs'
import {startCall} from './calls.mjs'
import {recorder} from './voice.mjs'
import {whityPet,earn,petState} from './pet.mjs'
import {looking,typing,presence,lastSeen,markOnline} from './presence.mjs'
const brief=o=>String(o.text||o.poll||o.sticker&&'Whity sticker'||o.audio&&'Voice note'||(o.art||o.drawing)&&'Doodle'||o.media==='video'&&'Video'||o.media==='audio'&&'Voice note'||(o.photo||o.media)&&'Picture'||'Message').slice(0,120)
/** Chats pinned to the top, at most three as in the app. The phone keeps its own, and so does this browser. */
const pinPlace=()=>'mw-pins:'+me.id
const pinned=()=>{try{const l=JSON.parse(localStorage.getItem(pinPlace()));return Array.isArray(l)?l.filter(x=>typeof x==='string').slice(0,3):[]}catch{return []}}
/** `known` are the chats there are now: someone who left takes no pin. */
function pinChat(id,on,known){
 const now=pinned().filter(x=>x!==id&&known.has(x))
 if(on&&now.length>=3)throw Error('You can pin up to 3 chats. Unpin one first.')
 try{localStorage.setItem(pinPlace(),JSON.stringify(on?[...now,id]:now))}catch{throw Error('This browser can’t remember pins. Allow site storage first.')}
}
// Chats opened since the page loaded, so opening one again shows it at once.
const recalled=new Map()
export function conversation({key,peer,id,share,roomFilter,go,opened,syncChats,restoreChats,friends,groups,alive}){
 const all=[{...me,display_name:'My notes'},...groups,...friends],self=peer.id===me.id
 const name=self?'My notes':peer.display_name
 const who=uid=>uid===me.id?'You':peer.members?.find(m=>m.user_id===uid)?.name||friends.find(f=>f.id===uid)?.display_name||'Member'
 const action=(op,arg={})=>rpc('web_chat',{op,peer:peer.id,is_group:!!peer.group,arg})
 const past=recalled.get(peer.id),pictures=past?.pictures||new Map()
 let peeking,overlays=[],rows=past?.rows||[],walls=past?.walls||[],calls=past?.calls||[],pinAt=0,archive=[],stamp,reply,replyId,edit,painting,recording,busy=false,again=false,cache=past?.cache||new Map()
 const subtitle=p=>p.id===me.id?'Only you':p.group?p.members.length+' members':p.username?'@'+p.username:''
 const face=p=>p.id===me.id?'<span class="avatar notes" data-tone="butter">'+icon('draw')+'</span>':p.group?'<span class="avatar group" data-tone="butter">'+icon('people')+'</span>':avatar(p)
 const history=recent(me.id,peer.id).then(r=>{archive=r}).catch(()=>note('Couldn’t open local chat history.'))
 const everyone=all.map(p=>p.id).join(' ')
 const listed=()=>'<section class="threads" data-people="'+everyone+'">'+title('Your people','',ib('seek','search','Search your people')+ib('people','plus','Add a friend or make a group'))+
  '<label class="room-search">'+icon('search')+'<input type="search" placeholder="Search your people" aria-label="Search chats"></label>'+
  '<div class="filters" role="group" aria-label="Filter chats">'+btn('filter:all','All')+btn('filter:unread','Unread')+btn('filter:groups','Groups')+'</div>'+
  '<div class="roomlist">'+all.map(p=>btn('room:'+p.id,face(p)+'<span class="grow"><span class="room-name"><strong>'+esc(p.display_name)+'</strong>'+(bondOf(p)?'<span class="sr-only">'+esc(bondOf(p))+'</span>':'')+'<i class="pin-mark" hidden>'+icon('pin')+'</i><time></time></span><small>'+esc(subtitle(p))+'</small></span>','contact '+(p.id===peer.id?'chosen':'')).replace('<button ','<button data-person="'+p.id+'" ')).join('')+'<div class="closest" hidden></div></div>'+
  '<div class="no-rooms" hidden><p role="status"></p>'+btn('reset','Show all chats','plain')+'</div>'+
  '<p class="offline" role="status" hidden>Couldn’t refresh messages. Reconnecting…</p></section>'
 const threaded=()=>'<section class="thread"><header class="row" data-person="'+peer.id+'">'+ib('back','back','All chats')+'<button type="button" class="whois" data-act="about" aria-label="About '+esc(name)+'">'+face(peer)+'<span class="grow"><strong class="named">'+esc(name)+'</strong><small>'+esc(subtitle(peer))+'</small></span></button>'+
  (self?'':ib('call','calls','Voice call')+ib('video','video','Video call'))+'</header>'+
  '<div class="pin-strip" hidden><button type="button" data-act="pins" aria-label="Go to the pinned message">'+icon('pin')+'<span></span><small></small></button>'+ib('unpin','close','Unpin')+'</div>'+
  '<div class="timeline" tabindex="0" aria-label="Chat history"></div>'+
  '<button type="button" class="latest icon" aria-label="Jump to latest message" data-act="latest" hidden>'+icon('next')+'</button><div class="peek"></div><div class="reply" hidden></div>'+
  '<form class="composer"><div class="compose-field">'+ib('add','plus','Send something')+
  '<textarea rows="1" maxlength="4000" name="msg" placeholder="Message" aria-label="Your message"></textarea>'+
  ib('stickers','smile','Whity stickers')+'</div>'+ib('mic','mic','Record a voice note')+'<button class="primary icon" aria-label="Send">'+icon('send')+'</button></form>'+
  '<input type="file" accept="image/jpeg,image/png,image/webp" hidden></section>'
 // Opening another chat keeps the list as it is: nothing blinks, and it stays where it was scrolled.
 const old=page.classList.contains('chats')&&$('.threads',page)?.dataset.people===everyone?$('.thread:not(.ghost)',page):null
 const was=page.classList.contains('opened')
 page.className='chats '+(id?'opened':'')
 if(old){
  for(const b of $$('.roomlist .contact',page))b.classList.toggle('chosen',b.dataset.person===peer.id)
  $('.ghost',page)?.remove()
  old.insertAdjacentHTML('beforebegin',threaded())
  if(!calm()&&was!==!!id&&matchMedia('(max-width:800px)').matches){
   // On a phone the list and the chat slide past each other, as in the app.
   const way=id?'entering':'leaving'
   page.classList.add(way)
   if(id)old.remove();else{old.classList.add('ghost');old.inert=true}
   setTimeout(()=>{page.classList.remove(way);old.remove()},340)
  }else old.remove()
 }else page.innerHTML=listed()+threaded()
 const timeline=$('.timeline',page),ink=inkSheet($('.timeline',page)),text=$('textarea',page),bar=$('.reply',page),file=$('[type=file]',page)
 const latest=$('.latest',page)
 // At the newest message the chat follows along. Once someone scrolls up it stays where they are.
 let stuck=true,from=0
 const gap=()=>timeline.scrollHeight-timeline.scrollTop-timeline.clientHeight
 const down=()=>{stuck=true;timeline.scrollTop=timeline.scrollHeight;from=timeline.scrollTop}
 const follow=()=>{if(stuck)down();updateLatest()}
 function updateLatest(){latest.hidden=gap()<160}
 timeline.addEventListener('scroll',()=>{
  // A picture that just loaded also leaves a gap below. Only moving up means someone is reading back.
  const now=timeline.scrollTop
  stuck=gap()<24||(stuck&&now>=from);from=now;updateLatest()
 },{passive:true})
 // Pictures arrive after the text, and the keyboard changes the height.
 timeline.addEventListener('load',follow,true)
 const sized=new ResizeObserver(follow);sized.observe(timeline)
 const search=$('.room-search input',page)
 search.value=roomFilter.query
 search.oninput=()=>{roomFilter.query=search.value;filterRooms()}
 const filters=$$('.filters button',page),none=$('.no-rooms',page)
 function filterRooms(){
  const {tab,query}=roomFilter,needle=query.trim().toLowerCase()
  let count=0
  for(const b of filters)b.setAttribute('aria-pressed',String(b.dataset.act==='filter:'+tab))
  for(const [id,b] of contacts){
   const u=people.get(id)
   const match=!needle||[u.display_name||"",subtitle(u),$('small',b).textContent].some(v=>v.toLowerCase().includes(needle))
   b.hidden=!match||(tab==='groups'&&!u.group)||(tab==='unread'&&!b.classList.contains('unread'))
   if(!b.hidden)count++
  }
  if(closest.dataset.id)closest.hidden=contacts.get(closest.dataset.id)?.hidden!==false
  none.hidden=count>0
  if(!count)$('p',none).textContent=needle?'No chats match your search.':tab==='unread'?'You’re all caught up.':'No group chats yet.'
 }
 const threads=$('.threads',page)
 if(roomFilter.query||roomFilter.tab!=='all')threads.classList.add('seeking')
 const list=$('.roomlist',page)
 const offline=$('.offline',page)
 if(!list.held){
  // Once for a list that stays while chats open and close; it always asks the chat that is open now.
  list.held=true;onHold(list,t=>t.closest('.contact'),el=>list.menu(el.dataset.person))
 }
 list.menu=id=>chatMenu(id)
 const lastSync=Number(localStorage.getItem('mw-sync:'+me.id))
 const people=new Map(all.map(p=>[p.id,p]))
 const stamps=list.stamps??={},seen=new Map(),contacts=new Map($$('.contact',list).map(b=>[b.dataset.person,b])),closest=$('.closest',list)
 filterRooms()
 // How far your messages have come: in every chat for the list, and in this one for each message.
 const reached=new Map(),last=new Map();let marks=[],toldRead=0
 function preview(person,row){
  if(!alive()||!person)return
  const el=contacts.get(person.id)
  if(!el)return
  const t=$('time',el),d=new Date(row?.at)
  if(!row){
   $('small',el).textContent=subtitle(person);t.textContent='';seen.delete(person.id)
  }else{
   seen.set(person.id,+d)
   const today=d.toDateString()===new Date().toDateString()
   t.textContent=today?d.toLocaleTimeString([],{hour:'numeric',minute:'2-digit'}):d.toLocaleDateString([],{month:'short',day:'numeric'})
   const mine=row.by===me.id&&person.id!==me.id
   $('small',el).innerHTML=(mine&&!person.group?light(stateOf(row,reached.get(person.id)||[])):'')+esc((mine?'You · ':'')+(row.content?brief(row.content):'Attachment'))
   last.set(person.id,row)
  }
  stamps[person.id]=row?+d:0;place(person.id)
  if(roomFilter.query)filterRooms()
 }
 /** Pinned chats first, then the newest. */
 function place(id){
  const el=contacts.get(id),up=pinned().includes(id),at=stamps[id]||0
  if(!el)return
  el.style.order=up?-2e9-(at?Math.floor((at/1000-17e8)/10):0):-Math.floor(at/1000)
  el.classList.toggle('pinned',up);$('.pin-mark',el).hidden=!up
  nearest()
 }
 /** The newest pinned person comes first, larger, with a way to call them. */
 function nearest(){
  const ids=pinned().filter(x=>contacts.has(x)&&people.get(x).level).sort((a,b)=>(stamps[b]||0)-(stamps[a]||0)),id=ids[0],el=contacts.get(id)
  for(const [k,b] of contacts)b.classList.toggle('closest-one',k===id)
  closest.hidden=!el||el.hidden;if(!el)return
  closest.style.order=el.style.order
  if(closest.dataset.id!==id){const p=people.get(id);closest.dataset.id=id;closest.innerHTML=btn('bond:'+id,icon('hearts')+' '+esc(bondOf(p)||'You two'))+ib('ring:'+id,'calls','Call '+p.display_name)+ib('ring:'+id+':video','video','Video call '+p.display_name)}
  if(el.nextElementSibling!==closest)el.after(closest)
 }
 for(const id of contacts.keys())place(id)
 /** Holding a chat in the list. */
 function chatMenu(id){
  const p=people.get(id),mine=id===me.id,up=pinned().includes(id);if(!p)return
  modal(mine?'My notes':p.display_name,'<div class="held-menu">'+btn('pin',icon('pin')+(up?' Unpin chat':' Pin chat to the top'),'primary')+btn('open',icon('chat')+' Open chat')+
   (mine?'':'<div class="row">'+btn('call',icon('calls')+' Call')+btn('video',icon('video')+' Video call')+'</div>')+'</div>',a=>{
   if(a==='pin'){pinChat(id,!up,contacts);place(id);sheet.close();$('.roomlist',page).scrollTop=0;return note(up?'Unpinned':'Pinned to the top on this browser')}
   sheet.close()
   return a==='open'?go('chat',id):startCall(p,a==='video')
  })
 }
 async function arrivals(){
  const all=await rpc('web_chat',{op:'marks'}).catch(()=>[])
  if(!alive()||!Array.isArray(all))return
  for(const m of all){const was=reached.get(m.by)?.[0];reached.set(m.by,[m]);if(last.has(m.by)&&(was?.read!==m.read||was?.delivered!==m.delivered))preview(people.get(m.by),last.get(m.by))}
 }
 /** Looks how far your messages here have come, and says how far you have read theirs. */
 async function lights(){
  if(self||!alive()||document.hidden)return
  const theirs=rows.findLast(r=>r.by!==me.id),at=theirs?Date.parse(theirs.at):0
  if(at>toldRead){toldRead=at;action('mark',{read:true}).catch(()=>{toldRead=0})}
  if(!rows.some(r=>r.by===me.id&&stateOf(r,marks,at)!=='read'))return
  const next=await action('marks',{}).catch(()=>null)
  if(!alive()||!Array.isArray(next)||JSON.stringify(next)===JSON.stringify(marks)||painting)return
  marks=next;if(direct)reached.set(peer.id,marks);show()
 }
 async function previews(){
  const items=await rpc('chat_previews',{p_device:key.device})
  for(const row of items){
   if(!alive())return
   if(row.peer===peer.id||Date.parse(row.at)<seen.get(row.peer))continue
   if(row.box)row.content=await openBox(row,key.secret).catch(()=>null)
   preview(people.get(row.peer),row)
  }
 }
 const clock=new Intl.DateTimeFormat([],{hour:'numeric',minute:'2-digit'})
 const dayLabel=new Intl.DateTimeFormat([],{weekday:'short',day:'numeric',month:'short',year:'numeric'})
 let answered=0
 /** A photo or video: its small preview first, in its own shape so nothing jumps, then the real one in its place. */
 function shot(id,f,o){
  const url=mediaUrl(id),film=/^video/.test(f.mime),thumb=/^data:image\/jpeg;base64,/.test(o.photo||'')?o.photo:'',shape=' style="aspect-ratio:'+Math.max(.6,Math.min(1.8,(f.w||4)/(f.h||3))).toFixed(3)+'"'
  if(film&&url)return '<video class="shot" controls playsinline preload="metadata"'+shape+' src="'+url+'"'+(thumb?' poster="'+esc(thumb)+'"':'')+'></video>'
  const s=Math.round((f.ms||0)/1000)
  return '<button type="button" class="shot'+(url?'':' soft')+'" data-act="shot:'+id+'"'+shape+' aria-label="'+(film?'Play video':'Open picture')+'">'+(url||thumb?'<img alt="" decoding="async" src="'+(url||esc(thumb))+'">':'')+(film?'<b aria-hidden="true"></b>'+(s?'<small>'+Math.floor(s/60)+':'+String(s%60).padStart(2,'0')+'</small>':''):'')+'</button>'
 }
 function message(row,joined,tail,newest){
  const f=fileOf(row),o=f&&/ · (preview|attachment on Android)$/.test(row.content.text||'')?{...row.content,text:''}:row.content
  const poll=Array.isArray(o.options)?'<b>'+esc(o.poll)+'</b>'+o.options.slice(0,8).map((s,i)=>btn('vote:'+row.id+':'+i,esc(s)+' · '+Object.values(row.votes).filter(v=>v===i).length,row.votes[me.id]===i?'light':'')).join(''):''
  const picture=f&&!/^audio/.test(f.mime)?shot(row.id,f,o):/^data:image\/(jpeg|png|webp);base64,/.test(o.photo)?'<img alt="Shared photo" decoding="async" src="'+esc(o.photo)+'">':''
  const audio=f&&/^audio/.test(f.mime)?mediaUrl(row.id)?'<audio controls preload="metadata" src="'+mediaUrl(row.id)+'"></audio>':btn('shot:'+row.id,icon('mic')+' Voice note','soft-note'):/^data:audio\/(webm|ogg|mp4)[^,]*;base64,/.test(o.audio)?'<audio controls preload="metadata" src="'+esc(o.audio)+'"></audio>':''
  const simple=o.text&&!o.reply&&!picture&&!poll&&!audio&&!o.sticker
  return '<article class="bubble '+(simple?'simple ':'')+(row.by===me.id?'mine ':'')+(row.sending?'sending ':'')+(joined?'joined':'')+'" id="m'+row.id+'">'+
   (peer.group&&!joined&&row.by!==me.id?'<small class="author">'+esc(who(row.by))+'</small>':'')+
   (o.reply?'<blockquote>'+esc(o.reply)+'</blockquote>':'')+(o.text?'<div class="words">'+esc(o.text)+'</div>':'')+
   (o.sticker?pictureOf(o.sticker)?whity(o.sticker,true):'<div class="words"><i>A new Whity sticker. Reload to see it.</i></div>':'')+poll+picture+audio+(Object.keys(row.reactions).length?'<small class="feels">'+esc([...new Set(Object.values(row.reactions))].join(' '))+(Object.keys(row.reactions).length>1?' '+Object.keys(row.reactions).length:'')+'</small>':'')+
   '<div class="stamp'+(tail?'':' quiet')+'">'+(row.pinned?'<i class="pin-mark" title="Pinned">'+icon('pin')+'</i>':'')+(tail?'<small>'+(row.edited?'edited · ':'')+clock.format(new Date(row.at))+'</small>'+(row.by===me.id&&!self?light(stateOf(row,marks,answered),newest):''):'')+(row.sending?'':ib('actions:'+row.id,'more','Message actions'))+'</div></article>'
 }
 /** Replaces only the rows that changed, and keeps the row being read in place. */
 function paint(parts){
  const want=new Map(parts),kids=()=>[...timeline.children].filter(n=>n.dataset.part)
  const edge=timeline.getBoundingClientRect().top,hold=stuck?null:kids().find(n=>n.getBoundingClientRect().bottom>edge)
  const key=hold?.dataset.part,was=hold?.getBoundingClientRect().top
  for(const n of kids())if(want.get(n.dataset.part)!==n.source&&n.dataset.part!==key)n.remove()
  const here=new Map(kids().map(n=>[n.dataset.part,n]))
  let at=kids()[0]||null
  const next=n=>{do n=n.nextElementSibling;while(n&&!n.dataset.part);return n}
  for(const [part,html] of parts){
   let n=here.get(part)
   if(n?.source!==html){
    const t=document.createElement('template');t.innerHTML=html
    const fresh=t.content.firstElementChild;fresh.dataset.part=part;fresh.source=html
    if(n){if(at===n)at=fresh;n.replaceWith(fresh);n=fresh}else{timeline.insertBefore(fresh,at);continue}
   }
   if(at===n)at=next(n);else timeline.insertBefore(n,at)
  }
  for(const n of kids())if(!want.has(n.dataset.part))n.remove()
  if(key){const n=kids().find(n=>n.dataset.part===key);if(n)timeline.scrollTop+=n.getBoundingClientRect().top-was}
 }
 // What was just sent is on the page at once, a little paler until the server has it.
 const sending=[];let lane=Promise.resolve()
 function show(){
  const bottom=stuck
  for(let i=sending.length;i--;)if(cache.has(sending[i].id))sending.splice(i,1)
  answered=Date.parse(rows.findLast(r=>r.by!==me.id)?.at||0)||0
  const drawn=rows.filter(r=>anchored(r.content.drawing))
  const art=rows.filter(r=>!anchored(r.content.drawing)&&r.content.art&&/^data:image\/png;base64,/.test(r.content.art))
  const flat=r=>r.content.art||r.content.drawing
  const labels=rows.filter(inkLabel).length
  const base=rows.filter(r=>!inkLabel(r)&&!anchored(r.content.drawing)&&(!r.content.art||!rows.some(t=>t.id===r.content.anchor&&!flat(t)))).concat(sending)
  // Ink over an earlier drawing belongs to the message under both.
  const roots=new Map(drawn.map(r=>['m:'+r.id,r.content.drawing.marks[0].anchor]))
  const root=key=>{const seen=new Set();while(roots.has(key)&&!seen.has(key)){seen.add(key);key=roots.get(key)}return seen.has(key)?'e2ee':key}
  const pins=rows.filter(r=>r.pinned),strip=$('.pin-strip',page)
  strip.hidden=!pins.length
  if(pins.length){
   const at=pins[pins.length-1-pinAt%pins.length]
   strip.dataset.id=at.id;$('span',strip).textContent=brief(at.content);$('small',strip).textContent=pins.length>1?(pinAt%pins.length+1)+' of '+pins.length:''
  }
  const today=new Date(),yesterday=new Date()
  yesterday.setDate(today.getDate()-1)
  const prevId=[...timeline.children].findLast(n=>n.dataset.part)?.dataset.id
  // Wallpapers sit between the messages, as they do on the phone.
  const oldest=rows.length>=100?Date.parse(rows[0].at):0
  base.push(...walls.filter(w=>Date.parse(w.at)>=oldest),...calls.filter(c=>Date.parse(c.at)>=(oldest||Date.parse(rows[0]?.at||0))));base.sort((a,b)=>Date.parse(a.at)-Date.parse(b.at))
  // If the message under a drawing is gone or too old to be here, use the one that came just before it.
  const words=base.filter(r=>!r.call),here=new Set(words.map(r=>(r.wallpaper?'w:':'m:')+r.id))
  const settle=(key,at)=>{
   if(key==null||key==='e2ee'||here.has(key))return key
   const near=words.findLast(b=>Date.parse(b.at)<=Date.parse(at))||words[0]
   return near?(near.wallpaper?'w:':'m:')+near.id:'e2ee'
  }
  const inked=drawn.map(r=>({row:r,side:['left','right'].includes(r.content.side)?r.content.side:null,marks:r.content.drawing.marks.map(m=>({...m,anchor:settle(root(m.anchor),r.at)}))}))
  const follows=(r,p)=>!!p&&!r.call&&!p.call&&p.by===r.by&&!p.content.art&&new Date(p.at).toDateString()===new Date(r.at).toDateString()&&Date.parse(r.at)-Date.parse(p.at)<300000
  const newest=base.findLast(r=>r.by===me.id&&!r.call&&!r.wallpaper)?.id,lastCall=calls.at(-1)?.id
  const parts=[]
  if(labels)parts.push(['ink-note','<div class="ink-note"><span>'+(labels===1?'1 older drawing is':labels+' older drawings are')+' still on your phone.</span>'+btn('restore','Bring back from Drive','plain')+btn('sync','Sync from phone','plain')+'</div>'])
  base.forEach((r,i)=>{
   const d=new Date(r.at),day=d.toDateString(),previous=base[i-1]
   const newDay=!previous||day!==new Date(previous.at).toDateString()
   const label=day===today.toDateString()?'Today':day===yesterday.toDateString()?'Yesterday':dayLabel.format(d)
   const joined=!newDay&&follows(r,previous),tail=!base[i+1]||!follows(base[i+1],r)
   if(newDay)parts.push(['day '+day,'<div class="day-label"><span>'+esc(label)+'</span></div>'])
   if(r.call)return parts.push(['c:'+r.id,callLine(r.call,r.id===lastCall)])
   if(r.wallpaper)return parts.push(['w:'+r.id,'<div class="line'+(inked.some(d=>d.marks.some(m=>m.anchor==='w:'+r.id))?' inked':'')+'" data-key="w:'+r.id+'"><article class="bubble wall '+(r.by===me.id?'mine':'')+'">'+(pictures.has(r.id)?'<button type="button" class="wallpic" data-act="wall:'+r.id+'" aria-label="View wallpaper"><img alt="Wallpaper" src="'+pictures.get(r.id)+'"></button>':'<div class="wallpic" title="This picture is only on your phone">🎨</div>')+'<div class="stamp"><small>'+esc(r.wallpaper)+' · '+clock.format(new Date(r.at))+'</small></div></article></div>'])
   const layers=art.filter(t=>t.id===r.id||t.content.anchor===r.id)
   parts.push(['m:'+r.id,'<div class="line'+(joined?' follow':'')+(tail?' tail':'')+(inked.some(d=>d.marks.some(m=>m.anchor==='m:'+r.id))?' inked':'')+'" data-id="'+r.id+'" data-key="m:'+r.id+'">'+(r.content.art?'':message(r,joined,tail,r.id===newest))+layers.map(t=>'<img class="layer" src="'+esc(t.content.art)+'" alt="Drawing from '+esc(who(t.by))+'">').join('')+
    '</div>'])
  })
  if(!base.length)parts.push(['first','<div class="first-page">'+whity(self?'flowers':'hi')+'<h2>'+esc(self?'A page of your own':'Say hi to '+name)+'</h2><p>'+(self?'Keep an idea, a photo or a quick sketch here.':'Write a message or send a little drawing.')+'</p><div class="row">'+(self?'':btn('wave','Send Whity','light'))+btn('blank',icon('draw')+' Draw')+'</div>'+(!self&&!lastSync?btn('restore','Restore earlier messages','plain'):'')+'</div>'])
  paint(parts)
  ink.show(inked)
  const tail=[...timeline.children].findLast(n=>n.dataset.part)
  if(bottom&&tail?.dataset.id&&tail.dataset.id!==prevId&&(!prevId?base.length===1:base.some(m=>m.id===prevId))&&matchMedia('(prefers-reduced-motion:no-preference)').matches){
   const el=tail.querySelector('.bubble')
   if(el)el.animate([{opacity:0,transform:'translateY(12px) scale(.94)'},{opacity:1,transform:'none'}],{duration:310,easing:'cubic-bezier(.15,.84,.33,1.25)'}).onfinish=()=>ink.redraw()
  }
  if(labels)timeline.insertAdjacentHTML('afterbegin','<div class="ink-note"><span>'+(labels===1?'1 older drawing is':labels+' older drawings are')+' still on your phone.</span>'+btn('restore','Bring back from Drive','plain')+btn('sync','Sync from phone','plain')+'</div>')
  // The app has no labels in the chat for these. They are listed in a menu instead.
  overlays=[...art.map(t=>({row:t,on:'m:'+(t.content.anchor||t.id)})),...inked.map(d=>({row:d.row,on:d.marks[0].anchor}))]
  preview(peer,rows.at(-1))
  follow()
  recalled.set(peer.id,{rows,cache,walls,calls,pictures})
  knowFiles().then(()=>{if(alive())reveal(rows)})
 }
 async function read(){
  if(!alive()||painting)return
  if(busy){again=true;return}
  busy=true
  try{
   let r
   try{r=await action('read',{device:key.device,stamp})}
   catch(error){
    await history
    if(!alive())return
    if(!stamp&&archive.length&&!error.status){
     rows=archive;cache=new Map(archive.map(m=>[m.id,m]));show()
    }
    offline.hidden=false
    throw error
   }
   offline.hidden=true
   if(!alive())return
   if(r.same){opened(peer.id,rows);lights();return}
   const next=new Map()
   await history
   const merged=combine(archive,r.rows,r.removed)
   const kept=merged.filter(row=>row.archive)
   if(archive.length!==kept.length){
    const removed=(r.removed||[]).map(m=>m.id).filter(id=>archive.some(m=>m.id===id))
    archive=kept
    await saveRecent(me.id,peer.id,archive,{removed}).catch(()=>note('Couldn’t refresh copied history.'))
   }
   for(const row of merged){
    if(row.archive){next.set(row.id,row);continue}
    const prev=cache.get(row.id)
    row.content=prev&&!prev.archive&&prev.edited===row.edited?prev.content:await openBox(row,key.secret).catch(()=>({text:'Message could not be opened'}))
    next.set(row.id,row)
   }
   if(alive()&&!painting){
    const last=merged.at(-1);if(stamp&&last&&last.by!==me.id&&!cache.has(last.id))peeking?.react('love')
    rows=merged;cache=next;stamp=r.stamp;show();opened(peer.id,rows);lights()}
  }finally{busy=false;if(again){again=false;guard(read)}}
 }
 const showBar=(label,words)=>{bar.hidden=false;bar.innerHTML='<div class="grow"><strong>'+esc(label)+'</strong><span>'+esc(words)+'</span></div>'+ib('clear','close','Cancel');text.focus()}
 function answer(row){
  clear();reply=brief(row.content);replyId=row.id
  showBar('Replying to '+(row.by===me.id?'yourself':who(row.by)),reply)
 }
 // Holding a message opens its menu, with the pin first.
 onHold(timeline,t=>painting||recording||t.closest('audio,a,input,textarea')?null:t.closest('.bubble')?.closest('.line[data-id]')&&t.closest('.bubble'),el=>{const row=cache.get(el.closest('.line').dataset.id);if(row)options(row)})
 swipeToReply(timeline,id=>{const row=rows.find(r=>r.id===id);if(row&&!painting&&!recording)answer(row)},calm)
 const clear=()=>{reply=null;replyId=null;edit=null;bar.hidden=true}
 async function send(content,editing,id=editing||crypto.randomUUID()){
  if(content.sticker)content={...content,sticker:phoneName(content.sticker)}
  const targets=await action('keys')
  if(!targets.some(x=>x.device===key.device))throw Error('Reload this browser to refresh your chat key.')
  if(!self&&!targets.some(x=>x.owner!==me.id))throw Error('Your friend needs to open the updated Meyouww app once to receive encrypted messages.')
  if(peer.group&&peer.members.some(m=>!targets.some(x=>x.owner===m.user_id))&&!confirm('Some members haven’t set up encrypted chat yet. Send to the other members?'))return false
  const payload=await seal(content,id,me.id,targets),go=()=>action(editing?'edit':'send',{id,payload})
  // No answer: once more. The server knows the message by its id, so it can't arrive twice.
  await go().catch(e=>{if(e.status)throw e;return go()})
  if(!alive())return true
  if(!editing){earn('message');peeking?.react('tap')}
  down();await read().catch(()=>note('Sent. Refreshing the chat…'));return true
 }
 /** Words, shown first and sent after. They go out in the order they were written, and come back to the box if they can't. */
 async function sendWords(content){
  const row={id:crypto.randomUUID(),by:me.id,at:new Date().toISOString(),content,reactions:{},votes:{},sending:true}
  const back=()=>{
   const i=sending.indexOf(row);if(i<0||!alive())return
   sending.splice(i,1);show();text.value=content.text+(text.value?'\n'+text.value:'')
   if(content.reply&&!replyId){reply=content.reply;replyId=content.replyId;showBar('Replying',reply)}
  }
  sending.push(row);show();down()
  const mine=lane.then(()=>send(content,null,row.id));lane=mine.catch(()=>{})
  try{if(!await mine)back()}catch(e){back();throw e}
 }
 const refresh=async(op,arg)=>{await action(op,arg);sheet.close();await read()}
 const compose=$('.composer',page)
 form(compose,async()=>{
  const msg=text.value.trim()
  if(!msg||compose.dataset.busy)return
  if(!edit){const words={text:msg,reply,replyId};text.value='';clear();return sendWords(words)}
  compose.dataset.busy='yes'
  try{if(await send({text:msg,reply,replyId},edit)){if(text.value.trim()===msg)text.value='';clear()}}finally{delete compose.dataset.busy}
 })
 text.addEventListener('input',()=>{if(text.value)typing()})
 text.onkeydown=e=>{if(e.key==='Enter'&&!e.shiftKey&&!e.isComposing){e.preventDefault();compose.requestSubmit()}}
 file.onchange=()=>guard(async()=>{
  const f=file.files[0];file.value=''
  if(!f)return
  if(!['image/jpeg','image/png','image/webp'].includes(f.type)||f.size>16000000)throw Error('Choose a JPG, PNG or WebP under 16 MB.')
  const image=await createImageBitmap(f)
  const c=document.createElement('canvas'),scale=Math.min(1,1400/Math.max(image.width,image.height))
  c.width=image.width*scale;c.height=image.height*scale;c.getContext('2d').drawImage(image,0,0,c.width,c.height);image.close()
  const small=c.toDataURL('image/webp',.8)
  await send({photo:small.startsWith('data:image/webp')?small:c.toDataURL('image/jpeg',.78)})
 })
 function draw(target){
  if(painting)return
  const line=target&&$('.line[data-id="'+target+'"]',timeline)
  $('.first-page',timeline)?.setAttribute('hidden','')
  line?.scrollIntoView({block:'nearest'})
  const tools=document.createElement('div');compose.after(tools);compose.hidden=true
  painting=sketch(ink,timeline,tools,
   (marks,side)=>send({drawing:{marks},anchor:marks[0].anchor,side}),
   ()=>{painting=null;tools.remove();compose.hidden=false;$('.first-page',timeline)?.removeAttribute('hidden');guard(read)})
 }
 const layerButtons=list=>list.map(({row:t})=>{
  const only=t.content.drawing?.marks?.every(m=>m.sticker)
  return btn('actions:'+t.id,icon(only?'sticker':'draw')+'<span class="grow"><strong>'+(only?'Sticker':'Drawing')+'</strong><small>'+esc(who(t.by))+' · '+when(t.at)+(t.pinned?' · Pinned':'')+'</small></span>'+icon('next'),'contact')
 }).join('')
 function drawings(){
  modal('Drawings on this chat',layerButtons([...overlays].sort((a,b)=>Date.parse(b.row.at)-Date.parse(a.row.at)))||empty('Nothing is drawn on this chat yet.'),(_,id)=>options(cache.get(id)))
 }
 const pin=(row,on)=>row.archive?saveRecent(me.id,peer.id,archive.map(r=>r.id===row.id?{...r,pinned:on}:r),{pin:{id:row.id,on}}).then(()=>{archive=archive.map(r=>r.id===row.id?{...r,pinned:on}:r);stamp=undefined;return read()}):
  rpc('message_pins',{p_peer:peer.id,p_group:!!peer.group,p_message:row.id,p_on:on}).then(()=>{pinAt=0;return read()})
 /** What you can do with a message. It stays lit while the chat behind it goes dark. */
 function options(row){
  const flat=row.content.art||row.content.drawing,own=row.by===me.id
  const over=overlays.filter(o=>o.on==='m:'+row.id&&o.row.id!==row.id)
  const at=$('#m'+row.id),spot=at?.getBoundingClientRect(),copy=at?.cloneNode(true)
  if(copy){copy.removeAttribute('id');copy.inert=true;copy.querySelector('.stamp')?.remove();copy.classList.remove('held')}
  const state=own&&!self&&!row.archive?stateOf(row,marks,answered):''
  const quick=(a,i,l)=>btn(a,icon(i)+'<span>'+l+'</span>')
  const line=(a,i,l,cls='')=>btn(a,icon(i)+'<span class="grow">'+l+'</span>',cls)
  modal(flat?'Drawing':'Message','<div class="lift'+(own?' mine':'')+'">'+
   (row.archive?'':'<div class="feel" role="group" aria-label="React">'+['❤️','😂','😮','😢','👍','🙏'].map(x=>btn('react:'+x,x,row.reactions[me.id]===x?'chosen':'')).join('')+'</div>')+
   (copy?'<div class="copy">'+copy.outerHTML+'</div>':'')+
   '<div class="menu"><div class="acts">'+quick('reply','reply','Reply')+(row.content.text?quick('copy','copy','Copy'):'')+quick('pin','pin',row.pinned?'Unpin':'Pin')+(!flat?quick('draw','draw','Draw'):'')+(!row.archive&&own&&row.content.text?quick('edit','edit','Edit'):'')+'</div>'+
   (state?'<p class="how">'+light(state,true)+'</p>':'')+
   over.map(({row:t})=>line('actions:'+t.id,t.content.drawing?.marks?.every(m=>m.sticker)?'sticker':'draw',(t.content.drawing?.marks?.every(m=>m.sticker)?'Sticker':'Drawing')+' from '+esc(who(t.by)))).join('')+
   line('hide','trash',row.archive?'Remove copy':'Delete for me')+(!row.archive&&own?line('delete','trash','Delete for everyone','danger'):'')+
   (row.archive?'<p class="how">Restored history. Pins and removals here apply to this browser.</p>':'')+'</div></div>',
   async(a,param,el)=>{
    if(a==='actions')return options(cache.get(param))
    if(a==='react'&&row.reactions[me.id]!==param)burst(el)
    if(a==='pin'){const on=!row.pinned;await pin(row,on);sheet.close();return note(on?self?'Pinned to the top of your notes':'Pinned for everyone in this chat':'Unpinned')}
    if(row.archive&&a==='hide'){
     if(!confirm('Remove the copy on this browser?'))return
     const changed=archive.filter(r=>r.id!==row.id)
     return saveRecent(me.id,peer.id,changed,{hide:row.id}).then(()=>{archive=changed;stamp=undefined;sheet.close();return read()})
    }
    if(['edit','reply'].includes(a)){sheet.close();clear();if(a==='reply')return answer(row)
     edit=row.id;replyId=row.content.replyId;text.value=row.content.text;reply=row.content.reply
     showBar('Editing',reply||'');return}
    if(a==='copy'){await navigator.clipboard.writeText(row.content.text);sheet.close();return note('Copied')}
    if(a==='draw'){sheet.close();draw(row.id);return}
    if(['hide','delete'].includes(a)&&!confirm(a==='delete'?'Delete for everyone?':'Hide this message from your account?'))return
    if(a==='react'){
     // Yours shows at once. If the server says no, it goes away again.
     const before=row.reactions,emoji=before[me.id]===param?'':param
     row.reactions={...before,[me.id]:emoji};if(!emoji)delete row.reactions[me.id]
     sheet.close();show()
     return action('react',{id:row.id,emoji}).then(read,e=>{row.reactions=before;if(alive())show();throw e})
    }
    return refresh(a,{id:row.id})
   },null,'lifted')
  // The copy lies where the message is, unless the menu needs the room.
  const lift=$('.lift',sheet),feel=$('.feel',lift)
  if(spot){
   const tall=lift.offsetHeight,want=spot.top-(feel?feel.offsetHeight+10:0)
   lift.style.top=Math.max(12,Math.min(want,innerHeight-tall-12))+'px'
   if(own)lift.style.right=Math.max(10,innerWidth-spot.right)+'px';else lift.style.left=Math.max(10,Math.min(spot.left,innerWidth-lift.offsetWidth-10))+'px'
  }else{const box=$('.thread').getBoundingClientRect();lift.style.left=Math.max(10,box.left+(box.width-lift.offsetWidth)/2)+'px'}
 }
 function jump(id){
  const target=$('#m'+id)||$('.line[data-id="'+id+'"]')
  // No longer at the newest one, even before the page has told us that it moved.
  if(target){stuck=false;target.scrollIntoView({block:'center'});target.classList.add('jumped');setTimeout(()=>target.classList.remove('jumped'),1800)}
  else if(cache.has(id))options(cache.get(id))
 }
 function find(){
  modal('Search this chat','<input type="search" placeholder="Search these messages" aria-label="Search messages"><label><input type="checkbox"> Pinned only</label><div class="stack results"></div>',(_,id)=>{sheet.close();jump(id)})
  const filter=()=>$('.results',sheet).innerHTML=rows.filter(r=>(!$('[type=checkbox]',sheet).checked||r.pinned)&&String(r.content.text||brief(r.content)).toLowerCase().includes($('input',sheet).value.toLowerCase())).reverse().map(r=>btn('jump:'+r.id,esc(brief(r.content)),'contact')).join('')||empty('No matching messages.')
  for(const el of $$('input',sheet))el.oninput=filter
  filter()
 }
 async function record(){
  if(recording)return
  recording={cancel(){}}
  try{recording=await recorder({alive,after:compose,done:()=>{recording=null;compose.hidden=false},
   send:audio=>send({audio})})}catch(e){recording=null;throw e.name==='NotAllowedError'?Error('Allow the microphone for this site to record a voice note.'):e}
 }
 handle(page,(a,p,q)=>{
  if(a==='filter'||a==='reset'){
   roomFilter.tab=a==='reset'?'all':p
   if(a==='reset')roomFilter.query=search.value=''
   filterRooms()
   return
  }
  if(a==='latest'){down();timeline.focus({preventScroll:true});return}
  if(a==='restore')return restoreChats(id&&id!==me.id?id:null)
  if(a==='sync')return syncChats(id&&id!==me.id?id:null)
  if(a==='people')return go('people')
  if(a==='room'||a==='back')return go('chat',a==='room'?p:null)
  if(a==='call'||a==='video')return startCall(peer,a==='video')
  if(a==='wallpaper')return go('draw',peer.id)
  if(a==='wave')return send({sticker:'hi'})
  if(a==='blank')return draw()
  if(a==='mic')return record()
  if(a==='voice-cancel')return recording?.cancel()
  if(a==='voice-stop')return recording?.toggle()
  if(a==='voice-send')return recording?.send()
  if(a==='actions')return options(cache.get(p))
  if(a==='shot'){
   const row=cache.get(p),url=mediaUrl(p);if(!row)return
   if(url)return modal('Picture','<img class="wallbig" alt="Shared photo" src="'+url+'">')
   const spot=$('[data-act="shot:'+p+'"]',timeline);spot?.classList.add('coming')
   return fetchNow(row).finally(()=>spot?.classList.remove('coming'))
  }
  if(a==='wall')return modal('Wallpaper','<img class="wallbig" alt="Wallpaper" src="'+pictures.get(p)+'">')
  if(a==='vote')return refresh('vote',{id:p,choice:+q})
  if(a==='clear'){if(edit)text.value='';clear()}
  if(a==='seek'){
   const on=threads.classList.toggle('seeking')
   if(on)search.focus();else{roomFilter.query=search.value='';roomFilter.tab='all';filterRooms()}
   return
  }
  if(a==='bond')return bond(people.get(p),{go})
  if(a==='ring')return startCall(people.get(p),q==='video')
  if(a==='callagain')return startCall(peer,p==='video')
  if(a==='calls')return callsWith(peer,name,startCall)
  if(a==='about')return about(peer,{name,self,rows,go,find,jump,startCall,pinned:pinned().includes(peer.id),pinChat(on){pinChat(peer.id,on,contacts);place(peer.id)}})
  if(a==='pins'){const id=$('.pin-strip',page).dataset.id;pinAt++;jump(id);return show()}
  if(a==='unpin'){const row=cache.get($('.pin-strip',page).dataset.id);return row&&pin(row,false).then(()=>note('Unpinned'))}
  if(a==='stickers')return modal('Whity stickers',stickerGrid()+'<small class="drag-hint">Tap to send, or hold one and drag it onto the chat</small>',async (op,value,el)=>{
   if(op!=='sticker')return
   burst(el)
   if(await send({sticker:value}))sheet.close()
  },null,'rise')
  if(a==='add'){
   const big=(act,i,l,tone)=>'<button type="button" class="tile main-one" data-act="'+act+'" data-tone="'+tone+'">'+icon(i)+'<span>'+l+'</span></button>',round=(act,i,l)=>'<button type="button" class="round-one" data-act="'+act+'"><i>'+icon(i)+'</i><span>'+l+'</span></button>'
   modal('Send something','<div class="bigs">'+big('photo','photo','Photo','blue')+big('blank','draw','Draw on chat','pink')+big('poll','bars','Poll','butter')+'</div>'+
    (self||peer.group?'':'<h3>On '+esc(name)+'’s phone</h3><div class="rounds">'+round('wallpaper','wallpaper','Wallpaper')+round('alarm','alarms','Alarm')+(peer.level==='partner'?round('sound','sound','Sound'):'')+'</div>')+
    (overlays.length||self?'<div class="rounds">'+(overlays.length?round('drawings','eraser','Drawings here'):'')+(self?round('alarm','alarms','Alarm'):'')+'</div>':'')+
    (peer.group?'<h3>Mention</h3><div class="row">'+peer.members.map(m=>btn('at:'+m.username,'@'+esc(m.username))).join('')+'</div>':''),async (op,value)=>{
   if(op==='wallpaper')return go('draw',peer.id)
   if(op==='alarm')return setAlarm({friends,to:self?null:peer.id})
   if(op==='sound')return modal('Sound on '+name+'’s phone','<div class="segments" role="group">'+[['ring','Ring'],['vibrate','Vibrate'],['mute','Mute']].map(([m,l])=>btn('mode:'+m,l)).join('')+'</div><p>It works when they allow it for you.</p>',async(_,m)=>{await run('set_ringer',{p_recipient:peer.id,p_mode:m});sheet.close();note('Sent to '+name+'’s phone')},null,'rise')
   if(op==='photo'){sheet.close();file.click()}
   if(op==='blank'){sheet.close();draw([...rows].reverse().find(r=>!r.content.art&&!r.content.drawing)?.id)}
   if(op==='drawings')return drawings()
   if(op==='at'){sheet.close();text.value+='@'+value+' ';text.focus()}
   if(op==='poll')modal('New poll','<form><label>Question<input name="q" required maxlength="200"></label><label>Options, one per line<textarea rows="5" name="options" required maxlength="800"></textarea></label><small>Members can see votes.</small><button class="primary">Send poll</button></form>',null,async d=>{
    const options=d.get('options').split('\n').map(x=>x.trim()).filter(Boolean)
    if(options.length<2||options.length>8)throw Error('Add 2 to 8 options.')
    if(await send({poll:d.get('q'),options}))sheet.close()
   })
   },null,'rise')
  }
 })
 if(past)show()
 else history.then(()=>{
  // What this browser already has is on screen while the newest messages load.
  if(!alive()||stamp||rows.length||!archive.length||painting)return
  rows=archive;cache=new Map(archive.map(m=>[m.id,m]));show()
 })
 guard(read)
 if(share)guard(()=>send(share))
 recentPreviews(me.id).then(items=>{
  for(const {peer:id,row} of items)if(row&&id!==peer.id&&!(seen.get(id)>=Date.parse(row.at)))preview(people.get(id),row)
 }).catch(()=>{})
 arrivals().then(previews).catch(()=>{})
 /** Whity sits in the corner over the message box while they have this chat open, and only then: '', 'here', 'web' or 'phone'. */
 function peek(here){
  const box=$('.peek',page)
  if(here===(box?.dataset.here||'')||!box)return
  box.dataset.here=here;peeking?.end();peeking=null
  if(here==='here'){peeking=whityPet(box,{label:name+' has this chat open'});return}
  box.classList.remove('pet-home')
  // They type: Whity does too, on what they use.
  const said=esc(name)+(here==='web'?' is typing on the web':' is typing on their phone')
  // On a phone she has her own bubble with the dots.
  const shown=petState().shown,dots=shown&&here!=='web'?'':'<span class="typing-dots" aria-hidden="true"><i></i><i></i><i></i></span>',art=here==='web'?'type_laptop':'phone_typing'+(document.documentElement.dataset.motion==='full'&&!calm()?'':'_still')
  box.innerHTML=here?'<div class="typist '+here+'" role="status">'+dots+(shown?'<img src="assets/'+art+'.webp" alt="'+said+'">':'<span class="sr-only">'+said+'</span>')+'</div>':''
 }
 const line=$('.whois small',page),direct=!self&&!peer.group
 async function status(){
  if(!direct||document.hidden)return
  const r=await presence(peer.id)
  if(!alive()||!r)return
  $('.thread header',page).classList.toggle('is-online',!!r.online)
  peek(r.typing?r.typing_on==='web'?'web':'phone':r.in_chat?'here':'')
  line.textContent=r.typing?'typing…':r.in_chat?'In this chat now':r.online?'Online':lastSeen(r.last_seen)||subtitle(peer)
 }
 if(!self&&id)pastCalls(peer).then(list=>{if(!alive()||!list.length)return;calls=list;if(!painting)show()}).catch(()=>{})
 if(direct&&id){
  rpc('open_conversation',{p_user:peer.id}).then(r=>{if(alive()&&r?.conversation_id)looking(r.conversation_id)}).catch(()=>{})
  status()
  Promise.all([rpc('list_sent_wallpapers',{p_limit:50}),rpc('list_received_wallpapers',{p_limit:50}),rpc('wallpaper_feedback')]).then(([out,into,mood])=>{
   if(!alive())return
   const words={applied:'applied',declined:'not now',scheduled:'scheduled',cancelled:'cancelled',expired:'expired',failed:'couldn’t be applied'}
   walls=[...out.filter(w=>w.recipient?.id===peer.id).map(w=>({...w,by:me.id})),...into.filter(w=>w.sender?.id===peer.id).map(w=>({...w,by:peer.id}))].filter(w=>!mood?.[w.id]?.hidden).map(w=>({
    id:w.id,by:w.by,at:w.created_at,content:{},
    wallpaper:'Wallpaper · '+(words[w.status]||'on its way')+[mood?.[w.id]?.mine,mood?.[w.id]?.theirs].filter(Boolean).map(e=>' '+e).join('')}))
   if(walls.length&&!painting)show()
   wallpaperPictures(me.id,walls.map(w=>w.id),(id,url)=>{pictures.set(id,url);if(!alive())return;if(!painting)show()}).catch(()=>{})
  }).catch(()=>{})
 }else looking(null)
 const online=()=>{if(!document.hidden&&alive())markOnline($('.threads',page),friends)}
 online()
 const circle=setInterval(online,45000)
 const update=()=>{if(!document.hidden){read().catch(()=>{});status()}}
 const timer=setInterval(update,4500)
 // While they are here, look more often: typing comes and goes quickly.
 const close=setInterval(()=>{if($('.peek',page)?.dataset.here)status()},1800)
 document.addEventListener('visibilitychange',update)
 addEventListener('online',update)
 const undrag=dragStickers(sheet,{
  over(x,y){const b=timeline.getBoundingClientRect();return x>=b.left&&x<=b.right&&y>=b.top&&y<=b.bottom},
  close(){sheet.close()},missed(){note('Drop Whity on the chat.')},
  drop(name,x,y){
   // Found before the tools open: they make the chat shorter, which moves the messages.
   const mark=stickerAt(ink,name,x,y);draw();painting?.stick(mark)
  }})
 // Pictures arrive one after the other: drawn together, a few times a second.
 let soon
 const arrived=e=>{if(!soon&&e.detail.some(id=>cache.has(id)))soon=setTimeout(()=>{soon=0;if(alive()&&!painting)show()},180)}
 addEventListener('mw-media',arrived)
 const dispose=()=>{removeEventListener('mw-media',arrived);clearTimeout(soon);peeking?.end();undrag();sized.disconnect();clearInterval(timer);clearInterval(close);clearInterval(circle);looking(null);ink.dispose();document.removeEventListener('visibilitychange',update);removeEventListener('online',update);recording?.cancel()}
 dispose.filter=filterRooms
 dispose.previews=()=>previews().catch(()=>{})
 return dispose
}
