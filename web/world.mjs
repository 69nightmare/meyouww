import {startSky} from './sky.mjs'
import {auth,hasSession,restore,login,logout,profile,me,run,clientId,hex,installed} from './api.mjs'
import {$,$$,esc,btn,ib,icon,form,guard,handle,toggle,note,calm,waiting} from './ui.mjs'
import {loadGoogle} from './google.mjs'
import {startRolling} from './roll.mjs'
import {arrived,inviteBanner} from './invite.mjs'
import {prepare,install,onInstall,ios,android} from './install.mjs'
startSky();prepare();startRolling();arrived()
// Only where there is a mouse, and after everything that matters.
if(matchMedia('(any-pointer: fine)').matches)addEventListener('load',()=>import('./trail.mjs').catch(()=>{}))
const box=$('#auth'), landing=$('#landing')
// On unless someone turns it off for a shared computer. Phones close browsers on their own.
let stay=true,justIn=false
const stayInput=()=>installed()?'':toggle('stay','Stay signed in',stay)
/** The loading screen lifts away once there is something behind it, after one card of its deck was thrown. */
let lifted=false
function reveal(){
 const splash=$('#splash')
 if(!splash||lifted)return
 lifted=true;document.documentElement.dataset.ready='1'
 try{sessionStorage.removeItem('mw-retry')}catch{}
 const off=()=>splash.remove()
 const wish=$('.wish',splash)&&document.documentElement.dataset.load==='wish',least=wish?+document.documentElement.dataset.from+3000:1150
 if(calm())return wish?setTimeout(off,Math.max(0,least-performance.now())):off()
 setTimeout(()=>{splash.classList.add('gone');splash.addEventListener('animationend',e=>{if(e.target===splash)off()});setTimeout(off,900)},Math.max(0,least-performance.now()))
}
/** The workspace is ready when its first page is, or after a while on a slow connection. */
function revealPage(){
 const page=$('#page'),ready=()=>page.childElementCount&&!$('.opening',page)
 if(ready())return reveal()
 const watch=new MutationObserver(()=>{if(ready()){watch.disconnect();reveal()}})
 watch.observe(page,{childList:true});setTimeout(()=>{watch.disconnect();reveal()},4000)
}
function welcome(){
 reveal()
 box.innerHTML='<div class="hello"><img src="assets/app_icon.webp" alt=""><h2>Come on in</h2><p>New here? Signing in creates your account.</p></div>'+inviteBanner()+
  '<div id="google">'+waiting('Connecting to Google…')+'</div><div class="or">or use your email</div>'+
  '<form><label>Email address<input name="email" type="email" autocomplete="email" placeholder="you@example.com" required></label>'+
  stayInput()+'<button class="primary">Email me a code '+icon('next')+'</button></form>'+
  '<a href="phone.html" id="qr-link">'+icon('qr')+'<span>Sign in by QR code<small>Sync your Android chats</small></span>'+icon('next')+'</a>'+
  // Two buttons don't fit at the top of a phone, so there this one is here.
  (android&&!installed()?'<button type="button" class="tile" data-act="install" data-tone="blue"><span class="coin">'+icon('download')+'</span><span class="grow"><strong>Install Meyouww</strong><small>Put it on your home screen</small></span>'+icon('next')+'</button>':'')
 handle(box,a=>a==='install'&&install())
 box.onchange=e=>{if(e.target.name==='stay')stay=e.target.checked}
 form(box,async data=>{
   const email=data.get('email').trim()
   await auth('otp',{email,create_user:true})
   verify(email)
 })
 $('#qr-link').onclick=()=>sessionStorage.setItem('mw-stay-next',String(stay))
 googleButton()
}
async function googleButton(){
 const slot=$('#google')
 try{
  await loadGoogle()
  if(!slot.isConnected)return
  const raw=hex(crypto.getRandomValues(new Uint8Array(32)))
  const nonce=hex(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(raw)))
  google.accounts.id.initialize({client_id:clientId,nonce,auto_select:false,callback:r=>guard(async()=>{
   if(!slot.isConnected)return
   await login('id_token',{provider:'google',id_token:r.credential,nonce:raw},stay)
   justIn=true
   await enter()
  })})
  // Google's own button, on our gradient. It ignores clicks unless all of it can be seen, so nothing may lie over
  // it, and it can't be see-through or stretched.
  slot.replaceChildren();slot.classList.add('ready')
  google.accounts.id.renderButton(slot,{type:'standard',theme:'outline',text:'continue_with',size:'large',shape:'pill',width:Math.floor(Math.min(400,slot.clientWidth)-12)})
 }catch{slot.classList.replace('ready','lost')||slot.classList.add('lost');slot.textContent='Google sign-in couldn’t load. Use email or reload.'}
}
function verify(email){
 box.innerHTML='<h2>Check your inbox</h2><p>Enter the code sent to '+esc(email)+'</p><form><label>Email code<input inputmode="numeric" autocomplete="one-time-code" name="code" pattern="[0-9]{6,10}" required></label>'+stayInput()+'<button class="primary">Continue</button></form>'+btn('back','Use a different email','plain')
 handle(box,welcome)
 form(box,async data=>{await login('verify',{email,token:data.get('code').trim(),type:'email'},stay);justIn=true;await enter()})
 $('input',box).focus()
}
async function enter(report){
 if(!me.id){welcome();return}
 if(!me.is_adult||!me.username){
  reveal()
  // A new account has nothing to bring back.
  justIn=false;try{localStorage.setItem('mw-auto-sync:'+me.id,'1')}catch{}
  const age=!me.is_adult, year=new Date().getFullYear()
  box.innerHTML='<h2>'+(age?'Confirm your age':'Make it yours')+'</h2><form>'+
   (age?'<p>Meyouww is for adults. You can’t change your birth year later.</p><label>Birth year<input name="year" type="number" min="'+(year-120)+'" max="'+(year-18)+'" required></label><label><input type="checkbox" required> I am at least 18 years old</label>':
   '<label>Your name<input name="display" required maxlength="40" autocomplete="name"></label><label>Username<input name="user" required minlength="3" maxlength="20" autocapitalize="none" pattern="[a-z][a-z0-9._]{2,19}"></label><small>Start with a letter. Use lowercase letters, numbers, dots or underscores.</small>')+
   '<button class="primary">Continue</button></form>'+btn('exit','Sign out','plain')
  handle(box,logout)
  form(box,async d=>{
   if(age)await run('complete_age_gate',{p_birth_year:+d.get('year'),p_confirmed_adult:true})
   else await run('claim_username',{p_username:d.get('user'),p_display_name:d.get('display'),p_nickname:null})
   await profile();await enter()
  })
  return
 }
 const {start}=await import('./desk.mjs')
 landing.hidden=true;$('#workspace').hidden=false
 start(report,justIn);revealPage()
}
const apkBase='https://github.com/69nightmare/meyouww/releases/download/'
export async function download(){
 const d=$('#getapp')
 $('#hint').hidden=true
 d.innerHTML='<header class="row between"><h2>Meyouww for Android</h2>'+ib('close','close','Close')+'</header><p>'+waiting('Checking the latest release…')+'</p>'
 handle(d,()=>d.close());if(!d.open)d.showModal()
 let tag='v0.40.0', live=false
 try{
  const r=await fetch('https://api.github.com/repos/69nightmare/meyouww/releases/latest',{cache:'no-store',signal:AbortSignal.timeout(5000)})
  const j=await r.json()
  if(/^v\d+\.\d+\.\d+$/.test(j.tag_name)&&!j.prerelease&&!j.draft&&j.assets.some(a=>a.name==='meyouww-'+j.tag_name+'.apk')){
   tag=j.tag_name;live=true
  }
 }catch{}
 if(!d.open)return
 const url=apkBase+tag+'/meyouww-'+tag+'.apk'
 $('p',d).textContent=(live?'Scan with your phone to download '+tag:'Couldn’t check for a newer version. This code downloads '+tag)+'. Android will ask before installing.'
 const qr=window.qrcode(0,'M');qr.addData(url,'Byte');qr.make()
 const c=document.createElement('canvas'),n=qr.getModuleCount()
 c.width=c.height=(n+8)*8
 const g=c.getContext('2d');g.fillStyle='#fff';g.fillRect(0,0,c.width,c.height)
 g.fillStyle='#332637'
 for(let y=0;y<n;y++)for(let x=0;x<n;x++)if(qr.isDark(y,x))g.fillRect((x+4)*8,(y+4)*8,8,8)
 d.append(c);d.insertAdjacentHTML('beforeend','<a class="primary" href="'+url+'" rel="noreferrer">Download APK · '+tag+'</a><a href="https://github.com/69nightmare/meyouww/releases/latest" target="_blank" rel="noreferrer">See latest release</a>')
}
for(const b of $$('#pet,#mini,#androidTop'))b.onclick=()=>guard(download)
const top=$('#installTop')
if(top){
 // An iPhone can't use the Android app, so it only sees the one that works there.
 const show=()=>{top.hidden=installed()||android;$('#androidTop').hidden=ios||installed()}
 show();onInstall(show);top.onclick=()=>guard(install)
}
$('[data-icon]').innerHTML=icon('download')
/** Signed in, but the server can't be reached. That is not a reason to ask anyone to sign in again. */
let attempt=0
function unreachable(e){
 if(!hasSession()){welcome();note(e.message);return}
 if(attempt++<2){setTimeout(begin,1500*attempt);return}
 reveal()
 box.innerHTML='<div class="hello"><img src="assets/app_icon.webp" alt=""><h2>Can’t reach Meyouww</h2><p>You’re still signed in. Check your connection and try again.</p></div>'+btn('again','Try again','primary')+btn('exit','Sign out','plain')
 handle(box,a=>a==='again'?begin():logout())
 addEventListener('online',begin,{once:true})
}
let beginning=false
function begin(){
 if(beginning||!$('#workspace').hidden)return
 beginning=true
 return restore().then(async()=>{
 if(location.pathname.endsWith('/phone.html')){
  const {scan}=await import('./signin.mjs')
  const keep=sessionStorage.getItem('mw-stay-next')!=='false'
  sessionStorage.removeItem('mw-stay-next')
  reveal()
  return scan(keep,enter)
 }
 return enter()
 }).catch(unreachable).finally(()=>{beginning=false})
}
begin()
