import {connect,ChatWindow} from './link.mjs'
import {claimPhone,hex,me} from './api.mjs'
import {$,btn,handle,esc,toggle} from './ui.mjs'
import {adapt,saveRecent} from './transfer.mjs'
const uuid=/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i
export async function scan(stay,enter){
 const slot=$('#auth')
 const proof=hex(crypto.getRandomValues(new Uint8Array(32)))
 const challenge=hex(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(proof)))
 let link,timer,ended=false,approved=false,owner,queue=[],total=0,windowRows=new ChatWindow()
 slot.innerHTML='<h2>Sign in by QR</h2><p>In Meyouww for Android 0.38 or newer, open Settings → Linked devices → Link a device.</p>'+
  '<div class="qr-box"><canvas hidden aria-label="Scan to sign in"></canvas><div id="qr-status" role="status">Preparing code…</div></div>'+
  '<div id="qr-options">'+toggle('stay','Stay signed in on this browser',stay)+'</div>'+
  '<small id="qr-time">Only approve your own computer.</small><div class="row between"><a href="/">Use email or Google</a>'+btn('retry','New code','plain')+'</div>'+
  '<details><summary>Using an older version?</summary><p>Update the app for independent sign-in. You can also <a href="mirror.html">mirror this phone temporarily</a>.</p></details>'
 const canvas=$('canvas',slot),state=$('#qr-status'),info=$('#qr-time'),check=$('[name=stay]',slot)
 function status(s){canvas.hidden=true;state.hidden=false;state.textContent=s;state.classList.toggle('code',/^\d{6}$/.test(s))}
 function stop(){
  clearInterval(timer);ended=true;link?.close()
 }
 async function finish(partial=false){
  if(ended)return
  clearInterval(timer);ended=true
  await link.logout()
  history.replaceState(null,'','/')
  if(partial)sessionStorage.setItem('mw-partial','yes')
  await enter()
 }
 function fail(s){
  if(approved)return finish(true)
  stop();status(s);info.textContent='Use a fresh code or sign in with email.'
 }
 async function next(){
  if(!queue.length)return finish()
  windowRows=new ChatWindow()
  status('Copying recent chats · '+(total-queue.length+1)+' of '+total)
  await link.send({type:'open',id:queue[0].id})
 }
 function display(e){
  const qr=window.qrcode(0,'M');qr.addData(e.value,'Byte');qr.make()
  const n=qr.getModuleCount(),ctx=canvas.getContext('2d')
  canvas.width=canvas.height=(n+8)*8
  ctx.fillStyle='#fff';ctx.fillRect(0,0,canvas.width,canvas.height);ctx.fillStyle='#35242c'
  for(let y=0;y<n;y++)for(let x=0;x<n;x++)if(qr.isDark(y,x))ctx.fillRect(8*(x+4),8*(y+4),8,8)
  canvas.hidden=false;state.hidden=true
  const tick=()=>{info.textContent='Code expires in '+Math.max(0,Math.ceil((e.expires-Date.now())/1000))+' seconds'}
  tick();timer=setInterval(tick,1000)
 }
 async function process(e){
  if(ended)return
  if(e.type==='qr')display(e)
  if(e.type==='pair'){
   clearInterval(timer);status(e.code);check.disabled=true
   info.textContent='Match these six digits on your phone and approve the sign-in.'
  }
  if(e.type==='linked'){
   if(!uuid.test(e.ticket)||!uuid.test(e.owner)||me.id&&me.id!==e.owner)throw Error('Use the same account on your phone and browser.')
   owner=e.owner
   status('Signing in…')
   if(!me.id)await claimPhone(e.ticket,proof,owner,check.checked)
   if(ended)return
   approved=true
   info.textContent='Your browser is signed in. Keep the app open until copying finishes.'
   $('[data-act=retry]',slot).textContent='Continue now'
   await link.send({type:'accepted'})
  }
  if(e.type==='chats'&&approved){
   for(const c of e.rows||[])if(uuid.test(c.id)&&uuid.test(c.peer))queue.push(c)
   if(e.end){total=queue.length;await next()}
  }
  if(e.type==='messages'&&approved&&queue[0]?.id===e.id&&windowRows.accept(e)){
   await saveRecent(owner,queue[0].peer,adapt(windowRows.rows))
   queue.shift();await next()
  }
  if(e.type==='unavailable'&&approved&&queue.length){queue.shift();await next()}
  if(e.type==='ended')return fail(e.reason)
 }
 handle(slot,()=>{if(approved)return finish(true);stop();return scan(check.checked,enter)})
 link=connect(e=>process(e).catch(err=>fail(err.message)),challenge)
 addEventListener('pagehide',stop,{once:true})
}
