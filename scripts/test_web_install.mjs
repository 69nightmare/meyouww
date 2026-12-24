// Meyouww as an installed app: the manifest, staying signed in, and calls that reach it while it is closed.
// Uses fixtures and Chrome's own push delivery. No account or push service is involved.
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {createServer} from 'node:http'
import {chromium} from 'playwright'
const site='http://127.0.0.1:4173',shots=process.env.SHOTS
const browser=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'})
const id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'other',avatar_path:null},room=id(7)
const until=async(fn,why)=>{for(let i=0;i<60;i++){const v=await fn();if(v)return v;await new Promise(ok=>setTimeout(ok,100))}assert.fail(why)}
const key='BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8'
/** A browser with the fixtures answering, optionally as an installed app. */
async function open({agent,app,phone}={}){
 const context=await browser.newContext({viewport:phone?{width:390,height:844}:{width:1280,height:840},...(agent?{userAgent:agent,hasTouch:true}:{})})
 await context.grantPermissions(['notifications'],{origin:site})
 const p=await context.newPage(),calls=[],errors=[];p.setDefaultTimeout(8000)
 // Christmas Day has a loading screen of its own; scripts/test_web_pet.mjs looks at it.
 if(/-12-25/.test(new Date().toLocaleDateString('sv')))await p.clock.setFixedTime(new Date(Date.now()+864e5))
 p.on('pageerror',e=>errors.push(e.message))
 await context.addInitScript(app=>{
  if(location.protocol==='about:')return
  localStorage['mw-motion']||='calm'
  // Of the two loading screens, the deck. scripts/test_web_pet.mjs looks at both.
  const random=Math.random;let first=true;Math.random=()=>first?(first=false,.1):random()
  if(app)Object.defineProperty(navigator,'standalone',{value:true})
  // Headless browsers have no push service to subscribe with.
  const b=n=>new Uint8Array(n).buffer
  PushManager.prototype.getSubscription=async()=>window.sub||null
  PushManager.prototype.subscribe=async o=>window.sub={endpoint:'https://fcm.googleapis.com/fcm/send/test',options:o,getKey:k=>b(k==='auth'?16:65),unsubscribe:async()=>{window.sub=null}}
 },!!app)
 await context.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await context.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}
  if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};calls.push([name,a]);let json=[]
  if(name==='profiles')json=[me]
  if(name==='web_timezone')json='UTC'
  if(['web_inbox','wallpaper_feedback'].includes(name))json={}
  if(name==='unread_activity_count')json=0
  if(['set_presence','web_push'].includes(name))json={status:'ok'}
  if(name==='web_chat')json=a.op==='enroll'?{ok:true}:[]
  if(name==='call_command')json={state:'unavailable',items:[]}
  if(name==='call-gateway')json={key}
  return r.fulfill({json,headers})
 })
 const signIn=async(brief=false)=>{
  await p.goto(site)
  await p.evaluate(([u,brief])=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e9,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1');if(brief)localStorage.setItem('mw-brief','1')},[me.id,brief])
  await p.reload();await p.waitForSelector('.morning')
 }
 return {context,p,calls,errors,signIn,click:q=>p.locator(q).first().click()}
}
try{
// What browsers read before they offer to install.
const manifest=JSON.parse(readFileSync(new URL('../web/manifest.webmanifest',import.meta.url)))
assert.equal(manifest.display,'fullscreen');assert.equal(manifest.start_url,'/');assert.ok(manifest.icons.some(i=>i.purpose==='maskable'))
for(const i of manifest.icons){
 const png=readFileSync(new URL('../web'+i.src,import.meta.url));assert.equal(png.readUInt32BE(16)+'x'+png.readUInt32BE(20),i.sizes,i.src)
}
{
 const {context,p,calls,errors,signIn,click}=await open()
 // The page itself waits until the deck has been looked at, however slow this computer is.
 let looked;const held=new Promise(ok=>looked=ok);await context.route('**/world.mjs',async r=>{await held;r.continue().catch(()=>{})})
 await p.goto(site,{waitUntil:'commit'})
 // The loading screen comes first and leaves by itself.
 await p.waitForSelector('#splash .card')
 assert.deepEqual(await p.locator('#splash .who span').allTextContents(),['Snuggling','Looking cool','Ribbiting','Sniffing','Hi, human!'])
 // Slowed to a stop at chosen moments: a new card is on top each time, all five in turn, and each shows Whity.
 const deck=await p.evaluate(async()=>{
  const splash=document.querySelector('#splash');await Promise.all([...splash.querySelectorAll('img')].map(i=>i.decode()))
  const all=splash.getAnimations({subtree:true}).filter(a=>/^deck-/.test(a.animationName)),was=all.map(a=>a.currentTime),seen=[]
  for(const a of all)a.pause()
  for(let k=0;k<5;k++){
   for(const a of all)a.currentTime=k*1100+250
   const box=splash.querySelector('.pile').getBoundingClientRect(),top=document.elementFromPoint(box.x+box.width/2,box.y+box.height-30).closest('.card')
   seen.push([top.querySelector('.who span').textContent,getComputedStyle(top).transform,top.querySelector('img').naturalWidth>100,getComputedStyle(splash).getPropertyValue('--p')])
  }
  all.forEach((a,i)=>{a.currentTime=was[i];a.play()});return seen
 })
 assert.deepEqual(deck.map(d=>d[0]),['Snuggling','Looking cool','Ribbiting','Sniffing','Hi, human!']);assert.ok(deck.every(d=>/^(none|matrix\(1, 0, 0, 1, 0, 0\))$/.test(d[1])&&d[2]),JSON.stringify(deck))
 assert.ok(deck.every((d,i)=>!i||+d[3]>+deck[i-1][3]),'the bar fills')
 assert.equal(await p.evaluate(()=>getComputedStyle(document.querySelector('#splash')).zIndex),'99')
 looked();
 if(shots){await p.screenshot({path:shots+'/splash.png'});await p.waitForSelector('#splash.gone');await p.waitForTimeout(260);await p.screenshot({path:shots+'/splash-lift.png'})}
 await p.waitForSelector('#splash',{state:'detached',timeout:5000})
 await p.evaluate(()=>{localStorage['mw-motion']='off'});await p.reload();await p.waitForSelector('#auth [type=email]');assert.equal(await p.locator('#splash').count(),0,'with motion off nothing is in the way')
 await p.evaluate(()=>{localStorage['mw-motion']='calm'});await p.reload()
 await p.waitForSelector('#auth [type=email]')
 // The browser's own offer opens from the button.
 await p.evaluate(()=>{const e=new Event('beforeinstallprompt',{cancelable:true});e.prompt=async()=>{window.offered=1};e.userChoice=Promise.resolve({outcome:'accepted'});dispatchEvent(e)})
 if(shots)await p.screenshot({path:shots+'/install-desk.png'})
 await click('#installTop');await until(()=>p.evaluate(()=>window.offered),'the install offer opens')
 // Without an offer, the steps are written out.
 await click('#installTop');await p.waitForSelector('#getapp .steps');await click('#getapp [data-act=close]')
 await signIn()
 await click('[data-act=alerts-on]');const saved=await until(()=>calls.find(c=>c[0]==='web_push'&&c[1].op==='save'),'this browser is registered')
 assert.equal(saved[1].arg.p256dh.length,87);assert.equal(saved[1].arg.auth.length,22)
 assert.equal(await p.evaluate(k=>{const b=window.sub.options.applicationServerKey;return btoa(String.fromCharCode(...b)).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'')===k},key),true)
 await until(async()=>!await p.locator('[data-act=alerts-on]').count(),'the card goes once alerts are on')
 await click('#rail [data-act=calls]');await p.waitForSelector('text=even when Meyouww is closed');await p.waitForSelector('[data-act=alerts-off]')
 console.log('Install offer and call alerts passed')
 // Real push messages, delivered by Chrome to the real service worker.
 const worker=context.serviceWorkers()[0]||await context.waitForEvent('serviceworker')
 const cdp=await context.newCDPSession(p);let registration
 cdp.on('ServiceWorker.workerRegistrationUpdated',e=>{registration=e.registrations.find(r=>!r.isDeleted)?.registrationId||registration})
 await cdp.send('ServiceWorker.enable');await until(()=>registration,'the worker is registered')
 const push=data=>cdp.send('ServiceWorker.deliverPushMessage',{origin:site,registrationId:registration,data:JSON.stringify(data)})
 const shown=()=>worker.evaluate(async()=>(await self.registration.getNotifications()).map(n=>({title:n.title,body:n.body,tag:n.tag})))
 const call={kind:'invite',room,name:'Mira',video:true,group:false,left:40000}
 // Open and visible: the page rings, so nothing else is shown.
 const asked=calls.filter(c=>c[0]==='call_command').length
 await push(call);await until(()=>calls.filter(c=>c[0]==='call_command').length>asked,'an open page looks for the call at once')
 assert.deepEqual(await shown(),[])
 // Closed.
 await p.goto('about:blank');await push(call)
 let list=await until(async()=>{const l=await shown();return l.length&&l},'a closed app shows the call')
 assert.deepEqual(list,[{title:'Mira',body:'Incoming video call · tap to answer',tag:'call'}])
 await push({...call,kind:'missed'});await until(async()=>(await shown())[0]?.body==='Missed video call','a missed call says so');assert.equal((await shown()).length,1)
 await push({...call,room:id(8),video:false});await until(async()=>(await shown())[0]?.body==='Incoming voice call · tap to answer','a voice call')
 await push({...call,room:id(8),kind:'taken'});await until(async()=>!(await shown()).length,'answered elsewhere: it stops')
 console.log('Calls reach the closed app, and stop when they are over')
 // Signing out here also ends the alerts.
 await p.goto(site);await p.waitForSelector('.morning');await p.evaluate(()=>{window.sub={endpoint:'https://fcm.googleapis.com/fcm/send/test',unsubscribe:async()=>{}}})
 await click('#rail [data-act=settings]');await click('[data-act=logout]');await until(()=>calls.some(c=>c[0]==='web_push'&&c[1].op==='drop'),'signing out stops alerts')
 await p.waitForSelector('#auth [type=email]')
 assert.deepEqual(errors,[]);await context.close()
 console.log('Signing out ends alerts')
}
{
 // A weak connection. One file is lost once: the page comes back by itself. Lost again: it says so.
 const {context,p,errors}=await open();let lose=1
 await context.route('**/sky.css',r=>lose-->0?r.abort():r.continue())
 await p.goto(site);await p.waitForSelector('#auth [type=email]',{timeout:9000});await p.waitForSelector('#splash',{state:'detached'})
 lose=9;await p.goto('about:blank');await p.goto(site,{waitUntil:'commit'}).catch(()=>{});lose=9
 await context.route('**/garden.mjs',r=>r.abort());await p.goto(site,{waitUntil:'commit'})
 await p.waitForSelector('#splash button:has-text("Try again")',{timeout:12000})
 // It has its own style, even without the style sheet.
 assert.equal(await p.evaluate(()=>getComputedStyle(document.querySelector('#splash')).position),'fixed')
 if(shots)await p.screenshot({path:shots+'/splash-lost.png'})
 assert.deepEqual(errors,[]);await context.close()
 console.log('A lost file is fetched again, and never leaves the loading screen stuck')
}
{
 // Signed in, but the server can't be reached: still signed in, not asked to sign in again.
 const {context,p,signIn,click}=await open();await signIn();let down=true
 await context.route('https://*.supabase.co/**',r=>down?r.abort():r.fallback())
 await p.reload();await p.waitForSelector('text=You’re still signed in',{timeout:15000})
 assert.equal(await p.locator('#auth [type=email]').count(),0);assert.ok(await p.evaluate(()=>localStorage.getItem('mw-web-1')))
 down=false;await click('[data-act=again]');await p.waitForSelector('.morning');await context.close()
 console.log('A lost connection never looks like being signed out')
}
{
 // Without a connection there is a page, not a browser error. This server really goes away.
 const types={html:'text/html',mjs:'text/javascript',js:'text/javascript',css:'text/css',png:'image/png',webp:'image/webp',webmanifest:'application/manifest+json'}
 const server=createServer((q,r)=>{
  const path=new URL(q.url,'http://x').pathname
  try{const body=readFileSync(new URL('../web'+(path==='/'?'/index.html':path),import.meta.url));r.writeHead(200,{'Content-Type':types[path.split('.').pop()]||'text/html','Connection':'close'}).end(body)}
  catch{r.writeHead(404,{'Connection':'close'}).end()}
 })
 await new Promise(ok=>server.listen(0,'127.0.0.1',ok))
 const own='http://127.0.0.1:'+server.address().port,context=await browser.newContext(),p=await context.newPage()
 await p.goto(own);await p.evaluate(()=>navigator.serviceWorker.ready.then(()=>navigator.serviceWorker.controller||new Promise(ok=>{navigator.serviceWorker.oncontrollerchange=ok})).then(()=>1))
 await new Promise(ok=>{server.close(ok);server.closeAllConnections()})
 await p.goto(own).catch(()=>{});await p.waitForSelector('h1:has-text("offline")',{timeout:8000})
 assert.ok(await until(()=>p.evaluate(()=>document.querySelector('img').naturalWidth),'the offline page has its picture'))
 await context.close();console.log('The offline page works')
}
{
 // An iPhone: its own steps, no Android button, and alerts only once installed.
 const iphone='Mozilla/5.0 (iPhone; CPU iPhone OS 19_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/19.1 Mobile/15E148 Safari/604.1'
 const web=await open({agent:iphone,phone:true})
 await web.p.goto(site);await web.p.waitForSelector('#auth [type=email]')
 assert.equal(await web.p.locator('#androidTop').isVisible(),false)
 await web.click('#installTop');await web.p.waitForSelector('.steps:has-text("Add to Home Screen")')
 if(shots)await web.p.screenshot({path:shots+'/install-iphone.png'})
 await web.click('#getapp [data-act=close]');await web.signIn();await web.p.waitForSelector('.tile[data-act=install]')
 if(shots)await web.p.screenshot({path:shots+'/install-home.png'})
 assert.deepEqual(web.errors,[]);await web.context.close()
 // Installed: a sign-in that would have ended with the browser stays.
 const app=await open({agent:iphone,phone:true,app:true})
 await app.p.goto(site);await app.p.waitForSelector('#auth [type=email]')
 assert.equal(await app.p.locator('#installTop').isVisible(),false);assert.equal(await app.p.locator('#auth [name=stay]').count(),0)
 await app.signIn(true);assert.equal(await app.p.evaluate(()=>localStorage.getItem('mw-brief')),null)
 await app.context.clearCookies();await app.p.evaluate(()=>sessionStorage.clear());await app.p.reload();await app.p.waitForSelector('.morning')
 await app.p.waitForSelector('.tile[data-act=alerts-on]');assert.equal(await app.p.locator('.tile[data-act=install]').count(),0)
 assert.deepEqual(app.errors,[]);await app.context.close()
 console.log('An installed app stays signed in and offers call alerts')
}
{
 // An Android phone gets the option inside the sign-in card.
 const web=await open({agent:'Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36',phone:true})
 for(const width of [390,360,320]){
  await web.p.setViewportSize({width,height:800});await web.p.goto(site);await web.p.waitForSelector('#auth .tile[data-act=install]')
  assert.ok(await web.p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'sign-in overflows at '+width)
 }
 await web.click('#auth .tile[data-act=install]');await web.p.waitForSelector('.steps:has-text("Install app")')
 if(shots)await web.p.screenshot({path:shots+'/install-android.png'})
 assert.deepEqual(web.errors,[]);await web.context.close()
 console.log('Android phones are offered the web app too')
}
}finally{await browser.close()}
