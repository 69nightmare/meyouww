import {auth,restore,login,logout,profile,me,run,clientId,hex} from './api.mjs'
import {$,$$,esc,btn,ib,icon,form,guard,handle,toggle,note} from './ui.mjs'
import {mascot} from './mascot.mjs'
const box=$('#auth'), landing=$('#landing')
let stay=false
const stayInput=()=>toggle('stay','Stay signed in on this browser',stay)
function welcome(){
 box.innerHTML='<h2>Sign in or join</h2><p>Use your Meyouww account or create one here.</p>'+
  '<div id="google"><small>Connecting to Google…</small></div><div class="or">or</div>'+
  '<form><label>Email address<input name="email" type="email" autocomplete="email" placeholder="you@example.com" required></label>'+
  '<button class="primary">Email me a code</button>'+stayInput()+'</form>'+
  '<hr><a class="row" href="phone.html" id="qr-link">'+icon('qr')+'Sign in by QR code '+icon('next')+'</a><small>Approve once on your phone. Keep chatting on your computer when your phone is offline.</small>'
 box.onchange=e=>{if(e.target.name==='stay')stay=e.target.checked}
 form(box,async data=>{
   const email=data.get('email').trim()
   await auth('otp',{email,create_user:true})
   verify(email)
 })
 $('#qr-link').onclick=()=>sessionStorage.setItem('mw-stay-next',String(stay))
 googleButton()
}
let gis
async function googleButton(){
 const slot=$('#google')
 try{
  if(!gis)gis=new Promise((ok,no)=>{
   const script=document.createElement('script')
   script.src='https://accounts.google.com/gsi/client'
   script.onload=ok;script.onerror=no;document.head.append(script)
  })
  await gis
  if(!slot.isConnected)return
  const raw=hex(crypto.getRandomValues(new Uint8Array(32)))
  const nonce=hex(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(raw)))
  google.accounts.id.initialize({client_id:clientId,nonce,auto_select:false,callback:r=>guard(async()=>{
   if(!slot.isConnected)return
   await login('id_token',{provider:'google',id_token:r.credential,nonce:raw},stay)
   await enter()
  })})
  slot.replaceChildren()
  google.accounts.id.renderButton(slot,{type:'standard',theme:'outline',text:'continue_with',size:'large',shape:'rectangular',width:Math.min(400,slot.clientWidth)})
 }catch{slot.textContent='Google sign-in couldn’t load. Use email or reload.'}
}
function verify(email){
 box.innerHTML='<h2>Check your inbox</h2><p>Enter the code sent to '+esc(email)+'</p><form><label>Email code<input inputmode="numeric" autocomplete="one-time-code" name="code" pattern="[0-9]{6,10}" required></label>'+stayInput()+'<button class="primary">Continue</button></form>'+btn('back','Use a different email','plain')
 handle(box,welcome)
 form(box,async data=>{await login('verify',{email,token:data.get('code').trim(),type:'email'},stay);await enter()})
 $('input',box).focus()
}
async function enter(){
 if(!me.id){welcome();return}
 if(!me.is_adult||!me.username){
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
 start()
 if(sessionStorage.getItem('mw-partial')){sessionStorage.removeItem('mw-partial');note('Signed in. Some older chats weren’t copied. You can sync them again in Account.')}
}
const apkBase='https://github.com/69nightmare/meyouww/releases/download/'
export async function download(){
 const d=$('#getapp')
 $('#hint').hidden=true
 d.innerHTML='<header class="row between"><h2>Meyouww for Android</h2>'+ib('close','close','Close')+'</header><p>Checking the latest release…</p>'
 handle(d,()=>d.close());if(!d.open)d.showModal()
 let tag='v0.37.0', live=false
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
$('[data-icon]').innerHTML=icon('download')
restore().then(async()=>{
 if(location.pathname.endsWith('/phone.html')){
  const {scan}=await import('./signin.mjs')
  const keep=sessionStorage.getItem('mw-stay-next')==='true'
  sessionStorage.removeItem('mw-stay-next')
  return scan(keep,enter)
 }
 return enter()
}).catch(e=>{welcome();note(e.message)})
try{mascot($('#puppy'),$('#backup'))}catch{$('#puppy').hidden=true}
