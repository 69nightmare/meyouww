import {me,rpc} from './api.mjs'
import {$,$$,esc,btn,ib,icon,guard,handle,form,note,avatar,empty,modal,sheet,page,title,when,stickerGrid,whity} from './ui.mjs'
import {seal,openBox} from './boxes.mjs'
import {paint} from './draw.mjs'
import {startCall} from './calls.mjs'
const brief=o=>String(o.text||o.poll||o.sticker&&'Whity sticker'||o.audio&&'Voice note'||o.art&&'Doodle'||o.photo&&'Picture'||'Message').slice(0,120)
export function conversation({key,peer,id,go,opened,friends,groups,alive}){
 const all=[{...me,display_name:'My notes'},...groups,...friends],self=peer.id===me.id
 const name=self?'My notes':peer.display_name
 const who=uid=>uid===me.id?'You':peer.members?.find(m=>m.user_id===uid)?.name||friends.find(f=>f.id===uid)?.display_name||'Member'
 const action=(op,arg={})=>rpc('web_chat',{op,peer:peer.id,is_group:!!peer.group,arg})
 let rows=[],stamp,reply,edit,painting,recording,stream,busy=false,again=false,cache=new Map()
 page.className='chats '+(id?'opened':'')
 page.innerHTML='<section class="threads">'+title('Chats','',ib('people','plus','Find people'))+
  '<input type="search" placeholder="Search your circle" aria-label="Search chats">'+
  all.map(p=>btn('room:'+p.id,avatar(p)+'<span class="grow">'+esc(p.display_name)+'</span>','contact '+(p.id===peer.id?'chosen':''))).join('')+
  '<a href="phone.html">Open my Android chats</a></section>'+
  '<section class="thread"><header class="row">'+ib('back','back','All chats')+'<div class="grow"><h2>'+esc(name)+'</h2><small>Web · latest 100 + your pins</small></div>'+
  (self?'':ib('call','calls','Voice call')+ib('video','video','Video call'))+ib('find','more','Search and pins')+'</header>'+
  '<div class="timeline" tabindex="0" aria-label="Chat history"></div><div class="reply" hidden></div>'+
  '<form class="composer">'+ib('add','plus','Add a photo, sticker or poll')+ib('ink','draw','Draw over a message')+
  '<textarea rows="1" maxlength="8000" name="msg" placeholder="Write a message" aria-label="Your message"></textarea>'+
  ib('mic','mic','Record a voice note')+'<button class="primary icon" aria-label="Send">'+icon('send')+'</button></form>'+
  '<input type="file" accept="image/jpeg,image/png,image/webp" hidden></section>'
 const timeline=$('.timeline',page),text=$('textarea',page),bar=$('.reply',page),file=$('[type=file]',page)
 $('input[type=search]',page).oninput=e=>{for(const b of $$('.threads .contact',page))b.hidden=!b.textContent.toLowerCase().includes(e.target.value.toLowerCase())}
 function message(row){
  const o=row.content
  const poll=Array.isArray(o.options)?'<b>'+esc(o.poll)+'</b>'+o.options.slice(0,8).map((s,i)=>btn('vote:'+row.id+':'+i,esc(s)+' · '+Object.values(row.votes).filter(v=>v===i).length,row.votes[me.id]===i?'light':'')).join(''):''
  const picture=/^data:image\/(jpeg|png|webp);base64,/.test(o.photo)?'<img alt="Shared photo" src="'+esc(o.photo)+'">':''
  const audio=/^data:audio\/(webm|ogg|mp4)[^,]*;base64,/.test(o.audio)?'<audio controls preload="metadata" src="'+esc(o.audio)+'"></audio>':''
  return '<article class="bubble '+(row.by===me.id?'mine':'')+'" id="m'+row.id+'">'+
   '<div class="row between"><small>'+esc(who(row.by))+(row.pinned?' · Pinned':'')+'</small>'+ib('actions:'+row.id,'more','Message actions')+'</div>'+
   (o.reply?'<blockquote>'+esc(o.reply)+'</blockquote>':'')+(o.text?'<div class="words">'+esc(o.text)+'</div>':'')+
   (o.sticker?whity(o.sticker):'')+poll+picture+audio+'<small>'+when(row.at)+(row.edited?' · edited':'')+' '+esc(Object.values(row.reactions).join(' '))+'</small></article>'
 }
 function show(){
  const bottom=timeline.scrollHeight-timeline.scrollTop-timeline.clientHeight<90,top=timeline.scrollTop
  const art=rows.filter(r=>r.content.art&&/^data:image\/png;base64,/.test(r.content.art))
  const base=rows.filter(r=>!r.content.art||!rows.some(t=>t.id===r.content.anchor&&!t.content.art))
  timeline.innerHTML=base.map(r=>{
   const layers=art.filter(t=>t.id===r.id||t.content.anchor===r.id)
   return '<div class="line" data-id="'+r.id+'">'+(r.content.art?'':message(r))+layers.map(t=>'<img class="layer" src="'+esc(t.content.art)+'" alt="Drawing from '+esc(who(t.by))+'">').join('')+
    (layers.length?'<div class="artlinks">'+layers.map(t=>btn('actions:'+t.id,(t.pinned?'Pinned · ':'')+esc(who(t.by))+' · Drawing','plain')).join('')+'</div>':'')+'</div>'
  }).join('')||empty(self?'A private page for your notes, photos and doodles.':'Send your first web message. Friends need to open Meyouww Web once to receive it.')
  timeline.scrollTop=bottom?timeline.scrollHeight:top
  if(bottom)for(const im of $$('img',timeline))im.onload=()=>{if(timeline.scrollTop>=top)timeline.scrollTop=timeline.scrollHeight}
 }
 async function read(){
  if(!alive()||painting)return
  if(busy){again=true;return}
  busy=true
  try{
   const r=await action('read',{device:key.device,stamp})
   if(!alive())return
   if(r.same){opened(peer.id,rows);return}
   const next=new Map()
   for(const row of r.rows){
    const prev=cache.get(row.id)
    row.content=prev&&prev.edited===row.edited?prev.content:await openBox(row,key.secret).catch(()=>({text:'Message could not be opened'}))
    next.set(row.id,row)
   }
   if(alive()&&!painting){rows=r.rows;cache=next;stamp=r.stamp;show();opened(peer.id,rows)}
  }finally{busy=false;if(again){again=false;guard(read)}}
 }
 const clear=()=>{reply=null;edit=null;bar.hidden=true}
 async function send(content,editing){
  const targets=await action('keys')
  if(!targets.some(x=>x.device===key.device))throw Error('Reload this browser to refresh your chat key.')
  if(!self&&!targets.some(x=>x.owner!==me.id))throw Error('Ask your friend to open Meyouww Web first.')
  if(peer.group&&peer.members.some(m=>!targets.some(x=>x.owner===m.user_id))&&!confirm('Some members haven’t joined Web. Send only to available members?'))return false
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
  try{if(await send({text:msg,reply},edit)){if(text.value.trim()===msg)text.value='';clear()}}finally{delete compose.dataset.busy}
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
  const line=target&&$('.line[data-id="'+target+'"]',timeline)
  const area=line||document.createElement('div')
  if(!line){area.className='line';timeline.append(area)}
  area.classList.add('drawing')
  const c=document.createElement('canvas');area.append(c)
  const tools=document.createElement('div');compose.after(tools);compose.hidden=true
  area.scrollIntoView({block:'nearest'})
  function end(){tools.remove();c.remove();compose.hidden=false;area.classList.remove('drawing');if(!line)area.remove();painting=null;guard(read)}
  painting=paint(c,tools,async()=>{if(await send({art:c.toDataURL(),anchor:line?.dataset.id}))end()},end)
 }
 function options(row){
  const own=row.by===me.id
  modal('Message','<div class="row">'+['❤️','😂','👍','😮','🥹'].map(x=>btn('react:'+x,x,row.reactions[me.id]===x?'light':'')).join('')+'</div>'+
   '<div class="row">'+btn('pin',row.pinned?'Unpin':'Pin for me')+btn('reply','Reply')+
   (!row.content.art?btn('draw','Draw here'):'')+(own&&row.content.text?btn('edit','Edit'):'')+
   btn('hide','Delete for me')+(own?btn('delete','Delete for everyone','plain'):'')+'</div>',
   (a,param)=>{
    if(['edit','reply'].includes(a)){sheet.close();clear();if(a==='reply')reply=brief(row.content);else{edit=row.id;text.value=row.content.text;reply=row.content.reply}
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
  if(a==='people')return go('people')
  if(a==='room'||a==='back')return go('chat',a==='room'?p:null)
  if(a==='call'||a==='video')return startCall(peer,a==='video')
  if(a==='mic')return record()
  if(a==='actions')return options(cache.get(p))
  if(a==='vote')return refresh('vote',{id:p,choice:+q})
  if(a==='ink')return draw([...rows].reverse().find(r=>!r.content.art)?.id)
  if(a==='clear'){if(edit)text.value='';clear()}
  if(a==='find'){
   modal('Search chats','<input type="search" placeholder="Search these messages" aria-label="Search messages"><label><input type="checkbox"> Pinned only</label><div class="stack results"></div>',(_,id)=>{
    sheet.close();const target=$('#m'+id)||$('.line[data-id="'+id+'"]');if(target)target.scrollIntoView({block:'center'});else options(cache.get(id))
   })
   const filter=()=>$('.results',sheet).innerHTML=rows.filter(r=>(!$('[type=checkbox]',sheet).checked||r.pinned)&&String(r.content.text||brief(r.content)).toLowerCase().includes($('input',sheet).value.toLowerCase())).reverse().map(r=>btn('jump:'+r.id,esc(brief(r.content)),'contact')).join('')
   for(const el of $$('input',sheet))el.oninput=filter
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
 const timer=setInterval(()=>{if(!document.hidden)read().catch(()=>{})},4500)
 return ()=>{clearInterval(timer);if(recording?.state==='recording')recording.stop();stream?.getTracks().forEach(t=>t.stop())}
}
