import {me,rpc,run,logout,kept,remember,usesGoogle} from './api.mjs'
import {$,esc,btn,ib,icon,form,guard,handle,toggle,note,person,choices,opt,empty,modal,sheet,page,title,when,whity} from './ui.mjs'
import {identity} from './boxes.mjs'
import {restoreDialog} from './restore.mjs'
import {removeRecent} from './transfer.mjs'
import {conversation} from './chat.mjs'
import {studio} from './draw.mjs'
import {planner,alarms,reminders,week} from './planner.mjs'
import {startCall,listen,history} from './calls.mjs'
const tabs={home:'Today',chat:'Chats',people:'Friends',calendar:'Calendar',cycle:'Periods',alarms:'Alarms',draw:'Sketchbook',calls:'Calls',inbox:'Activity',settings:'Account'}
const primary=['home','chat','people','calendar']
const secondary=['draw','alarms','cycle','calls','inbox','settings']
const navItem=id=>btn(id,icon(id)+'<span>'+tabs[id]+'</span>')
const rail=$('#rail')
let friends=[],groups=[],key,view,route=0,cleanup,initial,remind,enrollmentError
const hint=$('#hint')
let inbox={},reading=false
const roomFilter={tab:'all',query:''}
const lastRead=id=>'mw-opened:'+me.id+':'+id
function badges(){
 let any=false
 for(const room of page.querySelectorAll(".roomlist .unread")){
  if(!inbox[room.dataset.act.slice(5)]){room.classList.remove("unread");room.removeAttribute("aria-label")}
 }
 for(const [id,v] of Object.entries(inbox)){
  const unread=Number(localStorage.getItem(lastRead(id))||0)<Date.parse(v.at)
  any ||= unread
  const room=$('[data-act="room:'+id+'"]')
  room?.classList.toggle('unread',unread)
  if(room)room.setAttribute('aria-label',room.textContent+(unread?' · New messages':''))
 }
 cleanup?.filter?.()
 const tab=$('[data-act=chat]',rail)
 tab.classList.toggle('unread',any)
 tab.setAttribute('aria-label',any?'Chats, unread messages':'Chats')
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
  const fresh=Object.keys(next).some(id=>next[id].id!==inbox[id]?.id&&Date.parse(next[id].at)>Number(localStorage.getItem(lastRead(id))||0))
  if(fresh&&Object.keys(inbox).length)note('New message')
  inbox=next;badges();if(fresh)cleanup?.previews?.()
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
 const status=partial?'Sync stopped after '+copied+'. Sync again to finish.':count?(report.restored?'Restored ':'Synced ')+copied+'.':'No messages found on the phone for this account.'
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
function offerRestore(){
 const offered='mw-drive-offered:'+me.id
 if(view!=='home'||$('dialog[open]')||!$('.spread',page))return
 if(localStorage.getItem('mw-sync:'+me.id)||localStorage.getItem(offered))return
 restoreChats()
 localStorage.setItem(offered,'1')
}
export function start(report,googleLogin=false){
 rail.innerHTML='<a href="/" class="brand"><img src="logo.svg" alt="">meyouww</a>'+
  '<nav aria-label="Main">'+primary.map(navItem).join('')+btn('menu',icon('more')+'<span>More</span>')+
  '<div class="tools">'+secondary.slice(0,-1).map(navItem).join('')+'</div></nav>'+
  '<button type="button" data-act="settings" class="account" aria-label="Account" title="Account">'+person(me)+icon('next')+'</button>'
 handle(rail,a=>{
  if(a!=='menu')return go(a)
  modal('More','<div class="more-tools">'+secondary.map(navItem).join('')+'</div>',tab=>go(tab))
  $('.more-tools [data-act="'+view+'"]')?.setAttribute('aria-current','page')
 })
 initial=identity(me.id).then(async k=>{
  await rpc('web_chat',{op:'enroll',arg:{device:k.device,pub:k.pub}});key=k;pollInbox();setInterval(pollInbox,15000)
 }).catch(e=>{enrollmentError=e;note('Couldn’t connect chats. Open Chats to retry.')})
 if(report)afterSync(report)
 else go('home').then(()=>{if(googleLogin||usesGoogle())guard(offerRestore)})
 mini();listen();remind=reminders()
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)pollInbox()})
 addEventListener('storage',e=>{
  if(e.key!=='mw-sync:'+me.id||view!=='chat')return
  if($('textarea',page)?.value||$('.drawing',page)||sheet.open){
   note('History changed in another tab. Reopen this chat when ready.')
   return
  }
  go('chat',$('.roomlist .chosen',page)?.dataset.act.split(':')[1])
 })
}
async function go(tab,id){
 const current=++route
 cleanup?.();cleanup=null
 if(sheet.open)sheet.close()
 hint.hidden=true
 view=tab;page.dataset.view=tab;page.className='';page.scrollTop=0;page.onclick=page.onsubmit=null
 document.title=tabs[tab]+' · Meyouww'
 for(const b of rail.querySelectorAll('button')){
  b.classList.toggle('chosen',b.dataset.act===tab||(b.dataset.act==='menu'&&secondary.includes(tab)))
  if(b.dataset.act===tab)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current')
 }
 page.innerHTML=empty('Opening '+tabs[tab].toLowerCase()+'…')
 const alive=()=>current===route
 try{
  if(['chat','home','people','calendar','alarms','cycle','draw','calls'].includes(tab)){
   const pair=await Promise.all([rpc('list_friends'),rpc('list_my_groups')])
   if(!alive())return
   friends=pair[0];groups=pair[1].map(g=>({...g,group:true,id:g.group_id,display_name:g.members.filter(m=>m.user_id!==me.id).map(m=>m.name).join(', ')||'Group'}))
  }
  const ctx={go,opened,syncChats,restoreChats,friends,groups,alive,refresh:()=>go(tab,id),remind,peer:[...friends,...groups].find(p=>p.id===id)||me}
  if(tab==='home'){
   const [unread,calendar]=await Promise.all([rpc('unread_activity_count').catch(()=>0),week()])
   if(!alive())return
   const today=new Date(),hour=today.getHours()
   const greeting=hour<12?'Good morning':hour<17?'Good afternoon':'Good evening'
   const dateLabel=today.toLocaleDateString([],{weekday:'long',month:'long',day:'numeric'})
   page.innerHTML=title('Today','',btn('inbox',icon('inbox')+' Activity'+(Number(unread)?' · '+Number(unread):''),'plain'))+
    '<article class="spread"><div><p>'+esc(dateLabel)+'</p><h2>'+greeting+', '+esc(me.display_name)+'!</h2>'+
    '<div class="row">'+btn('chat',icon('chat')+' Open chats','primary')+btn('draw',icon('draw')+' Draw')+'</div></div>'+
    '<button type="button" data-act="apk" aria-label="Get Meyouww for Android" class="plain">'+whity('flowers')+'</button></article>'+
    '<div class="columns today-grid"><section><div class="row between"><h2>Your circle</h2>'+ib('people','plus','Add friends')+'</div>'+
    (friends.slice(0,5).map(p=>btn('chat:'+p.id,person(p)+icon('chat'),'contact')).join('')||empty('Add a friend by username to start a chat.'))+
    '<div class="history-actions">'+btn('restore',icon('download')+' Restore chats','plain')+btn('sync',icon('qr')+' Sync from Android','plain')+'</div></section>'+
    '<section><div class="row between"><h2>This week</h2>'+ib('calendar','calendar','Open calendar')+'</div>'+calendar+
    '<div class="shortcuts">'+['alarms','cycle'].map(t=>btn(t,icon(t)+'<span class="grow">'+tabs[t]+'</span>'+icon('next'),'contact')).join('')+'</div></section></div>'
   handle(page,(a,id)=>a==='restore'?restoreChats():a==='sync'?syncChats():a==='apk'?$('#mini').click():go(a,typeof id==='string'?id:null))
  }else if(tab==='chat'){
   await initial;if(!alive())return
   if(!key)throw Error(enrollmentError?.message||'Allow site storage, then reload to open chats.')
   cleanup=conversation({...ctx,key,roomFilter,id:typeof id==='string'?id:null});badges()
  }else if(tab==='people')await people(ctx)
  else if(tab==='calendar'||tab==='cycle')await planner(ctx,tab==='cycle',id)
  else if(tab==='alarms')await alarms(ctx)
  else if(tab==='draw')studio(ctx)
  else if(tab==='calls')await history(ctx)
  else if(tab==='inbox'){
   const list=await rpc('list_activity',{p_limit:50});if(!alive())return
   page.innerHTML=title('Activity','',btn('read','Mark all read'))+
    (list.map(i=>btn(/alarm/.test(i.kind)?'alarms':/event/.test(i.kind)?'calendar':/call/.test(i.kind)?'calls':'people','<div><strong>'+esc(i.actor?.display_name||'Meyouww')+'</strong> · '+esc(i.kind.replaceAll('_',' '))+'<small>'+when(i.created_at)+'</small></div>','contact '+(i.read?'':'light'))).join('')||empty('You’re all caught up.'))
   handle(page,async a=>{if(a==='read'){await rpc('mark_activity_read');return go(tab)}go(a)})
  }else await settings(ctx)
 }catch(e){
  if(!alive())return
  page.innerHTML=title(tabs[tab])+empty(e.message)+btn('retry','Try again')+btn('logout','Sign out','plain')
  handle(page,a=>a==='retry'?(tab==='chat'&&!key?location.reload():go(tab,id)):logout())
 }
}
async function people({alive,refresh}){
 const [r,blocked]=await Promise.all([rpc('list_friend_requests'),rpc('list_blocked')]);if(!alive())return
 const request=(x,incoming)=>'<div class="contact">'+person(x.user)+(incoming?btn('accept:'+x.id,'Accept','light')+btn('decline:'+x.id,'Decline'):btn('cancel:'+x.id,'Cancel'))+'</div>'
 page.innerHTML=title('Friends','Your username is @'+me.username,btn('group','New group'))+
 '<form class="row"><input class="grow" name="name" placeholder="Friend’s @username" aria-label="Friend’s username" required maxlength="21"><button class="primary">Add friend</button></form>'+
 '<section class="stack">'+r.incoming.map(x=>request(x,true)).join('')+r.outgoing.map(x=>request(x,false)).join('')+
 (friends.map(p=>'<div class="contact">'+person(p)+(p.invite?.direction==='in'?'<small>Invitation</small>':'')+ib('chat:'+p.id,'chat','Chat')+ib('open:'+p.id,'more','Friend options')+'</div>').join('')||empty('Add friends to chat, call and make plans.'))+
 groups.map(g=>btn('manage:'+g.id,icon('people')+'<span class="grow">'+esc(g.display_name)+'</span>'+icon('more'),'contact')).join('')+
 (Array.isArray(blocked)?blocked.map(x=>'<div class="contact">'+person(x.user||x)+btn('unblock:'+(x.user||x).id,'Unblock')+'</div>').join(''):'')+'</section>'
 const apply=async(name,args)=>{await run(name,args);refresh()}
 form(page,d=>apply('send_friend_request',{p_username:d.get('name').trim().replace(/^@/,'')}))
 handle(page,(a,id)=>{
  if(a==='chat')return go('chat',id)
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
   '<div class="row">'+btn('remove','Remove friend')+btn('block','Block','plain')+'</div>',
   (op,param)=>{
    if(['voice','video'].includes(op)){sheet.close();return startCall(p,op==='video')}
    if(op==='ring')return apply('set_ringer',{p_recipient:id,p_mode:param})
    if(['remove','block'].includes(op)){if(confirm((op==='block'?'Block ':'Remove ')+p.display_name+'?'))return apply(op==='block'?'block_user':'remove_friend',{p_user:id});return}
    if(op==='cancel')return apply('cancel_relationship_invite',{p_request_id:inv.id})
    return apply('respond_relationship_invite',{p_request_id:inv.id,p_accept:op==='accept'})
   },d=>{const value=d.get('relation'),best=value==='best_friend';return apply('send_relationship_invite',{p_user:id,p_level:best?value:'partner',p_label:best?null:value})})
 })
}
async function settings({alive,refresh}){
 await initial
 const devices=await rpc('web_chat',{op:'devices'});if(!alive())return
 page.innerHTML=title(me.display_name,'@'+me.username,btn('logout','Sign out','primary'))+
 '<div class="columns"><section class="stack"><h2>Sign-in</h2>'+toggle('stay','Stay signed in',kept())+
 '<form><label>Gender<select name="gender">'+[['','Prefer not to say'],['female','Female'],['male','Male'],['other','Other']].map(([v,l])=>opt(v,l,me.gender===v)).join('')+'</select></label><button>Save</button></form>'+btn('apk','Get the Android app')+'<h2>Earlier messages</h2><p>Restore the latest 100 messages per chat and older pins from a Drive backup, or sync directly from Android.</p>'+btn('restore','Restore from Google Drive','light')+btn('sync',icon('qr')+' Sync chats')+btn('forget','Clear copied history','plain')+'</section>'+
 '<section class="stack"><h2>Chat keys</h2><p>New messages go to your registered devices, including up to six recent browsers. Clearing site data loses this browser’s private key. Signing out keeps it here for your next sign-in.</p><p>Unlinking stops new messages until that browser signs in again. It does not sign the browser out.</p>'+
 devices.map(x=>'<div class="contact"><div class="grow"><b>'+(x.device===key?.device?'This browser':esc(x.device.slice(0,8)))+'</b><small>'+when(x.seen)+'</small></div>'+(x.device===key?.device?'':btn('unlink:'+x.device,'Unlink'))+'</div>').join('')+'</section></div>'
 $('input[name=stay]',page).onchange=e=>remember(e.target.checked)
 form(page,async d=>{await run('set_gender',{p_gender:d.get('gender')||null});me.gender=d.get('gender');note('Saved')})
 handle(page,async(a,id)=>{if(a==='logout')return logout();if(a==='apk')return $('#mini').click()
  if(a==='sync')return syncChats()
  if(a==='restore')return restoreChats()
  if(a==='forget'){
   if(confirm('Clear restored chats from this browser? Your phone and Drive backup won’t change.')){await removeRecent(me.id);localStorage.removeItem('mw-sync:'+me.id);note('Copied history cleared')}
   return
  }
  if(confirm('Stop sending new chats to this browser?')){await rpc('web_chat',{op:'unlink',arg:{device:id}});refresh()}})
}
