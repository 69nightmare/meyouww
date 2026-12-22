import {connect,ChatWindow} from './link.mjs'
import {claimPhone,hex,me} from './api.mjs'
import {$,btn,ib,handle,esc,toggle,waiting} from './ui.mjs'
import {adapt,saveRecent} from './transfer.mjs'
import {anchored} from './marks.mjs'
const uuid=/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i
export async function scan(stay,enter,dialog){
 const slot=dialog||$('#auth'),sync=!!me.id
 const account=me.id
 const report={count:0,chats:0,newest:0,latest:null,partial:false}
 const seen=new Set()
 const proof=hex(crypto.getRandomValues(new Uint8Array(32)))
 const challenge=hex(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(proof)))
 let link,timer,ended=false,approved=false,owner,queue=[],total=0,windowRows=new ChatWindow()
 if(dialog&&!dialog.open)return
 slot.innerHTML='<header class="row between"><h2>'+(sync?'Sync chats':'Sign in by QR')+'</h2>'+(dialog?ib('close','close','Close'):'')+'</header>'+
  (sync?'<p>Copy the latest 100 messages per chat and older pins from <strong>@'+esc(me.username)+'</strong> to this browser.</p>':'')+
  '<p>On Android, open <strong>Settings → Linked devices → Link a device</strong>. Scan below and compare the six digits.</p>'+
  '<div class="qr-box"><canvas hidden aria-label="Scan with Meyouww for Android"></canvas><div id="qr-status" role="status">'+waiting('Preparing code…')+'</div></div>'+
  (sync?'':'<div id="qr-options">'+toggle('stay','Stay signed in on this browser',stay)+'</div>')+
  '<div class="row between"><small id="qr-time">Only approve your own computer.</small>'+btn('retry','New code','plain')+'</div>'+
  '<div class="version-tip">Requires Android app v0.38.0 or later. '+btn('update','Get the update','plain')+'</div>'+
  (dialog?'':'<a href="/">'+(sync?'Back to Meyouww':'Use email or Google')+'</a><small>On v0.37.0 you can <a href="mirror.html">view a temporary mirror</a> until you update.</small>')
 const canvas=$('canvas',slot),state=$('#qr-status',slot),info=$('#qr-time',slot),check=$('[name=stay]',slot)
 function status(s){canvas.hidden=true;state.hidden=false;state.textContent=s;state.classList.toggle('code',/^\d{6}$/.test(s))}
 function stop(){
  clearInterval(timer);ended=true;link?.close()
  removeEventListener('pagehide',stop)
  dialog?.removeEventListener('close',stop)
 }
 async function finish(partial=false){
  if(ended)return
  clearInterval(timer);ended=true
  await link.logout()
  stop()
  if(dialog)dialog.close()
  else history.replaceState(null,'','/')
  report.partial ||= partial
  if(report.count&&!report.partial){
   try{localStorage.setItem('mw-sync:'+owner,String(Date.now()))}catch{}
  }
  await enter(report)
 }
 function fail(s){
  if(ended)return
  if(approved)return finish(true)
  stop();status(s);info.textContent='Select New code to try again.'
 }
 async function next(){
  if(!queue.length)return finish()
  windowRows=new ChatWindow()
  status('Syncing chat '+(total-queue.length+1)+' of '+total)
  info.textContent=report.count+' messages copied. Keep the app open.'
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
   clearInterval(timer);status(e.code);if(check)check.disabled=true
   info.textContent='Match these six digits on your phone and approve the sign-in.'
  }
  if(e.type==='linked'){
   if(!uuid.test(e.ticket)||!uuid.test(e.owner)||(sync&&account!==e.owner)||(me.id&&me.id!==e.owner))throw Error('Use the same account on your phone and browser.')
   owner=e.owner
   status(sync?'Checking the account…':'Signing in…')
   if(!sync)await claimPhone(e.ticket,proof,owner,check.checked)
   if(ended)return
   approved=true
   info.textContent='Your browser is signed in. Keep the app open until copying finishes.'
   $('[data-act=retry]',slot).textContent='Continue now'
   await link.send({type:'accepted'})
  }
  if(e.type==='chats'&&approved){
   for(const c of e.rows||[])if(uuid.test(c.id)&&uuid.test(c.peer)&&!seen.has(c.peer)){seen.add(c.peer);queue.push(c)}else report.partial=true
   if(e.end){total=queue.length;await next()}
  }
  if(e.type==='messages'&&approved&&queue[0]?.id===e.id&&windowRows.accept(e)){
   const peer=queue[0].peer,rows=adapt(windowRows.rows.map(r=>anchored(r.drawing)?r:{...r,drawing:undefined}))
   if(rows.length!==windowRows.rows.length){report.partial=true}
   else{
    await saveRecent(owner,peer,rows,{phone:true})
    if(ended)return
    if(rows.length){
     report.count+=rows.length;report.chats++
     const at=Date.parse(rows.at(-1).at)
     if(at>report.newest){report.latest=peer;report.newest=at}
    }
   }
   queue.shift();await next()
  }
  if(e.type==='unavailable'&&approved&&queue.length){report.partial=true;queue.shift();await next()}
  if(e.type==='ended')return fail(e.reason)
 }
 handle(slot,a=>{
  if(a==='close'){dialog.close();stop();return}
  if(a==='update')return $('#androidTop').click()
  if(approved)return finish(true)
  stop();return scan(check?.checked??stay,enter,dialog)
 })
 link=connect(e=>process(e).catch(err=>fail(err.message)),challenge)
 addEventListener('pagehide',stop,{once:true})
 dialog?.addEventListener('close',stop,{once:true})
}
