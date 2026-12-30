import {me,api,rpc,run,check,profile,logout as signOut,kept,remember,installed} from './api.mjs'
import {install,ios,android,alertState,alertWords,alertButton,alertsOn,alertsOff,keepAlerts,leaveAlerts} from './install.mjs'
import {ghosts,rolling,$,esc,btn,ib,icon,form,guard,handle,toggle,note,avatar,face,reach,contactLine,person,bondPill,burst,choices,opt,empty,modal,sheet,page,title,when,whity} from './ui.mjs'
import {phaseAt,phases,phaseNames,minute,sky,setSky,motion,motions,setMotion} from './sky.mjs'
import {identity} from './boxes.mjs'
import {restoreDialog,syncFromDrive,stopAutoSync,backupDialog,backupNote,copyNote} from './restore.mjs'
import {watchPhotos,framePhoto,removePhoto} from './photos.mjs'
import {heartbeat,markOnline} from './presence.mjs'
import {removeRecent,recentPreviews,lacksInk} from './transfer.mjs'
import {dropMedia} from './media.mjs'
import {latest,older} from './latest.mjs'
import {conversation} from './chat.mjs'
import {timeTogether} from './together.mjs'
import {studio} from './draw.mjs'
import {spill} from './spill.mjs'
import {planner,alarms,setAlarm,reminders,week,upNext,addEvent,cancelEvent} from './planner.mjs'
import {collection} from './stickers.mjs'
import {shareId,answerInvite,idIn} from './invite.mjs'
import {whityPet,visit,petState,setShown,setRoams} from './pet.mjs'
import {startCall,listen,history} from './calls.mjs'
import {lookUp} from './care.mjs'
const tabs={home:'Home',chat:'Chats',people:'Friends',calendar:'Calendar',draw:'Create',calls:'Calls',stickers:'Stickers',alarms:'Alarms',cycle:'Cycle',inbox:'Activity',settings:'Profile'}
const primary=['home','chat','calendar','draw']
const secondary=Object.keys(tabs).filter(t=>!primary.includes(t))
const glyphs={stickers:'sticker',draw:'spark'}
const navItem=id=>btn(id,icon(glyphs[id]||id)+'<span>'+tabs[id]+'</span>',primary.includes(id)?'':'extra')
const rail=$('#rail')
let friends=[],groups=[],key,view,route=0,cleanup,initial,remind,enrollmentError
const hint=$('#hint')
const logout=async()=>{await leaveAlerts();return signOut()}
const mobile=ios||android
let inbox={},reading=false
const roomFilter={tab:'all',query:''}
const lastRead=id=>'mw-opened:'+me.id+':'+id
function badges(){
 let any=false
 for(const room of page.querySelectorAll(".roomlist .unread")){
  if(!inbox[room.dataset.act.slice(5)]){room.classList.remove("unread");room.removeAttribute("aria-label")}
 }
 for(const [id,v] of Object.entries(inbox)){
  // Read or answered on another device counts as well.
  const unread=!v.seen&&Number(localStorage.getItem(lastRead(id))||0)<Date.parse(v.at)
  any ||= unread
  const room=$('.roomlist [data-act="room:'+id+'"]')
  room?.classList.toggle('unread',unread)
  if(room)room.setAttribute('aria-label',$('strong',room).textContent+' · '+$('small',room).textContent+(unread?' · New messages':''))
 }
 cleanup?.filter?.()
 const tab=$('[data-act=chat]',rail)
 tab.classList.toggle('unread',any)
 tab.setAttribute('aria-label',any?'Chats, unread messages':'Chats')
}
function activity(count){
 const n=Number(count)||0,tab=$('[data-act=inbox]',rail)
 tab.classList.toggle('unread',n>0)
 tab.setAttribute('aria-label',n?'Activity, '+n+' new':'Activity')
}
const known=id=>[...friends,...groups].find(p=>p.id===id)
function contact(a,id){
 if(a==='chat')return go('chat',id)
 const p=known(id)
 if(p)return startCall(p,a==='video')
}
// Newest conversations first, from copies on this browser and the server inbox.
let copied=new Map()
function recents(){
 const list=$('.recent-list',page)
 if(!list)return
 const at=p=>Math.max(copied.get(p.id)||0,Date.parse(inbox[p.id]?.at)||0)
 const top=[...friends,...groups].sort((a,b)=>at(b)-at(a)).slice(0,4),order=top.map(p=>p.id).join()
 if(list.dataset.order===order)return
 list.dataset.order=order
 list.innerHTML=top.map(contactLine).join('')||empty('Add a friend by username to start a chat.')
}
function opened(peer,rows){
 if(document.hidden)return
 const last=rows.findLast(row=>row.by!==me.id)
 if(last)localStorage.setItem(lastRead(peer),String(Date.parse(last.at)))
 badges()
}
async function pollInbox(){
 if(!key||reading||document.hidden)return
 reading=true
 try{
  const next=await rpc('web_inbox',{p_device:key.device})
  const fresh=Object.keys(next).some(id=>next[id].id!==inbox[id]?.id&&!next[id].seen&&Date.parse(next[id].at)>Number(localStorage.getItem(lastRead(id))||0))
  if(fresh&&Object.keys(inbox).length)note('New message')
  inbox=next;badges();recents();if(fresh)cleanup?.previews?.()
 }catch{}finally{reading=false}
}
function mini(){
 const pref='whity:'+me.id
 const remindMe=()=>{if(document.hidden||sheet.open||!$('#call').hidden||view==='chat'||view==='draw')return
  if(Date.now()-Number(localStorage.getItem(pref)||0)<3*86400000)return
  localStorage.setItem(pref,Date.now());hint.hidden=false;setTimeout(()=>hint.hidden=true,9000)}
 setTimeout(remindMe,90000);setInterval(remindMe,600000)
}
async function afterSync(report,preferred){
 const {count,chats,partial,latest}=report
 const copied=count+' message'+(count===1?'':'s')+' in '+chats+' chat'+(chats===1?'':'s')
 const destination=preferred||latest
 const nextRoute=route+1
 await go('chat',destination)
 if(nextRoute!==route)return
 // The chats are there, so there is nothing to announce unless something is missing.
 if(count&&!partial)return
 const status=partial?'Sync stopped after '+copied+'. Sync again to finish.':'No messages found on the phone for this account.'
 const header=$(destination?'.thread header':'.threads header',page)
 if(!header)return note(status)
 const banner=document.createElement('div')
 banner.className='sync-notice'
 banner.setAttribute('role','status')
 header.after(banner)
 banner.textContent=status
 setTimeout(()=>banner.remove(),partial?9000:4800)
}
async function syncChats(preferred){
 stopAutoSync()
 const {scan}=await import('./signin.mjs')
 const d=document.createElement('dialog')
 d.className='sync-dialog'
 d.setAttribute('aria-label','Sync chats')
 d.addEventListener('close',()=>d.remove(),{once:true})
 document.body.append(d)
 d.showModal()
 try{await scan(kept(),report=>afterSync(report,preferred),d)}
 catch(error){d.close();throw error}
}
function restoreChats(preferred){
 if($('dialog[open]'))return
 if($('textarea',page)?.value||$('.drawing',page)){
  note('Finish your message or drawing first.')
  return
 }
 restoreDialog({phone:()=>syncChats(preferred),done:report=>{
  roomFilter.query='';roomFilter.tab='all'
  return afterSync(report,preferred)
 }})
}
// Clicks that start something of their own never open Google's window as well.
const busyClick=/^(restore|sync|logout|apk|accept|decline|video|voice|call|join|mic|photo|backup)/
const tried=()=>'mw-auto-sync:'+me.id
function autoSync(){
 try{localStorage.setItem(tried(),'1')}catch{}
 return syncFromDrive({free:act=>!busyClick.test(act)&&!$('dialog[open]')&&($('#call')?.hidden??true),done:({count})=>count?historyChanged():undefined})
}
/** Shows newly copied history without losing what is being written. */
function historyChanged(){
 if(view!=='chat')return
 if($('textarea',page)?.value||$('.drawing',page)||sheet.open)return
 return go('chat',$('.roomlist .chosen',page)?.dataset.act.split(':')[1])
}
// Old apps miss calls and new features. Whoever still has one is told on every visit, until that phone is updated.
const OLDEST='0.44.0'
async function oldPhone(){
 const phones=await rpc('my_phones',{p_installation_id:''}).catch(()=>[]),old=Array.isArray(phones)&&phones.find(p=>older(p.version,OLDEST))
 if(!old)return
 const {version,url}=await latest()
 for(let i=0;i<40&&($('dialog[open]')||$('#splash'));i++)await new Promise(ok=>setTimeout(ok,1500))
 if($('dialog[open]')||!$('#call').hidden)return
 modal('Update your phone','<div class="old-phone">'+whity('hi',true)+'<p>Your '+esc(old.name)+' still has <strong>version '+esc(old.version)+'</strong>'+(version?'. The latest is <strong>'+esc(version)+'</strong>':'')+'. Calls and new features need it. Your chats stay.</p>'+
  (android?'<a class="primary" href="'+url+'" rel="noreferrer">'+icon('download')+' Download'+(version?' '+esc(version):' the latest')+'</a>':'<p>On the phone, open <strong>meyouww.vercel.app/get</strong></p>'+btn('code',icon('qr')+' Show a code to scan','primary'))+btn('later','Later','plain')+'</div>',a=>{sheet.close();if(a==='code')$('#mini').click()})
}
export function start(report,justIn=false){
 rail.innerHTML='<a href="/" class="brand"><img src="assets/app_icon.webp" alt="">meyouww</a>'+
  '<nav aria-label="Main">'+Object.keys(tabs).filter(t=>t!=='settings').map(navItem).join('')+btn('menu',icon('more')+'<span>More</span>')+'</nav>'+
  '<button type="button" data-act="settings" class="account" aria-label="Profile" title="Profile">'+person(me)+icon('next')+'</button>'
 handle(rail,a=>{
  if(a!=='menu')return go(a)
  modal('More','<div class="more-tools">'+secondary.map(navItem).join('')+'</div>',tab=>go(tab))
  $('.more-tools [data-act="'+view+'"]')?.setAttribute('aria-current','page')
 })
 initial=identity(me.id).then(async k=>{
  await rpc('web_chat',{op:'enroll',arg:{device:k.device,pub:k.pub}});key=k;pollInbox();setInterval(pollInbox,15000)
 }).catch(e=>{enrollmentError=e;note('Couldn’t connect chats. Open Chats to retry.')})
 oldPhone()
 if(report)afterSync(report)
 else go('home').then(async()=>{
  // Google's Drive window opens only where chats are missing: a browser without a copy, or once for a
  // copy made before drawings travelled with it. Signing in again where they are never opens it.
  const copied=localStorage.getItem('mw-sync:'+me.id)
  if(copied?!localStorage.getItem(tried())&&await lacksInk(me.id).catch(()=>false):justIn||!localStorage.getItem(tried()))guard(autoSync)
 })
 answerInvite({open:id=>go('chat',id),done:()=>{if(['people','home'].includes(view))go(view)}}).catch(()=>{})
 watchPhotos();heartbeat();mini();listen(known);keepAlerts();remind=reminders()
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)pollInbox()})
 addEventListener('storage',e=>{
  if(e.key!=='mw-sync:'+me.id||view!=='chat')return
  historyChanged()
 })
}
let circled=0
async function circle(){
 const [list,rooms]=await Promise.all([rpc('list_friends'),rpc('list_my_groups')])
 return [list,rooms.map(g=>({...g,group:true,id:g.group_id,display_name:g.members.filter(m=>m.user_id!==me.id).map(m=>m.name).join(', ')||'Group'}))]
}
/** Opens a page. The sketch page arrives through ink. */
async function go(tab,id,share){
 if(tab!=='draw'||view==='draw')return change(tab,id,share)
 const start=route
 // A dialog would sit on top of the ink. If something else opened meanwhile, that wins.
 if(sheet.open)sheet.close()
 return spill(()=>start===route?change(tab,id,share):undefined)
}
async function change(tab,id,share){
 const current=++route
 cleanup?.();cleanup=null
 if(sheet.open)sheet.close()
 hint.hidden=true
 // From one chat to another, the list and what it knows can stay.
 const within=tab==='chat'&&view==='chat'&&!!key&&page.classList.contains('chats')&&Date.now()-circled<120000
 view=tab;page.dataset.view=tab;page.onclick=page.onsubmit=null
 if(!within){page.className='';page.scrollTop=0}
 document.title=tabs[tab]+' · Meyouww'
 visit(page,['people','calendar','alarms','cycle','inbox','stickers','calls'].includes(tab))
 for(const b of rail.querySelectorAll('button')){
  b.classList.toggle('chosen',b.dataset.act===tab||(b.dataset.act==='menu'&&secondary.includes(tab)))
  if(b.dataset.act===tab)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current')
 }
 if(!within)page.innerHTML=rolling(tabs[tab],'Opening '+tabs[tab].toLowerCase()+'…')+ghosts
 const alive=()=>current===route
 try{
  if(!within&&['chat','home','people','calendar','alarms','cycle','draw','calls','stickers'].includes(tab)){
   const pair=await circle()
   if(!alive())return
   ;[friends,groups]=pair;circled=Date.now()
  }
  const ctx={go,contact,share,recipient:tab==='draw'?id:null,opened,syncChats,restoreChats,friends,groups,alive,refresh:()=>go(tab,id),remind,peer:[...friends,...groups].find(p=>p.id===id)||me}
  if(tab==='home'){
   const [unread,calendar,previews]=await Promise.all([rpc('unread_activity_count').catch(()=>0),week(),recentPreviews(me.id).catch(()=>[])])
   if(!alive())return
   copied=new Map(previews.filter(p=>p.row).map(p=>[p.peer,Date.parse(p.row.at)]))
   activity(unread)
   const hour=new Date().getHours()
   const hello=hour<5||hour>=21?'Good night':hour<12?'Good morning':hour<17?'Good afternoon':'Good evening'
   page.innerHTML='<article class="morning"><div class="hey"><em>'+hello+'</em><h1>'+esc(me.display_name)+'</h1>'+
    '<div class="row">'+btn('chat',icon('chat')+' Open chats','primary')+(Number(unread)?btn('inbox',icon('inbox')+' '+Number(unread)+' new'):'')+'</div></div>'+
    '<div class="stage"></div></article>'+
    '<div class="split today-grid"><div class="col"><section><div class="headrow"><h2>Today</h2><small class="grow">'+esc(new Date().toLocaleDateString([],{weekday:'short',day:'numeric',month:'short'}))+'</small>'+btn('calendar',esc(new Date().toLocaleDateString([],{month:'long'}))+icon('down'),'pill')+'</div>'+calendar+'</section>'+
    '<div class="tile alarm-tile" data-tone="blue"><button type="button" data-act="alarms"><span class="coin">'+icon('alarms')+'</span><span class="grow"><strong>Alarms</strong><small>For yourself or to wake up a friend</small></span></button>'+btn('alarm-new',icon('plus')+' Set alarm','primary')+'</div>'+invite()+'</div>'+
    '<section><div class="headrow"><h2>Your people</h2>'+ib('invite','share','Invite someone')+ib('people','personAdd','Add friends')+'</div><div class="recent-list"></div>'+
    (localStorage.getItem('mw-sync:'+me.id)?'':'<div class="history-actions">'+btn('restore',icon('download')+' Restore chats','plain')+btn('sync',icon('qr')+' Sync from Android','plain')+'</div>')+'</section></div>'+
    btn('add',icon('plus')+' Add a plan','primary fab')
   recents()
   whityPet($('.stage',page),{chatty:true,next:upNext});lookUp()
   handle(page,async(a,id)=>{
    if(a==='restore')return restoreChats()
    if(a==='sync')return syncChats()
    if(a==='invite')return shareId()
    if(a==='install')return install()
    if(a==='alerts-on'){await alertsOn();if(alive())go('home');return}
    if(['call','video'].includes(a))return contact(a,id)
    const refresh=()=>{remind();if(alive())go('home')}
    if(a==='add')return addEvent(friends,null,refresh)
    if(a==='alarm-new')return setAlarm({friends,done:refresh})
    if(a==='cancel'){if(await cancelEvent(id))refresh();return}
    go(a,typeof id==='string'?id:null)
   })
  }else if(tab==='chat'){
   await initial;if(!alive())return
   if(!key)throw Error(enrollmentError?.message||'Allow site storage, then reload to open chats.')
   cleanup=conversation({...ctx,key,roomFilter,id:typeof id==='string'?id:null});badges()
  }else if(tab==='people')await people(ctx)
  else if(tab==='calendar'||tab==='cycle')await planner(ctx,tab==='cycle',id)
  else if(tab==='alarms')await alarms(ctx)
  else if(tab==='draw')await studio(ctx)
  else if(tab==='stickers')collection(ctx)
  else if(tab==='calls')await history(ctx)
  else if(tab==='inbox'){
   const list=await rpc('list_activity',{p_limit:50});if(!alive())return
   const fresh=list.filter(i=>!i.read).length
   activity(fresh)
   page.innerHTML=title('Activity','',btn('read',icon('check')+(fresh?' Mark all read':' All read'),'pill'))+'<section class="alerts">'+
    (list.map(i=>{const [tab,glyph,words]=story(i.kind)
     return btn(tab,icon(glyph)+'<span class="grow">'+esc(i.actor?.display_name||'Meyouww')+' '+esc(words)+'</span><small>'+when(i.created_at)+'</small>','item '+(i.read?'':'fresh'))
    }).join('')||empty('You’re all caught up.'))+'</section>'
   $('[data-act=read]',page).disabled=!fresh
   handle(page,async a=>{if(a==='read'){await rpc('mark_activity_read');return go(tab)}go(a)})
  }else await settings(ctx)
 }catch(e){
  if(!alive())return
  page.innerHTML=title(tabs[tab])+empty(e.message)+btn('retry','Try again')+btn('logout','Sign out','plain')
  handle(page,a=>a==='retry'?(tab==='chat'&&!key?location.reload():go(tab,id)):logout())
 }
}
const stories={friend_request:'sent you a friend request',friend_accepted:'accepted your friend request',relationship_invite:'invited you to be closer',relationship_accepted:'accepted your invitation',together_invite:'wants to count your time together',together_on:'said yes: your time together counts now',
 girlfriend_added:'has a new girlfriend',event_invite:'invited you to a plan',event_added:'added you to a plan',event_accepted:'is coming to your plan',event_declined:'can’t make your plan',event_cancelled:'cancelled a plan',
 alarm_request:'wants to set an alarm for you',alarm_added:'set an alarm for you',alarm_accepted:'accepted your alarm',alarm_declined:'declined your alarm',
 wallpaper_request:'sent you a wallpaper',wallpaper_received:'received your wallpaper',wallpaper_applied:'is using your wallpaper',wallpaper_declined:'passed on your wallpaper',
 security_new_browser:'saw a new browser sign in to your account. Wasn’t you? Sign it out in Profile.'}
function story(kind){
 const [tab,glyph]=/^security/.test(kind)?['settings','lock']:/alarm/.test(kind)?['alarms','alarms']:/event/.test(kind)?['calendar','calendar']:/call/.test(kind)?['calls','calls']:/wallpaper/.test(kind)?['people','photo']:/relationship|girlfriend|together/.test(kind)?['people','hearts']:['people','people']
 return [tab,glyph,stories[kind]||'· '+kind.replaceAll('_',' ')]
}
async function people({alive,refresh}){
 const [r,blocked]=await Promise.all([rpc('list_friend_requests'),rpc('list_blocked')]);if(!alive())return
 const request=(x,incoming)=>'<div class="item">'+person(x.user)+(incoming?btn('accept:'+x.id,'Accept','pill')+btn('decline:'+x.id,'Decline','pill'):btn('cancel:'+x.id,'Cancel','pill'))+'</div>'
 const requests=r.incoming.map(x=>request(x,true)).join('')+r.outgoing.map(x=>request(x,false)).join('')
 page.innerHTML=title('Friends','',btn('invite',icon('share')+' Invite','pill')+btn('group',icon('people')+' New group','pill')+btn('add',icon('personAdd')+' Add friend','pill'))+
 (requests?'<section><h2>Requests</h2>'+requests+'</section>':'')+
 '<div class="friendsGrid">'+friends.map(p=>'<section data-person="'+p.id+'">'+avatar(p)+'<h2>'+esc(p.display_name)+'</h2><p>@'+esc(p.username)+'</p>'+(p.invite?.direction==='in'?'<small class="bond">'+icon('hearts')+'Invitation waiting</small>':bondPill(p))+'<div class="row">'+reach(p)+ib('open:'+p.id,'more','More about '+p.display_name)+'</div></section>').join('')+
 groups.map(g=>'<section>'+face(g)+'<h2>'+esc(g.display_name)+'</h2><p>'+g.members.length+' members</p><div class="row">'+reach(g)+ib('manage:'+g.id,'more','Group members')+'</div></section>').join('')+'</div>'+
 (friends.length||groups.length?'':'<section class="nap">'+whity('hi')+'<h2>Bring your people</h2><p>Add friends to chat, call and make plans.</p>'+'<div class="row">'+btn('invite',icon('share')+' Invite friends','primary')+btn('add',icon('personAdd')+' Add friend')+'</div></section>')+
 (Array.isArray(blocked)&&blocked.length?'<section><h2>Blocked</h2>'+blocked.map(x=>'<div class="item">'+person(x.user||x)+btn('unblock:'+(x.user||x).id,'Unblock','pill')+'</div>').join('')+'</section>':'')
 const apply=async(name,args)=>{await run(name,args);refresh()}
 markOnline($('.friendsGrid',page),friends)
 handle(page,(a,id)=>{
  if(['chat','call','video'].includes(a))return contact(a,id)
  if(a==='invite')return shareId()
  if(a==='add')return modal('Add a friend','<form><label>Friend’s username or link<input name="name" placeholder="@username" autocapitalize="none" autocomplete="off" required maxlength="300"></label><button class="primary">Send request</button></form><p>Yours is @'+esc(me.username)+'.</p>'+btn('invite',icon('share')+' Share my ID'),()=>shareId(),d=>{
   const id=idIn(d.get('name'));if(!id)throw Error('That isn’t a Meyouww username or link.')
   return apply('send_friend_request',{p_username:id})
  })
  if(a==='unblock')return apply('unblock_user',{p_user:id})
  if(a==='cancel')return apply('cancel_friend_request',{p_request_id:id})
  if(['accept','decline'].includes(a))return apply('respond_friend_request',{p_request_id:id,p_accept:a==='accept'})
  if(a==='group'||a==='manage'){
   const g=groups.find(g=>g.id===id),admin=!g||g.members.some(x=>x.user_id===me.id&&x.role==='admin')
   const rest=friends.filter(f=>!g?.members.some(x=>x.user_id===f.id))
   modal(g?'Group members':'New group',(g?btn('chat','Open chat','light')+g.members.map(x=>'<div class="row"><span class="grow">'+esc(x.name)+' · '+esc(x.role)+'</span>'+(x.user_id===me.id?btn('remove:'+me.id,'Leave'):admin?(x.role!=='admin'?btn('promote:'+x.user_id,'Promote'):'')+btn('remove:'+x.user_id,'Remove'):'')+'</div>').join(''):'')+
   (admin?(rest.length?'<form><label>Choose friends<select multiple name="members" required>'+choices(rest)+'</select></label><button class="primary">'+(g?'Add members':'Create group')+'</button></form>':empty('No other friends to add.')):''),
   (op,uid)=>{if(op==='chat')return go('chat',g.id)
    if(op==='remove'&&!confirm(uid===me.id?'Leave this group?':'Remove this member?'))return
    return apply(op+'_group_member',{p_group:g.id,p_user:uid})
   },d=>apply(g?'add_group_members':'create_group',{...(g?{p_group:g.id}:{}),p_members:d.getAll('members')}))
   return
  }
  const p=friends.find(x=>x.id===id),inv=p.invite
  modal(p.display_name,'<p>@'+esc(p.username)+' · '+esc(p.label||p.level.replace('_',' '))+'</p><div class="row">'+btn('voice',icon('calls')+' Call')+btn('video',icon('video')+' Video')+'</div>'+
   (inv?'<p>'+esc(inv.label||inv.level)+' invite</p><div class="row">'+(inv.direction==='in'?btn('accept','Accept')+btn('decline','Decline'):btn('cancel','Cancel invite'))+'</div>':
   '<form><label>Relationship<select name="relation"><option value="best_friend">Best friend</option><option value="girlfriend">Girlfriend</option><option value="boyfriend">Boyfriend</option></select></label><button>Send invitation</button></form>')+
   (p.level==='partner'?'<div class="row">Ringer '+['ring','vibrate','mute'].map(m=>btn('ring:'+m,m)).join('')+'</div>':'')+
   btn('allow',icon('lock')+' What '+esc(p.display_name)+' may do on my phone')+btn('wallpaper',icon('photo')+' Send a wallpaper')+btn('together',icon('hearts')+' Time together')+
   (p.level!=='friend'?btn('friend','Go back to just friends','plain'):'')+
   '<div class="row">'+btn('remove','Remove friend')+btn('block','Block','plain')+'</div>',
   (op,param)=>{
    if(['voice','video'].includes(op)){sheet.close();return startCall(p,op==='video')}
    if(op==='allow')return permissions(p)
    if(op==='together')return timeTogether(p)
    if(op==='wallpaper')return go('draw',id)
    if(op==='friend'){if(confirm('Go back to just friends with '+p.display_name+'? Automatic permissions turn off.'))return apply('set_relationship_level',{p_user:id,p_level:'friend',p_label:null});return}
    if(op==='ring')return apply('set_ringer',{p_recipient:id,p_mode:param})
    if(['remove','block'].includes(op)){if(confirm((op==='block'?'Block ':'Remove ')+p.display_name+'?'))return apply(op==='block'?'block_user':'remove_friend',{p_user:id});return}
    if(op==='cancel')return apply('cancel_relationship_invite',{p_request_id:inv.id})
    return apply('respond_relationship_invite',{p_request_id:inv.id,p_accept:op==='accept'})
   },d=>{const value=d.get('relation'),best=value==='best_friend';return apply('send_relationship_invite',{p_user:id,p_level:best?value:'partner',p_label:best?null:value})})
 })
}
// The same switches as Android's "What they may do on my phone".
const allowed=[['wallpaper_lock','Change my lock screen'],['wallpaper_home','Change my home screen'],['doodle_wallpapers','Send doodle wallpapers'],['receipts','See when a wallpaper is applied'],['alarm_requests','Ask to set alarms'],['alarm_auto','Set alarms by themselves'],['reminder_suggestions','Suggest reminders'],['ringer_allowed','Switch my phone to ring, vibrate or mute'],['share_screen_specs','See my screen size for previews']]
async function permissions(p){
 const r=await rpc('get_contact_permissions',{p_contact:p.id}),v=r.permissions
 if(!v)throw Error('Couldn’t load these permissions.')
 const near={alarm_auto:p.level!=='friend',ringer_allowed:p.level==='partner'},rows=allowed.filter(([k])=>near[k]!==false)
 const modes=[['ask','Ask me every time'],...(p.level==='partner'?[['auto','Put it on automatically']]:[]),...(v.wallpaper_mode==='paused'?[['paused','Paused']]:[]),['never','Never allow']]
 modal('What '+p.display_name+' may do','<form><p>These apply on your phone with the Android app.</p><label>When they send a wallpaper<select name="wallpaper_mode">'+modes.map(([k,l])=>opt(k,l,v.wallpaper_mode===k)).join('')+'</select></label>'+
  rows.map(([k,label])=>toggle(k,label,v[k])).join('')+'<label>Wallpapers a day, at most<input type="number" name="wallpaper_daily_limit" min="1" max="20" required value="'+v.wallpaper_daily_limit+'"></label><button class="primary">Save</button></form>',null,async f=>{
   const changes={}
   if(f.get('wallpaper_mode')!==v.wallpaper_mode)changes.wallpaper_mode=f.get('wallpaper_mode')
   if(+f.get('wallpaper_daily_limit')!==v.wallpaper_daily_limit)changes.wallpaper_daily_limit=+f.get('wallpaper_daily_limit')
   for(const [k] of rows)if(!!f.get(k)!==!!v[k])changes[k]=!!f.get(k)
   if(Object.keys(changes).length){
    const saved=await rpc('update_contact_permissions',{p_contact:p.id,p_changes:changes,p_expected_version:v.version})
    if(saved.status==='needs_notifications')throw Error('Turn on Meyouww notifications on your phone first.')
    if(saved.status==='conflict')throw Error('These changed on your phone. Open them again.')
    check(saved)
   }
   sheet.close();note('Saved')
  })
}
function changePhoto(refresh){
 const pick=document.createElement('input')
 pick.type='file';pick.accept='image/jpeg,image/png,image/webp'
 pick.onchange=()=>{if(pick.files[0])guard(()=>framePhoto(pick.files[0],refresh))}
 pick.click()
}
async function rename(form){
 const name=form.get('display').trim()
 // The server saves name and private nickname together, so keep the nickname as it is.
 const [own]=await api('rest/v1/profiles?select=nickname&id=eq.'+me.id)
 if(!own)throw Error('Could not read your profile. Try again in a moment.')
 const r=await rpc('claim_username',{p_username:me.username,p_display_name:name,p_nickname:own.nickname??null})
 if(r?.status==='too_soon')throw Error('You can change your name again on '+new Date(r.next_at).toLocaleDateString([],{dateStyle:'long'})+'.')
 check(r);await profile()
 sheet.close();note('Name updated')
}
/** One gentle card at a time: put Meyouww on the home screen, then let calls reach it. */
function invite(){
 const card=(act,i,head,words)=>'<button type="button" class="tile" data-act="'+act+'" data-tone="lilac"><span class="coin">'+icon(i)+'</span><span class="grow"><strong>'+head+'</strong><small>'+words+'</small></span>'+icon('next')+'</button>'
 if(mobile&&!installed())return card('install','download','Install Meyouww','Put it on your home screen. You stay signed in.')
 return alertState()==='off'?card('alerts-on','calls','Turn on call alerts','Get calls even when Meyouww is closed'):''
}
async function settings({alive,refresh}){
 await initial
 const refreshMe=()=>{$('.account',rail).innerHTML=person(me)+icon('next');refresh()}
 const devices=await rpc('web_chat',{op:'devices'});if(!alive())return
 // Older servers can only stop new messages. Say what will really happen.
 const ends=devices.some(x=>'can_end' in x)
 page.innerHTML=title('Profile')+
 '<div class="split"><section class="identity">'+avatar(me)+'<h2>'+esc(me.display_name)+'</h2><p>@'+esc(me.username)+'</p>'+btn('invite',icon('share')+' Share my ID','primary')+'<div class="row">'+btn('photo',icon('photo')+(me.avatar_path?' Change photo':' Add photo'))+btn('rename','Edit name')+(me.avatar_path?btn('unphoto','Remove photo','plain'):'')+btn('logout',icon('signout')+' Sign out')+'</div></section>'+
 '<section class="stack look"><h2>Look</h2><h3>Living Sky</h3><div class="segments" role="group" aria-label="Sky">'+[['auto','Follow my day'],...phases.map(p=>[p,phaseNames[p]])].map(([v,l])=>'<button type="button" data-act="sky:'+v+'" aria-pressed="'+(sky()===v)+'">'+l+'</button>').join('')+'</div>'+
 '<h3>Motion</h3><div class="segments" role="group" aria-label="Motion">'+motions.map(([v,l])=>'<button type="button" data-act="motion:'+v+'" aria-pressed="'+(motion()===v)+'">'+l+'</button>').join('')+'</div>'+
 '<h3>Whity</h3>'+toggle('petted','Show Whity to pet',petState().shown)+toggle('roams','Let her pop in and chat',petState().roams)+
 '<div class="row">'+btn('collection',icon('sticker')+' Whity stickers')+btn('apk',icon('phone')+' Get the Android app')+'</div></section>'+
 '<section class="stack"><h2>Your Google Drive backup</h2><p>One encrypted backup in your own Drive, shared by your phone and the web. Restoring brings the latest 100 messages per chat and older pins to this browser.</p><small>'+esc(copyNote())+'</small><small>'+esc(backupNote())+'</small>'+btn('backup',icon('send')+' Back up now','primary')+btn('restore',icon('download')+' Restore from Google Drive','light')+btn('sync',icon('qr')+' Sync chats')+btn('forget','Clear copied history','plain')+'</section>'+
 '<section class="stack"><h2>App and calls</h2><p>'+esc(alertWords[alertState()])+'</p>'+alertButton()+(installed()||alertState()==='install'?'':btn('install',icon('download')+' Install app'))+'</section>'+
 '<section class="stack"><h2>Account</h2>'+(installed()?'':toggle('stay','Stay signed in',kept()))+
 '<form><label>Gender<select name="gender">'+[['','Prefer not to say'],['female','Female'],['male','Male'],['other','Other']].map(([v,l])=>opt(v,l,(me.gender||'')===v)).join('')+'</select></label><button>Save</button></form></section>'+
 '<section class="stack wide"><h2>Your browsers</h2><p>New messages go to your registered devices, including up to six recent browsers. Clearing site data loses this browser’s private key. Signing out keeps it here for your next sign-in.</p><p>'+(ends?'Don’t recognise one, or lost a computer? Sign it out here. It loses access at once.':'Unlinking stops new messages until that browser signs in again. To sign it out too, sign out and back in on your phone.')+'</p><div>'+
 devices.map(x=>'<div class="item">'+icon('lock')+'<div class="grow">'+(x.device===key?.device?'This browser':esc(x.device.slice(0,8)))+'<small>'+when(x.seen)+'</small></div>'+(x.device===key?.device?'':btn('unlink:'+x.device,ends?'Sign out':'Unlink','pill'))+'</div>').join('')+'</div></section></div>'
 $('input[name=petted]',page).onchange=e=>setShown(e.target.checked);$('input[name=roams]',page).onchange=e=>setRoams(e.target.checked)
 const stays=$('input[name=stay]',page);if(stays)stays.onchange=e=>remember(e.target.checked)
 form(page,async d=>{await run('set_gender',{p_gender:d.get('gender')||null});me.gender=d.get('gender');note('Saved')})
 handle(page,async(a,id)=>{if(a==='logout')return logout();if(a==='apk')return $('#mini').click()
  if(a==='collection')return go('stickers')
  if(a==='invite')return shareId()
  if(a==='install')return install()
  if(a==='alerts-on'||a==='alerts-off'){await (a==='alerts-on'?alertsOn():alertsOff());return refresh()}
  if(a==='photo')return changePhoto(refreshMe)
  if(a==='unphoto'){if(confirm('Remove your photo?')){await removePhoto();refreshMe()}return}
  if(a==='backup'){
   if(!key)throw Error('Open Chats once, then try again.')
   const [friends,groups]=await circle()
   return backupDialog({key,friends,groups,done:s=>{note(s);refresh()}})
  }
  if(a==='rename')return modal('Edit name','<form><label>Name<input name="display" required maxlength="40" autocomplete="name" value="'+esc(me.display_name)+'"></label><small>You can change your name once every 15 days.</small><button class="primary">Save</button></form>',null,async d=>{await rename(d);refreshMe()})
  if(a==='sky'||a==='motion'){
   a==='sky'?setSky(id):setMotion(id)
   for(const b of page.querySelectorAll('[data-act^="'+a+':"]'))b.setAttribute('aria-pressed',String(b.dataset.act===a+':'+id))
   return
  }
  if(a==='sync')return syncChats()
  if(a==='restore')return restoreChats()
  if(a==='forget'){
   if(confirm('Clear restored chats from this browser? Your phone and Drive backup won’t change.')){dropMedia();await removeRecent(me.id);localStorage.removeItem('mw-sync:'+me.id);note('Copied history cleared')}
   return
  }
  if(a==='unlink'&&confirm(ends?'Sign out that browser?':'Stop sending new chats to that browser?')){
   const r=await rpc('web_chat',{op:'unlink',arg:{device:id}})
   note(r.ended?'Signed out':'It gets no new messages, but may still be signed in. To be sure, sign out and back in on your phone.');refresh()
  }})
}
