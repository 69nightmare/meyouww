// Sharing your ID, and what happens for whoever opens the link, against fixtures. No account is used.
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),site='http://127.0.0.1:4173',id=n=>String(n).repeat(8)+'-1111-4111-8111-'+String(n).repeat(12)
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},mira={id:id(2),display_name:'Mira',username:'mira.k'},errors=[]
async function open({relation='none',width=1280,height=860,agent,found=true}={}){
 const context=await b.newContext({viewport:{width,height},...(agent?{userAgent:agent}:{})}),p=await context.newPage(),calls=[];p.setDefaultTimeout(8000);p.on('pageerror',e=>errors.push(e.message))
 await context.grantPermissions(['clipboard-read','clipboard-write'],{origin:site})
 await p.addInitScript(()=>{localStorage['mw-sky']='day';localStorage['mw-motion']='calm';navigator.share=async d=>{window.shared=d}})
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:'window.google={accounts:{id:{initialize(){},renderButton(){}}}}'}))
 await p.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}
  if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};calls.push([name,a]);let json=[]
  if(name==='profiles')json=[me]
  if(name==='list_friends')json=relation==='friend'?[{...mira,level:'friend'}]:[]
  if(name==='list_friend_requests')json={incoming:[],outgoing:[]}
  if(name==='web_timezone')json='UTC'
  if(['web_inbox','wallpaper_feedback'].includes(name))json={}
  if(name==='unread_activity_count')json=0
  if(name==='set_presence')json={status:'ok'}
  if(name==='lookup_user_id')json={status:'ok',user:found?{...mira,relation}:null}
  if(name==='send_friend_request')json={status:relation==='incoming'?'accepted':'pending'}
  if(name==='web_chat')json=a.op==='enroll'?{ok:true}:a.op==='read'?{rows:[],stamp:1,removed:[]}:[]
  if(name==='call_command')json={state:'unavailable',items:[]}
  r.fulfill({json,headers}).catch(()=>{})
 })
 const session=()=>p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
 const enter=async(path='/')=>{await p.goto(site+'/privacy.html');await session();await p.goto(site+path);await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'})}
 return {p,context,calls,session,enter,sent:()=>calls.filter(c=>c[0]==='send_friend_request').map(c=>c[1])}
}
try{
 // The address people get is turned into the one the page reads.
 const [rule]=JSON.parse(readFileSync(new URL('../web/vercel.json',import.meta.url))).redirects;assert.deepEqual([rule.source.split('(')[0],rule.destination],['/add/:id','/?add=:id'])
 {
  const {p,context,enter,sent}=await open();await enter()
  await p.locator('.headrow [data-act=invite]').click();await p.waitForSelector('#sheet .share-code canvas')
  assert.equal(await p.locator('#sheet .share-id').textContent(),'@sample');if(shots){await p.waitForTimeout(300);await p.locator('#sheet').screenshot({path:shots+'/invite-share.png'})}
  await p.locator('#sheet [data-act=share]').click();const shared=await p.waitForFunction(()=>window.shared).then(h=>h.jsonValue());assert.match(shared.text,/https:\/\/meyouww\.vercel\.app\/add\/sample\n.*@sample/s)
  await p.locator('#sheet [data-act=copy]').click();await p.waitForSelector('#toast:has-text("Invitation copied")');assert.equal(await p.evaluate(()=>navigator.clipboard.readText()),shared.text)
  await p.locator('#sheet [data-act=id]').click();await p.waitForFunction(async()=>await navigator.clipboard.readText()==='@sample')
  assert.match(decodeURIComponent(await p.locator('#sheet a[href*="wa.me"]').getAttribute('href')),/add\/sample/)
  await p.keyboard.press('Escape')
  // Also from Friends and Profile. A pasted link works in place of a username.
  await p.evaluate(()=>document.querySelector('#rail [data-act=people]').click());await p.locator('.heading [data-act=invite]').click();await p.waitForSelector('.share-code canvas');await p.keyboard.press('Escape')
  await p.locator('.heading [data-act=add]').click();await p.locator('#sheet [name=name]').fill('not a name!');await p.locator('#sheet .primary').click();await p.waitForSelector('#toast:has-text("isn’t a Meyouww")');assert.deepEqual(sent(),[])
  await p.locator('#sheet [name=name]').fill('Join me! https://meyouww.vercel.app/add/Mira.K hi');await p.locator('#sheet .primary').click();await p.waitForFunction(()=>!document.querySelector('#sheet').open);assert.deepEqual(sent(),[{p_username:'mira.k'}])
  await p.evaluate(()=>document.querySelector('#rail [data-act=settings]').click());await p.locator('.identity [data-act=invite]').click();await p.waitForSelector('.share-code canvas');await context.close()
  console.log('Sharing an ID passed')
 }
 {
  // Not signed in yet: who invited them, kept until they are.
  const {p,context,session,sent}=await open({width:393,height:852,agent:'Mozilla/5.0 (Linux; Android 16; Pixel) AppleWebKit/537.36 Chrome/156.0.0.0 Mobile Safari/537.36'})
  await p.goto(site+'/?add=mira.k');await p.waitForSelector('.invited:has-text("@mira.k invited you")');assert.equal(await p.evaluate(()=>location.search),'');assert.match(await p.locator('.invited a').getAttribute('href'),/^intent:\/\/add\/mira\.k#Intent;scheme=meyouww;package=com\.meyouww\.app;/)
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),393);await p.waitForSelector('#splash',{state:'detached'});if(shots)await p.screenshot({path:shots+'/invite-banner.png'})
  await session();await p.reload();await p.waitForSelector('#sheet:has-text("Add Mira?")');if(shots){await p.waitForTimeout(400);await p.screenshot({path:shots+'/invite-add.png'})}
  assert.deepEqual(sent(),[],'nothing is sent before a tap');await p.locator('#sheet [data-act=yes]').click();await p.waitForSelector('#toast:has-text("Request sent")');assert.deepEqual(sent(),[{p_username:'mira.k'}])
  await p.reload();await p.waitForSelector('.morning');await p.waitForTimeout(700);assert.equal(await p.locator('#sheet[open]').count(),0,'asked once');await context.close()
 }
 {
  const {p,context,enter,sent}=await open();await enter('/?add=mira.k');await p.locator('#sheet button:has-text("Not now")').click();await p.waitForTimeout(300);assert.deepEqual(sent(),[]);await context.close()
 }
 {
  const {p,context,enter,sent}=await open({relation:'incoming'});await enter('/?add=mira.k');await p.waitForSelector('#sheet:has-text("wants to be friends")');await p.locator('#sheet [data-act=yes]').click();await p.waitForSelector('#toast:has-text("are friends now")');assert.equal(sent().length,1);await context.close()
 }
 {
  const {p,context,enter,sent}=await open({relation:'friend'});await enter('/?add=mira.k');await p.locator('#sheet [data-act=chat]').click();await p.waitForSelector('.thread h2:has-text("Mira")');assert.deepEqual(sent(),[]);await context.close()
 }
 {
  // Your own link, someone who isn't there, and nonsense.
  const {p,context,enter,calls}=await open({found:false});await enter('/?add=sample');await p.waitForTimeout(500);assert.equal(calls.some(c=>c[0]==='lookup_user_id'),false)
  await p.goto(site+'/?add='+encodeURIComponent('<img src=x onerror=alert(1)>'));await p.waitForSelector('.morning');await p.waitForTimeout(400);assert.equal(calls.some(c=>c[0]==='lookup_user_id'),false)
  await p.goto(site+'/?add=nobody1');await p.waitForSelector('#toast:has-text("couldn’t be found")');await context.close()
 }
 assert.deepEqual(errors,[]);console.log('Opening an invitation passed')
}finally{await b.close()}
