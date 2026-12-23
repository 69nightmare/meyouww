// "Join me on Meyouww": your ID as a link and a QR code, and what happens for whoever opens it. The Android app's
// scanner reads the same link (InviteLinks.parse in Friends.kt).
import {me,run,rpc} from './api.mjs'
import {$,esc,btn,icon,modal,sheet,note,avatar,burst} from './ui.mjs'
import {android} from './install.mjs'
const home='https://meyouww.vercel.app/',place='mw-invited',day=864e5
const valid=/^[a-z][a-z0-9._]{2,19}$/
export const inviteLink=name=>home+'add/'+name
/** The ID in a link, "@riya" or "riya", or '' when there is none. */
export function idIn(text){
 const raw=String(text||'').trim();if(raw.length>300)return ''
 const found=(/(?:^|[/\s])add\/@?([a-z0-9._]{3,20})(?:$|[/?#\s])/i.exec(raw)?.[1]||raw.replace(/^@/,'')).toLowerCase()
 return valid.test(found)?found:''
}
/** Someone's link brought this browser here. It is kept while they sign in or make an account, for a day. */
export function arrived(){
 const url=new URL(location.href),id=idIn(url.searchParams.get('add'))
 if(!url.searchParams.has('add'))return
 try{if(id)localStorage.setItem(place,JSON.stringify([id,Date.now()]))}catch{}
 url.searchParams.delete('add');history.replaceState(null,'',url.pathname+url.search+url.hash)
}
export function invitedBy(){try{const [id,at]=JSON.parse(localStorage.getItem(place));return valid.test(id)&&Date.now()-at<day?id:''}catch{return ''}}
const forget=()=>{try{localStorage.removeItem(place)}catch{}}
/** Above the sign-in: who invited you, and a way into the app for those who have it. */
export function inviteBanner(){
 const id=invitedBy();if(!id)return ''
 const app='intent://add/'+id+'#Intent;scheme=meyouww;package=com.meyouww.app;S.browser_fallback_url='+encodeURIComponent(home+'?add='+id)+';end'
 return '<div class="invited" data-tone="pink"><span class="coin">'+icon('hearts')+'</span><span class="grow"><strong>@'+esc(id)+' invited you</strong><small>Sign in or make your account, then add them.</small></span>'+(android?'<a class="pill" href="'+esc(app)+'">Open in app</a>':'')+'</div>'
}
function code(text){
 const qr=window.qrcode(0,'M');qr.addData(text,'Byte');qr.make()
 const c=document.createElement('canvas'),n=qr.getModuleCount(),g=c.getContext('2d')
 c.width=c.height=(n+8)*8;g.fillStyle='#fff';g.fillRect(0,0,c.width,c.height);g.fillStyle='#3a2a32'
 for(let y=0;y<n;y++)for(let x=0;x<n;x++)if(qr.isDark(y,x))g.fillRect((x+4)*8,(y+4)*8,8,8)
 return c
}
/** Your ID, ready to send: share, copy or scan. */
export function shareId(){
 const link=inviteLink(me.username),words='Join me on Meyouww! 💌 Tap to add me: '+link+'\nMy ID is @'+me.username
 modal('Invite to Meyouww','<div class="sharing"><div class="share-code"></div><strong class="share-id">@'+esc(me.username)+'</strong><p>Whoever opens your link can add you. New people make an account first.</p>'+
  '<div class="row">'+(navigator.share?btn('share',icon('share')+' Share','primary'):'')+btn('copy','Copy invitation',navigator.share?'':'primary')+'</div>'+
  '<div class="row"><a class="pill" href="https://wa.me/?text='+encodeURIComponent(words)+'" target="_blank" rel="noreferrer">WhatsApp</a>'+btn('id','Copy ID only','pill')+'</div><small>'+esc(link)+'</small></div>',async a=>{
   if(a==='share'){
    try{await navigator.share({title:'Meyouww',text:words})}catch(e){if(e.name!=='AbortError')throw Error('Sharing didn’t open. Copy the invitation instead.')}
    return
   }
   await navigator.clipboard.writeText(a==='id'?'@'+me.username:words).catch(()=>{throw Error('Copying isn’t allowed here. Press and hold the link to copy it.')})
   note(a==='id'?'Your ID is copied':'Invitation copied. Paste it in any chat.')
  })
 const c=code(link);c.setAttribute('role','img');c.setAttribute('aria-label','QR code that adds you on Meyouww');$('.share-code',sheet).append(c)
}
/** Signed in after opening someone's link: ask before anything is sent. `open` goes to their chat, `done` after a change. */
export async function answerInvite({open,done}){
 const id=invitedBy();if(!id)return
 if(id===me.username){forget();return}
 const found=await rpc('lookup_user_id',{p_username:id}).catch(()=>null)
 // Not reached: it is asked again next time.
 if(!found)return
 // The loading screen, or something else like bringing chats back: wait for it.
 while($('#splash')||$('dialog[open]'))await new Promise(ok=>setTimeout(ok,300))
 if(!invitedBy())return
 forget()
 const who=found.user;if(!who){note(found.status==='rate_limited'?'Too many searches. Add @'+id+' from Friends a little later.':'@'+id+' couldn’t be found.');return}
 const name=who.display_name||'@'+id
 if(who.relation==='friend')return modal('You’re friends already','<div class="sharing">'+avatar(who)+'<strong class="share-id">'+esc(name)+'</strong><p>@'+esc(id)+'</p>'+btn('chat',icon('chat')+' Open chat','primary')+'</div>',()=>{sheet.close();open(who.id)})
 if(who.relation==='requested')return note('You already asked '+name+'. They still need to accept.')
 modal(who.relation==='incoming'?name+' wants to be friends':'Add '+name+'?','<div class="sharing">'+avatar(who)+'<strong class="share-id">'+esc(name)+'</strong><p>@'+esc(id)+' invited you to Meyouww.</p><div class="row">'+btn('yes',icon('personAdd')+(who.relation==='incoming'?' Accept':' Add friend'),'primary')+btn('close','Not now')+'</div></div>',async()=>{
  const r=await run('send_friend_request',{p_username:id})
  burst($('.avatar',sheet));sheet.close();note(r.status==='accepted'?'You and '+name+' are friends now 💛':'Request sent. '+name+' only needs to accept.');done()
 })
}
