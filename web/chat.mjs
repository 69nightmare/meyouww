import {me,rpc} from './api.mjs'
import {$,$$,esc,btn,ib,icon,guard,handle,form,note,avatar,empty,modal,sheet,page,title,when,stickerGrid,whity} from './ui.mjs'
import {seal,openBox} from './boxes.mjs'
import {recent,recentPreviews,combine,saveRecent} from './transfer.mjs'
import {paint,renderDrawing} from './draw.mjs'
import {startCall} from './calls.mjs'
const brief=o=>String(o.text||o.poll||o.sticker&&'Whity sticker'||o.audio&&'Voice note'||(o.art||o.drawing)&&'Doodle'||o.photo&&'Picture'||'Message').slice(0,120)
export function conversation({key,peer,id,roomFilter,go,opened,syncChats,restoreChats,friends,groups,alive}){
 const all=[{...me,display_name:'My notes'},...groups,...friends],self=peer.id===me.id
 const name=self?'My notes':peer.display_name
 const who=uid=>uid===me.id?'You':peer.members?.find(m=>m.user_id===uid)?.name||friends.find(f=>f.id===uid)?.display_name||'Member'
 const action=(op,arg={})=>rpc('web_chat',{op,peer:peer.id,is_group:!!peer.group,arg})
 let rows=[],archive=[],stamp,reply,replyId,edit,painting,recording,stream,busy=false,again=false,cache=new Map()
 const subtitle=p=>p.id===me.id?'Only you':p.group?p.members.length+' members':p.username?'@'+p.username:''
 const face=p=>p.id===me.id?'<span class="avatar notes">'+icon('draw')+'</span>':p.group?'<span class="avatar group">'+icon('people')+'</span>':avatar(p)
 const history=recent(me.id,peer.id).then(r=>{archive=r}).catch(()=>note('Couldn’t open local chat history.'))
 page.className='chats '+(id?'opened':'')
 page.innerHTML='<section class="threads">'+title('Chats','',ib('people','plus','Find people'))+
  '<label class="room-search">'+icon('search')+'<input type="search" placeholder="Search chats" aria-label="Search chats"></label>'+
  '<div class="filters" role="group" aria-label="Filter chats">'+btn('filter:all','All')+btn('filter:unread','Unread')+btn('filter:groups','Groups')+'</div>'+
  '<div class="roomlist">'+all.map(p=>btn('room:'+p.id,face(p)+'<span class="grow"><span class="room-name"><strong>'+esc(p.display_name)+'</strong><time></time></span><small>'+esc(subtitle(p))+'</small></span>','contact '+(p.id===peer.id?'chosen':''))).join('')+'</div>'+
  '<div class="no-rooms" hidden><p role="status"></p>'+btn('reset','Show all chats','plain')+'</div>'+
  '<div class="sync-line"><div class="history-actions">'+btn('restore',icon('download')+' Restore','plain')+btn('sync',icon('qr')+' Sync chats','plain')+'</div><small role="status">Restore from Drive or sync with Android.</small></div></section>'+
  '<section class="thread"><header class="row">'+ib('back','back','All chats')+face(peer)+'<div class="grow"><h2>'+esc(name)+'</h2><small>'+esc(subtitle(peer))+'</small></div>'+
  (self?'':ib('call','calls','Voice call')+ib('video','video','Video call'))+ib('find','search','Search messages and pins')+'</header>'+
  '<button type="button" class="pin-strip" data-act="pins" hidden>'+icon('pin')+'<strong></strong><span></span>'+icon('next')+'</button>'+
  '<div class="timeline" tabindex="0" aria-label="Chat history"></div>'+
  '<button type="button" class="latest icon" aria-label="Jump to latest message" data-act="latest" hidden>'+icon('next')+'</button><div class="reply" hidden></div>'+
  '<form class="composer"><div class="compose-field">'+ib('add','plus','Add a photo, sticker or poll')+ib('ink','draw','Draw over a message')+
  '<textarea rows="1" maxlength="4000" name="msg" placeholder="Write a message" aria-label="Your message"></textarea>'+
  ib('mic','mic','Record a voice note')+'</div><button class="primary icon" aria-label="Send">'+icon('send')+'</button></form>'+
  '<input type="file" accept="image/jpeg,image/png,image/webp" hidden></section>'
 const timeline=$('.timeline',page),text=$('textarea',page),bar=$('.reply',page),file=$('[type=file]',page)
 const latest=$('.latest',page)
 function updateLatest(){
  latest.hidden=timeline.scrollHeight-timeline.scrollTop-timeline.clientHeight<160
 }
 timeline.addEventListener('scroll',updateLatest,{passive:true})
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
  none.hidden=count>0
  if(!count)$('p',none).textContent=needle?'No chats match your search.':tab==='unread'?'You’re all caught up.':'No group chats yet.'
 }
 const list=$('.roomlist',page)
 const syncHint=$('.sync-line small',page)
 const lastSync=Number(localStorage.getItem('mw-sync:'+me.id))
 if(lastSync)syncHint.textContent='Last copy · '+when(lastSync)
 rpc('web_chat',{op:'keys',peer:me.id,is_group:false}).then(keys=>{
  if(!alive())return
  if(!lastSync&&!keys.some(k=>k.owner===me.id&&k.android)){
   syncHint.textContent='Restore a Drive backup or sync from Android v0.38.0 or later.'
  }else if(!lastSync)syncHint.textContent='Restore from Drive or scan to get earlier chats.'
 }).catch(()=>{})
 const people=new Map(all.map(p=>[p.id,p]))
 const seen=new Map(),contacts=new Map(all.map((p,i)=>[p.id,list.children[i]]))
 filterRooms()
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
   $('small',el).textContent=(row.by===me.id&&person.id!==me.id?'You · ':'')+(row.content?brief(row.content):'Attachment')
  }
  el.style.order=row?-Math.floor(+d/1000):0
  if(roomFilter.query)filterRooms()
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
 function message(row,joined){
  const o=row.content
  const poll=Array.isArray(o.options)?'<b>'+esc(o.poll)+'</b>'+o.options.slice(0,8).map((s,i)=>btn('vote:'+row.id+':'+i,esc(s)+' · '+Object.values(row.votes).filter(v=>v===i).length,row.votes[me.id]===i?'light':'')).join(''):''
  const picture=/^data:image\/(jpeg|png|webp);base64,/.test(o.photo)?'<img alt="Shared photo" src="'+esc(o.photo)+'">':''
  const audio=/^data:audio\/(webm|ogg|mp4)[^,]*;base64,/.test(o.audio)?'<audio controls preload="metadata" src="'+esc(o.audio)+'"></audio>':''
  const simple=o.text&&!o.reply&&!picture&&!poll&&!audio&&!o.sticker
  return '<article class="bubble '+(simple?'simple ':'')+(row.by===me.id?'mine ':'')+(joined?'joined':'')+'" id="m'+row.id+'">'+
   ((!joined||row.pinned)?'<small class="author">'+esc(who(row.by))+(row.pinned?' · Pinned':'')+'</small>':'')+
   (o.reply?'<blockquote>'+esc(o.reply)+'</blockquote>':'')+(o.text?'<div class="words">'+esc(o.text)+'</div>':'')+
   (o.sticker?whity(o.sticker):'')+poll+picture+audio+'<div class="stamp"><small>'+esc(Object.values(row.reactions).join(' '))+(row.edited?' · edited ':' ')+clock.format(new Date(row.at))+'</small>'+ib('actions:'+row.id,'more','Message actions')+'</div></article>'
 }
 function show(){
  const bottom=timeline.scrollHeight-timeline.scrollTop-timeline.clientHeight<90,top=timeline.scrollTop
  const art=rows.filter(r=>r.content.art&&/^data:image\/png;base64,/.test(r.content.art))
  const base=rows.filter(r=>!r.content.art||!rows.some(t=>t.id===r.content.anchor&&!t.content.art))
  const pins=rows.filter(r=>r.pinned),strip=$('.pin-strip',page)
  strip.hidden=!pins.length
  if(pins.length){
   $('strong',strip).textContent=pins.length>1?pins.length+' pinned':'Pinned'
   $('span',strip).textContent=brief(pins.at(-1).content)
  }
  const today=new Date(),yesterday=new Date()
  yesterday.setDate(today.getDate()-1)
  timeline.innerHTML=base.map((r,i)=>{
   const d=new Date(r.at),day=d.toDateString(),previous=base[i-1]
   const newDay=!previous||day!==new Date(previous.at).toDateString()
   const label=day===today.toDateString()?'Today':day===yesterday.toDateString()?'Yesterday':dayLabel.format(d)
   const joined=!newDay&&previous.by===r.by&&!previous.content.art&&d-Date.parse(previous.at)<300000
   const layers=art.filter(t=>t.id===r.id||t.content.anchor===r.id)
   return (newDay?'<div class="day-label"><span>'+esc(label)+'</span></div>':'')+
    '<div class="line'+(joined?' follow':'')+'" data-id="'+r.id+'">'+(r.content.art?'':message(r,joined))+layers.map(t=>'<img class="layer" src="'+esc(t.content.art)+'" alt="Drawing from '+esc(who(t.by))+'">').join('')+
    (layers.length?'<div class="artlinks">'+layers.map(t=>btn('actions:'+t.id,(t.pinned?'Pinned · ':'')+esc(who(t.by))+' · Drawing','plain')).join('')+'</div>':'')+'</div>'
  }).join('')||'<div class="first-page">'+whity(self?'flowers':'hi')+'<h2>'+esc(self?'A page of your own':'Say hi to '+name)+'</h2><p>'+(self?'Keep an idea, a photo or a quick sketch here.':'Write a message or send a little drawing.')+'</p><div class="row">'+(self?'':btn('wave','Send Whity','light'))+btn('blank',icon('draw')+' Draw')+'</div>'+(!self&&!lastSync?btn('restore','Restore earlier messages','plain'):'')+'</div>'
  preview(peer,rows.at(-1))
  timeline.scrollTop=bottom?timeline.scrollHeight:top
  updateLatest()
  if(bottom)for(const im of $$('img',timeline))im.onload=()=>{if(timeline.scrollTop>=top)timeline.scrollTop=timeline.scrollHeight}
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
    syncHint.textContent='Couldn’t refresh messages. Reconnecting…'
    throw error
   }
   if(syncHint.textContent.includes('Reconnecting'))syncHint.textContent=lastSync?'Last copy · '+when(lastSync):'Copy earlier messages from your phone.'
   if(!alive())return
   if(r.same){opened(peer.id,rows);return}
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
    if(row.content.drawing&&!row.content.art){
     try{row.content.art=await renderDrawing(row.content.drawing)}catch{row.content.text='Drawing unavailable'}
    }
    next.set(row.id,row)
   }
   if(alive()&&!painting){rows=merged;cache=next;stamp=r.stamp;show();opened(peer.id,rows)}
  }finally{busy=false;if(again){again=false;guard(read)}}
 }
 const clear=()=>{reply=null;replyId=null;edit=null;bar.hidden=true}
 async function send(content,editing){
  const targets=await action('keys')
  if(!targets.some(x=>x.device===key.device))throw Error('Reload this browser to refresh your chat key.')
  if(!self&&!targets.some(x=>x.owner!==me.id))throw Error('Your friend needs to open the updated Meyouww app once to receive encrypted messages.')
  if(peer.group&&peer.members.some(m=>!targets.some(x=>x.owner===m.user_id))&&!confirm('Some members haven’t set up encrypted chat yet. Send to the other members?'))return false
  const id=editing||crypto.randomUUID()
  const payload=await seal(content,id,me.id,targets)
  if(!alive())return false
  await action(editing?'edit':'send',{id,payload})
  timeline.scrollTop=timeline.scrollHeight;await read().catch(()=>note('Sent. Refreshing the chat…'));return true
 }
 const refresh=async(op,arg)=>{await action(op,arg);sheet.close();await read()}
 const compose=$('.composer',page)
 form(compose,async()=>{
  const msg=text.value.trim()
  if(!msg||compose.dataset.busy)return
  compose.dataset.busy='yes'
  try{if(await send({text:msg,reply,replyId},edit)){if(text.value.trim()===msg)text.value='';clear()}}finally{delete compose.dataset.busy}
 })
 text.onkeydown=e=>{if(e.key==='Enter'&&!e.shiftKey&&!e.isComposing){e.preventDefault();compose.requestSubmit()}}
 file.onchange=()=>guard(async()=>{
  const f=file.files[0];file.value=''
  if(!f)return
  if(!['image/jpeg','image/png','image/webp'].includes(f.type)||f.size>16000000)throw Error('Choose a JPG, PNG or WebP under 16 MB.')
  const image=await createImageBitmap(f)
  const c=document.createElement('canvas'),scale=Math.min(1,1400/Math.max(image.width,image.height))
  c.width=image.width*scale;c.height=image.height*scale;c.getContext('2d').drawImage(image,0,0,c.width,c.height);image.close()
  await send({photo:c.toDataURL('image/jpeg',.78)})
 })
 function draw(target){
  if(painting)return
  $('.first-page',timeline)?.setAttribute('hidden','')
  const line=target&&$('.line[data-id="'+target+'"]',timeline)
  const area=line||document.createElement('div')
  if(!line){area.className='line';timeline.append(area)}
  area.classList.add('drawing')
  const c=document.createElement('canvas');area.append(c)
  const tools=document.createElement('div');compose.after(tools);compose.hidden=true
  area.scrollIntoView({block:'nearest'})
  function end(){$('.first-page',timeline)?.removeAttribute('hidden');tools.remove();c.remove();compose.hidden=false;area.classList.remove('drawing');if(!line)area.remove();painting=null;guard(read)}
  painting=paint(c,tools,async(canvas,marks)=>{
   const anchor=line?.dataset.id
   const drawing=marks&&{marks:marks.map(m=>({...m,anchor}))}
   if(await send({art:canvas.toDataURL(),anchor,drawing}))end()
  },end)
 }
 function options(row){
  const own=row.by===me.id
  const actions=row.archive?'<p>Restored history. Pins and removals here apply to this browser.</p>':'<div class="row">'+['❤️','😂','👍','😮','🥹'].map(x=>btn('react:'+x,x,row.reactions[me.id]===x?'light':'')).join('')+'</div>'
  modal('Message',actions+
   '<div class="row">'+btn('pin',row.pinned?'Unpin':'Pin for me')+btn('reply','Reply')+
   (!row.content.art?btn('draw','Draw here'):'')+(!row.archive&&own&&row.content.text?btn('edit','Edit'):'')+
   btn('hide',row.archive?'Remove copy':'Delete for me')+(!row.archive&&own?btn('delete','Delete for everyone','plain'):'')+'</div>',
   (a,param)=>{
    if(row.archive&&['pin','hide'].includes(a)){
     if(a==='hide'&&!confirm('Remove the copy on this browser?'))return
     const changed=a==='hide'?archive.filter(r=>r.id!==row.id):archive.map(r=>r.id===row.id?{...r,pinned:!r.pinned}:r)
     return saveRecent(me.id,peer.id,changed,a==='hide'?{hide:row.id}:{pin:{id:row.id,on:!row.pinned}}).then(()=>{archive=changed;stamp=undefined;sheet.close();return read()})
    }
    if(['edit','reply'].includes(a)){sheet.close();clear();if(a==='reply'){reply=brief(row.content);replyId=row.id}else{edit=row.id;replyId=row.content.replyId;text.value=row.content.text;reply=row.content.reply}
     bar.hidden=false;bar.innerHTML='<div class="grow">'+esc(edit?'Editing':reply)+'</div>'+ib('clear','close','Cancel');text.focus();return}
    if(a==='draw'){sheet.close();draw(row.id);return}
    if(['hide','delete'].includes(a)&&!confirm(a==='delete'?'Delete for everyone?':'Hide this message from your account?'))return
    return refresh(a,{id:row.id,...(a==='pin'?{on:!row.pinned}:a==='react'?{emoji:row.reactions[me.id]===param?'':param}:{})})
   })
 }
 async function record(){
  if(recording?.state==='recording'){recording.stop();return}
  const mic=$('[data-act=mic]',page)
  stream=await navigator.mediaDevices.getUserMedia({audio:true})
  const stop=()=>stream.getTracks().forEach(t=>t.stop())
  if(!alive()){stop();return}
  try{recording=new MediaRecorder(stream)}catch(e){stop();throw e}
  const chunks=[],rec=recording
  mic.textContent='Stop';mic.classList.add('light')
  rec.ondataavailable=e=>chunks.push(e.data)
  const timer=setTimeout(()=>{if(rec.state==='recording')rec.stop()},45000)
  rec.onstop=()=>{
   stop();clearTimeout(timer);mic.innerHTML=icon('mic');mic.classList.remove('light')
   if(!alive())return
   const reader=new FileReader()
   reader.onload=()=>modal('Voice note','<audio controls src="'+esc(reader.result)+'"></audio>'+btn('send','Send voice note','primary'),async()=>{if(await send({audio:reader.result}))sheet.close()})
   reader.readAsDataURL(new Blob(chunks,{type:rec.mimeType}))
  }
  rec.start()
 }
 handle(page,(a,p,q)=>{
  if(a==='filter'||a==='reset'){
   roomFilter.tab=a==='reset'?'all':p
   if(a==='reset')roomFilter.query=search.value=''
   filterRooms()
   return
  }
  if(a==='latest'){timeline.scrollTop=timeline.scrollHeight;timeline.focus({preventScroll:true});return}
  if(a==='restore')return restoreChats(id&&id!==me.id?id:null)
  if(a==='sync')return syncChats(id&&id!==me.id?id:null)
  if(a==='people')return go('people')
  if(a==='room'||a==='back')return go('chat',a==='room'?p:null)
  if(a==='call'||a==='video')return startCall(peer,a==='video')
  if(a==='wave')return send({sticker:'hi'})
  if(a==='blank')return draw()
  if(a==='mic')return record()
  if(a==='actions')return options(cache.get(p))
  if(a==='vote')return refresh('vote',{id:p,choice:+q})
  if(a==='ink')return draw([...rows].reverse().find(r=>!r.content.art)?.id)
  if(a==='clear'){if(edit)text.value='';clear()}
  if(a==='find'||a==='pins'){
   modal('Search this chat','<input type="search" placeholder="Search these messages" aria-label="Search messages"><label><input type="checkbox"> Pinned only</label><div class="stack results"></div>',(_,id)=>{
    sheet.close()
    const target=$('#m'+id)||$('.line[data-id="'+id+'"]')
    if(target){
     target.scrollIntoView({block:'center'})
     target.classList.add('jumped')
     setTimeout(()=>target.classList.remove('jumped'),1800)
    }else if(cache.has(id))options(cache.get(id))
   })
   const filter=()=>$('.results',sheet).innerHTML=rows.filter(r=>(!$('[type=checkbox]',sheet).checked||r.pinned)&&String(r.content.text||brief(r.content)).toLowerCase().includes($('input',sheet).value.toLowerCase())).reverse().map(r=>btn('jump:'+r.id,esc(brief(r.content)),'contact')).join('')||empty('No matching messages.')
   for(const el of $$('input',sheet))el.oninput=filter
   $('[type=checkbox]',sheet).checked=a==='pins'
   filter()
  }
  if(a==='add')modal('Share','<div class="row">'+btn('photo','Photo')+btn('poll','Poll')+btn('blank','New sketch')+'</div>'+stickerGrid()+(peer.group?'<h3>Mention</h3><div class="row">'+peer.members.map(m=>btn('at:'+m.username,'@'+esc(m.username))).join('')+'</div>':''),async (op,value)=>{
   if(op==='photo'){sheet.close();file.click()}
   if(op==='blank'){sheet.close();draw()}
   if(op==='at'){sheet.close();text.value+='@'+value+' ';text.focus()}
   if(op==='sticker'&&await send({sticker:value}))sheet.close()
   if(op==='poll')modal('New poll','<form><label>Question<input name="q" required maxlength="200"></label><label>Options, one per line<textarea rows="5" name="options" required maxlength="800"></textarea></label><small>Members can see votes.</small><button class="primary">Send poll</button></form>',null,async d=>{
    const options=d.get('options').split('\n').map(x=>x.trim()).filter(Boolean)
    if(options.length<2||options.length>8)throw Error('Add 2 to 8 options.')
    if(await send({poll:d.get('q'),options}))sheet.close()
   })
  })
 })
 guard(read)
 recentPreviews(me.id).then(items=>{
  for(const {peer:id,row} of items)if(row&&id!==peer.id&&!(seen.get(id)>=Date.parse(row.at)))preview(people.get(id),row)
 }).catch(()=>{})
 previews().catch(()=>{})
 const update=()=>{if(!document.hidden)read().catch(()=>{})}
 const timer=setInterval(update,4500)
 document.addEventListener('visibilitychange',update)
 addEventListener('online',update)
 const dispose=()=>{clearInterval(timer);document.removeEventListener('visibilitychange',update);removeEventListener('online',update);if(recording?.state==='recording')recording.stop();stream?.getTracks().forEach(t=>t.stop())}
 dispose.filter=filterRooms
 dispose.previews=()=>previews().catch(()=>{})
 return dispose
}
